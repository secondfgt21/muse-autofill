package id.impura.museautofill

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs

class MuseAccessibilityService : AccessibilityService() {

    private var windowManager: WindowManager? = null
    private var floatingBtn: TextView? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        showFloatingButton()
    }

    private fun showFloatingButton() {
        if (floatingBtn != null) return
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val density = resources.displayMetrics.density
        val sizePx = (56 * density).toInt()

        val bg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#E65100"))
            setStroke((2 * density).toInt(), Color.WHITE)
        }

        val btn = TextView(this).apply {
            text = "📋"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = bg
            elevation = 8f
        }

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (resources.displayMetrics.widthPixels - sizePx - 24)
            y = (resources.displayMetrics.heightPixels * 0.25f).toInt()
        }

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f

        btn.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - touchX).toInt()
                    params.y = initialY + (event.rawY - touchY).toInt()
                    windowManager?.updateViewLayout(btn, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (abs(event.rawX - touchX) < 18 && abs(event.rawY - touchY) < 18) {
                        dumpScreenToClipboard()
                    }
                    true
                }
                else -> false
            }
        }

        windowManager?.addView(btn, params)
        floatingBtn = btn
    }

    private fun dumpScreenToClipboard() {
        val sb = StringBuilder()
        val w = resources.displayMetrics.widthPixels
        val h = resources.displayMetrics.heightPixels
        sb.append("SCREEN: ${w}x${h}\n")

        val roots = mutableListOf<AccessibilityNodeInfo>()
        try {
            windows?.forEach { win -> win.root?.let { roots.add(it) } }
        } catch (_: Exception) {}
        rootInActiveWindow?.let { if (!roots.contains(it)) roots.add(it) }

        roots.forEachIndexed { idx, root ->
            val pkg = root.packageName?.toString() ?: "?"
            if (pkg == packageName || pkg.contains("systemui")) return@forEachIndexed
            sb.append("--- WIN[$idx] pkg=$pkg ---\n")
            dumpNode(root, 0, sb)
        }

        val result = sb.toString()
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("muse_dump", result))
        Toast.makeText(this, "Disalin! (${result.lines().size} baris)", Toast.LENGTH_SHORT).show()
    }

    private fun dumpNode(node: AccessibilityNodeInfo?, depth: Int, sb: StringBuilder) {
        if (node == null) return
        val cls = node.className?.toString()?.substringAfterLast('.') ?: ""
        val txt = node.text?.toString()?.replace("\n", " ") ?: ""
        val desc = node.contentDescription?.toString()?.replace("\n", " ") ?: ""
        val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            node.hintText?.toString()?.replace("\n", " ") ?: ""
        } else ""
        val id = node.viewIdResourceName?.substringAfterLast('/') ?: ""

        val flags = buildString {
            if (node.isClickable) append("C")
            if (node.isEditable) append("E")
            if (node.isScrollable) append("S")
            if (node.isFocusable) append("F")
        }

        val rect = Rect()
        node.getBoundsInScreen(rect)

        if (txt.isNotEmpty() || desc.isNotEmpty() || hint.isNotEmpty() || id.isNotEmpty() || flags.isNotEmpty()) {
            val indent = " ".repeat(depth.coerceAtMost(8))
            sb.append("$indent$cls[$flags]")
            if (id.isNotEmpty()) sb.append(" id=$id")
            if (txt.isNotEmpty()) sb.append(" txt=\"$txt\"")
            if (hint.isNotEmpty()) sb.append(" hint=\"$hint\"")
            if (desc.isNotEmpty()) sb.append(" desc=\"$desc\"")
            sb.append(" (${rect.left},${rect.top},${rect.right},${rect.bottom})\n")
        }

        for (i in 0 until node.childCount) {
            dumpNode(node.getChild(i), depth + 1, sb)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        floatingBtn?.let { windowManager?.removeView(it) }
        floatingBtn = null
    }
}
