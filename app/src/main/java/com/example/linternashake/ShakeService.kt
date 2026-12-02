package com.example.linternashake

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import kotlin.math.abs
import kotlin.math.sqrt

class ShakeService : Service(), SensorEventListener {

    companion object {
        @Volatile
        var running = false

        private const val CHANNEL_ID = "shake"

        // Cuánto tiene que desviarse la aceleración de la gravedad para contar
        // como sacudida (m/s²). Sube el valor si se activa sin querer, bájalo si
        // cuesta que detecte las sacudidas.
        private const val SHAKE_THRESHOLD = 13f

        // Tiempo mínimo entre dos sacudidas para no contar la misma dos veces.
        private const val MIN_GAP_MS = 250L

        // Si pasa más de esto sin sacudir, el contador vuelve a cero.
        private const val RESET_MS = 1200L

        // Pausa tras encender/apagar para evitar rebotes.
        private const val COOLDOWN_MS = 1500L
    }

    private lateinit var sensorManager: SensorManager
    private lateinit var cameraManager: CameraManager
    private var cameraId: String? = null
    private var torchOn = false
    private var wakeLock: PowerManager.WakeLock? = null

    private var count = 0
    private var lastShake = 0L
    private var lastToggle = 0L

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(id: String, enabled: Boolean) {
            if (id == cameraId) torchOn = enabled
        }
    }

    override fun onCreate() {
        super.onCreate()
        running = true

        cameraManager = getSystemService(CAMERA_SERVICE) as CameraManager
        cameraId = cameraManager.cameraIdList.firstOrNull { id ->
            val c = cameraManager.getCameraCharacteristics(id)
            c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        }
        cameraManager.registerTorchCallback(torchCallback, null)

        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME)

        // Mantiene la CPU despierta para seguir leyendo el sensor con la pantalla apagada.
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "linternashake:wl").apply {
            acquire()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Servicio de sacudidas", NotificationManager.IMPORTANCE_LOW)
        )
        val notification: Notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("Linterna por sacudidas activa")
            .setContentText("Sacude el móvil para encender o apagar la linterna")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setOngoing(true)
            .build()
        startForeground(1, notification)
        return START_STICKY
    }

    override fun onSensorChanged(event: SensorEvent) {
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val force = abs(sqrt(x * x + y * y + z * z) - SensorManager.GRAVITY_EARTH)
        if (force < SHAKE_THRESHOLD) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastShake < MIN_GAP_MS) return
        if (now - lastShake > RESET_MS) count = 0

        lastShake = now
        count++

        val needed = getSharedPreferences("cfg", MODE_PRIVATE).getInt("shakes", 3)
        if (count >= needed && now - lastToggle > COOLDOWN_MS) {
            count = 0
            lastToggle = now
            toggleTorch()
        }
    }

    private fun toggleTorch() {
        val id = cameraId ?: return
        try {
            cameraManager.setTorchMode(id, !torchOn)
        } catch (e: Exception) {
            // Si la cámara está en uso por otra app, simplemente no hace nada.
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        running = false
        sensorManager.unregisterListener(this)
        cameraManager.unregisterTorchCallback(torchCallback)
        wakeLock?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }
}
