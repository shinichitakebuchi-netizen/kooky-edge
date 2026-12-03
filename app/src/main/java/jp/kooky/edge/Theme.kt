package jp.kooky.edge

import android.content.Context
import android.content.res.Configuration

/**
 * Apple のシステムカラーに合わせた配色。
 *  外観：自動（端末のダーク設定に合わせる）／ライト／ダーク
 *  アクセントカラー：10色（ブルーが標準）
 */
object Theme {
    const val AUTO = 0
    const val LIGHT = 1
    const val DARK = 2
    val names = listOf("自動", "ライト", "ダーク")

    data class Pal(
        val bg: Int,       // 画面の背景（grouped background）
        val card: Int,     // セルの背景
        val text: Int,     // ラベル
        val sub: Int,      // セカンダリラベル
        val line: Int,     // 区切り線
        val accent: Int,   // アクセント
        val ok: Int,       // オン（スイッチ）
        val fill: Int,     // セグメントの地・つまみの溝
        val dock: Int,     // ドックの地
        val dark: Boolean,
    )

    /** アクセントカラー（名前, ライト, ダーク） */
    val ACCENTS = listOf(
        Triple("ブルー", 0xFF007AFF.toInt(), 0xFF0A84FF.toInt()),
        Triple("インディゴ", 0xFF5856D6.toInt(), 0xFF5E5CE6.toInt()),
        Triple("パープル", 0xFFAF52DE.toInt(), 0xFFBF5AF2.toInt()),
        Triple("ピンク", 0xFFFF2D55.toInt(), 0xFFFF375F.toInt()),
        Triple("レッド", 0xFFFF3B30.toInt(), 0xFFFF453A.toInt()),
        Triple("オレンジ", 0xFFFF9500.toInt(), 0xFFFF9F0A.toInt()),
        Triple("イエロー", 0xFFFFCC00.toInt(), 0xFFFFD60A.toInt()),
        Triple("グリーン", 0xFF34C759.toInt(), 0xFF30D158.toInt()),
        Triple("ティール", 0xFF30B0C7.toInt(), 0xFF40C8E0.toInt()),
        Triple("グラファイト", 0xFF8E8E93.toInt(), 0xFF98989D.toInt()),
    )

    /** 帯・カーソルの色の選択肢（アクセント10色＋白・黒） */
    val COLORS: List<Pair<String, Int>> =
        ACCENTS.map { it.first to it.second } + listOf("ホワイト" to 0xFFFFFFFF.toInt(), "ブラック" to 0xFF000000.toInt())

    fun isDark(ctx: Context, mode: Int): Boolean = when (mode) {
        LIGHT -> false
        DARK -> true
        else -> (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    fun palette(dark: Boolean, accentIndex: Int): Pal {
        val a = ACCENTS.getOrElse(accentIndex) { ACCENTS[0] }
        return if (dark) Pal(
            bg = 0xFF000000.toInt(), card = 0xFF1C1C1E.toInt(), text = 0xFFFFFFFF.toInt(),
            sub = 0x99EBEBF5.toInt(), line = 0xFF38383A.toInt(), accent = a.third,
            ok = 0xFF30D158.toInt(), fill = 0x3D767680, dock = 0xF01C1C1E.toInt(), dark = true,
        ) else Pal(
            bg = 0xFFF2F2F7.toInt(), card = 0xFFFFFFFF.toInt(), text = 0xFF000000.toInt(),
            sub = 0x993C3C43.toInt(), line = 0xFFC6C6C8.toInt(), accent = a.second,
            ok = 0xFF34C759.toInt(), fill = 0x1F767680, dock = 0xF0F9F9FB.toInt(), dark = false,
        )
    }

    val darkPal = palette(true, 0)

    fun pal(ctx: Context, mode: Int, accentIndex: Int): Pal = palette(isDark(ctx, mode), accentIndex)
}
