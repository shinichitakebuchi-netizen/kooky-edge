package jp.kooky.edge

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View

/**
 * 音量の表示（iOS のコントロールセンターのような縦長のカプセル）。
 * 全画面・タッチ不可のオーバーレイに描く。座標はスクリーン座標。
 */
class VolumeHudView(context: Context) : View(context) {

    private val d = resources.displayMetrics.density
    private val loc = IntArray(2)

    var pal: Theme.Pal = Theme.darkPal
    var level = 0f            // 0〜1
    private var cx = 0f
    private var cy = 0f

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val box = RectF()
    private val path = Path()

    private val w get() = 50f * d
    private val h get() = 180f * d

    /** fromRight=右の帯から。y=指を置いた高さ */
    fun place(fromRight: Boolean, y: Float, screenW: Int, screenH: Int) {
        val inset = 56f * d
        cx = if (fromRight) screenW - inset - w / 2 else inset + w / 2
        cy = y.coerceIn(h / 2 + 24f * d, screenH - h / 2 - 24f * d)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        getLocationOnScreen(loc)
        canvas.save()
        canvas.translate(-loc[0].toFloat(), -loc[1].toFloat())
        box.set(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
        val r = w / 2.2f

        // 影と地（すりガラス風）
        fill.color = 0x33000000
        fill.setShadowLayer(16f * d, 0f, 5f * d, 0x40000000)
        canvas.drawRoundRect(box, r, r, fill)
        fill.clearShadowLayer()
        fill.color = if (pal.dark) 0xE62C2C2E.toInt() else 0xE6E5E5EA.toInt()
        canvas.drawRoundRect(box, r, r, fill)

        // 音量の分だけ下から白く塗る
        canvas.save()
        path.reset()
        path.addRoundRect(box, r, r, Path.Direction.CW)
        canvas.clipPath(path)
        fill.color = if (pal.dark) 0xFFFFFFFF.toInt() else 0xFFFFFFFF.toInt()
        canvas.drawRect(box.left, box.bottom - box.height() * level.coerceIn(0f, 1f), box.right, box.bottom, fill)
        canvas.restore()

        // スピーカーの印（下のほう）
        val sy = box.bottom - 22f * d
        val ink = if (level > 0.12f) 0xFF8E8E93.toInt() else (if (pal.dark) 0xFFFFFFFF.toInt() else 0xFF3A3A3C.toInt())
        fill.color = ink
        path.reset()
        path.moveTo(cx - 9f * d, sy - 3f * d)
        path.lineTo(cx - 5f * d, sy - 3f * d)
        path.lineTo(cx, sy - 7.5f * d)
        path.lineTo(cx, sy + 7.5f * d)
        path.lineTo(cx - 5f * d, sy + 3f * d)
        path.lineTo(cx - 9f * d, sy + 3f * d)
        path.close()
        canvas.drawPath(path, fill)
        stroke.color = ink
        stroke.strokeWidth = 1.6f * d
        if (level > 0f) canvas.drawArc(cx - 2f * d, sy - 5f * d, cx + 6f * d, sy + 5f * d, -50f, 100f, false, stroke)
        if (level > 0.5f) canvas.drawArc(cx - 2f * d, sy - 9f * d, cx + 10f * d, sy + 9f * d, -50f, 100f, false, stroke)
        canvas.restore()
    }
}
