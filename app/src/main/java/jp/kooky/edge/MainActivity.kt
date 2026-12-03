package jp.kooky.edge

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.input.pointer.PointerInputChange
import kotlin.math.roundToInt
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ───────── 色（Apple のシステムカラー。Theme.kt） ─────────
private val pal = mutableStateOf(Theme.darkPal)
private val Sumi: Color get() = Color(pal.value.bg)          // 画面の背景
private val Kinari: Color get() = Color(pal.value.text)      // ラベル
private val Usuzumi: Color get() = Color(pal.value.sub)      // セカンダリラベル
private val Line: Color get() = Color(pal.value.line)        // 区切り線
private val Shu: Color get() = Color(pal.value.accent)       // アクセント
private val Wakatake: Color get() = Color(pal.value.ok)      // オン（スイッチ）
private val Area: Color get() = Color(pal.value.bg)          // ドックの置き場
private val Raised: Color get() = Color(pal.value.card)      // セル・持ち上げた行

/** 文字：Inter（英数字）＋端末の日本語フォント */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private val Inter = FontFamily(
    Font(R.font.inter, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.inter, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.inter, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.inter, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)
private val Mincho: FontFamily get() = Inter

private const val RELEASES_URL =
    "https://github.com/shinichitakebuchi-netizen/kooky-edge/releases/latest"

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_EDIT_DOCK = "edit_dock"
        const val EXTRA_HOME = "home"
    }

    /** 設定の階層：-1=一覧 / 0〜5=各ページ（庵と同じ作り） */
    private val settingsPage = mutableIntStateOf(-1)


    private val serviceOn = mutableStateOf(false)
    /** 表示中の画面："main" / "editor"（ドックの中身） / "overview"（ドックの設置） / "picker"（項目の追加） */
    private val page = mutableStateOf("main")
    private var pickerBack = "main"

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        if (i?.getBooleanExtra(EXTRA_EDIT_DOCK, false) == true) page.value = "editor"
        if (i?.getBooleanExtra(EXTRA_HOME, false) == true) { page.value = "main"; settingsPage.intValue = -1 }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Settings.prefs(this)
        handleIntent(intent)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Kinari,
                    background = Sumi,
                    surface = Sumi,
                    onPrimary = Sumi,
                )
            ) {
                var st by remember { mutableStateOf(Settings.load(prefs)) }
                val update: (Settings) -> Unit = { n -> st = n; n.save(prefs) }
                val dark = when (st.theme) {
                    Theme.LIGHT -> false
                    Theme.DARK -> true
                    else -> isSystemInDarkTheme()
                }
                val p = Theme.palette(dark, st.accent)
                if (pal.value != p) pal.value = p
                SideEffect {
                    window.decorView.setBackgroundColor(p.bg)
                    androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                        .isAppearanceLightStatusBars = !dark
                    androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                        .isAppearanceLightNavigationBars = !dark
                }
                val fontFamily = Inter
                run {
                ProvideTextStyle(TextStyle(fontFamily = fontFamily)) {
                when (page.value) {
                    "picker" -> {
                        BackHandler { page.value = pickerBack }
                        DockPicker(st, update) { page.value = pickerBack }
                        return@ProvideTextStyle
                    }
                    "overview" -> {
                        BackHandler { page.value = "main" }
                        DockOverview(st, update, home = { page.value = "main"; settingsPage.intValue = -1 }) { page.value = "main" }
                        return@ProvideTextStyle
                    }
                    "editor" -> {
                        BackHandler { page.value = "main" }
                        DockEditor(
                            st, update,
                            openPicker = { pickerBack = "editor"; page.value = "picker" },
                            close = { page.value = "main" },
                            home = { page.value = "main"; settingsPage.intValue = -1 }
                        )
                        return@ProvideTextStyle
                    }
                }
                if (settingsPage.intValue >= 0) BackHandler { settingsPage.intValue = -1 }
                Screen(
                    settingsPage = settingsPage.intValue,
                    openPage = { settingsPage.intValue = it },
                    closeApp = { finish() },
                    openPicker = { pickerBack = "main"; page.value = "picker" },
                    openEditor = { page.value = "editor" },
                    openOverview = { page.value = "overview" },
                    st = st,
                    update = update,
                    serviceOn = serviceOn.value,
                    openA11y = {
                        startActivity(Intent(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                    openUpdate = {
                        startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(RELEASES_URL))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    },
                    version = runCatching {
                        packageManager.getPackageInfo(packageName, 0).versionName
                    }.getOrNull() ?: "",
                    openAppInfo = {
                        startActivity(
                            Intent(
                                AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", packageName, null)
                            )
                        )
                    }
                )
                }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        serviceOn.value = isServiceEnabled()
        CursorService.setPreview(true)   // 設定画面を開いている間は触れる範囲をはっきり表示
    }

    override fun onPause() {
        CursorService.setPreview(false)
        super.onPause()
    }

    private fun isServiceEnabled(): Boolean {
        val am = getSystemService(AccessibilityManager::class.java) ?: return false
        return am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.resolveInfo.serviceInfo.packageName == packageName }
    }
}

@Composable
private fun Screen(
    settingsPage: Int,
    openPage: (Int) -> Unit,
    closeApp: () -> Unit,
    openPicker: () -> Unit,
    openEditor: () -> Unit,
    openOverview: () -> Unit,
    st: Settings,
    update: (Settings) -> Unit,
    serviceOn: Boolean,
    openA11y: () -> Unit,
    openAppInfo: () -> Unit,
    openUpdate: () -> Unit,
    version: String,
) {
    val titles = listOf("エッジ", "カーソル", "ドック", "音量", "外観", "操作")
    Column(
        Modifier
            .fillMaxSize()
            .background(Sumi)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // ── ナビゲーションバー ──
        if (settingsPage >= 0) {
            Box(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 8.dp)) {
                Text(
                    "‹ 設定", color = Shu, fontSize = 17.sp,
                    modifier = Modifier.align(Alignment.CenterStart).clip(RoundedCornerShape(8.dp))
                        .clickable { openPage(-1) }.padding(horizontal = 8.dp, vertical = 8.dp)
                )
                Text(
                    titles[settingsPage], color = Kinari, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.Center)
                )
                Text(
                    "完了", color = Shu, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.CenterEnd).clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = closeApp).padding(horizontal = 8.dp, vertical = 8.dp)
                )
            }
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            if (settingsPage < 0) {
                // ── 大きな見出し ──
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.weight(1f))
                    Text(
                        "完了", color = Shu, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = closeApp)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
                Text("Edge", color = Kinari, fontSize = 34.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 12.dp))

                // ── 状態カード ──
                Group {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        AppTile(Color(0xFF007AFF), "E", 56)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Edge", color = Kinari, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(2.dp))
                            Text("画面の端から、片手でぜんぶ。", color = Usuzumi, fontSize = 13.sp)
                        }
                    }
                    Sep(0)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(if (serviceOn) Wakatake else Color(0xFFFF3B30)))
                        Spacer(Modifier.width(10.dp))
                        Text(if (serviceOn) "オン" else "オフ（ユーザー補助で有効にしてください）", color = Kinari, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    }
                }
                Footer("長押ししてから滑らせるとカーソル、そのまま横へ滑らせるとドック、縦へ滑らせると音量。")

                if (!serviceOn) {
                    Header("はじめに")
                    Group {
                        NavRow("ユーザー補助を開く", null, Color(0xFF007AFF), "人", onClick = openA11y)
                        Sep()
                        NavRow("アプリ情報を開く", null, Color(0xFF8E8E93), "i", onClick = openAppInfo)
                    }
                    Footer("ユーザー補助で「Edge」をオンにします。オンにできないときは、アプリ情報の右上「︙」→「制限付き設定を許可」を選んでから、もう一度お試しください。")
                }

                // ── 一覧 ──
                val sideName = when (st.edgeMode) { Settings.EDGE_LEFT -> "左"; Settings.EDGE_RIGHT -> "右"; else -> "両側" }
                Header("")
                Group {
                    NavRow("エッジ", if (st.enabled) sideName + "・" + BarStyles.names[st.bar(st.edgeMode != Settings.EDGE_LEFT).style] else "オフ",
                        Color(0xFF007AFF), "▏") { openPage(0) }
                    Sep()
                    NavRow("カーソル", CursorShapes.names.getOrElse(st.cursorShape) { "" }, Color(0xFF5856D6), "◎") { openPage(1) }
                    Sep()
                    NavRow("ドック", if (st.dockEnabled) "${DockItems.parse(st.dockItems).size}個" else "オフ", Color(0xFFFF9500), "▦") { openPage(2) }
                    Sep()
                    NavRow("音量", if (st.volumeEnabled) "オン" else "オフ", Color(0xFFFF2D55), "♪") { openPage(3) }
                }
                Header("")
                Group {
                    NavRow("外観", Theme.names.getOrElse(st.theme) { "" } + "・" + Theme.ACCENTS.getOrElse(st.accent) { Theme.ACCENTS[0] }.first,
                        Color(0xFF8E8E93), "◐") { openPage(4) }
                    Sep()
                    NavRow("操作", "触覚 " + (if (st.vibrate) "オン" else "オフ"), Color(0xFF34C759), "✋") { openPage(5) }
                }
                Header("")
                Group {
                    NavRow("ソフトウェア・アップデート", "v$version", Color(0xFF8E8E93), "↻", onClick = openUpdate)
                }
                Spacer(Modifier.height(40.dp))
            } else {
                when (settingsPage) {
                    0 -> EdgePage(st, update)
                    1 -> CursorPage(st, update)
                    2 -> DockPage(st, update, openOverview, openEditor)
                    3 -> VolumePage(st, update)
                    4 -> AppearancePage(st, update)
                    5 -> OpsPage(st, update)
                }
                Footer("この画面を開いている間は、カーソルやドックを出しても、指を離したときに押したり開いたりしません。")
                Spacer(Modifier.height(40.dp))
            }
        }
    }
}

// ───────── 各ページ ─────────

@Composable
private fun SideSwitch(st: Settings, right: Boolean, onPick: (Boolean) -> Unit, onCopy: () -> Unit) {
    if (st.edgeMode != Settings.EDGE_BOTH) return
    Header("設定する側")
    Group {
        Box(Modifier.padding(12.dp)) {
            Segmented(listOf("左", "右"), if (right) 1 else 0) { onPick(it == 1) }
        }
        Sep(0)
        ButtonRow("反対側と同じにする", onClick = onCopy)
    }
}

@Composable
private fun EdgePage(st: Settings, update: (Settings) -> Unit) {
    Header("")
    Group {
        SwitchRow("エッジを表示", st.enabled) { update(st.copy(enabled = it)) }
        Sep()
        Box(Modifier.padding(12.dp)) {
            Segmented(listOf("左", "右", "両側"), st.edgeMode) { update(st.copy(edgeMode = it)) }
        }
    }
    Header("")
    Group {
        SliderRow("長押しの時間", st.holdMs.toFloat(), 100f..800f, "${st.holdMs} ms", default = 250f, step = 10f) {
            update(st.copy(holdMs = (it / 10).roundToInt() * 10))
        }
        Sep()
        SwitchRow("触れる範囲をうっすら表示", st.showArea) { update(st.copy(showArea = it)) }
    }

    var editRight by remember { mutableStateOf(true) }
    val right = when (st.edgeMode) { Settings.EDGE_LEFT -> false; Settings.EDGE_RIGHT -> true; else -> editRight }
    SideSwitch(st, right, { editRight = it }) { update(st.withBar(right, st.bar(!right))) }
    val bar = st.bar(right)
    val setBar: (Bar) -> Unit = { update(st.withBar(right, it)) }

    Header(if (right) "右のエッジのスタイル" else "左のエッジのスタイル")
    Group {
        Box(Modifier.padding(12.dp)) {
            BarPicker(bar.style, { i -> if (bar.customColor) bar.color else BarStyles.defaultColor(i) }) {
                setBar(bar.copy(style = it))
            }
        }
    }
    Header("カラー")
    Group {
        SwitchRow("スタイルに合わせる（${BarStyles.defaultColorName(bar.style)}）", !bar.customColor) {
            setBar(bar.copy(customColor = !it))
        }
        if (bar.customColor) {
            Sep(0)
            Box(Modifier.padding(12.dp)) {
                ColorPicker(bar.color) { setBar(bar.copy(customColor = true, color = it)) }
            }
        }
    }
    Header("位置とサイズ")
    Group {
        SliderRow("上下の位置", bar.posPercent.toFloat(), 0f..100f, "${bar.posPercent}%", default = 55f, step = 1f) {
            setBar(bar.copy(posPercent = it.roundToInt()))
        }
        Sep()
        SliderRow("長さ", bar.lengthDp.toFloat(), 60f..500f, "${bar.lengthDp} dp", default = 180f, step = 1f) {
            setBar(bar.copy(lengthDp = it.roundToInt()))
        }
        Sep()
        SliderRow("触れる幅", bar.widthDp.toFloat(), 8f..48f, "${bar.widthDp} dp", default = 20f, step = 1f) {
            setBar(bar.copy(widthDp = it.roundToInt()))
        }
        Sep()
        SliderRow("透明度", bar.transparency.toFloat(), 0f..100f, "${bar.transparency}%", default = 40f, step = 1f) {
            setBar(bar.copy(transparency = it.roundToInt()))
        }
    }
}

@Composable
private fun CursorPage(st: Settings, update: (Settings) -> Unit) {
    Header("スタイル")
    Group {
        Box(Modifier.padding(12.dp)) {
            ShapePicker(st.cursorShape, st.cursorColor) { update(st.copy(cursorShape = it)) }
        }
        Sep(0)
        SliderRow("サイズ", st.cursorRadiusDp.toFloat(), 6f..30f, "${st.cursorRadiusDp} dp", default = 14f, step = 1f) {
            update(st.copy(cursorRadiusDp = it.roundToInt()))
        }
    }
    Header("カラー")
    Group {
        Box(Modifier.padding(12.dp)) { ColorPicker(st.cursorColor) { update(st.copy(cursorColor = it)) } }
    }
    if (st.cursorShape == CursorShapes.ARROW) Footer("矢印は macOS と同じ黒い矢印で表示します（カラーは使いません）。")

    var curRight by remember { mutableStateOf(true) }
    val right = when (st.edgeMode) { Settings.EDGE_LEFT -> false; Settings.EDGE_RIGHT -> true; else -> curRight }
    SideSwitch(st, right, { curRight = it }) { update(st.withCursor(right, st.cursor(!right))) }
    val cur = st.cursor(right)
    val setCur: (CursorSide) -> Unit = { update(st.withCursor(right, it)) }

    Header("動き")
    Group {
        SliderRow("速さ", cur.speed, 0.5f..5f, String.format("%.1f", cur.speed), default = 2.5f, step = 0.1f) {
            setCur(cur.copy(speed = (it * 10).roundToInt() / 10f))
        }
    }
    Header("出てくる位置")
    Group {
        Box(Modifier.padding(12.dp)) {
            Segmented(listOf("指の近く", "決まった位置"), if (cur.startFixed) 1 else 0) { setCur(cur.copy(startFixed = it == 1)) }
        }
        Sep(0)
        if (!cur.startFixed) {
            SliderRow("指から内側へ", cur.offsetXDp.toFloat(), 0f..300f, "${cur.offsetXDp} dp", default = 70f, step = 1f) {
                setCur(cur.copy(offsetXDp = it.roundToInt()))
            }
            Sep()
            SliderRow("指から上へ", cur.offsetYDp.toFloat(), -200f..400f, "${cur.offsetYDp} dp", default = 40f, step = 1f) {
                setCur(cur.copy(offsetYDp = it.roundToInt()))
            }
        } else {
            SliderRow("横", cur.xPercent.toFloat(), 0f..100f, "${cur.xPercent}%", default = 50f, step = 1f) {
                setCur(cur.copy(xPercent = it.roundToInt()))
            }
            Sep()
            SliderRow("縦", cur.yPercent.toFloat(), 0f..100f, "${cur.yPercent}%", default = 40f, step = 1f) {
                setCur(cur.copy(yPercent = it.roundToInt()))
            }
        }
    }
}

@Composable
private fun DockPage(st: Settings, update: (Settings) -> Unit, openOverview: () -> Unit, openEditor: () -> Unit) {
    Header("")
    Group {
        SwitchRow("横に滑らせてドックを出す", st.dockEnabled) { update(st.copy(dockEnabled = it)) }
    }
    Footer("エッジを長押しせずに内側へ滑らせるとドックが出ます。アイコンの上で指を離すと開きます。")
    Header("")
    Group {
        NavRow("ドックをカスタマイズ", "${DockItems.parse(st.dockItems).size}個", Color(0xFFFF9500), "▦", onClick = openEditor)
        Sep()
        NavRow("ドックの位置", if (st.dockFixed) "固定" else "指の高さ", Color(0xFF007AFF), "⤢", onClick = openOverview)
    }
    Footer("ドック上部の「編集」で指を離すとカスタマイズ、「設定」で離すとこの設定が開きます。")
}

@Composable
private fun VolumePage(st: Settings, update: (Settings) -> Unit) {
    Header("")
    Group {
        SwitchRow("縦に滑らせて音量を変える", st.volumeEnabled) { update(st.copy(volumeEnabled = it)) }
        Sep()
        SliderRow("1段あたりの距離", st.volumeStepDp.toFloat(), 8f..80f, "${st.volumeStepDp} dp", default = 24f, step = 1f) {
            update(st.copy(volumeStepDp = it.roundToInt()))
        }
    }
    Footer("エッジに沿って上へ滑らせると大きく、下へ滑らせると小さくなります（メディアの音量）。")
    Header("表示")
    Group {
        Box(Modifier.padding(12.dp)) {
            Segmented(listOf("Edge", "端末"), if (st.volumeShowUi) 1 else 0) { update(st.copy(volumeShowUi = it == 1)) }
        }
    }
    Footer("Edge：エッジの横に縦長のスライダーを表示します。端末：Galaxy の音量表示を使います。")
}

@Composable
private fun AppearancePage(st: Settings, update: (Settings) -> Unit) {
    Header("外観")
    Group {
        Box(Modifier.padding(12.dp)) {
            Segmented(Theme.names, st.theme) { update(st.copy(theme = it)) }
        }
    }
    Footer("自動：端末のダークモードに合わせて切り替わります。")
    Header("アクセントカラー")
    Group {
        Box(Modifier.padding(horizontal = 12.dp, vertical = 14.dp)) {
            AccentPicker(st.accent) { update(st.copy(accent = it)) }
        }
    }
}

@Composable
private fun OpsPage(st: Settings, update: (Settings) -> Unit) {
    Header("")
    Group {
        SwitchRow("触覚フィードバック", st.vibrate) { update(st.copy(vibrate = it)) }
        Sep()
        SwitchRow("エッジに戻して離すとキャンセル", st.cancelOnReturn) { update(st.copy(cancelOnReturn = it)) }
    }
    Footer("カーソルを出したあと、指をエッジの上に戻して離すと、何も押さずに閉じます。")
}

// ───────── 部品（iOS の「設定」アプリに合わせた形） ─────────

/** 角丸のグループ（inset grouped） */
@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Raised),
        content = content
    )
}

/** グループの上の小さな見出し */
@Composable
private fun Header(t: String) {
    if (t.isEmpty()) { Spacer(Modifier.height(28.dp)); return }
    Text(t, color = Usuzumi, fontSize = 13.sp,
        modifier = Modifier.padding(start = 16.dp, top = 26.dp, bottom = 7.dp))
}

/** グループの下の説明 */
@Composable
private fun Footer(t: String) {
    Text(t, color = Usuzumi, fontSize = 13.sp, lineHeight = 18.sp,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 7.dp))
}

/** 区切り線（左に余白） */
@Composable
private fun Sep(start: Int = 16) {
    Box(Modifier.padding(start = start.dp).fillMaxWidth().height(0.5.dp).background(Line))
}

/** 色付きの角丸アイコン */
@Composable
private fun AppTile(color: Color, glyph: String, size: Int = 29) {
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape((size * 0.23f).dp)).background(color),
        contentAlignment = Alignment.Center
    ) { Text(glyph, color = Color.White, fontSize = (size * 0.5f).sp, fontWeight = FontWeight.SemiBold) }
}

/** 次の画面へ進む行：アイコン・名前・今の値・› */
@Composable
private fun NavRow(title: String, value: String?, tile: Color?, glyph: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (tile != null) { AppTile(tile, glyph); Spacer(Modifier.width(14.dp)) }
        Text(title, color = Kinari, fontSize = 17.sp, modifier = Modifier.weight(1f), maxLines = 1)
        if (value != null) Text(value, color = Usuzumi, fontSize = 17.sp, maxLines = 1)
        Spacer(Modifier.width(8.dp))
        Text("›", color = Usuzumi, fontSize = 22.sp)
    }
}

/** 文字だけのボタン行（アクセント色） */
@Composable
private fun ButtonRow(title: String, onClick: () -> Unit) {
    Text(title, color = Shu, fontSize = 17.sp,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp))
}

/** iOS のスイッチ */
@Composable
private fun IosSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val x by androidx.compose.animation.core.animateDpAsState(if (checked) 22.dp else 2.dp, label = "sw")
    val bgc by androidx.compose.animation.animateColorAsState(if (checked) Wakatake else Color(pal.value.fill).copy(alpha = 1f).let { if (pal.value.dark) Color(0xFF39393D) else Color(0xFFE9E9EA) }, label = "swbg")
    Box(
        Modifier.size(width = 51.dp, height = 31.dp).clip(RoundedCornerShape(16.dp)).background(bgc)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onChange(!checked) }
    ) {
        Box(
            Modifier.padding(start = x, top = 2.dp).size(27.dp)
                .shadow(2.dp, CircleShape).clip(CircleShape).background(Color.White)
        )
    }
}

/** 名前とスイッチの行（行全体を押しても切り替わる） */
@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Kinari, fontSize = 17.sp, modifier = Modifier.weight(1f))
        IosSwitch(checked, onChange)
    }
}

/** セグメンテッドコントロール */
@Composable
private fun Segmented(items: List<String>, selected: Int, onPick: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(34.dp).clip(RoundedCornerShape(9.dp)).background(Color(pal.value.fill)).padding(2.dp)
    ) {
        items.forEachIndexed { i, t ->
            val sel = i == selected
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .then(if (sel) Modifier.shadow(2.dp, RoundedCornerShape(7.dp)).clip(RoundedCornerShape(7.dp))
                        .background(if (pal.value.dark) Color(0xFF636366) else Color.White) else Modifier)
                    .clip(RoundedCornerShape(7.dp))
                    .clickable { onPick(i) },
                contentAlignment = Alignment.Center
            ) {
                Text(t, color = Kinari, fontSize = 13.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
            }
        }
    }
}

/** 選択肢ボタン（編集画面などで使う） */
@Composable
private fun Choice(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(10.dp))
            .background(if (selected) Shu else Color(pal.value.fill))
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(text, color = if (selected) Color.White else Kinari, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable private fun Note(t: String) = Footer(t)
@Composable private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) = SwitchRow(label, checked, onChange)
@Composable private fun Label(t: String) =
    Text(t, color = Kinari, fontSize = 15.sp, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
@Composable private fun HRule(thin: Boolean = false) = Sep(0)
@Composable private fun Section(title: String) = Header(title)

/** iOS のステッパー（− ＋） */
@Composable
private fun Stepper(onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(
        Modifier.height(32.dp).clip(RoundedCornerShape(8.dp)).background(Color(pal.value.fill)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(46.dp).fillMaxHeight().clickable(onClick = onMinus), contentAlignment = Alignment.Center) {
            Text("−", color = Kinari, fontSize = 20.sp)
        }
        Box(Modifier.width(0.5.dp).height(18.dp).background(Line))
        Box(Modifier.width(46.dp).fillMaxHeight().clickable(onClick = onPlus), contentAlignment = Alignment.Center) {
            Text("＋", color = Kinari, fontSize = 18.sp)
        }
    }
}

/** スライダーの行：名前・値・ステッパー／iOS のスライダー／リセット */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    default: Float? = null,
    step: Float = 1f,
    onChange: (Float) -> Unit,
) {
    fun clampSet(v: Float) = onChange(v.coerceIn(range.start, range.endInclusive))
    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, color = Kinari, fontSize = 17.sp)
                Text(display, color = Usuzumi, fontSize = 15.sp)
            }
            Stepper({ clampSet(value - step) }, { clampSet(value + step) })
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.height(34.dp),
            thumb = {
                Box(Modifier.size(26.dp).shadow(3.dp, CircleShape).clip(CircleShape).background(Color.White))
            },
            track = { state ->
                val span = state.valueRange.endInclusive - state.valueRange.start
                val f = if (span == 0f) 0f else ((state.value - state.valueRange.start) / span).coerceIn(0f, 1f)
                val off = if (pal.value.dark) Color(0xFF39393D) else Color(0xFFE3E3E8)
                val on = Shu
                Canvas(Modifier.fillMaxWidth().height(4.dp)) {
                    val y = size.height / 2
                    val w = 4.dp.toPx()
                    drawLine(off, Offset(0f, y), Offset(size.width, y), strokeWidth = w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    drawLine(on, Offset(0f, y), Offset(size.width * f, y), strokeWidth = w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                }
            }
        )
        if (default != null && value != default) {
            Text("リセット", color = Shu, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { onChange(default) }.padding(vertical = 2.dp))
        }
    }
}

/** アクセントカラー：丸い色見本を1列に（選択中は外側に輪） */
@Composable
private fun AccentPicker(current: Int, onPick: (Int) -> Unit) {
    Column {
        Theme.ACCENTS.chunked(5).forEachIndexed { r, row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEachIndexed { c, (name, light, dark) ->
                    val i = r * 5 + c
                    val col = Color(if (pal.value.dark) dark else light)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable { onPick(i) }.padding(vertical = 6.dp)
                    ) {
                        Box(
                            Modifier.size(34.dp)
                                .border(2.dp, if (i == current) col else Color.Transparent, CircleShape)
                                .padding(4.dp).clip(CircleShape).background(col)
                        )
                        Text(name, color = if (i == current) Kinari else Usuzumi, fontSize = 10.sp, maxLines = 1,
                            modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun BarPicker(current: Int, colorFor: (Int) -> Int, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        BarStyles.names.indices.forEach { i ->
            val selected = i == current
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (pal.value.dark) Color(0xFF2C2C2E) else Color(0xFFF2F2F7))
                    .border(2.dp, if (selected) Shu else Color.Transparent, RoundedCornerShape(12.dp))
                    .clickable { onPick(i) }
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier.size(width = 44.dp, height = 80.dp).clip(RoundedCornerShape(8.dp))
                        .background(if (pal.value.dark) Color(0xFF48484A) else Color(0xFFD1D1D6)),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(Modifier.fillMaxSize().padding(vertical = 8.dp)) {
                        drawIntoCanvas {
                            BarStyles.draw(it.nativeCanvas, size.width - 9.dp.toPx(), 0f, size.height, i, colorFor(i), false, density)
                        }
                    }
                }
                Text(BarStyles.names[i], color = if (selected) Kinari else Usuzumi, fontSize = 11.sp, maxLines = 1,
                    modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

@Composable
private fun ShapePicker(current: Int, color: Int, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        CursorShapes.names.forEachIndexed { i, name ->
            val selected = i == current
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (pal.value.dark) Color(0xFF2C2C2E) else Color(0xFFF2F2F7))
                    .border(2.dp, if (selected) Shu else Color.Transparent, RoundedCornerShape(12.dp))
                    .clickable { onPick(i) }
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Canvas(Modifier.size(42.dp)) {
                    val r = 11.dp.toPx()
                    val ox = if (i == CursorShapes.ARROW) size.width * 0.32f else size.width / 2
                    val oy = if (i == CursorShapes.ARROW) size.height * 0.15f else size.height / 2
                    drawIntoCanvas { CursorShapes.draw(it.nativeCanvas, ox, oy, i, r, color, 255) }
                }
                Spacer(Modifier.height(4.dp))
                Text(name, color = if (selected) Kinari else Usuzumi, fontSize = 10.sp, maxLines = 1)
            }
        }
    }
}

/** 色の選択：アクセントの10色＋白・黒（6色×2行） */
@Composable
private fun ColorPicker(current: Int, onPick: (Int) -> Unit) {
    Column {
        Theme.COLORS.chunked(6).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { (name, c) ->
                    val sel = c == current
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable { onPick(c) }.padding(vertical = 6.dp)
                    ) {
                        Box(
                            Modifier.size(32.dp)
                                .border(2.dp, if (sel) Shu else Color.Transparent, CircleShape)
                                .padding(4.dp).clip(CircleShape).background(Color(c))
                                .border(0.5.dp, Line, CircleShape)
                        )
                        Text(name, color = if (sel) Kinari else Usuzumi, fontSize = 9.sp, maxLines = 1,
                            modifier = Modifier.padding(top = 3.dp))
                    }
                }
            }
        }
    }
}

/** 置く項目の一覧。頭に「行-列」を表示し、長押しで浮かせて上下に動かして並べ替える */
@Composable
private fun DockItemList(st: Settings, update: (Settings) -> Unit, openPicker: () -> Unit) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val items = DockItems.parse(st.dockItems)
    val cols = st.dockCols
    val cap = cols * st.dockRows
    val rowH = 52.dp
    val rowPx = with(LocalDensity.current) { rowH.toPx() }

    var dragIndex by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val target = if (dragIndex >= 0)
        (dragIndex + (dragOffset / rowPx).roundToInt()).coerceIn(0, items.lastIndex) else -1

    Label("置く項目（${items.size} / $cap）")
    Note("長押しで持ち上げて、上下に動かすと並べ替えできます。番号はドックの「行-列」です。")
    if (items.size > cap) Note("並びに入りきらない ${items.size - cap} 個（「—」）は表示されません。")
    Spacer(Modifier.height(8.dp))

    Column {
        items.forEachIndexed { i, key ->
            // 並べ替え後に何番目になるか（番号の表示用）
            val pos = when {
                dragIndex < 0 -> i
                i == dragIndex -> target
                dragIndex < target && i in (dragIndex + 1)..target -> i - 1
                dragIndex > target && i in target until dragIndex -> i + 1
                else -> i
            }
            val shift = when {
                dragIndex < 0 -> 0f
                i == dragIndex -> dragOffset
                else -> (pos - i) * rowPx
            }
            val lifted = i == dragIndex
            Column(
                Modifier
                    .fillMaxWidth()
                    .height(rowH)
                    .zIndex(if (lifted) 1f else 0f)
                    .graphicsLayer { translationY = shift }
                    .background(if (lifted) Raised else Sumi)
                    .then(if (lifted) Modifier.border(1.dp, Kinari) else Modifier)
                    .pointerInput(key, i) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                dragIndex = i; dragOffset = 0f
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                dragOffset += amount.y
                            },
                            onDragEnd = {
                                val from = dragIndex
                                val to = (from + (dragOffset / rowPx).roundToInt()).coerceIn(0, items.lastIndex)
                                dragIndex = -1; dragOffset = 0f
                                if (from >= 0 && from != to) {
                                    val l = items.toMutableList(); l.add(to, l.removeAt(from))
                                    update(st.copy(dockItems = DockItems.join(l)))
                                }
                            },
                            onDragCancel = { dragIndex = -1; dragOffset = 0f }
                        )
                    }
            ) {
                Row(
                    Modifier.weight(1f).padding(horizontal = if (lifted) 8.dp else 0.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (pos < cap) "${pos / cols + 1}-${pos % cols + 1}" else "—",
                        color = if (pos < cap) Shu else Line,
                        fontSize = 12.sp, fontFamily = Mincho,
                        modifier = Modifier.width(34.dp)
                    )
                    ItemIcon(key, 26)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        DockItems.label(ctx, key) ?: "（見つかりません）",
                        color = Kinari, fontSize = 14.sp, maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    Text("外す", color = Usuzumi, fontSize = 12.sp,
                        modifier = Modifier.clickable {
                            update(st.copy(dockItems = DockItems.join(items - key)))
                        }.padding(horizontal = 8.dp, vertical = 6.dp))
                    Text("≡", color = Line, fontSize = 16.sp, modifier = Modifier.padding(start = 4.dp))
                }
                HRule(thin = true)
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    Choice("項目を追加する", false, onClick = openPicker)
}

@Composable
private fun ItemIcon(key: String, sizeDp: Int) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, key) {
        value = withContext(Dispatchers.IO) {
            DockItems.icon(ctx, key)?.toBitmap(96, 96)?.asImageBitmap()
        }
    }
    val b = bmp
    if (b != null) {
        Image(b, null, Modifier.size(sizeDp.dp))
    } else {
        Box(
            Modifier.size(sizeDp.dp).border(1.dp, Line, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(DockItems.action(key)?.glyph ?: "", color = Kinari, fontSize = (sizeDp / 2).sp)
        }
    }
}

private data class AppEntry(val key: String, val label: String)

/** 項目を選ぶ画面（操作＋インストール済みアプリ） */
@Composable
private fun DockPicker(st: Settings, update: (Settings) -> Unit, close: () -> Unit) {
    val ctx = LocalContext.current
    var query by remember { mutableStateOf("") }
    val apps by produceState<List<AppEntry>?>(null) {
        value = withContext(Dispatchers.IO) {
            val pm = ctx.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(intent, 0)
                .map {
                    val cn = android.content.ComponentName(it.activityInfo.packageName, it.activityInfo.name)
                    AppEntry(DockItems.appKey(cn), it.loadLabel(pm).toString())
                }
                .filter { it.key != "app:" + ctx.packageName + "/" + MainActivity::class.java.name }
                .sortedBy { it.label }
        }
    }
    val chosen = DockItems.parse(st.dockItems)
    fun toggle(key: String) {
        val l = if (key in chosen) chosen - key else chosen + key
        update(st.copy(dockItems = DockItems.join(l)))
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Sumi)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 28.dp)
    ) {
        Spacer(Modifier.height(28.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("項目を追加", color = Kinari, fontSize = 24.sp, fontFamily = Mincho, modifier = Modifier.weight(1f))
            Choice("完了", true, onClick = close)
        }
        Spacer(Modifier.height(18.dp))
        BasicTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            textStyle = TextStyle(color = Kinari, fontSize = 15.sp),
            cursorBrush = SolidColor(Kinari),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Column {
                    Box {
                        if (query.isEmpty()) Text("さがす", color = Usuzumi, fontSize = 15.sp)
                        inner()
                    }
                    Spacer(Modifier.height(8.dp))
                    HRule()
                }
            }
        )
        val list = apps
        LazyColumn(Modifier.fillMaxSize()) {
            if (query.isEmpty()) {
                item { Section("操作") }
                items(DockItems.actions) { a ->
                    PickRow(DockItems.actionKey(a.id), a.label, DockItems.actionKey(a.id) in chosen) {
                        toggle(DockItems.actionKey(a.id))
                    }
                }
            }
            item { Section("アプリ") }
            if (list == null) {
                item { Note("読み込み中…") }
            } else {
                items(list.filter { query.isEmpty() || it.label.contains(query, ignoreCase = true) }, key = { it.key }) { a ->
                    PickRow(a.key, a.label, a.key in chosen) { toggle(a.key) }
                }
            }
            item { Spacer(Modifier.height(40.dp)) }
        }
    }
}

@Composable
private fun PickRow(key: String, label: String, selected: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            ItemIcon(key, 32)
            Spacer(Modifier.width(14.dp))
            Text(label, color = Kinari, fontSize = 15.sp, maxLines = 1, modifier = Modifier.weight(1f))
            Text(if (selected) "置く" else "", color = Shu, fontSize = 13.sp)
        }
        HRule(thin = true)
    }
}

// ───────── ドックの中身の画面 ─────────

/**
 * 上にドック、下に設定。ドックの中身（アプリ）と見た目を整える画面。
 *  - 項目を長押し → 持ち上げて動かす → 離した所へ移動
 *  - 項目右上の「×」→ 外す ／ 帯の右「＋ 追加」→ 項目を追加
 * ドックを置く場所は「設置」（画面全体を縮小した図）で決める。
 */
@Composable
private fun DockEditor(st: Settings, update: (Settings) -> Unit, openPicker: () -> Unit, close: () -> Unit, home: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val items = DockItems.parse(st.dockItems)
    var dockRef by remember { mutableStateOf<DockView?>(null) }
    var area by remember { mutableStateOf(androidx.compose.ui.unit.IntSize(0, 0)) }
    val stNow by rememberUpdatedState(st)

    Column(
        Modifier
            .fillMaxSize()
            .background(Sumi)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // ── 上：ドック ──
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Area)
                .onSizeChanged { area = it }
        ) {
            AndroidView(
                factory = { ctx -> DockView(ctx).also { dockRef = it } },
                modifier = Modifier.fillMaxSize(),
                update = { v ->
                    v.editMode = true
                    v.pal = pal.value
                    v.cols = st.dockCols
                    v.rows = st.dockRows
                    v.cellDp = st.dockCellDp.toFloat()
                    v.showLabels = st.dockLabels
                    v.show(items, 0f, 0f, true, area.width, area.height)
                }
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(area) {
                        awaitEachGesture {
                            val dock = dockRef ?: return@awaitEachGesture
                            val down = awaitFirstDown()
                            val p0 = down.position
                            val hit0 = dock.hit(p0.x, p0.y)

                            // 長押しを待つ（その前に離したらタップ）
                            var up: PointerInputChange? = null
                            val released = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                up = waitForUpOrCancellation(); true
                            }
                            if (released == true) {
                                val u = up ?: return@awaitEachGesture
                                val rm = dock.hitRemove(u.position.x, u.position.y)
                                val h = dock.hit(u.position.x, u.position.y)
                                val cur = DockItems.parse(stNow.dockItems)
                                when {
                                    rm >= 0 -> update(stNow.copy(dockItems = DockItems.join(cur.filterIndexed { i, _ -> i != rm })))
                                    h == DockView.HIT_ADD -> openPicker()
                                }
                                return@awaitEachGesture
                            }

                            // 長押し → 項目を持ち上げる
                            if (hit0 < 0) return@awaitEachGesture
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            dock.dragFrom = hit0
                            dock.dragX = p0.x; dock.dragY = p0.y
                            dock.dropAt = hit0
                            dock.invalidate()
                            var lastPos = p0
                            while (true) {
                                val ev = awaitPointerEvent()
                                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!c.pressed) { lastPos = c.position; break }
                                c.consume()
                                lastPos = c.position
                                dock.dragX = c.position.x; dock.dragY = c.position.y
                                val ci = dock.cellIndex(c.position.x, c.position.y)
                                if (ci >= 0) dock.dropAt = ci
                                dock.invalidate()
                            }
                            val from = dock.dragFrom
                            val ci = dock.cellIndex(lastPos.x, lastPos.y)
                            val to = (if (ci >= 0) ci else dock.dropAt).coerceIn(0, (items.size - 1).coerceAtLeast(0))
                            dock.dragFrom = -1; dock.dropAt = -1
                            dock.invalidate()
                            val cur = DockItems.parse(stNow.dockItems).toMutableList()
                            if (from in cur.indices && from != to) {
                                cur.add(to, cur.removeAt(from))
                                update(stNow.copy(dockItems = DockItems.join(cur)))
                            }
                        }
                    }
            )
        }

        // ── 下：設定 ──
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = 14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "‹　設定", color = Usuzumi, fontSize = 14.sp, letterSpacing = 2.sp,
                    modifier = Modifier.clickable(onClick = home).padding(end = 16.dp, top = 6.dp, bottom = 6.dp)
                )
                Spacer(Modifier.weight(1f))
                Choice("完了", true, onClick = close)
            }
            Spacer(Modifier.height(4.dp))
            Text("ドックの中身", color = Shu, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            HRule()
            Spacer(Modifier.height(6.dp))
            Note("長押しで持ち上げて移動／「×」で外す／右上の「＋ 追加」で追加")
            Label("横の数")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(3, 4, 5).forEach { c -> Choice("$c", st.dockCols == c) { update(st.copy(dockCols = c)) } }
            }
            Label("縦の数（最大）")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(2, 3, 4, 5, 6).forEach { r -> Choice("$r", st.dockRows == r) { update(st.copy(dockRows = r)) } }
            }
            SliderRow("大きさ", st.dockCellDp.toFloat(), 52f..110f, "${st.dockCellDp}dp", default = 76f, step = 1f) {
                update(st.copy(dockCellDp = it.roundToInt()))
            }
            ToggleRow("アプリ名を表示", st.dockLabels) { update(st.copy(dockLabels = it)) }
        }
    }
}

// ───────── 位置の調整（画面全体を縮小して見る） ─────────

@Composable
private fun DockOverview(st: Settings, update: (Settings) -> Unit, home: () -> Unit, close: () -> Unit) {
    val ctx = LocalContext.current
    val d = LocalDensity.current.density
    val bounds = remember {
        (ctx.getSystemService(android.content.Context.WINDOW_SERVICE) as android.view.WindowManager)
            .currentWindowMetrics.bounds
    }
    val sw = bounds.width()
    val sh = bounds.height()
    val fromRight = st.edgeMode != Settings.EDGE_LEFT
    val count = DockItems.parse(st.dockItems).size.coerceAtMost(st.dockCols * st.dockRows)
    val stNow by rememberUpdatedState(st)

    // 指で動かしている途中の位置（px、実寸）
    var centerY by remember { mutableFloatStateOf(sh * st.dockYPercent / 100f) }
    var gapPx by remember { mutableFloatStateOf(st.dockGapDp * d) }

    Column(
        Modifier
            .fillMaxSize()
            .background(Sumi)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 28.dp)
    ) {
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "‹　設定", color = Usuzumi, fontSize = 14.sp, letterSpacing = 2.sp,
                modifier = Modifier.clickable(onClick = home).padding(end = 16.dp, top = 6.dp, bottom = 6.dp)
            )
            Spacer(Modifier.weight(1f))
            Choice("完了", true, onClick = close)
        }
        Spacer(Modifier.height(4.dp))
        Text("ドックの位置", color = Shu, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        HRule()
        Spacer(Modifier.height(6.dp))
        Note("画面全体を縮めて表示しています。ドックを指で動かして置き場所を決めてください。")
        Spacer(Modifier.height(4.dp))
        Text(
            "高さ ${st.dockYPercent}%　・　端から ${st.dockGapDp}dp" +
                if (!st.dockFixed) "　（今は「指の高さ」なので高さは指に合わせて変わります）" else "",
            color = Usuzumi, fontSize = 11.sp
        )
        Spacer(Modifier.height(12.dp))

        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val availW = constraints.maxWidth.toFloat()
            val availH = constraints.maxHeight.toFloat()
            val scale = minOf(availW / sw, availH / sh) * 0.95f
            val fw = sw * scale
            val fh = sh * scale

            Canvas(
                Modifier
                    .size(width = (fw / d).dp, height = (fh / d).dp)
                    .pointerInput(scale) {
                        detectDragGestures(
                            onDrag = { change, amount ->
                                change.consume()
                                centerY = (centerY + amount.y / scale).coerceIn(0f, sh.toFloat())
                                gapPx = (gapPx + (if (fromRight) -amount.x else amount.x) / scale)
                                    .coerceIn(0f, 300f * d)
                                update(
                                    stNow.copy(
                                        dockFixed = true,
                                        dockYPercent = (centerY / sh * 100f).toInt().coerceIn(0, 100),
                                        dockGapDp = (gapPx / d).toInt().coerceIn(0, 300)
                                    )
                                )
                            }
                        )
                    }
            ) {
                val r = 22f * d * scale * 2f
                // 画面の枠
                drawRoundRect(
                    color = Area,
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r)
                )
                drawRoundRect(
                    color = Line, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r)
                )
                // ホーム画面のアプリのイメージ（4列 × 6段の薄い四角）
                val ic = fw / 4f
                for (row in 0 until 6) for (col in 0 until 4) {
                    val s0 = ic * 0.5f
                    drawRoundRect(
                        color = Line.copy(alpha = 0.35f),
                        topLeft = Offset(col * ic + (ic - s0) / 2, fh * 0.12f + row * ic * 1.15f),
                        size = androidx.compose.ui.geometry.Size(s0, s0),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(s0 * 0.25f, s0 * 0.25f)
                    )
                }
                // 触れる帯（左右それぞれの位置・長さ・色）
                for (right in listOf(false, true)) {
                    if (if (right) !st.rightOn else !st.leftOn) continue
                    val bb = st.bar(right)
                    val bh = bb.lengthDp * d * scale
                    val by = (fh * bb.posPercent / 100f - bh / 2).coerceIn(0f, (fh - bh).coerceAtLeast(0f))
                    val x = if (right) fw - 3.dp.toPx() else 3.dp.toPx()
                    drawLine(Color(bb.shownColor), Offset(x, by), Offset(x, by + bh), 3.dp.toPx())
                }

                // ドック（実寸で計算して縮小）
                val (w, h) = DockView.size(st.dockCols, st.dockRows, count, st.dockCellDp.toFloat(), d)
                val (left, top) = DockView.origin(w, h, fromRight, gapPx / d, centerY, sw, sh, d)
                val tl = Offset(left * scale, top * scale)
                val dsz = androidx.compose.ui.geometry.Size(w * scale, h * scale)
                drawRect(Sumi, tl, dsz)
                drawRect(Kinari, tl, dsz, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                // 上の帯とマス
                val hh = DockView.HEADER_DP * d * scale
                drawLine(Line, Offset(tl.x, tl.y + hh), Offset(tl.x + dsz.width, tl.y + hh), 1f)
                val cell = st.dockCellDp * d * scale
                val pad = DockView.PAD_DP * d * scale
                for (i in 0 until count) {
                    val cx = tl.x + pad + (i % st.dockCols) * cell + cell / 2
                    val cy = tl.y + hh + pad + (i / st.dockCols) * cell + cell / 2
                    drawCircle(Kinari.copy(alpha = 0.7f), radius = cell * 0.22f, center = Offset(cx, cy))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("出す高さ", color = Kinari, fontSize = 14.sp)
            Spacer(Modifier.width(4.dp))
            Choice("指の高さ", !st.dockFixed) { update(st.copy(dockFixed = false)) }
            Choice("決まった高さ", st.dockFixed) { update(st.copy(dockFixed = true)) }
        }
        Spacer(Modifier.height(16.dp))
    }
}
