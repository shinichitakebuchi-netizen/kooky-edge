package jp.kooky.edge

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View

/**
 * 全画面・タッチ不可のオーバーレイにカーソルを描くだけのView。
 * 座標はスクリーン座標で受け取り、Viewの画面上の位置を差し引いて描画する。
 */
class CursorOverlayView(context: Context) : View(context) {

    private val density = resources.displayMetrics.density
    private val loc = IntArray(2)

    var posX = 0f
        private set
    var posY = 0f
        private set

    var radiusDp = 14f
    var color = 0xFFFF8A2B.toInt()
    var shape = CursorShapes.POINTER
    var active = true          // 操作中は濃く、放置で薄く
    var dragging = false

    fun setPos(x: Float, y: Float) {
        posX = x
        posY = y
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        getLocationOnScreen(loc)
        CursorShapes.draw(
            canvas, posX - loc[0], posY - loc[1],
            shape, radiusDp * density, color, if (active) 255 else 90
        )
    }
}

/**
 * カーソルの形（Apple風の5種類）。設定画面のプレビューでも同じ描画を使う。
 * (x, y) が常に「タップされる位置」（矢印は先端、それ以外は中心）。
 * 寸法は r=14 を基準にした単位で書き、u で拡大縮小する。
 */
object CursorShapes {
    const val POINTER = 0    // iPadOS のポインタ：半透明の円
    const val ARROW = 1      // macOS の矢印（黒地に白い縁）
    const val DOT = 2        // ドット
    const val RING = 3       // リング
    const val TARGET = 4     // ターゲット（細い十字）

    val names = listOf("ポインタ", "矢印", "ドット", "リング", "ターゲット")

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val path = Path()

    private fun Paint.set(c: Int, a: Int, w: Float = strokeWidth): Paint {
        color = c
        alpha = a.coerceIn(0, 255)
        strokeWidth = w
        return this
    }

    fun draw(canvas: Canvas, x: Float, y: Float, shape: Int, r: Float, color: Int, alpha: Int) {
        val u = r / 14f
        val white = Color.WHITE
        stroke.strokeCap = Paint.Cap.ROUND
        stroke.strokeJoin = Paint.Join.ROUND
        canvas.save()
        canvas.translate(x, y)
        when (shape) {
            ARROW -> {
                // macOS の矢印。先端が (0,0)
                path.reset()
                path.moveTo(0f, 0f)
                path.lineTo(0f, 22f * u)
                path.lineTo(5.2f * u, 17.2f * u)
                path.lineTo(8.6f * u, 25f * u)
                path.lineTo(12.2f * u, 23.4f * u)
                path.lineTo(8.8f * u, 15.8f * u)
                path.lineTo(15.6f * u, 15.8f * u)
                path.close()
                canvas.drawPath(path, stroke.set(Color.BLACK, (alpha * .25f).toInt(), 4.5f * u))
                canvas.drawPath(path, stroke.set(white, alpha, 2.6f * u))
                canvas.drawPath(path, fill.set(Color.BLACK, alpha))
            }

            DOT -> {
                canvas.drawCircle(0f, 0f, 7.5f * u, fill.set(Color.BLACK, (alpha * .18f).toInt()))
                canvas.drawCircle(0f, 0f, 6.5f * u, fill.set(white, alpha))
                canvas.drawCircle(0f, 0f, 5f * u, fill.set(color, alpha))
            }

            RING -> {
                canvas.drawCircle(0f, 0f, 14f * u, stroke.set(Color.BLACK, (alpha * .2f).toInt(), 5f * u))
                canvas.drawCircle(0f, 0f, 14f * u, stroke.set(color, alpha, 2.6f * u))
                canvas.drawCircle(0f, 0f, 2.2f * u, fill.set(color, alpha))
            }

            TARGET -> {
                val segs = listOf(
                    floatArrayOf(0f, -15f, 0f, -5f), floatArrayOf(0f, 5f, 0f, 15f),
                    floatArrayOf(-15f, 0f, -5f, 0f), floatArrayOf(5f, 0f, 15f, 0f),
                )
                for (pass in 0..1) for (sg in segs) {
                    if (pass == 0) stroke.set(Color.BLACK, (alpha * .22f).toInt(), 4.2f * u) else stroke.set(color, alpha, 2f * u)
                    canvas.drawLine(sg[0] * u, sg[1] * u, sg[2] * u, sg[3] * u, stroke)
                }
                canvas.drawCircle(0f, 0f, 1.8f * u, fill.set(color, alpha))
            }

            else -> { // POINTER：iPadOS の半透明の円
                canvas.drawCircle(0f, 0f, 14f * u, fill.set(color, (alpha * .38f).toInt()))
                canvas.drawCircle(0f, 0f, 14f * u, stroke.set(white, (alpha * .55f).toInt(), 1f * u))
                canvas.drawCircle(0f, 0f, 14.6f * u, stroke.set(Color.BLACK, (alpha * .15f).toInt(), .8f * u))
                canvas.drawCircle(0f, 0f, 1.6f * u, fill.set(white, (alpha * .9f).toInt()))
            }
        }
        canvas.restore()
    }
}
