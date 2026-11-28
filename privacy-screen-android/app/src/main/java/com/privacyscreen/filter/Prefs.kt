package com.privacyscreen.filter

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    private const val FILE = "privacy_prefs"

    const val KEY_INTENSITY = "intensity"      // 10..100 (%)
    const val KEY_PATTERN = "pattern"          // 0 ninguno, 1 horizontal, 2 vertical, 3 rejilla
    const val KEY_DENSITY = "density"          // periodo de la rejilla en píxeles (2..10)
    const val KEY_GUARD = "guard"              // modo guardián (cámara)
    const val KEY_GUARD_EMPTY = "guard_empty"  // tapar si no hay nadie mirando
    const val KEY_RUNNING = "running"

    const val DEFAULT_INTENSITY = 55
    const val DEFAULT_PATTERN = 2
    const val DEFAULT_DENSITY = 3

    fun get(context: Context): SharedPreferences =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}
