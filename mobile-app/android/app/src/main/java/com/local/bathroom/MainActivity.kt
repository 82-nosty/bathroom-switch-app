package com.local.bathroom

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var statusText: TextView
    private lateinit var btnOn: Button
    private lateinit var btnOff: Button
    private lateinit var btnToggle: Button
    private lateinit var btnCancel: Button
    private lateinit var btnCheck: Button
    private lateinit var btnSetup: Button
    private lateinit var setupPanel: LinearLayout
    private lateinit var valOnText: TextView
    private lateinit var valOffText: TextView
    private lateinit var urlEdit: EditText
    private lateinit var tokenEdit: EditText

    private var checkEnabled = true
    private var setupMode = false
    private var angleOn = 70
    private var angleOff = 110

    private val handler = Handler(Looper.getMainLooper())
    private val pollTask = object : Runnable {
        override fun run() {
            sendApi("/api/status")
            handler.postDelayed(this, 2000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("cfg", Context.MODE_PRIVATE)

        val scroll = ScrollView(this).apply { setBackgroundColor(Color.parseColor("#1E1E2E")) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 60, 40, 60)
        }
        scroll.addView(root)

        val title = TextView(this).apply {
            text = "화장실 스위치"
            textSize = 22f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 30)
        }
        root.addView(title)

        statusText = TextView(this).apply {
            text = "연결 중..."
            textSize = 20f
            setTextColor(Color.BLACK)
            gravity = Gravity.CENTER
            setPadding(24, 36, 24, 36)
            setBackgroundColor(Color.LTGRAY)
        }
        root.addView(statusText, lp(0, 24))

        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnOn = makeBtn("불 켜기 (ON)", "#89B4FA") { sendApi("/api/on") }
        btnOff = makeBtn("불 끄기 (OFF)", "#F38BA8") { sendApi("/api/off") }
        row1.addView(btnOn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = 12 })
        row1.addView(btnOff, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(row1, lp(0, 16))

        btnToggle = makeBtn("토글 (TOGGLE)", "#F9E2AF") { sendApi("/api/toggle") }
        root.addView(btnToggle, lp(0, 16))

        btnCancel = makeBtn("경고음 취소", "#EBA0AC") { sendApi("/api/cancel") }.apply { visibility = View.GONE }
        root.addView(btnCancel, lp(0, 16))

        btnCheck = makeBtn("상태 체크: ...", "#A6E3A1") { sendApi("/api/config?check=" + if (checkEnabled) "0" else "1") }
        root.addView(btnCheck, lp(0, 16))

        btnSetup = makeBtn("각도 설정 모드", "#585B70") { sendApi("/api/setup?mode=" + if (setupMode) "0" else "1") }
        root.addView(btnSetup, lp(0, 20))

        setupPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(20, 20, 20, 20)
            setBackgroundColor(Color.parseColor("#313244"))
        }
        valOnText = TextView(this).apply { setTextColor(Color.WHITE); textSize = 16f }
        valOffText = TextView(this).apply { setTextColor(Color.WHITE); textSize = 16f }
        setupPanel.addView(makeAngleRow("ON", valOnText) { d ->
            val next = (angleOn + d).coerceIn(0, 180)
            sendApi("/api/config?angleOn=$next&test=on")
        })
        setupPanel.addView(makeAngleRow("OFF", valOffText) { d ->
            val next = (angleOff + d).coerceIn(0, 180)
            sendApi("/api/config?angleOff=$next&test=off")
        })
        root.addView(setupPanel, lp(0, 24))

        urlEdit = EditText(this).apply {
            setText(prefs.getString("url", "http://bathroom.local:18088"))
            hint = "http://IP:18088"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
        }
        tokenEdit = EditText(this).apply {
            setText(prefs.getString("token", ""))
            hint = "API 토큰 (선택)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
        }
        val saveUrlBtn = makeBtn("서버 주소/토큰 저장", "#89B4FA") {
            prefs.edit()
                .putString("url", urlEdit.text.toString().trim())
                .putString("token", tokenEdit.text.toString().trim())
                .apply()
            sendApi("/api/status")
        }
        root.addView(urlEdit, lp(0, 10))
        root.addView(tokenEdit, lp(0, 10))
        root.addView(saveUrlBtn, lp(0, 10))

        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        handler.post(pollTask)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(pollTask)
    }

    private fun makeAngleRow(label: String, valTv: TextView, onStep: (Int) -> Unit): LinearLayout {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        valTv.text = "$label: "
        row.addView(valTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f))
        for (d in listOf(-5, -1, 1, 5)) {
            val b = Button(this).apply {
                text = if (d > 0) "+$d" else "$d"
                setOnClickListener { onStep(d) }
            }
            row.addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        return row
    }

    private fun makeBtn(label: String, hex: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        setBackgroundColor(Color.parseColor(hex))
        setTextColor(Color.BLACK)
        setOnClickListener { onClick() }
    }

    private fun lp(top: Int, bottom: Int) = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = top; bottomMargin = bottom }

    private fun sendApi(path: String) {
        val base = urlEdit.text.toString().trim().trimEnd('/')
        val tok = tokenEdit.text.toString().trim()
        if (base.isEmpty()) return

        thread {
            try {
                val conn = (URL(base + path).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 2500
                    readTimeout = 2500
                    setRequestProperty("X-App-Client", "BathroomSwitchApp-v1")
                    if (tok.isNotEmpty()) setRequestProperty("X-Token", tok)
                }
                val code = conn.responseCode
                if (code == 200) {
                    val body = conn.inputStream.bufferedReader().readText()
                    val j = JSONObject(body)
                    runOnUiThread { render(j) }
                }
                conn.disconnect()
            } catch (_: Exception) {}
        }
    }

    private fun render(j: JSONObject) {
        val light = j.optBoolean("light", false)
        val virt = j.optBoolean("virtual", false)
        checkEnabled = j.optBoolean("check", true)
        val alarm = j.optBoolean("alarm", false)
        setupMode = j.optBoolean("setup", false)
        angleOn = j.optInt("angleOn", 70)
        angleOff = j.optInt("angleOff", 110)

        when {
            setupMode -> {
                statusText.text = "설정 모드 (일반 제어 OFF)"
                statusText.setBackgroundColor(Color.parseColor("#F9E2AF"))
            }
            alarm -> {
                statusText.text = "전환 실패 알람!"
                statusText.setBackgroundColor(Color.parseColor("#F38BA8"))
            }
            else -> {
                statusText.text = (if (light) "켜짐 (ON)" else "꺼짐 (OFF)") + " | LV:" + (if (virt) "ON" else "OFF")
                statusText.setBackgroundColor(Color.parseColor(if (light) "#A6E3A1" else "#585B70"))
            }
        }
        btnOn.isEnabled = !setupMode
        btnOff.isEnabled = !setupMode
        btnToggle.isEnabled = !setupMode
        btnCancel.visibility = if (alarm) View.VISIBLE else View.GONE
        btnCheck.text = if (checkEnabled) "상태 체크: 사용 중 (TC)" else "상태 체크: 꺼짐 (FC)"
        btnSetup.text = if (setupMode) "각도 설정 모드 (종료)" else "각도 설정 모드 진입"
        setupPanel.visibility = if (setupMode) View.VISIBLE else View.GONE
        valOnText.text = "ON: ${angleOn}°"
        valOffText.text = "OFF: ${angleOff}°"
    }
}

