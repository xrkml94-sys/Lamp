package com.example.usbclamp

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import com.hoho.android.usbserial.driver.UsbSerialDriver
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.sin

class MainActivity : Activity() {
    private val ACTION = "com.example.usbclamp.USB_PERMISSION"
    private var on = false
    private var color = Color.rgb(255, 154, 60)
    private var br = 80
    private var speed = 50
    private var mode = "solid"
    private var tEnd = 0L
    private var port: UsbSerialPort? = null
    private var pending: UsbSerialDriver? = null
    private val io = Executors.newSingleThreadExecutor()
    private val h = Handler(Looper.getMainLooper())
    private lateinit var status: TextView
    private lateinit var conn: Button
    private lateinit var pwr: Button
    private lateinit var brv: TextView
    private lateinit var cd: TextView

    private val rx = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val d = pending
            if (d != null && i.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)) openPort(d)
            else status.text = "ไม่ได้รับอนุญาตให้ใช้ USB"
        }
    }

    inner class Lamp(c: Context) : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(cv: Canvas) {
            val t = SystemClock.uptimeMillis().toDouble()
            var f = 1.0
            when (mode) {
                "fade" -> f = 0.5 + 0.5 * sin(t / (2200 - speed * 20) * 2 * PI)
                "strobe" -> { val q = 420 - speed * 3.7; f = if (t % q < q * 0.25) 1.0 else 0.0 }
                "flash" -> { val q = 1800 - speed * 15.0; f = if (t % q < q * 0.5) 1.0 else 0.0 }
            }
            val a = if (on) br / 100f * f.toFloat() else 0f
            val cx = width / 2f
            val cy = height / 2f
            val r = min(width, height) * 0.22f
            val rr = Color.red(color); val gg = Color.green(color); val bb = Color.blue(color)
            if (a > 0f) {
                p.shader = RadialGradient(cx, cy, r * 2.6f,
                    intArrayOf(Color.argb((200 * a).toInt(), rr, gg, bb), Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP)
                cv.drawCircle(cx, cy, r * 2.6f, p)
                p.shader = null
            }
            p.color = if (on) Color.argb((255 * (0.25f + 0.75f * a)).toInt(), rr, gg, bb) else 0xFF555555.toInt()
            cv.drawCircle(cx, cy, r, p)
            postInvalidateOnAnimation()
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(32))
        }
        fun tv(t: String) = TextView(this).apply {
            text = t; setTextColor(Color.WHITE); textSize = 15f; setPadding(0, dp(14), 0, dp(4))
        }
        fun btn(t: String, w: Float = 0f, f: () -> Unit) = Button(this).apply {
            text = t; isAllCaps = false; setOnClickListener { f() }
            layoutParams = if (w > 0) LinearLayout.LayoutParams(0, -2, w) else LinearLayout.LayoutParams(-1, -2)
        }
        fun row(vararg v: View) = LinearLayout(this).apply { v.forEach { addView(it) } }
        fun seek(mx: Int, v: Int, f: (Int) -> Unit) = SeekBar(this).apply {
            max = mx; progress = v
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, u: Boolean) { if (u) f(p) }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }

        status = tv("ยังไม่เชื่อมต่อ (โหมดจำลอง)").apply { setPadding(0, 0, 0, 0) }
        conn = btn("เชื่อมต่อโคมไฟ") { toggleConn() }
        root.addView(status); root.addView(conn)

        root.addView(Lamp(this), LinearLayout.LayoutParams(-1, dp(240)))
        pwr = btn("เปิด") { on = !on; update() }.apply { textSize = 18f }
        root.addView(pwr)

        brv = tv("ความสว่าง 80%")
        val brBar = seek(99, br - 1) { br = it + 1; update() }
        root.addView(brv)
        root.addView(row(
            btn("−", 1f) { br = maxOf(1, br - 10); brBar.progress = br - 1; update() },
            btn("+", 1f) { br = minOf(100, br + 10); brBar.progress = br - 1; update() }))
        root.addView(brBar)

        root.addView(tv("สีไฟ"))
        val sw = listOf("#ff3b30", "#ff9a3c", "#ffd60a", "#34c759", "#32ade6", "#5e5ce6", "#ff2d92", "#ffffff")
        root.addView(row(*sw.map { c ->
            btn("", 1f) { color = Color.parseColor(c); update() }.apply { setBackgroundColor(Color.parseColor(c)) }
        }.toTypedArray()))
        root.addView(seek(360, 30) { color = Color.HSVToColor(floatArrayOf(it.toFloat(), 1f, 1f)); update() })

        root.addView(tv("โหมด"))
        root.addView(row(
            btn("นิ่ง", 1f) { mode = "solid"; update() },
            btn("Fade", 1f) { mode = "fade"; update() },
            btn("Strobe", 1f) { mode = "strobe"; update() },
            btn("Flash", 1f) { mode = "flash"; update() }))
        root.addView(tv("ความเร็ว"))
        root.addView(seek(99, speed - 1) { speed = it + 1; update() })

        root.addView(tv("ตั้งเวลาปิด"))
        root.addView(row(
            btn("5 นาที", 1f) { startTimer(5) },
            btn("15", 1f) { startTimer(15) },
            btn("30", 1f) { startTimer(30) },
            btn("60", 1f) { startTimer(60) },
            btn("ยกเลิก", 1f) { tEnd = 0; cd.text = "ยกเลิกตั้งเวลาแล้ว" }))
        cd = tv("")
        root.addView(cd)

        setContentView(ScrollView(this).apply { setBackgroundColor(0xFF16130F.toInt()); addView(root) })

        val fl = IntentFilter(ACTION)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(rx, fl, Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(rx, fl)
        h.post(object : Runnable {
            override fun run() {
                if (tEnd > 0) {
                    val left = tEnd - SystemClock.elapsedRealtime()
                    if (left <= 0) { tEnd = 0; on = false; cd.text = "ปิดตามเวลาแล้ว"; update() }
                    else { val sec = ceil(left / 1000.0).toInt(); cd.text = "จะปิดใน %02d:%02d".format(sec / 60, sec % 60) }
                }
                h.postDelayed(this, 250)
            }
        })
        update()
    }

    private fun startTimer(m: Int) { tEnd = SystemClock.elapsedRealtime() + m * 60_000L }

    private fun update() {
        pwr.text = if (on) "ปิด" else "เปิด"
        brv.text = "ความสว่าง $br%"
        send()
    }

    private fun send() {
        val p = port ?: return
        val line = "S ${if (on) 1 else 0} ${Color.red(color)} ${Color.green(color)} ${Color.blue(color)} ${Math.round(br * 2.55)} $mode $speed\n"
        io.execute { try { p.write(line.toByteArray(), 200) } catch (e: Exception) { runOnUiThread { disconnect("อุปกรณ์หลุด: ${e.message}") } } }
    }

    private fun toggleConn() {
        if (port != null) { disconnect("ยังไม่เชื่อมต่อ (โหมดจำลอง)"); return }
        val mgr = getSystemService(Context.USB_SERVICE) as UsbManager
        val d = UsbSerialProber.getDefaultProber().findAllDrivers(mgr).firstOrNull()
        if (d == null) { status.text = "ไม่พบอุปกรณ์ USB เสียบสายแล้วลองใหม่"; return }
        pending = d
        if (mgr.hasPermission(d.device)) openPort(d)
        else {
            val pi = PendingIntent.getBroadcast(this, 0, Intent(ACTION).setPackage(packageName), PendingIntent.FLAG_MUTABLE)
            mgr.requestPermission(d.device, pi)
        }
    }

    private fun openPort(d: UsbSerialDriver) {
        try {
            val mgr = getSystemService(Context.USB_SERVICE) as UsbManager
            val c = mgr.openDevice(d.device) ?: throw Exception("เปิดอุปกรณ์ไม่ได้")
            val p = d.ports[0]
            p.open(c)
            p.setParameters(115200, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
            p.dtr = true
            port = p
            conn.text = "ตัดการเชื่อมต่อ"
            status.text = "เชื่อมต่อแล้ว"
            send()
        } catch (e: Exception) { status.text = "เชื่อมต่อไม่สำเร็จ: ${e.message}" }
    }

    private fun disconnect(msg: String) {
        try { port?.close() } catch (_: Exception) {}
        port = null
        conn.text = "เชื่อมต่อโคมไฟ"
        status.text = msg
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(rx)
        try { port?.close() } catch (_: Exception) {}
    }
}
