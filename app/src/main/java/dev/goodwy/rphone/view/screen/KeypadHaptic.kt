package dev.goodwy.rphone.view.screen

import android.content.Context
import dev.goodwy.rphone.controller.util.PreferenceManager
import dev.goodwy.rphone.view.components.performAppHaptic

internal fun performKeypadHaptic(context: Context, prefs: PreferenceManager) {
    if (!prefs.getBoolean(PreferenceManager.KEY_APP_HAPTICS, true)) return
    performAppHaptic(
        context,
        prefs.getString(PreferenceManager.KEY_HAPTICS_STRENGTH, "light") ?: "light",
        prefs.getFloat(PreferenceManager.KEY_HAPTICS_CUSTOM_INTENSITY, 0.5f),
    )
}
