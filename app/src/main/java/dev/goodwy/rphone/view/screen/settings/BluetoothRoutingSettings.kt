package dev.goodwy.rphone.view.screen.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.goodwy.rphone.R
import dev.goodwy.rphone.controller.util.*
import io.github.bootika.dotdialer.core.license.AppPlan
import io.github.bootika.dotdialer.core.license.PlanFeature
import java.io.IOException
import kotlinx.coroutines.launch

@Composable
internal fun BluetoothRoutingSettings(prefs: PreferenceManager) {
    val revision by prefs.settingsChanged.collectAsStateWithLifecycle()
    val allowed = remember(revision) { prefs.hasRouting() }
    var open by remember { mutableStateOf(false) }
    DotSettingsNavigationRow(stringResource(R.string.bt_title),
        supporting = if (allowed) stringResource(R.string.bt_hint)
        else stringResource(R.string.plan_upgrade_to, AppPlan.PLUS.displayName),
        contentActive = allowed, onClick = { open = prefs.requireFeature(PlanFeature.CALL_PRODUCTIVITY) })
    if (open && allowed) BluetoothEditor(prefs) { open = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BluetoothEditor(prefs: PreferenceManager, dismiss: () -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(context.bluetoothAllowed()) }
    val grant = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LifecycleResumeEffect(Unit) {
        granted = context.bluetoothAllowed()
        if (!prefs.hasRouting()) dismiss()
        onPauseOrDispose { }
    }
    var rules by remember { mutableStateOf<List<BluetoothRule>?>(null) }
    var error by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(granted) {
        if (granted) try { rules = BluetoothRules.read(context) } catch (_: IOException) { error = true }
    }
    ModalBottomSheet(onDismissRequest = { if (!saving) dismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Text(stringResource(R.string.bt_title), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            if (error) Text(stringResource(R.string.bt_error), color = MaterialTheme.colorScheme.error)
            val snapshot = rules
            if (!granted) {
                TextButton(onClick = { if (Build.VERSION.SDK_INT >= 31) grant.launch(Manifest.permission.BLUETOOTH_CONNECT) }) {
                    Text(stringResource(R.string.bt_permission))
                }
            } else if (snapshot != null) {
                val known = remember(snapshot) { snapshot.map { it.id }.toSet() }
                val devices by remember(known) { context.audioAccessories(known, true) }
                    .collectAsStateWithLifecycle(initialValue = emptyList())
                val indexed = devices.associateBy { it.id }
                val visible = snapshot.filter { it.id in indexed } + devices.filter { it.id !in known }
                    .sortedBy { it.label }.map { BluetoothRule(it.id) }
                val device = indexed[selected]
                if (device != null) {
                    Text(device.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                    val current = visible.first { it.id == device.id }.choice
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                        AudioChoices(current, device.calls) { choice ->
                            rules = visible.map { if (it.id == device.id) it.copy(choice = choice) else it } +
                                snapshot.filter { it.id !in indexed }
                            selected = null
                        }
                    }
                    TextButton(onClick = { selected = null }) { Text(stringResource(R.string.cancel)) }
                } else {
                    Text(stringResource(if (visible.isEmpty()) R.string.bt_empty else R.string.bt_order),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Box(Modifier.weight(1f, fill = false)) {
                        BluetoothRows(visible, indexed, { selected = it }) { id, step ->
                            rules = visible.moveDevice(id, step) + snapshot.filter { it.id !in indexed }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = dismiss, enabled = !saving) { Text(stringResource(R.string.cancel)) }
                        Button(enabled = visible.isNotEmpty() && !saving, onClick = {
                            if (!prefs.requireFeature(PlanFeature.CALL_PRODUCTIVITY)) return@Button dismiss()
                            saving = true
                            scope.launch {
                                val saved = try { BluetoothRules.save(context, prefs, snapshot) }
                                    catch (_: IOException) { false }
                                saving = false
                                if (saved) dismiss() else error = true
                            }
                        }) { Text(stringResource(R.string.save)) }
                    }
                }
            } else if (!error) CircularProgressIndicator()
        }
    }
}

private fun AudioChoice.label() = when (this) {
    AudioChoice.AUTO -> R.string.bt_auto
    AudioChoice.DEVICE -> R.string.audio_route_bluetooth
    AudioChoice.PHONE -> R.string.audio_route_handset
    AudioChoice.SPEAKER -> R.string.audio_route_speaker
}

@Composable
private fun AudioChoices(current: AudioChoice, calls: Boolean, change: (AudioChoice) -> Unit) {
    for (choice in AudioChoice.entries) {
        val enabled = choice != AudioChoice.DEVICE || calls
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).selectable(choice == current,
            enabled = enabled, role = Role.RadioButton, onClick = { change(choice) }),
            verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = choice == current, onClick = null, enabled = enabled)
            Spacer(Modifier.width(14.dp))
            Text(stringResource(choice.label()), Modifier.alpha(if (enabled) 1f else .45f))
        }
    }
}

@Composable
internal fun BluetoothRows(
    rules: List<BluetoothRule>, devices: Map<String, AudioAccessory>, edit: (String) -> Unit,
    move: (String, Int) -> Unit,
) {
    val currentMove by rememberUpdatedState(move)
    val up = stringResource(R.string.bt_up)
    val down = stringResource(R.string.bt_down)
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 350.dp).padding(vertical = 8.dp)) {
        itemsIndexed(rules, key = { _, rule -> rule.id }) { index, rule ->
            val device = devices.getValue(rule.id)
            Row(Modifier.fillMaxWidth().heightIn(min = 76.dp).semantics {
                customActions = buildList {
                    if (index > 0) add(CustomAccessibilityAction(up) { move(rule.id, -1); true })
                    if (index < rules.lastIndex) add(CustomAccessibilityAction(down) { move(rule.id, 1); true })
                }
            }, verticalAlignment = Alignment.CenterVertically) {
                Text("${index + 1}", Modifier.width(28.dp), color = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f).clickable { edit(rule.id) }.padding(vertical = 12.dp)) {
                    Text(device.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                    val state = if (device.connected) R.string.bt_connected else R.string.bt_disconnected
                    Text(stringResource(state) + " · " + stringResource(rule.choice.label()),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (rules.size > 1) Box(Modifier.size(48.dp).pointerInput(rule.id) {
                    var offset = 0f
                    val distance = 76.dp.toPx()
                    detectVerticalDragGestures(onDragStart = { offset = 0f }) { change, amount ->
                        change.consume()
                        offset += amount
                        while (kotlin.math.abs(offset) >= distance * .65f) {
                            val step = if (offset > 0) 1 else -1
                            currentMove(rule.id, step)
                            offset -= step * distance
                        }
                    }
                }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.DragHandle, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
