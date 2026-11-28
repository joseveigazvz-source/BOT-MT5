package com.privacyscreen.filter

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Botón "Desactivar" de la notificación. */
class StopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        PrivacyService.stop(context)
    }
}
