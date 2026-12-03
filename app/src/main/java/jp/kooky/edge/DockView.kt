package jp.kooky.edge

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.text.TextPaint
import android.text.TextUtils
import android.view.View

/**
 * ドック（アプリの並んだ板）。
 *  - 実際の操作：全画面・タッチ不可のオーバーレイに描き、指の位置で項目を判定する
 *  - 設置画面：同じViewを設定アプリ内に置き、editMode で「×」「＋」や持ち上げた項目を描く
 * 座標は panel も含めてすべてスクリーン座標（設置画面は全画面に置くので画面内の座標と一致する）。
 */
class DockView(context: Context) : View(context) {

    companion object {
        const val HIT_NONE = -1
        const val HIT_HEADER = -2   // 上の「設定」ボタン（設置画面では位置調整のつまみ）
        const val HIT_ADD = -3      // 設置画面の「＋ 追加」
        const val HIT_HOME = -4     // 上の帯の右半分「設定」（設定の一覧へ）

        const val HEADER_DP = 38f
        const val PAD_DP = 14f
        const val MARGIN_DP = 8f

        /** ドックの大きさ(px)。count=項目数 */
        fun size(cols: Int, rows: Int, count: Int, cellDp: Float, d: Float): Pair<Float, Float> {
            val cell = cellDp * d
            val shownRows = if (count == 0) 1 else ((count + cols - 1) / cols).coerceAtMost(rows)
            return (cols * cell + PAD_DP * d * 2) to (HEADER_DP * d + shownRows * cell + PAD_DP * d * 2)
        }

        /** ドックの左上(px) */
        fun origin(
            w: Float, h: Float, fromRight: Boolean, gapDp: Float, centerY: Float,
            screenW: Int, screenH: Int, d: Float,
        ): Pair<Float, Float> {
            val gap = gapDp * d
            val left = (if (fromRight) screenW - gap - w else gap).coerceIn(0f, (screenW - w).coerceAtLeast(0f))
            val m = MARGIN_DP * d
            val top = (centerY - h / 2).coerceIn(m, (screenH - h - m).coerceAtLeast(m))
            return left to top
        }
    }

    private val d = resources.displayMetrics.density
    private val loc = IntArray(2)

    // 配色（Apple のシステムカラー）
    var pal: Theme.Pal = Theme.darkPal
    private val cDock get() = pal.dock      // 板の色（すりガラス風）
    private val cText get() = pal.text      // ラベル
    private val cSub get() = pal.sub        // セカンダリラベル
    private val cLine get() = pal.line      // 区切り線
    private val cAccent get() = pal.accent  // アクセント

    private var keys: List<String> = emptyList()
    private val labels = HashMap<String, String>()
    private val icons = HashMap<String, Drawable?>()

    var cols = 4
    var rows = 4
    var cellDp = 76f          // 1マスの大きさ
    var showLabels = true     // アプリ名を表示するか
    var posFixed = false      // true=決まった高さ / false=指の高さ
    var posYPercent = 50      // 決まった高さ（画面の上端=0% / 下端=100%、ドックの中心）
    var gapDp = 36f           // 端からの距離

    // 設置画面用
    var editMode = false      // true のとき、渡された範囲の中央に置き、座標はView内の座標として扱う
    var dragFrom = -1         // 持ち上げている項目
    var dragX = 0f
    var dragY = 0f
    var dropAt = -1           // 落とす位置（マス番号）

    private val panel = RectF()
    private var hovered = HIT_NONE

    private val cell get() = cellDp * d
    private val pad get() = PAD_DP * d
    private val headerH get() = HEADER_DP * d

    private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = runCatching { androidx.core.content.res.ResourcesCompat.getFont(context, R.font.inter) }.getOrNull()
    }
    private val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val tmp = RectF()

    private fun cap() = (cols * rows).coerceAtLeast(1)

    /** 表示する。fromRight=右端から出したか。(rawX, rawY)=指を置いた位置 */
    fun show(items: List<String>, rawX: Float, rawY: Float, fromRight: Boolean, screenW: Int, screenH: Int) {
        keys = items.take(cap())
        keys.forEach { k ->
            if (!labels.containsKey(k)) labels[k] = DockItems.label(context, k) ?: "（不明）"
            if (!icons.containsKey(k)) icons[k] = DockItems.icon(context, k)
        }
        val (w, h) = size(cols, rows, keys.size, cellDp, d)
        val (left, top) = if (editMode) {
            ((screenW - w) / 2).coerceAtLeast(0f) to ((screenH - h) / 2).coerceAtLeast(MARGIN_DP * d)
        } else {
            val centerY = if (posFixed) screenH * posYPercent / 100f else rawY
            origin(w, h, fromRight, gapDp, centerY, screenW, screenH, d)
        }
        panel.set(left, top, left + w, top + h)
        hovered = HIT_NONE
        visibility = VISIBLE
        invalidate()
    }

    fun hide() {
        visibility = GONE
        hovered = HIT_NONE
    }

    fun panelRect(): RectF = RectF(panel)

    /** マス番号（項目の有無に関係なく）。外なら -1 */
    fun cellIndex(x: Float, y: Float): Int {
        val gx = x - panel.left - pad
        val gy = y - panel.top - headerH - pad
        if (gx < 0 || gy < 0) return -1
        val c = (gx / cell).toInt()
        val r = (gy / cell).toInt()
        if (c >= cols || r >= rows) return -1
        return r * cols + c
    }

    /** 指の位置にあるもの：項目の番号 / HIT_HEADER / HIT_ADD / HIT_NONE */
    fun hit(x: Float, y: Float): Int {
        if (!panel.contains(x, y)) return HIT_NONE
        if (y < panel.top + headerH) {
            // 設置画面：帯の右側は「＋ 追加」
            if (editMode && keys.size < cap() && x > panel.right - 84f * d) return HIT_ADD
            if (!editMode && x > panel.centerX()) return HIT_HOME
            return HIT_HEADER
        }
        val i = cellIndex(x, y)
        if (i in keys.indices) return i
        return HIT_NONE
    }

    /** 設置画面：項目右上の「×」を押したか。押した項目の番号 or -1 */
    fun hitRemove(x: Float, y: Float): Int {
        val i = cellIndex(x, y)
        if (i < 0 || i >= keys.size) return -1
        val (cx, top) = cellOrigin(i)
        val bx = cx - cell / 2 + 12f * d
        val by = top + 12f * d
        return if (x < bx + 14f * d && y < by + 14f * d) i else -1
    }

    /** 選択中を更新。変わったら true */
    fun setHovered(i: Int): Boolean {
        if (i == hovered) return false
        hovered = i
        invalidate()
        return true
    }

    fun keyAt(i: Int): String? = keys.getOrNull(i)

    private fun cellOrigin(i: Int): Pair<Float, Float> {
        val c = i % cols
        val r = i / cols
        val cx = panel.left + pad + c * cell + cell / 2
        val top = panel.top + headerH + pad + r * cell
        return cx to top
    }

    override fun onDraw(canvas: Canvas) {
        // panel はスクリーン座標なので、Viewの画面上の位置だけずらして描く
        canvas.save()
        if (!editMode) {
            getLocationOnScreen(loc)
            canvas.translate(-loc[0].toFloat(), -loc[1].toFloat())
        }
        drawPanel(canvas)
        canvas.restore()
    }

    private fun drawPanel(canvas: Canvas) {
        val k0 = cell / (76f * d)   // 標準(76dp)に対する倍率
        val radius = 26f * d

        // 板：やわらかい影 ＋ すりガラス風の地 ＋ ごく細い縁
        if (!editMode) {
            shadow.color = 0x33000000
            shadow.setShadowLayer(18f * d, 0f, 6f * d, 0x40000000)
            canvas.drawRoundRect(panel, radius, radius, shadow)
            shadow.clearShadowLayer()
        }
        bg.color = cDock
        canvas.drawRoundRect(panel, radius, radius, bg)
        line.color = if (pal.dark) 0x26FFFFFF else 0x14000000; line.strokeWidth = 1f * d
        canvas.drawRoundRect(panel, radius, radius, line)

        // 上：つまみ（グラバー）と、左「編集」／右「設定」
        val hb = panel.top + headerH
        tmp.set(panel.centerX() - 18f * d, panel.top + 7f * d, panel.centerX() + 18f * d, panel.top + 12f * d)
        bg.color = cSub; bg.alpha = 110
        canvas.drawRoundRect(tmp, 2.5f * d, 2.5f * d, bg)

        val headOn = hovered == HIT_HEADER
        val homeOn = hovered == HIT_HOME
        val ty = panel.top + headerH / 2 + 10f * d
        text.textSize = 13f * d
        text.isFakeBoldText = false
        if (editMode) {
            text.textAlign = Paint.Align.LEFT
            text.color = cSub
            canvas.drawText("長押しで並べ替え", panel.left + pad + 4f * d, ty, text)
            if (keys.size < cap()) {
                text.textAlign = Paint.Align.RIGHT
                text.color = cAccent
                canvas.drawText("＋ 追加", panel.right - pad - 4f * d, ty, text)
            }
            text.textAlign = Paint.Align.CENTER
        } else {
            for ((on, rectLeft, rectRight) in listOf(
                Triple(headOn, panel.left + 8f * d, panel.centerX() - 4f * d),
                Triple(homeOn, panel.centerX() + 4f * d, panel.right - 8f * d),
            )) {
                if (on) {
                    tmp.set(rectLeft, panel.top + 15f * d, rectRight, hb + 2f * d)
                    bg.color = cAccent; bg.alpha = 36
                    canvas.drawRoundRect(tmp, 10f * d, 10f * d, bg)
                }
            }
            text.color = cAccent
            text.textAlign = Paint.Align.LEFT
            canvas.drawText("編集", panel.left + pad + 4f * d, ty, text)
            text.textAlign = Paint.Align.RIGHT
            canvas.drawText("設定", panel.right - pad - 4f * d, ty, text)
            text.textAlign = Paint.Align.CENTER
        }

        if (keys.isEmpty()) {
            text.color = cSub; text.textSize = 13f * d
            canvas.drawText(if (editMode) "右上の「＋ 追加」から追加" else "「編集」から追加", panel.centerX(), hb + (panel.bottom - hb) / 2 + 5f * d, text)
            return
        }

        // 持ち上げ中は、落とす位置に向けて他の項目をずらして見せる
        val order = keys.indices.toMutableList()
        if (editMode && dragFrom in keys.indices && dropAt >= 0) {
            val to = dropAt.coerceIn(0, keys.lastIndex)
            order.add(to, order.removeAt(dragFrom))
        }

        order.forEachIndexed { slot, i ->
            val (cx, top) = cellOrigin(slot)
            if (editMode && i == dragFrom) {
                // 空いたマス：うっすら
                tmp.set(cx - cell / 2 + 6f * d, top + 6f * d, cx + cell / 2 - 6f * d, top + cell - 6f * d)
                bg.color = pal.fill
                canvas.drawRoundRect(tmp, 16f * d, 16f * d, bg)
                return@forEachIndexed
            }
            drawItem(canvas, keys[i], cx, top, i == hovered, k0)
            if (editMode) drawRemoveBadge(canvas, cx, top)
        }

        // 持ち上げた項目：少し大きく、影つきで指の位置に
        if (editMode && dragFrom in keys.indices) {
            canvas.save()
            canvas.translate(dragX, dragY)
            canvas.scale(1.12f, 1.12f)
            tmp.set(-cell / 2 + 4f * d, -cell / 2 + 4f * d, cell / 2 - 4f * d, cell / 2 - 4f * d)
            shadow.color = cDock
            shadow.setShadowLayer(14f * d, 0f, 6f * d, 0x55000000)
            canvas.drawRoundRect(tmp, 18f * d, 18f * d, shadow)
            shadow.clearShadowLayer()
            drawItem(canvas, keys[dragFrom], 0f, -cell / 2, false, k0)
            canvas.restore()
        }
    }

    /** 編集中：iOS と同じく、左上の「−」で外す */
    private fun drawRemoveBadge(canvas: Canvas, cx: Float, top: Float) {
        val bx = cx - cell / 2 + 12f * d
        val by = top + 12f * d
        bg.color = if (pal.dark) 0xFF636366.toInt() else 0xFF8E8E93.toInt()
        canvas.drawCircle(bx, by, 9f * d, bg)
        line.color = 0xFFFFFFFF.toInt(); line.strokeWidth = 2f * d
        line.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(bx - 4f * d, by, bx + 4f * d, by, line)
        line.strokeCap = Paint.Cap.BUTT
    }

    private fun drawItem(canvas: Canvas, k: String, cx: Float, top: Float, on: Boolean, k0: Float) {
        if (on) {
            tmp.set(cx - cell / 2 + 3f * d, top + 3f * d, cx + cell / 2 - 3f * d, top + cell - 3f * d)
            bg.color = cAccent; bg.alpha = 40
            canvas.drawRoundRect(tmp, 16f * d, 16f * d, bg)
        }
        val iconSize = cell * (if (showLabels) 0.56f else 0.64f) * (if (on) 1.06f else 1f)
        val iTop = if (showLabels) top + 7f * d * k0 else top + (cell - iconSize) / 2
        val icon = icons[k]
        if (icon != null) {
            icon.setBounds(
                (cx - iconSize / 2).toInt(), iTop.toInt(),
                (cx + iconSize / 2).toInt(), (iTop + iconSize).toInt()
            )
            icon.draw(canvas)
        } else {
            // 操作の項目：コントロールセンターのような丸いボタン
            tmp.set(cx - iconSize / 2, iTop, cx + iconSize / 2, iTop + iconSize)
            bg.color = if (pal.dark) 0xFF3A3A3C.toInt() else 0xFFE5E5EA.toInt()
            canvas.drawRoundRect(tmp, iconSize / 2, iconSize / 2, bg)
            glyph.color = cText; glyph.textSize = iconSize * 0.42f
            canvas.drawText(DockItems.action(k)?.glyph ?: "?", cx, tmp.centerY() + glyph.textSize * 0.35f, glyph)
        }
        if (showLabels) {
            text.color = if (on) cText else cSub
            text.textSize = 11f * d * k0.coerceIn(0.8f, 1.3f)
            val label = TextUtils.ellipsize(labels[k] ?: "", text, cell - 8f * d, TextUtils.TruncateAt.END)
            canvas.drawText(label, 0, label.length, cx, iTop + iconSize + text.textSize * 1.45f, text)
        }
    }
}
