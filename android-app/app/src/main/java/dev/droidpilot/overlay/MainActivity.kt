package dev.droidpilot.overlay

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.*

class MainActivity : Activity() {

    private lateinit var statusView: TextView
    private lateinit var permBtn: Button
    private lateinit var toggleBtn: Button
    private lateinit var demoBtn: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 101)
        }
        buildUi()
    }

    override fun onResume() {
        super.onResume()
        refreshState()
    }

    private fun buildUi() {
        val dp = resources.displayMetrics.density
        val prefs = getSharedPreferences("droidpilot", MODE_PRIVATE)

        val root = ScrollView(this).apply { setBackgroundColor(0xFF0D1017.toInt()) }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((24 * dp).toInt(), (44 * dp).toInt(), (24 * dp).toInt(), (32 * dp).toInt())
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            layoutParams = LinearLayout.LayoutParams((36 * dp).toInt(), (36 * dp).toInt()).apply {
                marginEnd = (10 * dp).toInt()
            }
        })
        header.addView(TextView(this).apply {
            text = "DroidPilot"
            textSize = 28f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
        })
        col.addView(header)

        statusView = TextView(this).apply {
            textSize = 14f
            setPadding(0, (6 * dp).toInt(), 0, (20 * dp).toInt())
        }
        col.addView(statusView)

        permBtn = makeButton("Grant Draw-Over-Apps Permission", 0xFF334155.toInt(), dp) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        col.addView(permBtn)

        toggleBtn = makeButton("Start Overlay Service", 0xFF4285F4.toInt(), dp) {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Grant overlay permission first!", Toast.LENGTH_SHORT).show()
                return@makeButton
            }
            val i = Intent(this, OverlayService::class.java)
            if (OverlayService.isRunning) {
                stopService(i)
            } else {
                startForegroundService(i)
            }
            toggleBtn.postDelayed({ refreshState() }, 250)
        }
        col.addView(toggleBtn)

        demoBtn = makeButton("✨ Test Glow & Cursor Demo", 0xFF6D28D9.toInt(), dp) {
            if (!OverlayService.isRunning) {
                Toast.makeText(this, "Start Overlay Service first!", Toast.LENGTH_SHORT).show()
            } else {
                OverlayService.runDemo()
            }
        }
        col.addView(demoBtn)

        col.addView(TextView(this).apply {
            text = "Glow Theme"
            textSize = 14f
            setTextColor(0xFF94A3B8.toInt())
            setPadding(0, (20 * dp).toInt(), 0, (8 * dp).toInt())
        })

        val themeGroup = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        val savedTheme = prefs.getInt("theme", 0)
        GlowTheme.entries.forEachIndexed { idx, t ->
            themeGroup.addView(RadioButton(this).apply {
                id = idx + 100
                text = t.label
                setTextColor(Color.WHITE)
                isChecked = idx == savedTheme
                setPadding(0, 0, (16 * dp).toInt(), 0)
            })
        }
        themeGroup.setOnCheckedChangeListener { _, checkedId ->
            val idx = (checkedId - 100).coerceIn(0, GlowTheme.entries.lastIndex)
            prefs.edit().putInt("theme", idx).apply()
            pushConfig()
        }
        col.addView(themeGroup)

        col.addView(makeSwitch("Edge Glow", prefs.getBoolean("glow", true), dp) {
            prefs.edit().putBoolean("glow", it).apply(); pushConfig()
        })
        col.addView(makeSwitch("Animated Cursor & Ripple", prefs.getBoolean("cursor", true), dp) {
            prefs.edit().putBoolean("cursor", it).apply(); pushConfig()
        })
        col.addView(makeSwitch("Floating Status Pill", prefs.getBoolean("pill", true), dp) {
            prefs.edit().putBoolean("pill", it).apply(); pushConfig()
        })
        col.addView(makeSwitch("Allow LAN (0.0.0.0 — restart service)", prefs.getBoolean("allow_lan", false), dp) {
            prefs.edit().putBoolean("allow_lan", it).apply()
        })

        col.addView(TextView(this).apply {
            text = "Local API: http://127.0.0.1:${OverlayService.PORT}/health\nPC USB mode: adb forward tcp:8765 tcp:8765"
            textSize = 12f
            setTextColor(0xFF64748B.toInt())
            setPadding(0, (24 * dp).toInt(), 0, 0)
        })

        root.addView(col)
        setContentView(root)
    }

    private fun pushConfig() {
        val p = getSharedPreferences("droidpilot", MODE_PRIVATE)
        OverlayService.applyConfig(
            GlowTheme.entries.getOrElse(p.getInt("theme", 0)) { GlowTheme.GEMINI },
            p.getBoolean("glow", true),
            p.getBoolean("cursor", true),
            p.getBoolean("pill", true)
        )
    }

    private fun refreshState() {
        val hasPerm = Settings.canDrawOverlays(this)
        permBtn.visibility = if (hasPerm) Button.GONE else Button.VISIBLE
        if (OverlayService.isRunning) {
            statusView.text = "● Running on port ${OverlayService.PORT}"
            statusView.setTextColor(0xFF34D399.toInt())
            toggleBtn.text = "Stop Overlay Service"
        } else {
            statusView.text = if (hasPerm) "○ Stopped (ready to start)" else "⚠ Needs Draw-Over-Apps permission"
            statusView.setTextColor(0xFFFBBF24.toInt())
            toggleBtn.text = "Start Overlay Service"
        }
    }

    private fun makeButton(label: String, bgColor: Int, dp: Float, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            setTextColor(Color.WHITE)
            textSize = 15f
            background = GradientDrawable().apply {
                setColor(bgColor)
                cornerRadius = 14f * dp
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, (48 * dp).toInt()
            ).apply { bottomMargin = (12 * dp).toInt() }
            setOnClickListener { onClick() }
        }

    private fun makeSwitch(label: String, checked: Boolean, dp: Float, onChange: (Boolean) -> Unit): Switch =
        Switch(this).apply {
            text = label
            isChecked = checked
            setTextColor(Color.WHITE)
            textSize = 15f
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (12 * dp).toInt(), 0, (12 * dp).toInt())
            setOnCheckedChangeListener { _, isChecked -> onChange(isChecked) }
        }
}
