package com.example.linternashake

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var toggle: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        val prefs = getSharedPreferences("cfg", MODE_PRIVATE)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
        }

        val title = TextView(this).apply {
            text = "Linterna por sacudidas"
            textSize = 24f
        }

        val info = TextView(this).apply {
            textSize = 18f
            setPadding(0, 48, 0, 16)
        }

        val seek = SeekBar(this).apply {
            min = 2
            max = 6
            progress = prefs.getInt("shakes", 3)
        }
        info.text = "Sacudidas necesarias: ${seek.progress}"
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                prefs.edit().putInt("shakes", p).apply()
                info.text = "Sacudidas necesarias: $p"
            }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) {}
        })

        toggle = Button(this).apply {
            setOnClickListener {
                val intent = Intent(this@MainActivity, ShakeService::class.java)
                val willRun = !ShakeService.running
                if (willRun) startForegroundService(intent) else stopService(intent)
                text = if (willRun) "Parar servicio" else "Activar servicio"
            }
        }

        val help = TextView(this).apply {
            textSize = 14f
            setPadding(0, 64, 0, 0)
            text = "Para que funcione con la pantalla bloqueada en MIUI: activa el inicio " +
                "automático de esta app y pon el ahorro de batería en \"Sin restricciones\"."
        }

        layout.addView(title)
        layout.addView(info)
        layout.addView(seek)
        layout.addView(toggle)
        layout.addView(help)
        setContentView(layout)
    }

    override fun onResume() {
        super.onResume()
        toggle.text = if (ShakeService.running) "Parar servicio" else "Activar servicio"
    }
}
