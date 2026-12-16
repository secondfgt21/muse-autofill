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
                    if (abs(event.rawX - touchX) < 35 && abs(event.rawY - touchY) < 35) {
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

        // Jika di halaman Daftar Tunggu, langsung klik Gabung
        if (clickByExactText("Gabung ke daftar tunggu")) {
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

        // 2. Klik tombol "Ulang tahun, tidak diatur" (pakai contentDescription)
        handler.postDelayed({
            val bdayNode = findNodeByDescContaining("Ulang tahun")
            if (bdayNode != null) {
                performClickOnNodeOrParent(bdayNode)
            } else {
                resetButton()
                return@postDelayed
            }

            // 3. Tunggu dialog muncul, cari SeekBar desc="Tahun", lalu swipe turun 6x
            handler.postDelayed({
                val yearNode = findNodeByDescExact("Tahun")
                if (yearNode == null) {
                    resetButton()
                    return@postDelayed
                }

                val rect = Rect()
                yearNode.getBoundsInScreen(rect)
                val xYear = rect.exactCenterX()
                val yStart = rect.top + rect.height() * 0.20f
                val yEnd = rect.bottom - rect.height() * 0.20f

                val swipeCount = 6
                for (i in 0 until swipeCount) {
                    handler.postDelayed({
                        swipeLine(xYear, yStart, xYear, yEnd, 160L)
                    }, i * 300L)
                }

                // 4. Tunggu roda benar-benar berhenti & tombol Selesai aktif (800ms), lalu klik
                handler.postDelayed({
                    clickByExactText("Selesai")

                    // 5. Tunggu dialog menutup (600ms), lalu klik Konfirmasi
                    handler.postDelayed({
                        clickByExactText("Konfirmasi")
                        resetButton()
                    }, 600L)
                }, swipeCount * 300L + 800L)
            }, 550L)
        }, 200L)
    }

    private fun resetButton() {
        isRunning = false
        floatingBtn?.text = "⚡"
    }

    private fun collectEditTexts(node: AccessibilityNodeInfo?, list: MutableList<AccessibilityNodeInfo>) {
        if (node == null) return
        val cls = node.className?.toString() ?: ""
        if (node.isEditable || cls.contains("EditText")) {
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

    private fun findNodeByDescContaining(query: String): AccessibilityNodeInfo? {
        for (root in getAllRoots()) {
            val res = searchByDesc(root, query, exact = false)
            if (res != null) return res
        }
        return null
    }

    private fun findNodeByDescExact(query: String): AccessibilityNodeInfo? {
        for (root in getAllRoots()) {
            val res = searchByDesc(root, query, exact = true)
            if (res != null) return res
        }
        return null
    }

    private fun searchByDesc(node: AccessibilityNodeInfo?, query: String, exact: Boolean): AccessibilityNodeInfo? {
        if (node == null) return null
        val desc = node.contentDescription?.toString()?.trim() ?: ""
        val match = if (exact) desc.equals(query, ignoreCase = true) else desc.contains(query, ignoreCase = true)
        if (match) return node
        for (i in 0 until node.childCount) {
            val res = searchByDesc(node.getChild(i), query, exact)
            if (res != null) return res
        }
        return null
    }

    private fun clickByExactText(target: String): Boolean {
        for (root in getAllRoots()) {
            val nodes = root.findAccessibilityNodeInfosByText(target)
            for (n in nodes) {
                val txt = n.text?.toString()?.trim() ?: ""
                if (txt.equals(target, ignoreCase = true)) {
                    if (performClickOnNodeOrParent(n)) return true
                }
            }
        }
        return false
    }

    private fun performClickOnNodeOrParent(node: AccessibilityNodeInfo): Boolean {
        var curr: AccessibilityNodeInfo? = node
        while (curr != null) {
            if (curr.isClickable) {
                return curr.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            curr = curr.parent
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
