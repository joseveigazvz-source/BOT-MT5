package com.privacyscreen.filter

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings

/**
 * Actividad invisible: arrancar el servicio desde una actividad permite a Android
 * conceder el uso de la cámara (modo guardián) aunque se active desde los ajustes rápidos.
 */
class ToggleActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        when {
            PrivacyService.isRunning -> PrivacyService.stop(this)
            Settings.canDrawOverlays(this) -> PrivacyService.start(this)
            else -> startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        finish()
    }
}
