package com.privacyscreen.filter

import android.Manifest
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var statusText: TextView
    private lateinit var toggleButton: MaterialButton
    private lateinit var intensityLabel: TextView
    private lateinit var intensitySeek: SeekBar
    private lateinit var densityLabel: TextView
    private lateinit var densitySeek: SeekBar
    private lateinit var patternGroup: RadioGroup
    private lateinit var guardSwitch: MaterialSwitch
    private lateinit var emptySwitch: MaterialSwitch

    private var pendingStart = false
    private var updatingUi = false

    private val cameraPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                prefs.edit().putBoolean(Prefs.KEY_GUARD, true).apply()
            } else {
                Toast.makeText(this, "Sin permiso de cámara el modo guardián no puede funcionar", Toast.LENGTH_LONG).show()
            }
            refreshUi()
        }

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val runningListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == Prefs.KEY_RUNNING || key == Prefs.KEY_GUARD) refreshUi()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs.get(this)

        statusText = findViewById(R.id.statusText)
        toggleButton = findViewById(R.id.toggleButton)
        intensityLabel = findViewById(R.id.intensityLabel)
        intensitySeek = findViewById(R.id.intensitySeek)
        densityLabel = findViewById(R.id.densityLabel)
        densitySeek = findViewById(R.id.densitySeek)
        patternGroup = findViewById(R.id.patternGroup)
        guardSwitch = findViewById(R.id.guardSwitch)
        emptySwitch = findViewById(R.id.emptySwitch)

        toggleButton.setOnClickListener { onToggle() }

        intensitySeek.setOnSeekBarChangeListener(object : SimpleSeekListener() {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                intensityLabel.text = "Intensidad: $progress%"
                if (!updatingUi) prefs.edit().putInt(Prefs.KEY_INTENSITY, progress).apply()
            }
        })
        densitySeek.setOnSeekBarChangeListener(object : SimpleSeekListener() {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                densityLabel.text = "Finura de la rejilla: $progress px"
                if (!updatingUi) prefs.edit().putInt(Prefs.KEY_DENSITY, progress).apply()
            }
        })
        patternGroup.setOnCheckedChangeListener { _, id ->
            if (updatingUi) return@setOnCheckedChangeListener
            val pattern = when (id) {
                R.id.patternNone -> 0
                R.id.patternHorizontal -> 1
                R.id.patternVertical -> 2
                else -> 3
            }
            prefs.edit().putInt(Prefs.KEY_PATTERN, pattern).apply()
            refreshUi()
        }
        guardSwitch.setOnCheckedChangeListener { _, checked ->
            if (updatingUi) return@setOnCheckedChangeListener
            if (checked && !hasCamera()) {
                cameraPermission.launch(Manifest.permission.CAMERA)
            } else {
                prefs.edit().putBoolean(Prefs.KEY_GUARD, checked).apply()
            }
            refreshUi()
        }
        emptySwitch.setOnCheckedChangeListener { _, checked ->
            if (!updatingUi) prefs.edit().putBoolean(Prefs.KEY_GUARD_EMPTY, checked).apply()
        }
    }

    override fun onStart() {
        super.onStart()
        prefs.registerOnSharedPreferenceChangeListener(runningListener)
    }

    override fun onStop() {
        prefs.unregisterOnSharedPreferenceChangeListener(runningListener)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        if (pendingStart && Settings.canDrawOverlays(this)) {
            pendingStart = false
            startFilter()
        }
        refreshUi()
    }

    private fun hasCamera() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun onToggle() {
        if (PrivacyService.isRunning) {
            PrivacyService.stop(this)
            toggleButton.postDelayed({ refreshUi() }, 300)
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            AlertDialog.Builder(this)
                .setTitle("Permiso necesario")
                .setMessage("Para poner el filtro encima de todas las apps, activa «Mostrar sobre otras apps» para Filtro Privacidad en la siguiente pantalla y vuelve atrás.")
                .setPositiveButton("Ir a ajustes") { _, _ ->
                    pendingStart = true
                    startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                    )
                }
                .setNegativeButton("Cancelar", null)
                .show()
            return
        }
        startFilter()
    }

    private fun startFilter() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        PrivacyService.start(this)
        toggleButton.postDelayed({ refreshUi() }, 300)
    }

    private fun refreshUi() {
        updatingUi = true
        val running = PrivacyService.isRunning
        statusText.text = if (running) "● Activado" else "○ Desactivado"
        toggleButton.text = if (running) "Desactivar filtro" else "Activar filtro"

        val intensity = prefs.getInt(Prefs.KEY_INTENSITY, Prefs.DEFAULT_INTENSITY)
        intensitySeek.progress = intensity
        intensityLabel.text = "Intensidad: $intensity%"

        val density = prefs.getInt(Prefs.KEY_DENSITY, Prefs.DEFAULT_DENSITY)
        densitySeek.progress = density
        densityLabel.text = "Finura de la rejilla: $density px"

        val pattern = prefs.getInt(Prefs.KEY_PATTERN, Prefs.DEFAULT_PATTERN)
        patternGroup.check(
            when (pattern) {
                0 -> R.id.patternNone
                1 -> R.id.patternHorizontal
                2 -> R.id.patternVertical
                else -> R.id.patternGrid
            }
        )
        densitySeek.isEnabled = pattern != 0

        val guardOn = prefs.getBoolean(Prefs.KEY_GUARD, false) && hasCamera()
        guardSwitch.isChecked = guardOn
        emptySwitch.isChecked = prefs.getBoolean(Prefs.KEY_GUARD_EMPTY, false)
        emptySwitch.isEnabled = guardOn
        updatingUi = false
    }

    private abstract class SimpleSeekListener : SeekBar.OnSeekBarChangeListener {
        override fun onStartTrackingTouch(seekBar: SeekBar?) {}
        override fun onStopTrackingTouch(seekBar: SeekBar?) {}
    }
}
