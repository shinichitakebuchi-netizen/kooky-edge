package jp.kooky.edge

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader

/**
 * 触れる帯の見た目（Apple風）。トリガー本体と設定画面のプレビューで同じ描画を使う。
 * cx = 帯の中心のx、top..bottom = 帯の上下。d = density。
 */
object BarStyles {
    const val PILL = 0      // カプセル：ホームインジケーターのような細いカプセル
    const val LINE = 1      // ライン：髪の毛のような細い線
    const val GLOW = 2      // グロー：Apple Intelligence のような光のグラデーション
    const val HANDLE = 3    // ハンドル：短く太いつまみ

    val names = listOf("カプセル", "ライン", "グロー", "ハンドル")

    /** グローの「インテリジェンス」（虹色）を表す色の値（不透明度0の特別な値） */
    const val RAINBOW = 0x00FFFFFF
    private val RAINBOW_COLORS = intArrayOf(
        0xFFFF9F0A.toInt(), 0xFFFF375F.toInt(), 0xFFBF5AF2.toInt(), 0xFF0A84FF.toInt(), 0xFF64D2FF.toInt(),
    )

    /** 形に合わせた初期の色（色名, 色） */
    val defaults = listOf(
        "ホワイト" to 0xFFFFFFFF.toInt(),      // カプセル
        "ブルー" to 0xFF007AFF.toInt(),        // ライン
        "インテリジェンス" to RAINBOW,          // グロー
        "グラファイト" to 0xFF8E8E93.toInt(),  // ハンドル
    )
    fun defaultColor(style: Int): Int = defaults.getOrElse(style) { defaults[0] }.second
    fun defaultColorName(style: Int): String = defaults.getOrElse(style) { defaults[0] }.first

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rect = RectF()

    private fun capsule(canvas: Canvas, cx: Float, top: Float, bottom: Float, w: Float, color: Int, d: Float) {
        // 明るい画面でも暗い画面でも見えるよう、ごく薄い縁取りを付ける
        rect.set(cx - w / 2 - d, top - d, cx + w / 2 + d, bottom + d)
        fill.shader = null
        fill.color = if (isLight(color)) 0x40000000 else 0x40FFFFFF
        canvas.drawRoundRect(rect, rect.width() / 2, rect.width() / 2, fill)
        rect.set(cx - w / 2, top, cx + w / 2, bottom)
        fill.color = color
        fill.alpha = (0.92f * 255).toInt()
        canvas.drawRoundRect(rect, w / 2, w / 2, fill)
    }

    private fun isLight(c: Int): Boolean {
        val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
        return (r * 299 + g * 587 + b * 114) / 1000 > 160
    }

    fun draw(
        canvas: Canvas, cx: Float, top: Float, bottom: Float,
        style: Int, color: Int, active: Boolean, d: Float, inward: Float = -1f,
    ) {
        val h = bottom - top
        if (h <= 0f) return
        val k = if (active) 1.3f else 1f
        when (style) {
            LINE -> capsule(canvas, cx, top, bottom, 2f * d * k, if (color == RAINBOW) 0xFF007AFF.toInt() else color, d * 0.5f)

            GLOW -> {
                // 外側ほど広く淡い層を重ね、上下は透明に抜ける
                val colors = if (color == RAINBOW) RAINBOW_COLORS else intArrayOf(color, color, color)
                for ((w, a) in listOf(16f to .10f, 10f to .18f, 6f to .45f, 3f to .95f)) {
                    val ww = w * d * k
                    val alpha = (a * 255).toInt()
                    val cs = IntArray(colors.size + 2)
                    cs[0] = colors[0] and 0x00FFFFFF
                    for (i in colors.indices) cs[i + 1] = (colors[i] and 0x00FFFFFF) or (alpha shl 24)
                    cs[cs.size - 1] = colors.last() and 0x00FFFFFF
                    fill.shader = LinearGradient(0f, top, 0f, bottom, cs, null, Shader.TileMode.CLAMP)
                    fill.alpha = 255
                    rect.set(cx - ww / 2, top, cx + ww / 2, bottom)
                    canvas.drawRoundRect(rect, ww / 2, ww / 2, fill)
                }
                fill.shader = null
            }

            HANDLE -> {
                val len = (h * 0.42f).coerceAtLeast(28f * d)
                val mid = (top + bottom) / 2
                capsule(canvas, cx, mid - len / 2, mid + len / 2, 6f * d * k,
                    if (color == RAINBOW) 0xFF8E8E93.toInt() else color, d)
            }

            else -> capsule(canvas, cx, top, bottom, 5f * d * k,
                if (color == RAINBOW) 0xFFFFFFFF.toInt() else color, d)
        }
    }
}
