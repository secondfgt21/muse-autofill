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

        // Jika sedang di halaman Daftar Tunggu, langsung klik Gabung
        if (clickByTextAllWindows("Gabung ke daftar tunggu")) {
            return
        }

        isRunning = true
        floatingBtn?.text = "…"

        val editBoxes = mutableListOf<AccessibilityNodeInfo>()
        getAllRoots().forEach { collectEditTexts(it, editBoxes) }

        val fn = firstNames[Random.nextInt(firstNames.size)]
        val ln = lastNames[Random.nextInt(lastNames.size)]

        // 1. Isi Nama Depan & Nama Belakang langsung tanpa ACTION_FOCUS (agar keyboard tidak naik)
        if (editBoxes.size >= 2) {
            setNodeText(editBoxes[0], fn)
            setNodeText(editBoxes[1], ln)
        } else if (editBoxes.size == 1) {
            setNodeText(editBoxes[0], fn)
        }

        // 2. Buka kotak Tanggal (abaikan teks link "Mengapa/lahir") lalu paksa tapPoint 100ms jika belum terbuka
        handler.postDelayed({
            val w = resources.displayMetrics.widthPixels.toFloat()
            val h = resources.displayMetrics.heightPixels.toFloat()
            val tNode = findTanggalFieldNode()
            val tRect = Rect()
            tNode?.getBoundsInScreen(tRect)

            if (tNode != null) {
                var curr: AccessibilityNodeInfo? = tNode
                while (curr != null) {
                    if (curr.isClickable) {
                        curr.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                        break
                    }
                    curr = curr.parent
                }
            }

            handler.postDelayed({
                if (findNodeRectExact("Selesai") == null) {
                    if (!tRect.isEmpty) {
                        tapPoint(tRect.exactCenterX(), tRect.exactCenterY())
                    } else {
                        tapPoint(w * 0.5f, h * 0.53f)
                    }
                }
            }, 350L)

            // 3. Geser roda tahun 5x hanya jika dialog tanggal benar-benar terbuka
            handler.postDelayed({
                val w = resources.displayMetrics.widthPixels.toFloat()
                val h = resources.displayMetrics.heightPixels.toFloat()

                val selesaiCheck = findNodeRectExact("Selesai")
                val yearRect = findNodeRectContaining("2026")
                    ?: findNodeRectContaining("2025")
                    ?: findNodeRectContaining("2024")

                if (selesaiCheck == null && yearRect == null) {
                    isRunning = false
                    floatingBtn?.text = "⚡"
                    return@postDelayed
                }

                val xYear = yearRect?.exactCenterX() ?: (w * 0.74f)
                val yStart = h * 0.41f
                val yEnd = h * 0.56f

                for (i in 0 until 5) {
                    handler.postDelayed({
                        swipeLine(xYear, yStart, xYear, yEnd, 240L)
                    }, i * 380L)
                }

                // 4. Klik Selesai
                handler.postDelayed({
                    if (!clickExactTextAllWindows("Selesai")) {
                        findNodeRectExact("Selesai")?.let {
                            tapPoint(it.exactCenterX(), it.exactCenterY())
                        }
                    }

                    // 5. Klik Konfirmasi
                    handler.postDelayed({
                        if (!clickExactTextAllWindows("Konfirmasi")) {
                            findNodeRectExact("Konfirmasi")?.let {
                                tapPoint(it.exactCenterX(), it.exactCenterY())
                            }
                        }
                        isRunning = false
                        floatingBtn?.text = "⚡"
                    }, 450L)
                }, 5 * 380L + 250L)
            }, 950L)
        }, 300L)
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

    private fun findTanggalFieldNode(): AccessibilityNodeInfo? {
        for (root in getAllRoots()) {
            val found = searchTanggalRecursive(root)
            if (found != null) return found
        }
        return null
    }

    private fun searchTanggalRecursive(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        val txt = node.text?.toString()?.trim() ?: ""
        val desc = node.contentDescription?.toString()?.trim() ?: ""
        val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) node.hintText?.toString()?.trim() ?: "" else ""
        val combined = "$txt $desc $hint"
        if (combined.contains("Tanggal", ignoreCase = true) &&
            !combined.contains("Mengapa", ignoreCase = true) &&
            !combined.contains("lahir", ignoreCase = true)
        ) {
            return node
        }
        for (i in 0 until node.childCount) {
            val res = searchTanggalRecursive(node.getChild(i))
            if (res != null) return res
        }
        return null
    }

    private fun clickExactTextAllWindows(query: String): Boolean {
        for (root in getAllRoots()) {
            val found = searchNodeExact(root, query)
            if (found != null) {
                var curr: AccessibilityNodeInfo? = found
                while (curr != null) {
                    if (curr.isClickable) {
                        curr.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                        return true
                    }
                    curr = curr.parent
                }
                val rect = Rect()
                found.getBoundsInScreen(rect)
                if (!rect.isEmpty) {
                    tapPoint(rect.exactCenterX(), rect.exactCenterY())
                    return true
                }
            }
        }
        return false
    }

    private fun findNodeRectExact(query: String): Rect? {
        for (root in getAllRoots()) {
            val found = searchNodeExact(root, query)
            if (found != null) {
                val rect = Rect()
                found.getBoundsInScreen(rect)
                if (!rect.isEmpty) return rect
            }
        }
        return null
    }

    private fun searchNodeExact(node: AccessibilityNodeInfo?, query: String): AccessibilityNodeInfo? {
        if (node == null) return null
        val txt = node.text?.toString()?.trim() ?: ""
        val desc = node.contentDescription?.toString()?.trim() ?: ""
        val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) node.hintText?.toString()?.trim() ?: "" else ""
        if (txt.equals(query, ignoreCase = true) ||
            desc.equals(query, ignoreCase = true) ||
            hint.equals(query, ignoreCase = true)
        ) {
            return node
        }
        for (i in 0 until node.childCount) {
            val res = searchNodeExact(node.getChild(i), query)
            if (res != null) return res
        }
        return null
    }

    private fun findNodeRectContaining(query: String): Rect? {
        for (root in getAllRoots()) {
            val found = searchNodeRecursive(root, query)
            if (found != null) {
                val rect = Rect()
                found.getBoundsInScreen(rect)
                if (!rect.isEmpty) return rect
            }
        }
        return null
    }

    private fun searchNodeRecursive(node: AccessibilityNodeInfo?, query: String): AccessibilityNodeInfo? {
        if (node == null) return null
        val txt = node.text?.toString() ?: ""
        val desc = node.contentDescription?.toString() ?: ""
        val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) node.hintText?.toString() ?: "" else ""
        if (txt.contains(query, ignoreCase = true) ||
            desc.contains(query, ignoreCase = true) ||
            hint.contains(query, ignoreCase = true)
        ) {
            return node
        }
        for (i in 0 until node.childCount) {
            val res = searchNodeRecursive(node.getChild(i), query)
            if (res != null) return res
        }
        return null
    }

    private fun clickByTextAllWindows(target: String): Boolean {
        for (root in getAllRoots()) {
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
        }
        return false
    }

    private fun tapPoint(x: Float, y: Float) {
        val path = Path().apply {
            moveTo(x, y)
            lineTo(x + 1f, y + 1f)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 100L)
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
