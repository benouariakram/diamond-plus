package com.diamondplus.player.ui.theme

import android.app.UiModeManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.diamondplus.player.R
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.delay

enum class DeviceLayoutClass {
    COMPACT_PORTRAIT, // Phones in portrait (< 600dp)
    TABLET_MEDIUM,    // Tablets / iPad / landscape phones (600dp..899dp)
    TV_EXPANDED       // Android TV, Fire TV, Firestick, large tablets landscape (>= 900dp)
}

@Composable
fun rememberDeviceLayoutClass(): DeviceLayoutClass {
    val config = LocalConfiguration.current
    val context = LocalContext.current
    val isTv = remember(context) { isTvDevice(context) }
    val isCar = remember(context) { isCarDevice(context) }
    if (isTv) return DeviceLayoutClass.TV_EXPANDED
    if (isCar) {
        return if (config.screenWidthDp >= 900) DeviceLayoutClass.TV_EXPANDED else DeviceLayoutClass.TABLET_MEDIUM
    }
    return when {
        config.screenWidthDp < 600 -> DeviceLayoutClass.COMPACT_PORTRAIT
        config.screenWidthDp < 900 -> DeviceLayoutClass.TABLET_MEDIUM
        else -> DeviceLayoutClass.TV_EXPANDED
    }
}

@Composable
fun rememberIsShortHeightPhone(): Boolean {
    val config = LocalConfiguration.current
    val context = LocalContext.current
    val isTv = remember(context) { isTvDevice(context) }
    val isCar = remember(context) { isCarDevice(context) }
    if (isCar) return config.screenHeightDp < 540
    return !isTv && config.screenHeightDp < 500
}

fun isCarDevice(context: Context): Boolean {
    val uiMode = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    if (uiMode?.currentModeType == Configuration.UI_MODE_TYPE_CAR) return true
    val pm = context.packageManager ?: return false
    return pm.hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE)
}

fun isTvDevice(context: Context): Boolean {
    val uiMode = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    if (uiMode?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION) return true
    val pm = context.packageManager ?: return false
    if (pm.hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE)) return false
    return pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
        !pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
}

fun applyImmersiveStickyBars(window: Window?) {
    if (window == null) return
    WindowCompat.setDecorFitsSystemWindows(window, false)
    window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    @Suppress("DEPRECATION")
    window.addFlags(
        WindowManager.LayoutParams.FLAG_FULLSCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val attrs = window.attributes
        if (attrs.layoutInDisplayCutoutMode != WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES) {
            attrs.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            window.attributes = attrs
        }
    }
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    controller.hide(WindowInsetsCompat.Type.systemBars())
}

@Composable
fun ImmersiveDialogBars() {
    val view = LocalView.current
    SideEffect {
        val dialogWindow = (view.parent as? DialogWindowProvider)?.window
        applyImmersiveStickyBars(dialogWindow)
    }
}

/**
 * Preserves full 100% edge-to-edge screen coverage across all TV sizes (32"–85"+ 1080p/4K),
 * Fire TV / Fire Stick, Android TV boxes, tablets, and phones (screens already manage
 * their own internal safe padding).
 */
fun Modifier.tvOverscanSafePadding(enabled: Boolean = true): Modifier = this

/**
 * High-contrast Android TV D-Pad Focus Modifier ("DiamondPlus Neon Dark"):
 * - Clean transparent/dark interior (no inner glow or cyan fill)
 * - Draws a crisp 3dp `#00E5FF` Neon Cyan rounded border ON TOP of content
 *   strictly within the unscaled clip bounds so it is never clipped off by a caller's `.clip()`.
 */
@Suppress("UNUSED_PARAMETER")
fun Modifier.diamondFocusable(
    shape: Shape = RoundedCornerShape(14.dp),
    focusedScale: Float = 1.0f,
    focusedBorderColor: Color = DiamondProColors.NeonCyan,
    focusedOverlayColor: Color = Color.Transparent,
    focusedBorderWidth: Dp = 3.dp,
    showFocusGlow: Boolean = false
): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    this
        .then(
            if (focused && showFocusGlow) {
                Modifier.shadow(
                    elevation = 10.dp,
                    shape = shape,
                    ambientColor = focusedBorderColor,
                    spotColor = focusedBorderColor
                )
            } else {
                Modifier
            }
        )
        .onFocusChanged { focused = it.isFocused || it.hasFocus }
        .drawWithContent {
            drawContent()
            if (focused) {
                if (focusedOverlayColor != Color.Transparent) {
                    drawRect(color = focusedOverlayColor)
                }
                val strokePx = focusedBorderWidth.toPx()
                val halfStroke = strokePx / 2f
                val insetW = (size.width - strokePx).coerceAtLeast(1f)
                val insetH = (size.height - strokePx).coerceAtLeast(1f)
                val outline = shape.createOutline(
                    size = Size(insetW, insetH),
                    layoutDirection = layoutDirection,
                    density = this
                )
                translate(left = halfStroke, top = halfStroke) {
                    drawOutline(
                        outline = outline,
                        color = focusedBorderColor,
                        style = Stroke(width = strokePx)
                    )
                }
            }
        }
}

/**
 * Complete Android TV D-Pad + Touch Clickable Modifier ("DiamondPlus Neon Dark"):
 * Clean transparent/dark interior with a crisp Neon Cyan rounded border drawn ON TOP of content
 * on focus (unclipped even when caller applies `.clip(...)` first), plus explicit D-Pad OK / Center / Enter
 * key handling and touch click support.
 */
@Suppress("UNUSED_PARAMETER")
fun Modifier.tvFocusableClickable(
    shape: Shape = RoundedCornerShape(14.dp),
    focusedScale: Float = 1.0f,
    focusedBorderColor: Color = DiamondProColors.NeonCyan,
    focusedOverlayColor: Color = Color.Transparent,
    focusedBorderWidth: Dp = 3.dp,
    showFocusGlow: Boolean = false,
    onClick: () -> Unit
): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    this
        .then(
            if (focused && showFocusGlow) {
                Modifier.shadow(
                    elevation = 10.dp,
                    shape = shape,
                    ambientColor = focusedBorderColor,
                    spotColor = focusedBorderColor
                )
            } else {
                Modifier
            }
        )
        .clip(shape)
        .drawWithContent {
            drawContent()
            if (focused) {
                if (focusedOverlayColor != Color.Transparent) {
                    drawRect(color = focusedOverlayColor)
                }
                val strokePx = focusedBorderWidth.toPx()
                val halfStroke = strokePx / 2f
                val insetW = (size.width - strokePx).coerceAtLeast(1f)
                val insetH = (size.height - strokePx).coerceAtLeast(1f)
                val outline = shape.createOutline(
                    size = Size(insetW, insetH),
                    layoutDirection = layoutDirection,
                    density = this
                )
                translate(left = halfStroke, top = halfStroke) {
                    drawOutline(
                        outline = outline,
                        color = focusedBorderColor,
                        style = Stroke(width = strokePx)
                    )
                }
            }
        }
        .onFocusChanged { focused = it.isFocused || it.hasFocus }
        .onPreviewKeyEvent { event ->
            val code = event.nativeKeyEvent.keyCode
            val isSelectKey = code == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                code == android.view.KeyEvent.KEYCODE_ENTER ||
                code == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER
            when {
                isSelectKey && event.type == KeyEventType.KeyDown -> true
                isSelectKey && event.type == KeyEventType.KeyUp -> {
                    onClick()
                    true
                }
                else -> false
            }
        }
        .clickable(onClick = onClick)
}

data class DiamondThemeSpec(
    val id: String,
    val name: String,
    val descEn: String,
    val descFr: String,
    val swatches: List<Color>,
    val bgMidnight: Color,
    val bgDeepPanel: Color,
    val surfaceCard: Color,
    val surfaceElevated: Color,
    val borderSubtle: Color,
    val borderLight: Color,
    val accentPrimary: Color,
    val accentIndigo: Color,
    val accentFuchsia: Color,
    val accentSecondary: Color,
    val textSecondary: Color = Color(0xFF94A3B8),
    val textMuted: Color = Color(0xFF64748B),
    val isSquareSwatches: Boolean = false
)

val DIAMOND_THEMES: List<DiamondThemeSpec> = listOf(
    DiamondThemeSpec(
        id = "diamond_neon",
        name = "Diamond Neon",
        descEn = "Midnight obsidian with neon cyan & violet accents.",
        descFr = "Noir obsidienne avec accents cyan néon et violet.",
        swatches = listOf(Color(0xFF070B14), Color(0xFF0F172A), Color(0xFF6366F1), Color(0xFF00E5FF)),
        bgMidnight = Color(0xFF070B14),
        bgDeepPanel = Color(0xFF0A1020),
        surfaceCard = Color(0xCC0F172A),
        surfaceElevated = Color(0xE6162036),
        borderSubtle = Color(0xFF1E293B),
        borderLight = Color(0xFF334155),
        accentPrimary = Color(0xFF00E5FF),
        accentIndigo = Color(0xFF6366F1),
        accentFuchsia = Color(0xFFD946EF),
        accentSecondary = Color(0xFFEC4899)
    ),
    DiamondThemeSpec(
        id = "diamond_gold",
        name = "Diamond Gold",
        descEn = "Deep obsidian black with luxury warm gold accents.",
        descFr = "Noir obsidienne profond avec accents or chaud luxe.",
        swatches = listOf(Color(0xFF07080B), Color(0xFF151820), Color(0xFF2B2414), Color(0xFFEAB308)),
        bgMidnight = Color(0xFF07080B),
        bgDeepPanel = Color(0xFF0D0F14),
        surfaceCard = Color(0xEB151820),
        surfaceElevated = Color(0xF21E222D),
        borderSubtle = Color(0xFF262A36),
        borderLight = Color(0xFF3A4052),
        accentPrimary = Color(0xFFEAB308),
        accentIndigo = Color(0xFFD97706),
        accentFuchsia = Color(0xFFFACC15),
        accentSecondary = Color(0xFFF59E0B),
        textSecondary = Color(0xFF9CA3AF),
        textMuted = Color(0xFF6B7280)
    ),
    DiamondThemeSpec(
        id = "diamond_navy",
        name = "Diamond Navy",
        descEn = "Deep navy with blue accents.",
        descFr = "Bleu marine profond avec accents bleus.",
        swatches = listOf(Color(0xFF081020), Color(0xFF101D36), Color(0xFF1E3A5F), Color(0xFF3B82F6)),
        bgMidnight = Color(0xFF060C1A),
        bgDeepPanel = Color(0xFF0B152A),
        surfaceCard = Color(0xD9111F3C),
        surfaceElevated = Color(0xEB172A4F),
        borderSubtle = Color(0xFF1E3257),
        borderLight = Color(0xFF2D4A7C),
        accentPrimary = Color(0xFF3B82F6),
        accentIndigo = Color(0xFF2563EB),
        accentFuchsia = Color(0xFF60A5FA),
        accentSecondary = Color(0xFF38BDF8)
    ),
    DiamondThemeSpec(
        id = "diamond_luna",
        name = "Diamond Luna",
        descEn = "Indigo surfaces with a pink accent.",
        descFr = "Surfaces indigo avec accent rose.",
        swatches = listOf(Color(0xFF15122B), Color(0xFF231D45), Color(0xFF3C2F6B), Color(0xFFF472B6)),
        bgMidnight = Color(0xFF100E24),
        bgDeepPanel = Color(0xFF181434),
        surfaceCard = Color(0xD9221C47),
        surfaceElevated = Color(0xEB2D255C),
        borderSubtle = Color(0xFF362D69),
        borderLight = Color(0xFF4C3F8F),
        accentPrimary = Color(0xFFF472B6),
        accentIndigo = Color(0xFF818CF8),
        accentFuchsia = Color(0xFFEC4899),
        accentSecondary = Color(0xFFA855F7),
        textSecondary = Color(0xFFB4AED6)
    ),
    DiamondThemeSpec(
        id = "diamond_buddy",
        name = "Diamond Buddy",
        descEn = "Slate blue-grey with a bright blue accent.",
        descFr = "Gris-bleu ardoise avec accent bleu vif.",
        swatches = listOf(Color(0xFF121821), Color(0xFF1D2736), Color(0xFF2E4360), Color(0xFF38BDF8)),
        bgMidnight = Color(0xFF0F141C),
        bgDeepPanel = Color(0xFF161E2A),
        surfaceCard = Color(0xD91E293B),
        surfaceElevated = Color(0xEB27354A),
        borderSubtle = Color(0xFF2F4059),
        borderLight = Color(0xFF43597A),
        accentPrimary = Color(0xFF38BDF8),
        accentIndigo = Color(0xFF0EA5E9),
        accentFuchsia = Color(0xFF60A5FA),
        accentSecondary = Color(0xFF3B82F6)
    ),
    DiamondThemeSpec(
        id = "diamond_oled",
        name = "Diamond OLED",
        descEn = "True black and monochrome, made for OLED screens.",
        descFr = "Noir pur monochrome conçu pour les écrans OLED.",
        swatches = listOf(Color(0xFF000000), Color(0xFF141414), Color(0xFF3A3A3A), Color(0xFFFFFFFF)),
        bgMidnight = Color(0xFF000000),
        bgDeepPanel = Color(0xFF080808),
        surfaceCard = Color(0xE6111111),
        surfaceElevated = Color(0xF21B1B1B),
        borderSubtle = Color(0xFF262626),
        borderLight = Color(0xFF404040),
        accentPrimary = Color(0xFFF8FAFC),
        accentIndigo = Color(0xFFCBD5E1),
        accentFuchsia = Color(0xFF94A3B8),
        accentSecondary = Color(0xFFE2E8F0),
        textSecondary = Color(0xFFA3A3A3),
        textMuted = Color(0xFF737373)
    ),
    DiamondThemeSpec(
        id = "diamond_marquee",
        name = "Diamond Marquee",
        descEn = "Gold on warm charcoal with crisp corners.",
        descFr = "Or sur charbon chaud avec lignes nettes.",
        swatches = listOf(Color(0xFF141210), Color(0xFF24201B), Color(0xFF3B332A), Color(0xFFF59E0B)),
        bgMidnight = Color(0xFF11100E),
        bgDeepPanel = Color(0xFF1A1714),
        surfaceCard = Color(0xE024201B),
        surfaceElevated = Color(0xEB302B24),
        borderSubtle = Color(0xFF3A3229),
        borderLight = Color(0xFF54483A),
        accentPrimary = Color(0xFFF59E0B),
        accentIndigo = Color(0xFFD97706),
        accentFuchsia = Color(0xFFFBBF24),
        accentSecondary = Color(0xFFEA580C),
        textSecondary = Color(0xFFC2B5A3),
        isSquareSwatches = true
    ),
    DiamondThemeSpec(
        id = "diamond_pulse",
        name = "Diamond Pulse",
        descEn = "Green on soft black with vibrant emerald accents.",
        descFr = "Vert émeraude sur noir doux.",
        swatches = listOf(Color(0xFF0A110D), Color(0xFF122118), Color(0xFF1A3A28), Color(0xFF22C55E)),
        bgMidnight = Color(0xFF080E0B),
        bgDeepPanel = Color(0xFF0E1812),
        surfaceCard = Color(0xD914241B),
        surfaceElevated = Color(0xEB1C3226),
        borderSubtle = Color(0xFF213E2E),
        borderLight = Color(0xFF2F5A43),
        accentPrimary = Color(0xFF22C55E),
        accentIndigo = Color(0xFF10B981),
        accentFuchsia = Color(0xFF4ADE80),
        accentSecondary = Color(0xFF14B8A6),
        textSecondary = Color(0xFF9AC2AA)
    ),
    DiamondThemeSpec(
        id = "diamond_light",
        name = "Diamond Light",
        descEn = "Frosted steel-grey surfaces with a sky-blue accent.",
        descFr = "Gris clair givré avec accent bleu ciel.",
        swatches = listOf(Color(0xFFF8FAFC), Color(0xFFCBD5E1), Color(0xFF64748B), Color(0xFF0EA5E9)),
        bgMidnight = Color(0xFF1E293B),
        bgDeepPanel = Color(0xFF263449),
        surfaceCard = Color(0xEB33445E),
        surfaceElevated = Color(0xF53E5270),
        borderSubtle = Color(0xFF4B6284),
        borderLight = Color(0xFF647EA3),
        accentPrimary = Color(0xFF38BDF8),
        accentIndigo = Color(0xFF0EA5E9),
        accentFuchsia = Color(0xFF7DD3FC),
        accentSecondary = Color(0xFF0284C7),
        textSecondary = Color(0xFFCBD5E1),
        textMuted = Color(0xFF94A3B8)
    ),
    DiamondThemeSpec(
        id = "diamond_hula",
        name = "Diamond Hula",
        descEn = "Deep teal with ocean-blue and aqua accents.",
        descFr = "Turquoise profond avec accents bleu océan et aqua.",
        swatches = listOf(Color(0xFF061B21), Color(0xFF0C2E38), Color(0xFF134B5A), Color(0xFF22D3EE)),
        bgMidnight = Color(0xFF05151A),
        bgDeepPanel = Color(0xFF09222A),
        surfaceCard = Color(0xD90E303B),
        surfaceElevated = Color(0xEB15404E),
        borderSubtle = Color(0xFF1B4F5F),
        borderLight = Color(0xFF286E84),
        accentPrimary = Color(0xFF22D3EE),
        accentIndigo = Color(0xFF06B6D4),
        accentFuchsia = Color(0xFF2DD4BF),
        accentSecondary = Color(0xFF0EA5E9),
        textSecondary = Color(0xFF92C5D1)
    ),
    DiamondThemeSpec(
        id = "diamond_mary",
        name = "Diamond Mary",
        descEn = "Aubergine with a ruby accent.",
        descFr = "Aubergine profond avec accent rubis.",
        swatches = listOf(Color(0xFF190A19), Color(0xFF29132B), Color(0xFF421F44), Color(0xFFF43F5E)),
        bgMidnight = Color(0xFF140915),
        bgDeepPanel = Color(0xFF1E0F21),
        surfaceCard = Color(0xE02A162E),
        surfaceElevated = Color(0xEB381E3E),
        borderSubtle = Color(0xFF45244C),
        borderLight = Color(0xFF63346D),
        accentPrimary = Color(0xFFF43F5E),
        accentIndigo = Color(0xFFE11D48),
        accentFuchsia = Color(0xFFFB7185),
        accentSecondary = Color(0xFFEC4899),
        textSecondary = Color(0xFFC8A6CB)
    ),
    DiamondThemeSpec(
        id = "diamond_zone",
        name = "Diamond Zone",
        descEn = "Pure black with a bright yellow accent.",
        descFr = "Noir pur avec accent jaune vif.",
        swatches = listOf(Color(0xFF000000), Color(0xFF161614), Color(0xFF333126), Color(0xFFFACC15)),
        bgMidnight = Color(0xFF040403),
        bgDeepPanel = Color(0xFF0E0E0B),
        surfaceCard = Color(0xE6181814),
        surfaceElevated = Color(0xF224241E),
        borderSubtle = Color(0xFF333126),
        borderLight = Color(0xFF4D4A36),
        accentPrimary = Color(0xFFFACC15),
        accentIndigo = Color(0xFFEAB308),
        accentFuchsia = Color(0xFFFDE047),
        accentSecondary = Color(0xFFF59E0B),
        textSecondary = Color(0xFFB5B29E)
    ),
    DiamondThemeSpec(
        id = "diamond_ember",
        name = "Diamond Ember",
        descEn = "Mahogany with a coral accent.",
        descFr = "Acajou chaleureux avec accent corail.",
        swatches = listOf(Color(0xFF1B0E0B), Color(0xFF2E1813), Color(0xFF4D281E), Color(0xFFFB7185)),
        bgMidnight = Color(0xFF160B09),
        bgDeepPanel = Color(0xFF22120E),
        surfaceCard = Color(0xE02F1A15),
        surfaceElevated = Color(0xEB3E231C),
        borderSubtle = Color(0xFF4F2D24),
        borderLight = Color(0xFF6E3F33),
        accentPrimary = Color(0xFFFB923C),
        accentIndigo = Color(0xFFF97316),
        accentFuchsia = Color(0xFFFB7185),
        accentSecondary = Color(0xFFEF4444),
        textSecondary = Color(0xFFCBB0A8)
    ),
    DiamondThemeSpec(
        id = "diamond_jade",
        name = "Diamond Jade",
        descEn = "Deep green with a warm brass accent.",
        descFr = "Vert profond avec accent laiton doré.",
        swatches = listOf(Color(0xFF081912), Color(0xFF102A1F), Color(0xFF1B4533), Color(0xFFD6B97B)),
        bgMidnight = Color(0xFF07140F),
        bgDeepPanel = Color(0xFF0D2119),
        surfaceCard = Color(0xE0142F24),
        surfaceElevated = Color(0xEB1C3F31),
        borderSubtle = Color(0xFF244E3D),
        borderLight = Color(0xFF346E57),
        accentPrimary = Color(0xFFD6B97B),
        accentIndigo = Color(0xFFBFA05A),
        accentFuchsia = Color(0xFFE5CFA0),
        accentSecondary = Color(0xFF34D399),
        textSecondary = Color(0xFFA0C2B3)
    ),
    DiamondThemeSpec(
        id = "diamond_dusk",
        name = "Diamond Dusk",
        descEn = "Smoky violet with a lavender accent.",
        descFr = "Violet fumé avec accent lavande.",
        swatches = listOf(Color(0xFF14111E), Color(0xFF231E33), Color(0xFF3A3154), Color(0xFFC4B5FD)),
        bgMidnight = Color(0xFF110E1A),
        bgDeepPanel = Color(0xFF1A1628),
        surfaceCard = Color(0xE0252038),
        surfaceElevated = Color(0xEB312B4A),
        borderSubtle = Color(0xFF3F365E),
        borderLight = Color(0xFF584C82),
        accentPrimary = Color(0xFFC4B5FD),
        accentIndigo = Color(0xFFA78BFA),
        accentFuchsia = Color(0xFFD8B4FE),
        accentSecondary = Color(0xFF818CF8),
        textSecondary = Color(0xFFB7B0CC)
    ),
    DiamondThemeSpec(
        id = "diamond_mesa",
        name = "Diamond Mesa",
        descEn = "Warm stone with a turquoise accent.",
        descFr = "Pierre chaude avec accent turquoise.",
        swatches = listOf(Color(0xFF181613), Color(0xFF28241F), Color(0xFF423B32), Color(0xFF5EEAD4)),
        bgMidnight = Color(0xFF141210),
        bgDeepPanel = Color(0xFF1F1C18),
        surfaceCard = Color(0xE02B2721),
        surfaceElevated = Color(0xEB38332B),
        borderSubtle = Color(0xFF474036),
        borderLight = Color(0xFF63594C),
        accentPrimary = Color(0xFF5EEAD4),
        accentIndigo = Color(0xFF2DD4BF),
        accentFuchsia = Color(0xFF99F6E4),
        accentSecondary = Color(0xFF14B8A6),
        textSecondary = Color(0xFFC0B9AE)
    )
)

data class DiamondAppearancePrefs(
    val themeId: String = "diamond_neon",
    val visualProfile: String = "auto",
    val fontFamilyChoice: String = "theme",
    val fontWeightChoice: String = "regular",
    val textSizeScale: Int = 100,
    val postersOnly: Boolean = false,
    val bottomBarItems: List<String> = listOf("live_tv", "movies", "series", "sports", "multi_screen", "recordings", "downloads"),
    // Live TV & General live-reactive preferences
    val liveTvLayout: String = "tv_guide",
    val programArtwork: Boolean = true,
    val programArtworkBackgrounds: Boolean = true,
    val groupChannelVersions: Boolean = false,
    val showVersionCount: Boolean = true,
    val channelQualityTags: Boolean = true,
    val backupStreamsEnabled: Boolean = true,
    val categorySortOrder: String = "provider",
    val timeFormat: String = "auto"
)

val LocalAppearancePrefs = compositionLocalOf { DiamondAppearancePrefs() }

fun buildDiamondTypography(fontChoice: String, weightChoice: String): Typography {
    val family = when (fontChoice.lowercase()) {
        "serif" -> FontFamily.Serif
        "mono" -> FontFamily.Monospace
        "sans" -> FontFamily.SansSerif
        else -> FontFamily.Default
    }
    val baseWeight = when (weightChoice.lowercase()) {
        "light" -> FontWeight.Light
        "bold" -> FontWeight.Bold
        else -> FontWeight.Normal
    }
    val default = Typography()
    fun TextStyle.applyPref(): TextStyle = copy(
        fontFamily = family,
        fontWeight = if (weightChoice.lowercase() == "regular") this.fontWeight else baseWeight
    )
    return Typography(
        displayLarge = default.displayLarge.applyPref(),
        displayMedium = default.displayMedium.applyPref(),
        displaySmall = default.displaySmall.applyPref(),
        headlineLarge = default.headlineLarge.applyPref(),
        headlineMedium = default.headlineMedium.applyPref(),
        headlineSmall = default.headlineSmall.applyPref(),
        titleLarge = default.titleLarge.applyPref(),
        titleMedium = default.titleMedium.applyPref(),
        titleSmall = default.titleSmall.applyPref(),
        bodyLarge = default.bodyLarge.applyPref(),
        bodyMedium = default.bodyMedium.applyPref(),
        bodySmall = default.bodySmall.applyPref(),
        labelLarge = default.labelLarge.applyPref(),
        labelMedium = default.labelMedium.applyPref(),
        labelSmall = default.labelSmall.applyPref()
    )
}

object PlaybackDiagnosticsLog {
    private val entries = mutableListOf<String>()

    @Synchronized
    fun record(event: String) {
        val stamp = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())
        if (entries.size >= 30) entries.removeAt(0)
        entries.add("[$stamp] $event")
    }

    @Synchronized
    fun snapshot(): List<String> = entries.toList()
}

object DiamondProColors {
    private val activeThemeState = mutableStateOf(DIAMOND_THEMES.first())

    val activeTheme: DiamondThemeSpec
        get() = activeThemeState.value

    fun applyTheme(themeId: String) {
        val target = DIAMOND_THEMES.firstOrNull { it.id == themeId } ?: DIAMOND_THEMES.first()
        if (activeThemeState.value.id != target.id) {
            activeThemeState.value = target
        }
    }

    val BgMidnight: Color get() = activeThemeState.value.bgMidnight
    val BgDeepPanel: Color get() = activeThemeState.value.bgDeepPanel
    val BgDeepSlate: Color get() = activeThemeState.value.bgDeepPanel
    val SurfaceCard: Color get() = activeThemeState.value.surfaceCard
    val SurfaceElevated: Color get() = activeThemeState.value.surfaceElevated
    val BorderSubtle: Color get() = activeThemeState.value.borderSubtle
    val BorderLight: Color get() = activeThemeState.value.borderLight

    val NeonCyan: Color get() = activeThemeState.value.accentPrimary
    val NeonIndigo: Color get() = activeThemeState.value.accentIndigo
    val NeonPurple: Color get() = activeThemeState.value.accentSecondary
    val NeonFuchsia: Color get() = activeThemeState.value.accentFuchsia
    val NeonMagenta: Color get() = activeThemeState.value.accentSecondary
    val FocusOverlay: Color = Color.Transparent

    val GoldPrimary: Color get() = activeThemeState.value.accentPrimary
    val GoldGradientStart: Color get() = activeThemeState.value.accentPrimary
    val GoldGradientEnd: Color get() = activeThemeState.value.accentFuchsia
    val GoldTint: Color get() = activeThemeState.value.accentPrimary.copy(alpha = 0.14f)
    val GoldBorder: Color get() = activeThemeState.value.accentPrimary.copy(alpha = 0.70f)

    val Emerald = Color(0xFF10B981)
    val SuccessGreen = Emerald
    val EmeraldTint = Color(0x1E10B981)
    val EmeraldBorder = Color(0x6610B981)

    val Crimson = Color(0xFFEC4899)
    val CrimsonDark = Color(0xFFDB2777)
    val CrimsonTint = Color(0x26EC4899)
    val CrimsonBorder = Color(0x66EC4899)

    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary: Color get() = activeThemeState.value.textSecondary
    val TextMuted: Color get() = activeThemeState.value.textMuted

    val SignatureGradientBrush: Brush
        get() = Brush.linearGradient(
            colors = listOf(NeonCyan, NeonIndigo, NeonFuchsia)
        )
    val SecondaryNeonBrush: Brush
        get() = Brush.linearGradient(
            colors = listOf(NeonPurple, NeonMagenta)
        )
    val GoldPanelBrush: Brush
        get() = SignatureGradientBrush
}

@Composable
fun DiamondProLogo(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    showProBadge: Boolean = true,
    showText: Boolean = true
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 10.dp)
    ) {
        val iconSize = when {
            !showText -> if (compact) 42.dp else 52.dp
            compact -> 34.dp
            else -> 42.dp
        }
        Image(
            painter = painterResource(id = R.drawable.ic_diamond_logo),
            contentDescription = "DIAMONDPlus",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(iconSize)
                .shadow(
                    elevation = 10.dp,
                    shape = RoundedCornerShape(if (compact) 10.dp else 12.dp),
                    ambientColor = DiamondProColors.NeonCyan,
                    spotColor = DiamondProColors.NeonCyan
                )
                .clip(RoundedCornerShape(if (compact) 10.dp else 12.dp))
                .border(
                    width = 1.dp,
                    color = DiamondProColors.NeonCyan.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(if (compact) 10.dp else 12.dp)
                )
        )

        if (showText) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.ExtraBold)) {
                            append("DIAMOND")
                        }
                        withStyle(SpanStyle(color = DiamondProColors.NeonCyan, fontWeight = FontWeight.ExtraBold)) {
                            append("Plus")
                        }
                    },
                    fontSize = if (compact) 16.sp else 21.sp,
                    letterSpacing = (-0.4).sp
                )
                if (showProBadge) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(DiamondProColors.NeonCyan.copy(alpha = 0.14f))
                            .border(
                                1.dp,
                                DiamondProColors.NeonCyan.copy(alpha = 0.55f),
                                RoundedCornerShape(6.dp)
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "4K",
                            color = DiamondProColors.NeonCyan,
                            fontSize = if (compact) 9.sp else 10.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CloseCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(DiamondProColors.SurfaceElevated)
            .border(1.dp, DiamondProColors.BorderLight, CircleShape)
            .tvFocusableClickable(shape = CircleShape, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = tr("Close", "Fermer"),
            tint = Color.White,
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * Reliable Search Bar across Android TV, Fire TV, Google TV, Tablets, and Mobile:
 * - On Android TV: pressing OK/Center/Enter opens [DiamondTvSearchDialog] backed by a native
 *   Android [EditText] with `SOFT_INPUT_STATE_ALWAYS_VISIBLE` + forced [InputMethodManager.showSoftInput]
 *   so the Leanback on-screen keyboard ALWAYS pops up on Mi Box, Shield, Google TV, and Fire Stick.
 *   When closed via Done/Search or Back, focus returns cleanly to the search bar so D-Pad navigation
 *   (Left/Right/Up/Down) never gets stuck.
 * - On Mobile / Tablet: supports instant inline editing with native IME trigger.
 */
@Composable
fun DiamondSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    height: Dp = 46.dp
) {
    val context = LocalContext.current
    val isTv = remember(context) { isTvDevice(context) }
    var containerFocused by remember { mutableStateOf(false) }
    var isEditing by remember { mutableStateOf(false) }
    var showTvDialog by remember { mutableStateOf(false) }
    var restoreFocusOnExit by remember { mutableStateOf(false) }
    var imeWasOpenDuringEdit by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val hostView = LocalView.current
    val containerFocusRequester = remember { FocusRequester() }
    val textFieldFocusRequester = remember { FocusRequester() }
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    val shape = RoundedCornerShape(24.dp)

    // Restore focus cleanly to the search bar container after closing the Android TV search dialog
    LaunchedEffect(showTvDialog) {
        if (!showTvDialog && restoreFocusOnExit) {
            restoreFocusOnExit = false
            delay(80)
            runCatching { containerFocusRequester.requestFocus() }
        }
    }

    // Mobile/Tablet inline editing lifecycle
    LaunchedEffect(isEditing) {
        if (isTv) return@LaunchedEffect
        if (isEditing) {
            restoreFocusOnExit = true
            imeWasOpenDuringEdit = false
            delay(40)
            runCatching { textFieldFocusRequester.requestFocus() }
            keyboardController?.show()
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(hostView, InputMethodManager.SHOW_IMPLICIT)
        } else {
            imeWasOpenDuringEdit = false
            keyboardController?.hide()
            if (restoreFocusOnExit) {
                restoreFocusOnExit = false
                delay(40)
                runCatching { containerFocusRequester.requestFocus() }
            }
        }
    }

    LaunchedEffect(isEditing, isImeVisible) {
        if (!isTv && isEditing) {
            if (isImeVisible) {
                imeWasOpenDuringEdit = true
            } else if (imeWasOpenDuringEdit) {
                imeWasOpenDuringEdit = false
                restoreFocusOnExit = true
                isEditing = false
            }
        }
    }

    BackHandler(enabled = !isTv && isEditing) {
        keyboardController?.hide()
        restoreFocusOnExit = true
        isEditing = false
    }

    fun openSearchInput() {
        if (isTv) {
            restoreFocusOnExit = true
            showTvDialog = true
        } else {
            isEditing = true
        }
    }

    val isHighlighted = containerFocused || isEditing || showTvDialog

    Box(
        modifier = modifier
            .height(height)
            .clip(shape)
            .background(DiamondProColors.SurfaceCard)
            .border(
                width = if (isHighlighted) 2.dp else 1.dp,
                color = if (isHighlighted) DiamondProColors.NeonCyan else DiamondProColors.BorderLight.copy(alpha = 0.5f),
                shape = shape
            )
            .focusRequester(containerFocusRequester)
            .onFocusChanged { state ->
                containerFocused = state.isFocused
                if (!isTv && !state.hasFocus && isEditing) {
                    restoreFocusOnExit = false
                    isEditing = false
                    keyboardController?.hide()
                }
            }
            .onPreviewKeyEvent { event ->
                val code = event.nativeKeyEvent.keyCode
                if (isTv || !isEditing) {
                    val isSelectKey = code == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                        code == android.view.KeyEvent.KEYCODE_ENTER ||
                        code == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER ||
                        code == android.view.KeyEvent.KEYCODE_SEARCH
                    when {
                        isSelectKey && event.type == KeyEventType.KeyDown -> true
                        isSelectKey && event.type == KeyEventType.KeyUp -> {
                            openSearchInput()
                            true
                        }
                        else -> false
                    }
                } else {
                    when {
                        (code == android.view.KeyEvent.KEYCODE_BACK || code == android.view.KeyEvent.KEYCODE_ESCAPE) -> {
                            if (event.type == KeyEventType.KeyUp) {
                                keyboardController?.hide()
                                restoreFocusOnExit = true
                                isEditing = false
                            }
                            true
                        }
                        code == android.view.KeyEvent.KEYCODE_DPAD_DOWN -> {
                            if (event.type == KeyEventType.KeyDown) {
                                keyboardController?.hide()
                                restoreFocusOnExit = false
                                isEditing = false
                                focusManager.moveFocus(FocusDirection.Down)
                            }
                            true
                        }
                        code == android.view.KeyEvent.KEYCODE_DPAD_UP -> {
                            if (event.type == KeyEventType.KeyDown) {
                                keyboardController?.hide()
                                restoreFocusOnExit = false
                                isEditing = false
                                focusManager.moveFocus(FocusDirection.Up)
                            }
                            true
                        }
                        code == android.view.KeyEvent.KEYCODE_DPAD_LEFT && (!isImeVisible || query.isEmpty()) -> {
                            if (event.type == KeyEventType.KeyDown) {
                                keyboardController?.hide()
                                restoreFocusOnExit = false
                                isEditing = false
                                focusManager.moveFocus(FocusDirection.Left)
                            }
                            true
                        }
                        code == android.view.KeyEvent.KEYCODE_DPAD_RIGHT && (!isImeVisible || query.isEmpty()) -> {
                            if (event.type == KeyEventType.KeyDown) {
                                keyboardController?.hide()
                                restoreFocusOnExit = false
                                isEditing = false
                                focusManager.moveFocus(FocusDirection.Right)
                            }
                            true
                        }
                        else -> false
                    }
                }
            }
            .then(
                if (isTv || !isEditing) {
                    Modifier.clickable { openSearchInput() }
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = "Search",
                tint = if (isHighlighted || query.isNotEmpty()) DiamondProColors.NeonCyan else DiamondProColors.TextSecondary,
                modifier = Modifier.size(19.dp)
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (!isTv && isEditing) {
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = Color.White,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        cursorBrush = SolidColor(DiamondProColors.NeonCyan),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                keyboardController?.hide()
                                isEditing = false
                                runCatching { containerFocusRequester.requestFocus() }
                            },
                            onDone = {
                                keyboardController?.hide()
                                isEditing = false
                                runCatching { containerFocusRequester.requestFocus() }
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(textFieldFocusRequester),
                        decorationBox = { innerTextField ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (query.isEmpty()) {
                                    Text(
                                        text = placeholder,
                                        color = DiamondProColors.TextSecondary,
                                        fontSize = 14.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                innerTextField()
                            }
                        }
                    )
                } else {
                    Text(
                        text = query.ifEmpty { placeholder },
                        color = if (query.isEmpty()) DiamondProColors.TextSecondary else Color.White,
                        fontSize = 14.5.sp,
                        fontWeight = if (query.isEmpty()) FontWeight.Normal else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (query.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(DiamondProColors.SurfaceElevated)
                        .tvFocusableClickable(shape = CircleShape) { onQueryChange("") },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear",
                        tint = DiamondProColors.NeonCyan,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }

    if (showTvDialog) {
        DiamondTvSearchDialog(
            initialQuery = query,
            placeholder = placeholder,
            onQueryChange = onQueryChange,
            onDismiss = { showTvDialog = false }
        )
    }
}

/**
 * Dedicated Android TV Search Input Dialog using a real native Android [EditText].
 * Guarantees that Gboard TV / Leanback soft keyboard opens immediately on Mi Box,
 * Google TV, Fire TV, and Android TV boxes across Live TV, Movies, Series, Multi-Screen, and Player.
 */
@Composable
private fun DiamondTvSearchDialog(
    initialQuery: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(initialQuery) { mutableStateOf(initialQuery) }
    var editTextRef by remember { mutableStateOf<EditText?>(null) }
    val context = LocalContext.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogView = LocalView.current
        SideEffect {
            val window = (dialogView.parent as? DialogWindowProvider)?.window
            window?.let { win ->
                win.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
                win.setSoftInputMode(
                    WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or
                        WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
                )
            }
        }

        LaunchedEffect(editTextRef) {
            val et = editTextRef ?: return@LaunchedEffect
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            // Force native focus + soft keyboard show with short retries for Mi Box / Leanback IME
            delay(80)
            et.requestFocus()
            et.setSelection(et.text?.length ?: 0)
            @Suppress("DEPRECATION")
            imm?.showSoftInput(et, InputMethodManager.SHOW_FORCED)
            delay(220)
            if (et.hasFocus()) {
                @Suppress("DEPRECATION")
                imm?.showSoftInput(et, InputMethodManager.SHOW_FORCED)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xCC070B14))
                .padding(horizontal = 36.dp, vertical = 28.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .widthIn(min = 340.dp, max = 660.dp)
                    .shadow(
                        elevation = 20.dp,
                        shape = RoundedCornerShape(16.dp),
                        ambientColor = DiamondProColors.NeonCyan,
                        spotColor = DiamondProColors.NeonCyan
                    )
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xF00F172A))
                    .border(
                        BorderStroke(1.5.dp, DiamondProColors.NeonCyan.copy(alpha = 0.7f)),
                        RoundedCornerShape(16.dp)
                    )
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = DiamondProColors.NeonCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = tr("Search", "Rechercher"),
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Text(
                        text = tr("Type with TV keyboard · Press Search / Back", "Tapez avec le clavier TV · Appuyez sur Rechercher / Retour"),
                        color = DiamondProColors.TextSecondary,
                        fontSize = 11.sp
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(DiamondProColors.BgMidnight)
                        .border(2.dp, DiamondProColors.NeonCyan, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxWidth(),
                        factory = { ctx ->
                            EditText(ctx).apply {
                                hint = placeholder
                                setText(initialQuery)
                                setTextColor(android.graphics.Color.WHITE)
                                setHintTextColor(android.graphics.Color.parseColor("#94A3B8"))
                                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                                typeface = Typeface.DEFAULT_BOLD
                                background = null
                                gravity = Gravity.CENTER_VERTICAL
                                isSingleLine = true
                                isFocusable = true
                                isFocusableInTouchMode = true
                                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                                imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
                                setSelection(text?.length ?: 0)

                                addTextChangedListener(object : TextWatcher {
                                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                                        val value = s?.toString().orEmpty()
                                        draft = value
                                        onQueryChange(value)
                                    }
                                    override fun afterTextChanged(s: Editable?) = Unit
                                })

                                setOnEditorActionListener { v, actionId, keyEvent ->
                                    val isDone = actionId == EditorInfo.IME_ACTION_SEARCH ||
                                        actionId == EditorInfo.IME_ACTION_DONE ||
                                        actionId == EditorInfo.IME_ACTION_GO ||
                                        (keyEvent != null && keyEvent.keyCode == android.view.KeyEvent.KEYCODE_ENTER)
                                    if (isDone) {
                                        val imm = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                                        imm?.hideSoftInputFromWindow(v.windowToken, 0)
                                        onDismiss()
                                        true
                                    } else {
                                        false
                                    }
                                }

                                editTextRef = this
                            }
                        },
                        update = { et ->
                            if (et.text?.toString() != draft) {
                                et.setText(draft)
                                et.setSelection(draft.length)
                            }
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (draft.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(DiamondProColors.BgMidnight)
                                .border(1.dp, DiamondProColors.BorderLight, RoundedCornerShape(10.dp))
                                .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) {
                                    draft = ""
                                    onQueryChange("")
                                    editTextRef?.setText("")
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = tr("Clear", "Effacer"),
                                color = DiamondProColors.TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(DiamondProColors.SignatureGradientBrush)
                            .tvFocusableClickable(shape = RoundedCornerShape(10.dp)) {
                                editTextRef?.let { et ->
                                    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                                    imm?.hideSoftInputFromWindow(et.windowToken, 0)
                                }
                                onDismiss()
                            }
                            .padding(horizontal = 22.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = tr("Search", "Valider"),
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun QrCodeBitmapCard(
    content: String,
    sizeDp: Dp = 156.dp,
    modifier: Modifier = Modifier
) {
    val qrBitmap = remember(content) {
        runCatching {
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 420, 420)
            val width = matrix.width
            val height = matrix.height
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    pixels[offset + x] = if (matrix.get(x, y)) 0xFF070B14.toInt() else 0xFFFFFFFF.toInt()
                }
            }
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, width, 0, 0, width, height)
            }
        }.getOrNull()
    }

    Box(
        modifier = modifier
            .size(sizeDp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        if (qrBitmap != null) {
            Image(
                bitmap = qrBitmap.asImageBitmap(),
                contentDescription = "QR Code",
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text("QR", color = Color.Black, fontWeight = FontWeight.Bold)
        }
    }
}

val LocalAppLanguage = compositionLocalOf { "English" }

fun isFrenchLanguage(lang: String): Boolean {
    return AppTranslations.resolveLang(lang) == AppLang.FR
}

fun trLang(lang: String, en: String, fr: String): String {
    return AppTranslations.translate(lang, en, fr)
}

@Composable
fun tr(en: String, fr: String): String {
    return AppTranslations.translate(LocalAppLanguage.current, en, fr)
}

fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
}

fun openWebPortal(context: Context, url: String = "https://diamondplus.ai.studio/playlist") {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, "Open: $url", Toast.LENGTH_LONG).show()
    }
}
