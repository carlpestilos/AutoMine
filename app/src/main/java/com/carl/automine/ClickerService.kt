package com.carl.automine

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.TextView
import android.widget.Toast
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.math.abs

class ClickerService : AccessibilityService() {

    private val main = Handler(Looper.getMainLooper())
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private var wm: WindowManager? = null
    private var button: TextView? = null
    private var running = false
    private var feathers = 3

    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        addOverlay()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {
        stopRun()
    }

    override fun onDestroy() {
        running = false
        button?.let { try { wm?.removeView(it) } catch (_: Exception) {} }
        super.onDestroy()
    }

    private fun addOverlay() {
        val tv = TextView(this).apply {
            text = "▶ START"
            setTextColor(Color.WHITE)
            textSize = 14f
            setPadding(32, 20, 32, 20)
            background = GradientDrawable().apply {
                setColor(0xCC1B5E20.toInt())
                cornerRadius = 40f
            }
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 20
            y = 400
        }

        var startX = 0f
        var startY = 0f
        var origX = 0
        var origY = 0
        var moved = false
        tv.setOnTouchListener { v, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = ev.rawX; startY = ev.rawY
                    origX = lp.x; origY = lp.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.rawX - startX).toInt()
                    val dy = (ev.rawY - startY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    if (moved) {
                        lp.x = origX + dx
                        lp.y = origY + dy
                        wm?.updateViewLayout(v, lp)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) toggle()
                    true
                }
                else -> false
            }
        }
        wm?.addView(tv, lp)
        button = tv
    }

    private fun toggle() {
        if (running) stopRun() else startRun()
    }

    private fun startRun() {
        running = true
        button?.text = "■ STOP"
        tick()
    }

    private fun stopRun() {
        running = false
        button?.text = "▶ START"
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

    private fun next(ms: Long) {
        main.postDelayed({ tick() }, ms)
    }

    private fun tick() {
        if (!running) return
        takeScreenshot(
            Display.DEFAULT_DISPLAY,
            mainExecutor,
            object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                    val hb = result.hardwareBuffer
                    val bmp = Bitmap.wrapHardwareBuffer(hb, result.colorSpace)
                        ?.copy(Bitmap.Config.ARGB_8888, false)
                    hb.close()
                    if (bmp == null) {
                        next(1000)
                        return
                    }
                    recognizer.process(InputImage.fromBitmap(bmp, 0))
                        .addOnSuccessListener { text -> next(handle(text, bmp.width, bmp.height)) }
                        .addOnFailureListener { next(1000) }
                }

                override fun onFailure(errorCode: Int) {
                    next(1200)
                }
            }
        )
    }

    private fun handle(t: Text, w: Int, h: Int): Long {
        if (!running) return 1000
        val lines = t.textBlocks.flatMap { it.lines }.filter { it.boundingBox != null }
        val all = lines.joinToString(" ") { it.text }.lowercase()
        val stage = getSharedPreferences("cfg", MODE_PRIVATE).getInt("stage", 160)

        fun find(re: Regex) = lines.firstOrNull { re.containsMatchIn(it.text.trim()) }
        fun tapLine(l: Text.Line) {
            val b = l.boundingBox!!
            tap(b.centerX().toFloat(), b.centerY().toFloat())
        }

        val confirm = find(Regex("^confirm$", RegexOption.IGNORE_CASE))
        if (confirm != null) {
            tapLine(confirm)
            return 700
        }
        if ("box reward" in all) {
            tap(w * 0.5f, h * 0.895f)
            return 700
        }

        if ("multiplied" in all || "forfeited" in all) {
            val pick = when {
                feathers >= 3 -> 3
                feathers == 2 -> 2
                feathers == 1 -> 1
                else -> 0
            }
            if (pick == 0) {
                stopRun()
                toast("Out of feathers - stopped.")
                return 1000
            }
            val fx = floatArrayOf(0.203f, 0.5f, 0.773f)[pick - 1]
            tap(w * fx, h * 0.771f)
            return 900
        }

        val area5 = find(Regex("^area\\s*5$", RegexOption.IGNORE_CASE))
        if (area5 != null) {
            tapLine(area5)
            return 900
        }
        if (find(Regex("^area\\s*1$", RegexOption.IGNORE_CASE)) != null &&
            find(Regex("^area\\s*2$", RegexOption.IGNORE_CASE)) != null
        ) {
            tap(w * 0.792f, h * 0.879f)
            return 900
        }

        if ("closed mine" in all) {
            lines.firstOrNull {
                val b = it.boundingBox!!
                Regex("^[\\d,]+$").matches(it.text.trim()) &&
                    b.left > w * 0.75 && b.top > h * 0.18 && b.top < h * 0.26
            }?.let { feathers = it.text.replace(",", "").trim().toIntOrNull() ?: feathers }

            val floorRe = Regex("^(\\d{1,4})\\s*Floor$", RegexOption.IGNORE_CASE)
            val floors = lines.mapNotNull { l ->
                floorRe.find(l.text.trim())?.groupValues?.get(1)?.toIntOrNull()?.let { it to l }
            }
            if (floors.isEmpty()) return 1000

            val target = floors.firstOrNull { it.first == stage }
            if (target != null) {
                tapLine(target.second)
                return 900
            }
            val mx = w * 0.5f
            if (floors.maxOf { it.first } < stage) swipe(mx, h * 0.65f, mx, h * 0.30f)
            else swipe(mx, h * 0.30f, mx, h * 0.65f)
            return 900
        }

        return 1000
    }

    private fun tap(x: Float, y: Float) {
        val p = Path().apply { moveTo(x, y) }
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(p, 0, 60))
            .build()
        dispatchGesture(g, null, null)
    }

    private fun swipe(x1: Float, y1: Float, x2: Float, y2: Float) {
        val p = Path().apply { moveTo(x1, y1); lineTo(x2, y2) }
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(p, 0, 350))
            .build()
        dispatchGesture(g, null, null)
    }
}
