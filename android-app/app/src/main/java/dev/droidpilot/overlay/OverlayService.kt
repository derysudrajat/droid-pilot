package dev.droidpilot.overlay

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.*
import android.view.Gravity
import android.view.WindowManager
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.Executors

class OverlayService : Service() {

    companion object {
        const val PORT = 8765
        private const val CHANNEL_ID = "droidpilot_overlay"
        private const val NOTIF_ID = 7701

        @Volatile var isRunning = false
        @Volatile private var instance: OverlayService? = null

        fun applyConfig(theme: GlowTheme, glow: Boolean, cursor: Boolean, pill: Boolean) {
            instance?.mainHandler?.post {
                instance?.overlayView?.apply {
                    this.theme = theme
                    this.enableGlow = glow
                    this.enableCursor = cursor
                    this.enablePill = pill
                }
            }
        }

        fun runDemo() {
            val svc = instance ?: return
            val v = svc.overlayView ?: return
            svc.mainHandler.post {
                val w = v.width.coerceAtLeast(800).toFloat()
                val h = v.height.coerceAtLeast(800).toFloat()
                v.showActive("Demo mode active...", 4800L)
                svc.mainHandler.postDelayed({ v.showTap(w * 0.30f, h * 0.35f, "Tapping target #1") }, 450L)
                svc.mainHandler.postDelayed({ v.showTap(w * 0.72f, h * 0.48f, "Tapping target #2") }, 1350L)
                svc.mainHandler.postDelayed({
                    v.showSwipe(w * 0.65f, h * 0.72f, w * 0.35f, h * 0.30f, 520L, "Swiping screen...")
                }, 2200L)
                svc.mainHandler.postDelayed({ v.hideAll() }, 3800L)
            }
        }
    }

    private lateinit var wm: WindowManager
    private var overlayView: OverlayView? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var serverSocket: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool()

    override fun onCreate() {
        super.onCreate()
        instance = this
        isRunning = true
        startForegroundNotif()
        attachOverlay()
        startHttpServer()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY
    override fun onBind(intent: Intent?): IBinder? = null

    private fun startForegroundNotif() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "DroidPilot Overlay", NotificationManager.IMPORTANCE_LOW)
        )
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val notif = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("DroidPilot Overlay Active")
            .setContentText("Listening on port $PORT")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun attachOverlay() {
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val prefs = getSharedPreferences("droidpilot", MODE_PRIVATE)
        val view = OverlayView(this).apply {
            theme = GlowTheme.entries.getOrElse(prefs.getInt("theme", 0)) { GlowTheme.GEMINI }
            enableGlow = prefs.getBoolean("glow", true)
            enableCursor = prefs.getBoolean("cursor", true)
            enablePill = prefs.getBoolean("pill", true)
            visibility = android.view.View.INVISIBLE
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val im = getSystemService(android.hardware.input.InputManager::class.java)
                ((im?.maximumObscuringOpacityForTouch ?: 0.8f) * 0.98f).coerceIn(0.1f, 0.78f)
            } else {
                0.78f
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        wm.addView(view, params)
        overlayView = view
    }

    private fun startHttpServer() {
        val allowLan = getSharedPreferences("droidpilot", MODE_PRIVATE).getBoolean("allow_lan", false)
        val host = if (allowLan) "0.0.0.0" else "127.0.0.1"
        pool.execute {
            try {
                val ss = ServerSocket(PORT, 16, InetAddress.getByName(host))
                serverSocket = ss
                while (isRunning && !ss.isClosed) {
                    val client = ss.accept()
                    pool.execute { handleClient(client) }
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            s.soTimeout = 3000
            val input = BufferedInputStream(s.getInputStream())
            val reqLine = readLine(input) ?: return
            val parts = reqLine.split(" ")
            if (parts.size < 2) return
            val rawTarget = parts[1]

            var contentLength = 0
            while (true) {
                val h = readLine(input) ?: break
                if (h.isEmpty()) break
                if (h.lowercase().startsWith("content-length:")) {
                    contentLength = h.substringAfter(":").trim().toIntOrNull() ?: 0
                }
            }

            val body = if (contentLength in 1..65536) {
                val buf = ByteArray(contentLength)
                var read = 0
                while (read < contentLength) {
                    val n = input.read(buf, read, contentLength - read)
                    if (n <= 0) break
                    read += n
                }
                String(buf, 0, read, Charsets.UTF_8)
            } else ""

            val path = rawTarget.substringBefore("?")
            val params = parseQuery(rawTarget.substringAfter("?", ""))
            if (body.trim().startsWith("{")) {
                try {
                    val obj = JSONObject(body)
                    obj.keys().forEach { k -> params[k] = obj.optString(k, "") }
                } catch (_: Exception) {}
            }

            val resp = dispatch(path, params)
            writeJson(s.getOutputStream(), 200, resp)
        }
    }

    private fun dispatch(path: String, p: Map<String, String>): String {
        val v = overlayView
        when (path) {
            "/health" -> {
                val res = JSONObject()
                    .put("ok", true)
                    .put("app", "DroidPilot")
                    .put("version", "0.1.0")
                    .put("width", v?.width ?: 0)
                    .put("height", v?.height ?: 0)
                    .put("theme", v?.theme?.name ?: "GEMINI")
                return res.toString()
            }
            "/glow", "/status" -> {
                val active = p["active"]?.lowercase() != "false"
                val label = p["label"] ?: p["text"]
                val timeout = p["timeout_ms"]?.toLongOrNull() ?: 5000L
                val themeArg = p["theme"]?.uppercase()
                mainHandler.post {
                    themeArg?.let { t -> GlowTheme.entries.firstOrNull { it.name == t }?.let { v?.theme = it } }
                    if (active) v?.showActive(label, timeout) else v?.hideAll()
                }
            }
            "/tap" -> {
                val x = p["x"]?.toFloatOrNull() ?: 0f
                val y = p["y"]?.toFloatOrNull() ?: 0f
                val label = p["label"] ?: "Tap (${x.toInt()}, ${y.toInt()})"
                mainHandler.post { v?.showTap(x, y, label) }
            }
            "/swipe" -> {
                val x1 = p["x1"]?.toFloatOrNull() ?: 0f
                val y1 = p["y1"]?.toFloatOrNull() ?: 0f
                val x2 = p["x2"]?.toFloatOrNull() ?: 0f
                val y2 = p["y2"]?.toFloatOrNull() ?: 0f
                val dur = p["duration_ms"]?.toLongOrNull() ?: 320L
                val label = p["label"] ?: "Swiping..."
                mainHandler.post { v?.showSwipe(x1, y1, x2, y2, dur, label) }
            }
            "/hide" -> mainHandler.post { v?.hideAll() }
            else -> return """{"ok":false,"error":"unknown route"}"""
        }
        return """{"ok":true}"""
    }

    private fun readLine(input: BufferedInputStream): String? {
        val sb = StringBuilder()
        var b = input.read()
        if (b == -1) return null
        while (b != -1 && b != '\n'.code) {
            if (b != '\r'.code) sb.append(b.toChar())
            b = input.read()
        }
        return sb.toString()
    }

    private fun parseQuery(q: String): MutableMap<String, String> {
        val map = mutableMapOf<String, String>()
        if (q.isBlank()) return map
        for (pair in q.split("&")) {
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                map[k] = v
            }
        }
        return map
    }

    private fun writeJson(out: OutputStream, code: Int, json: String) {
        val bytes = json.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $code OK\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    override fun onDestroy() {
        isRunning = false
        instance = null
        try { serverSocket?.close() } catch (_: Exception) {}
        pool.shutdownNow()
        overlayView?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        overlayView = null
        super.onDestroy()
    }
}
