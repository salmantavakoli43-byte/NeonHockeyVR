package com.salmix.neonhockey

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.sqrt

class MainActivity : AppCompatActivity(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private var rotSensor: Sensor? = null
    private var accelSensor: Sensor? = null
    private lateinit var wsClient: GameWsClient
    private lateinit var padView: TouchPadView
    private lateinit var ipInput: EditText
    private lateinit var statusTv: TextView
    private lateinit var scoreTv: TextView
    private lateinit var btnP1: Button
    private lateinit var btnP2: Button
    private lateinit var btnInputMode: Button
    private lateinit var btnCalibrate: Button
    private lateinit var btnFire: Button

    private var playerId = 2
    private var useGyro = false
    private var invertAxes = false
    private var firePressed = 0

    private var rawGx = 0f
    private var rawGy = 0f
    private var zeroGx = 0f
    private var zeroGy = 0f
    private var paddleX = 0f
    private var paddleY = 0f
    private var lastEventSeq = -1

    private val mainHandler = Handler(Looper.getMainLooper())
    private val sendRunnable = object : Runnable {
        override fun run() {
            if (wsClient.isConnected) {
                val msg = String.format(Locale.US, "PHONE:%d,%.3f,%.3f,%d", playerId, paddleX, paddleY, firePressed)
                wsClient.send(msg)
            }
            mainHandler.postDelayed(this, 16L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("neon_hockey", Context.MODE_PRIVATE)
        val savedIp = prefs.getString("pc_ip", "") ?: ""
        playerId = prefs.getInt("player_id", 2)

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        rotSensor = sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
        accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        wsClient = GameWsClient(
            onStatus = { connected, text ->
                runOnUiThread {
                    statusTv.text = text
                    statusTv.setTextColor(if (connected) Color.parseColor("#10B981") else Color.parseColor("#F59E0B"))
                }
            },
            onState = { st ->
                runOnUiThread {
                    scoreTv.text = "P1  ${st.s1}  -  ${st.s2}  P2"
                    if (st.seq != lastEventSeq) {
                        lastEventSeq = st.seq
                        if (st.ev == "HIT") vibrateMs(22)
                        else if (st.ev == "G1" || st.ev == "G2") vibrateMs(90)
                    }
                }
            }
        )

        buildUi(savedIp)
        autoFindPc()
    }

    private fun buildUi(savedIp: String) {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#030712"))
            setPadding(28, 28, 28, 28)
        }

        val title = TextView(this).apply {
            text = "NEON HOCKEY VR — کنترلر اندروید"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#06B6D4"))
            gravity = Gravity.CENTER
        }
        root.addView(title, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        statusTv = TextView(this).apply {
            text = "در حال جستجوی کامپیوتر..."
            textSize = 13f
            setTextColor(Color.parseColor("#F59E0B"))
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 12)
        }
        root.addView(statusTv, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        // IP & Connect Row
        val ipRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        ipInput = EditText(this).apply {
            hint = "IP کامپیوتر (مثلا 192.168.1.10)"
            setText(savedIp)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#64748B"))
            setBackgroundColor(Color.parseColor("#111827"))
            setPadding(22, 18, 22, 18)
            textSize = 14f
        }
        val btnConnect = makeBtn("اتصال", "#06B6D4", "#020617") {
            val ip = ipInput.text.toString().trim()
            getSharedPreferences("neon_hockey", Context.MODE_PRIVATE).edit().putString("pc_ip", ip).apply()
            wsClient.connect(ip)
        }
        val btnScan = makeBtn("یافتن", "#1E293B", "#E2E8F0") { autoFindPc() }

        ipRow.addView(ipInput, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1.5f).apply { marginEnd = 8 })
        ipRow.addView(btnConnect, LinearLayout.LayoutParams(0, WRAP_CONTENT, 0.7f).apply { marginEnd = 8 })
        ipRow.addView(btnScan, LinearLayout.LayoutParams(0, WRAP_CONTENT, 0.7f))
        root.addView(ipRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = 14 })

        // Player & Input Mode Row
        val ctrlRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnP1 = makeBtn("بازیکن ۱ (آبی)", "#1E293B", "#E2E8F0") { setPlayer(1) }
        btnP2 = makeBtn("بازیکن ۲ (صورتی)", "#1E293B", "#E2E8F0") { setPlayer(2) }
        btnInputMode = makeBtn("حالت: لمسی", "#1E293B", "#38BDF8") { toggleInputMode() }

        ctrlRow.addView(btnP1, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = 8 })
        ctrlRow.addView(btnP2, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = 8 })
        ctrlRow.addView(btnInputMode, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        root.addView(ctrlRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = 12 })

        // Scoreboard
        scoreTv = TextView(this).apply {
            text = "P1  0  -  0  P2"
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#0F172A"))
            setPadding(0, 14, 0, 14)
        }
        root.addView(scoreTv, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = 12 })

        // TouchPad Arena
        padView = TouchPadView(this).apply {
            playerId = this@MainActivity.playerId
            touchControlEnabled = !useGyro
            onPadChanged = { nx, ny ->
                paddleX = nx
                paddleY = ny
            }
        }
        root.addView(padView, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { bottomMargin = 12 })

        // Mode & Action Row
        val modeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        modeRow.addView(makeBtn("هاکی", "#1E293B", "#E2E8F0") { wsClient.send("MODE:hockey") },
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = 6 })
        modeRow.addView(makeBtn("تنیس", "#1E293B", "#E2E8F0") { wsClient.send("MODE:tennis") },
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = 6 })
        modeRow.addView(makeBtn("شوتر VR", "#1E293B", "#E2E8F0") { wsClient.send("MODE:shooter") },
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = 6 })
        modeRow.addView(makeBtn("ریست", "#334155", "#FCA5A5") { wsClient.send("RESET") },
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 0.8f))
        root.addView(modeRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = 12 })

        // Bottom Calibrate + Invert + Fire Row
        val actRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnCalibrate = makeBtn("صفر ژیرو", "#064E3B", "#6EE7B7") {
            zeroGx = rawGx
            zeroGy = rawGy
            paddleX = 0f
            paddleY = 0f
            padView.updatePreview(0f, 0f)
            vibrateMs(30)
        }
        val btnInvert = makeBtn("معکوس", "#1E293B", "#FBBF24") {
            invertAxes = !invertAxes
            vibrateMs(20)
        }
        btnFire = makeBtn("شوت / شلیک", "#BE123C", "#FFFFFF") {}.apply {
            setOnTouchListener { _, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        firePressed = 1
                        vibrateMs(25)
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        firePressed = 0
                    }
                }
                false
            }
        }
        actRow.addView(btnCalibrate, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = 6 })
        actRow.addView(btnInvert, LinearLayout.LayoutParams(0, WRAP_CONTENT, 0.7f).apply { marginEnd = 6 })
        actRow.addView(btnFire, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1.1f))
        root.addView(actRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        setContentView(root)
        setPlayer(playerId)
    }

    private fun makeBtn(label: String, bgHex: String, fgHex: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 12f
            isAllCaps = false
            setBackgroundColor(Color.parseColor(bgHex))
            setTextColor(Color.parseColor(fgHex))
            setOnClickListener { onClick() }
        }
    }

    private fun setPlayer(pid: Int) {
        playerId = pid
        padView.playerId = pid
        getSharedPreferences("neon_hockey", Context.MODE_PRIVATE).edit().putInt("player_id", pid).apply()
        btnP1.setBackgroundColor(Color.parseColor(if (pid == 1) "#06B6D4" else "#1E293B"))
        btnP1.setTextColor(Color.parseColor(if (pid == 1) "#020617" else "#E2E8F0"))
        btnP2.setBackgroundColor(Color.parseColor(if (pid == 2) "#EC4899" else "#1E293B"))
        btnP2.setTextColor(Color.parseColor(if (pid == 2) "#020617" else "#E2E8F0"))
    }

    private fun toggleInputMode() {
        useGyro = !useGyro
        padView.touchControlEnabled = !useGyro
        if (useGyro) {
            zeroGx = rawGx
            zeroGy = rawGy
            btnInputMode.text = "حالت: ژیروسکوپ"
            btnInputMode.setTextColor(Color.parseColor("#34D399"))
        } else {
            btnInputMode.text = "حالت: لمسی"
            btnInputMode.setTextColor(Color.parseColor("#38BDF8"))
        }
    }

    private fun autoFindPc() {
        statusTv.text = "در حال جستجوی خودکار سرور در شبکه..."
        statusTv.setTextColor(Color.parseColor("#F59E0B"))
        DiscoveryClient.discoverPc(playerId) { ip ->
            runOnUiThread {
                if (ip != null) {
                    ipInput.setText(ip)
                    getSharedPreferences("neon_hockey", Context.MODE_PRIVATE).edit().putString("pc_ip", ip).apply()
                    wsClient.connect(ip)
                } else {
                    val existing = ipInput.text.toString().trim()
                    if (existing.isNotEmpty()) {
                        wsClient.connect(existing)
                    } else {
                        statusTv.text = "سرور پیدا نشد — IP کامپیوتر را دستی وارد کنید"
                        statusTv.setTextColor(Color.parseColor("#F87171"))
                    }
                }
            }
        }
    }

    private fun vibrateMs(ms: Long) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(ms)
                }
            }
        } catch (_: Exception) {
        }
    }

    override fun onResume() {
        super.onResume()
        rotSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        if (rotSensor == null) {
            accelSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        }
        mainHandler.post(sendRunnable)
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
        mainHandler.removeCallbacks(sendRunnable)
    }

    override fun onDestroy() {
        super.onDestroy()
        wsClient.disconnect()
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_GAME_ROTATION_VECTOR) {
            val rotMat = FloatArray(9)
            SensorManager.getRotationMatrixFromVector(rotMat, event.values)
            // Gravity vector in device coordinates: rotMat[6]=X (right+), rotMat[7]=Y (top+)
            rawGx = rotMat[6]
            rawGy = rotMat[7]
        } else if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            val ax = event.values[0]
            val ay = event.values[1]
            val az = event.values[2]
            val mag = sqrt((ax * ax + ay * ay + az * az).toDouble()).toFloat().coerceAtLeast(1f)
            rawGx = ax / mag
            rawGy = ay / mag
        }

        if (useGyro) {
            val sign = if (invertAxes) -1f else 1f
            // Tilt right -> +nx, tilt top forward -> rotMat[7] > 0 -> -ny (up on screen)
            val nx = (sign * (rawGx - zeroGx) / 0.50f).coerceIn(-1f, 1f)
            val ny = (sign * -(rawGy - zeroGy) / 0.50f).coerceIn(-1f, 1f)
            paddleX = paddleX * 0.65f + nx * 0.35f
            paddleY = paddleY * 0.65f + ny * 0.35f
            padView.updatePreview(paddleX, paddleY)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}

