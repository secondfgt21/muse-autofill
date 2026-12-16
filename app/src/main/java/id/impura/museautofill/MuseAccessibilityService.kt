package id.impura.museautofill

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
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

    private fun runAutoFill() {
        if (isRunning) return
        val root = rootInActiveWindow ?: return

        // Jika sedang di halaman Daftar Tunggu, langsung klik Gabung
        if (clickByText(root, "Gabung ke daftar tunggu")) {
            return
        }

        isRunning = true
        floatingBtn?.text = "…"

        val editBoxes = mutableListOf<AccessibilityNodeInfo>()
        collectEditTexts(root, editBoxes)

        val fn = firstNames[Random.nextInt(firstNames.size)]
        val ln = lastNames[Random.nextInt(lastNames.size)]

        // 1. Isi Nama Depan & Nama Belakang langsung tanpa keyboard
        if (editBoxes.size >= 2) {
            setNodeText(editBoxes[0], fn)
            setNodeText(editBoxes[1], ln)
        } else if (editBoxes.size == 1) {
            setNodeText(editBoxes[0], fn)
        }

        // 2. Buka kolom Tanggal
        handler.postDelayed({
            val r1 = rootInActiveWindow
            if (!clickByText(r1, "Tanggal")) {
                val w = resources.displayMetrics.widthPixels.toFloat()
                val h = resources.displayMetrics.heightPixels.toFloat()
                tapPoint(w * 0.5f, h * 0.53f)
            }

            // 3. Geser roda tahun 3x agar >19 tahun
            handler.postDelayed({
                val w = resources.displayMetrics.widthPixels.toFloat()
                val h = resources.displayMetrics.heightPixels.toFloat()
                val rPicker = rootInActiveWindow

                // Cari posisi X roda tahun dari teks "2026" atau "2025", fallback ke 74% lebar layar
                val yearRect = findBoundsByText(rPicker, "2026")
                    ?: findBoundsByText(rPicker, "2025")
                    ?: findBoundsByText(rPicker, "2024")

                val xYear = yearRect?.exactCenterX() ?: (w * 0.74f)
                val yStart = h * 0.40f
                val yEnd = h * 0.60f

                swipeLine(xYear, yStart, xYear, yEnd, 180L)

                handler.postDelayed({
                    swipeLine(xYear, yStart, xYear, yEnd, 180L)
                }, 320L)

                handler.postDelayed({
                    swipeLine(xYear, yStart, xYear, yEnd, 180L)
                }, 640L)

                // 4. Klik Selesai
                handler.postDelayed({
                    clickByText(rootInActiveWindow, "Selesai")

                    // 5. Klik Konfirmasi
                    handler.postDelayed({
                        clickByText(rootInActiveWindow, "Konfirmasi")
                        isRunning = false
                        floatingBtn?.text = "⚡"
                    }, 350L)
                }, 1050L)
            }, 450L)
        }, 250L)
    }

    private fun collectEditTexts(node: AccessibilityNodeInfo?, list: MutableList<AccessibilityNodeInfo>) {
        if (node == null) return
        val cls = node.className?.toString() ?: ""
        val txt = node.text?.toString() ?: ""
        if ((node.isEditable || cls.contains("EditText")) && !txt.equals("Tanggal", ignoreCase = true)) {
            list.add(node)
        }
        for (i in 0 until node.childCount) {
            collectEditTexts(node.getChild(i), list)
        }
    }

    private fun setNodeText(node: AccessibilityNodeInfo, text: String) {
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun findBoundsByText(root: AccessibilityNodeInfo?, query: String): Rect? {
        if (root == null) return null
        val nodes = root.findAccessibilityNodeInfosByText(query)
        for (n in nodes) {
            val rect = Rect()
            n.getBoundsInScreen(rect)
            if (!rect.isEmpty) return rect
        }
        return null
    }

    private fun clickByText(root: AccessibilityNodeInfo?, target: String): Boolean {
        if (root == null) return false
        val nodes = root.findAccessibilityNodeInfosByText(target)
        for (n in nodes) {
            var curr: AccessibilityNodeInfo? = n
            while (curr != null) {
                if (curr.isClickable) {
                    curr.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    return true
                }
                curr = curr.parent
            }
            val rect = Rect()
            n.getBoundsInScreen(rect)
            if (!rect.isEmpty) {
                tapPoint(rect.exactCenterX(), rect.exactCenterY())
                return true
            }
        }
        return false
    }

    private fun tapPoint(x: Float, y: Float) {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 40L)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    private fun swipeLine(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long) {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        floatingBtn?.let { windowManager?.removeView(it) }
        floatingBtn = null
    }
}
