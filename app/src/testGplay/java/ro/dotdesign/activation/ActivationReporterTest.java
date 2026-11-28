package ro.dotdesign.activation;

import static org.junit.Assert.*;

import java.time.LocalDate;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, manifest = Config.NONE, application = android.app.Application.class)
public class ActivationReporterTest {
    @Test public void outgoingCallMustCarryDialerOriginInEitherTelecomLayout() {
        String key = dev.goodwy.rphone.controller.ConnectedCallCounterKt.APP_PLACED_CALL_EXTRA;
        android.os.Bundle nested = new android.os.Bundle();
        android.os.Bundle extras = new android.os.Bundle();
        assertFalse(dev.goodwy.rphone.controller.ConnectedCallCounterKt.isAppPlacedCall(extras));
        nested.putBoolean(key, true);
        extras.putBundle(android.telecom.TelecomManager.EXTRA_OUTGOING_CALL_EXTRAS, nested);
        assertTrue(dev.goodwy.rphone.controller.ConnectedCallCounterKt.isAppPlacedCall(extras));
        assertTrue(dev.goodwy.rphone.controller.ConnectedCallCounterKt.isAppPlacedCall(nested));
    }

    @Test public void repeatedUseOnTheSameDayDoesNotCountAsReturn() throws Exception {
        LocalDate day = LocalDate.parse("2026-11-01");
        JSONObject profile = new JSONObject().put("enrolled", day.toString());
        ActivationReporter.advance(profile, day, false, false);
        assertFalse(profile.has("configured"));
        ActivationReporter.advance(profile, day, true, false);
        assertFalse(profile.has("first_success"));
        ActivationReporter.advance(profile, day, true, true);
        ActivationReporter.advance(profile, day, true, true);
        assertEquals("2026-11-01", profile.getString("first_success"));
        assertFalse(profile.has("return_day"));
    }

    @Test public void daySevenCountsAndDayEightDoesNot() throws Exception {
        LocalDate day = LocalDate.parse("2026-11-01");
        JSONObject profile = new JSONObject().put("enrolled", day.toString());
        ActivationReporter.advance(profile, day, true, true);
        ActivationReporter.advance(profile, day.plusDays(8), true, true);
        assertFalse(profile.has("return_day"));
        ActivationReporter.advance(profile, day.plusDays(7), true, true);
        assertEquals("2026-11-08", profile.getString("return_day"));
    }

    @Test public void expiredOrEarlierObservationsDoNotChangeTheProfile() throws Exception {
        LocalDate day = LocalDate.parse("2026-11-01");
        JSONObject profile = new JSONObject().put("enrolled", day.toString());
        ActivationReporter.advance(profile, day.minusDays(1), true, true);
        ActivationReporter.advance(profile, day.plusDays(35), true, true);
        assertFalse(profile.has("configured"));
        assertFalse(profile.has("first_success"));
    }
}
