package ro.dotdesign.activation;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.util.AtomicFile;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import org.json.JSONArray;
import org.json.JSONObject;

/** Reports only UTC days and an install-scoped random token, independently of licensing. */
public final class ActivationReporter {
    private static final long MAX_AGE_DAYS = 35;
    private static ActivationReporter instance;

    private final Context app;
    private final String endpoint;
    private final boolean test;
    private final BooleanSupplier allowed;
    private final AtomicFile file;
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private final AtomicInteger generation = new AtomicInteger();
    private boolean retryScheduled;

    public static synchronized ActivationReporter get(
            Context context, String endpoint, boolean test, BooleanSupplier allowed) {
        if (instance == null) instance = new ActivationReporter(context, endpoint, test, allowed);
        return instance;
    }

    private ActivationReporter(Context context, String endpoint, boolean test, BooleanSupplier allowed) {
        this.app = context.getApplicationContext();
        this.endpoint = endpoint;
        this.test = test;
        this.allowed = allowed;
        this.file = new AtomicFile(new File(app.getNoBackupFilesDir(), "product-activation-v1.json"));
    }

    public void observe(boolean configured, boolean success) {
        int current = generation.get();
        boolean collect = allowed.getAsBoolean();
        LocalDate day = LocalDate.now(ZoneOffset.UTC);
        worker.execute(() -> {
            if (!collect || !currentConsent(current)) {
                if (!allowed.getAsBoolean()) eraseLocalProfile();
                return;
            }
            try {
                JSONObject state = read();
                JSONObject profile = state.optJSONObject("profile");
                if (profile == null) {
                    PackageInfo info = app.getPackageManager().getPackageInfo(app.getPackageName(), 0);
                    boolean fresh = info.firstInstallTime > 0 && info.firstInstallTime == info.lastUpdateTime;
                    profile = new JSONObject().put("token", UUID.randomUUID().toString())
                            .put("cohort", (test ? "test_" : "") + (fresh ? "new" : "update"))
                            .put("enrolled", day.toString());
                    state.put("profile", profile);
                }
                advance(profile, day, configured, success);
                write(state);
                deliver();
            } catch (Exception ignored) {
                scheduleRetry();
            }
        });
    }

    public void revoke() {
        generation.incrementAndGet();
        worker.execute(this::eraseLocalProfile);
    }

    private void eraseLocalProfile() {
        try {
            JSONObject state = read();
            JSONObject profile = state.optJSONObject("profile");
            if (profile != null) {
                JSONArray erase = state.optJSONArray("erase");
                if (erase == null) erase = new JSONArray();
                erase.put(profile.getString("token"));
                state.put("erase", erase);
                state.remove("profile");
                state.remove("ack");
                write(state);
            }
            deliver();
        } catch (Exception ignored) {
            scheduleRetry();
        }
    }

    static void advance(JSONObject profile, LocalDate day, boolean configured, boolean success)
            throws org.json.JSONException {
        LocalDate enrolled = LocalDate.parse(profile.getString("enrolled"));
        if (day.isBefore(enrolled) || !day.isBefore(enrolled.plusDays(MAX_AGE_DAYS))) return;
        if ((configured || success) && !profile.has("configured")) profile.put("configured", day.toString());
        if (!success || day.isBefore(LocalDate.parse(profile.getString("configured")))) return;
        if (!profile.has("first_success")) {
            profile.put("first_success", day.toString());
        } else if (!profile.has("return_day")) {
            LocalDate first = LocalDate.parse(profile.getString("first_success"));
            if (day.isAfter(first) && !day.isAfter(first.plusDays(7))) profile.put("return_day", day.toString());
        }
    }

    private JSONObject read() throws Exception {
        try {
            return new JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
        } catch (FileNotFoundException missing) {
            return new JSONObject();
        }
    }

    private void write(JSONObject value) throws Exception {
        FileOutputStream output = file.startWrite();
        try {
            output.write(value.toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(output);
        } catch (Exception error) {
            file.failWrite(output);
            throw error;
        }
    }

    private void deliver() throws Exception {
        JSONObject state = read();
        JSONArray erase = state.optJSONArray("erase");
        while (erase != null && erase.length() > 0) {
            if (!post(new JSONObject().put("erase", erase.getString(0)), () -> true)) {
                scheduleRetry();
                return;
            }
            erase.remove(0);
            write(state);
        }
        JSONObject profile = state.optJSONObject("profile");
        int current = generation.get();
        if (profile == null || !currentConsent(current)
                || !LocalDate.now(ZoneOffset.UTC).isBefore(LocalDate.parse(profile.getString("enrolled")).plusDays(MAX_AGE_DAYS))) {
            return;
        }
        String value = profile.toString();
        if (value.equals(state.optString("ack"))) return;
        if (post(profile, () -> currentConsent(current))) {
            state.put("ack", value);
            write(state);
        } else if (currentConsent(current)) {
            scheduleRetry();
        }
    }

    private boolean currentConsent(int current) {
        return generation.get() == current && allowed.getAsBoolean();
    }

    private boolean post(JSONObject body, BooleanSupplier permitted) throws Exception {
        if (!permitted.getAsBoolean()) return false;
        byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
        HttpURLConnection connection = (HttpURLConnection) new URL(endpoint).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        connection.setRequestMethod("POST");
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type", "application/json");
        connection.setFixedLengthStreamingMode(bytes.length);
        try {
            if (!permitted.getAsBoolean()) return false;
            try (java.io.OutputStream output = connection.getOutputStream()) { output.write(bytes); }
            if (connection.getResponseCode() != 200) return false;
            try (InputStream input = connection.getInputStream()) {
                ByteArrayOutputStream reply = new ByteArrayOutputStream();
                byte[] block = new byte[128];
                int length;
                while ((length = input.read(block)) != -1) {
                    if (reply.size() + length > 256) return false;
                    reply.write(block, 0, length);
                }
                return Boolean.TRUE.equals(new JSONObject(reply.toString("UTF-8")).opt("accepted"));
            }
        } finally {
            connection.disconnect();
        }
    }

    private void scheduleRetry() {
        if (retryScheduled) return;
        retryScheduled = true;
        worker.schedule(() -> {
            retryScheduled = false;
            try {
                if (allowed.getAsBoolean()) deliver(); else eraseLocalProfile();
            } catch (Exception ignored) {
                scheduleRetry();
            }
        }, 5, TimeUnit.MINUTES);
    }
}
