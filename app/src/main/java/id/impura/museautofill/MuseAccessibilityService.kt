package id.impura.museautofill

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs
import kotlin.random.Random

class MuseAccessibilityService : AccessibilityService() {

    private var windowManager: WindowManager? = null
    private var floatingBtn: TextView? = null
    private val handler = Handler(Looper.getMainLooper())
    private var isRunning = false

    private val firstNames = listOf(
        "Andi", "Budi", "Dimas", "Eko", "Fajar", "Gilang", "Hendra", "Indra",
        "Joko", "Kevin", "Lukman", "Nanda", "Putra", "Rizky", "Satria", "Taufik",
        "Wahyu", "Yusuf", "Zaki", "Ayu", "Bella", "Citra", "Dewi", "Fitri",
        "Gita", "Hana", "Intan", "Maya", "Nadia", "Putri", "Sari", "Tiara", "Wulan"
    )

    private val lastNames = listOf(
        "Saputra", "Pratama", "Wijaya", "Kusuma", "Hidayat", "Nugroho",
        "Santoso", "Setiawan", "Permana", "Ramadhan", "Siregar", "Utama",
        "Purnama", "Suryadi", "Gunawan", "Wibowo", "Susanto", "Kurniawan",
        "Hermawan", "Maulana", "Firmansyah", "Hakim", "Syahputra", "Lestari"
    )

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
            setColor(Color.parseColor("#1A73E8"))
            setStroke((2 * density).toInt(), Color.WHITE)
        }

        val btn = TextView(this).apply {
            text = "⚡"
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
                        runAutoFill()
                    }
                    true
                }
                else -> false
            }
        }

        windowManager?.addView(btn, params)
        floatingBtn = btn
    }

    private fun getAllRoots(): List<AccessibilityNodeInfo> {
        val roots = mutableListOf<AccessibilityNodeInfo>()
        try {
            windows?.forEach { w -> w.root?.let { roots.add(it) } }
        } catch (_: Exception) {}
        rootInActiveWindow?.let { if (!roots.contains(it)) roots.add(it) }
        return roots
    }

    private fun runAutoFill() {
        if (isRunning) return

        if (clickByTextSafe("Gabung ke daftar tunggu")) {
            return
        }

        isRunning = true
        floatingBtn?.text = "…"

        val editBoxes = mutableListOf<AccessibilityNodeInfo>()
        getAllRoots().forEach { collectEditTexts(it, editBoxes) }

        val fn = firstNames[Random.nextInt(firstNames.size)]
        val ln = lastNames[Random.nextInt(lastNames.size)]

        // 1. Isi Nama Depan & Nama Belakang
        if (editBoxes.size >= 2) {
            setNodeText(editBoxes[0], fn)
            setNodeText(editBoxes[1], ln)
        } else if (editBoxes.size == 1) {
            setNodeText(editBoxes[0], fn)
        }

        // 2. Buka kotak Tanggal pakai findAccessibilityNodeInfosByText (metode v1 yang berhasil)
        handler.postDelayed({
            val clicked = clickTanggalV1()
            if (!clicked) {
                Toast.makeText(this, "Kotak Tanggal tidak ketemu", Toast.LENGTH_SHORT).show()
                isRunning = false
                floatingBtn?.text = "⚡"
                return@postDelayed
            }

            // 3. Tunggu dialog tanggal muncul lalu putar roda tahun
            handler.postDelayed({
                val scrollables = mutableListOf<AccessibilityNodeInfo>()
                getAllRoots().forEach { collectScrollables(it, scrollables) }

                if (scrollables.isNotEmpty()) {
                    // Biasanya roda tahun adalah komponen scrollable paling kanan (index terakhir)
                    val yearWheel = scrollables.maxByOrNull { node ->
                        val r = Rect()
                        node.getBoundsInScreen(r)
                        r.centerX()
                    } ?: scrollables.last()

                    // Putar mundur 22 tahun pakai ACTION_SCROLL_BACKWARD (tanpa gesture)
                    for (i in 0 until 22) {
                        handler.postDelayed({
                            yearWheel.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
                        }, i * 60L)
                    }

                    // 4. Klik Selesai lalu Konfirmasi
                    handler.postDelayed({
                        clickByTextSafe("Selesai")
                        handler.postDelayed({
                            clickByTextSafe("Konfirmasi")
                            isRunning = false
                            floatingBtn?.text = "⚡"
                        }, 450L)
                    }, 22 * 60L + 300L)
                } else {
                    // Fallback: jika tidak ada scrollable node, coba swipe 5x
                    val w = resources.displayMetrics.widthPixels.toFloat()
                    val h = resources.displayMetrics.heightPixels.toFloat()
                    val xYear = w * 0.74f
                    val yStart = h * 0.41f
                    val yEnd = h * 0.56f

                    for (i in 0 until 5) {
                        handler.postDelayed({
                            swipeLine(xYear, yStart, xYear, yEnd, 240L)
                        }, i * 350L)
                    }

                    handler.postDelayed({
                        clickByTextSafe("Selesai")
                        handler.postDelayed({
                            clickByTextSafe("Konfirmasi")
                            isRunning = false
                            floatingBtn?.text = "⚡"
                        }, 450L)
                    }, 5 * 350L + 300L)
                }
            }, 600L)
        }, 250L)
    }

    private fun clickTanggalV1(): Boolean {
        for (root in getAllRoots()) {
            val nodes = root.findAccessibilityNodeInfosByText("Tanggal")
            for (n in nodes) {
                val txt = n.text?.toString() ?: ""
                if (txt.contains("Mengapa", ignoreCase = true) || txt.contains("lahir", ignoreCase = true)) {
                    continue
                }
                var curr: AccessibilityNodeInfo? = n
                while (curr != null) {
                    if (curr.isClickable) {
                        curr.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                        return true
                    }
                    curr = curr.parent
                }
            }
        }
        return false
    }

    private fun collectScrollables(node: AccessibilityNodeInfo?, list: MutableList<AccessibilityNodeInfo>) {
        if (node == null) return
        val cls = node.className?.toString() ?: ""
        if (node.isScrollable || cls.contains("NumberPicker") || cls.contains("Picker")) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (!rect.isEmpty && rect.height() > 100) {
                list.add(node)
            }
        }
        for (i in 0 until node.childCount) {
            collectScrollables(node.getChild(i), list)
        }
    }

    private fun collectEditTexts(node: AccessibilityNodeInfo?, list: MutableList<AccessibilityNodeInfo>) {
        if (node == null) return
        val cls = node.className?.toString() ?: ""
        val txt = node.text?.toString() ?: ""
        val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) node.hintText?.toString() ?: "" else ""
        if ((node.isEditable || cls.contains("EditText")) &&
            !txt.contains("Tanggal", ignoreCase = true) &&
            !hint.contains("Tanggal", ignoreCase = true)
        ) {
            list.add(node)
        }
        for (i in 0 until node.childCount) {
            collectEditTexts(node.getChild(i), list)
        }
    }

    private fun setNodeText(node: AccessibilityNodeInfo, text: String) {
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun clickByTextSafe(target: String): Boolean {
        for (root in getAllRoots()) {
            val nodes = root.findAccessibilityNodeInfosByText(target)
            for (n in nodes) {
                val txt = n.text?.toString()?.trim() ?: ""
                if (!txt.equals(target, ignoreCase = true)) continue
                var curr: AccessibilityNodeInfo? = n
                while (curr != null) {
                    if (curr.isClickable) {
                        curr.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                        return true
                    }
                    curr = curr.parent
                }
            }
        }
        return false
    }

    private fun swipeLine(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long): Boolean {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        floatingBtn?.let { windowManager?.removeView(it) }
        floatingBtn = null
    }
}
