package com.diamondplus.player.ui.theme

import android.app.UiModeManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.Window
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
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
    if (isTv) return DeviceLayoutClass.TV_EXPANDED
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
    return !isTv && config.screenHeightDp < 500
}

fun isTvDevice(context: Context): Boolean {
    val uiMode = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    return uiMode?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
}

fun applyImmersiveStickyBars(window: Window?) {
    if (window == null) return
    WindowCompat.setDecorFitsSystemWindows(window, false)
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
 * Applies standard TV overscan safe margins on Android TV / Fire TV / Firestick devices
 * while preserving full edge-to-edge space on phones and tablets.
 */
fun Modifier.tvOverscanSafePadding(enabled: Boolean = true): Modifier = composed {
    val context = LocalContext.current
    val isTv = remember(context) { isTvDevice(context) }
    if (enabled && isTv) {
        this.padding(horizontal = 24.dp, vertical = 16.dp)
    } else {
        this
    }
}

/**
 * High-contrast Android TV D-Pad Focus Modifier:
 * - Scales the item when focused
 * - Renders a warm Gold highlight tint overlay (`drawWithContent`) AND a 3dp bright Gold border
 *   so the user always sees clearly which item, poster, or button is focused on TV.
 * - Does NOT add a duplicate `.focusable()` before `.clickable()` so `.clickable()` receives D-Pad OK clicks.
 */
fun Modifier.diamondFocusable(
    shape: Shape = RoundedCornerShape(12.dp),
    focusedScale: Float = 1.04f,
    focusedBorderColor: Color = DiamondProColors.GoldPrimary,
    focusedOverlayColor: Color = Color(0x3DF5A623)
): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    this
        .scale(if (focused) focusedScale else 1f)
        .onFocusChanged { focused = it.isFocused || it.hasFocus }
        .drawWithContent {
            drawContent()
            if (focused) {
                drawRect(color = focusedOverlayColor)
            }
        }
        .then(
            if (focused) {
                Modifier.border(3.dp, focusedBorderColor, shape)
            } else {
                Modifier
            }
        )
}

/**
 * Complete Android TV D-Pad + Touch Clickable Modifier:
 * Combines high-contrast visual focus highlight (3dp Gold border + Gold surface tint + scale)
 * with explicit D-Pad OK / Center / Enter key handling and touch click support.
 */
fun Modifier.tvFocusableClickable(
    shape: Shape = RoundedCornerShape(12.dp),
    focusedScale: Float = 1.04f,
    focusedBorderColor: Color = DiamondProColors.GoldPrimary,
    focusedOverlayColor: Color = Color(0x3DF5A623),
    onClick: () -> Unit
): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    this
        .scale(if (focused) focusedScale else 1f)
        .clip(shape)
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
        .drawWithContent {
            drawContent()
            if (focused) {
                drawRect(color = focusedOverlayColor)
            }
        }
        .then(
            if (focused) {
                Modifier.border(3.dp, focusedBorderColor, shape)
            } else {
                Modifier
            }
        )
}

object DiamondProColors {
    val BgMidnight = Color(0xFF070912)
    val BgDeepPanel = Color(0xFF0B0E1A)
    val SurfaceCard = Color(0xFF0F1322)
    val SurfaceElevated = Color(0xFF141A2C)
    val BorderSubtle = Color(0xFF1F263D)
    val BorderLight = Color(0xFF2B3452)

    val GoldPrimary = Color(0xFFF5A623)
    val GoldGradientStart = Color(0xFFFAD051)
    val GoldGradientEnd = Color(0xFFE58600)
    val GoldTint = Color(0x22F5A623)
    val GoldBorder = Color(0xB3F5A623)

    val Emerald = Color(0xFF10B981)
    val EmeraldTint = Color(0x1E10B981)
    val EmeraldBorder = Color(0x6610B981)

    val Crimson = Color(0xFFEF4444)
    val CrimsonDark = Color(0xFFDC2626)
    val CrimsonTint = Color(0x22EF4444)
    val CrimsonBorder = Color(0x66EF4444)

    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFF8C96AD)
    val TextMuted = Color(0xFF5A647B)

    val GoldPanelBrush = Brush.linearGradient(
        colors = listOf(GoldGradientStart, GoldPrimary, GoldGradientEnd)
    )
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
        horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp)
    ) {
        Canvas(modifier = Modifier.size(if (compact) 28.dp else 34.dp)) {
            val w = size.width
            val h = size.height
            val outer = Path().apply {
                moveTo(w * 0.50f, h * 0.08f)
                lineTo(w * 0.90f, h * 0.38f)
                lineTo(w * 0.50f, h * 0.92f)
                lineTo(w * 0.10f, h * 0.38f)
                close()
            }
            drawPath(path = outer, color = DiamondProColors.GoldPrimary.copy(alpha = 0.25f))
            drawPath(path = outer, color = DiamondProColors.GoldPrimary, style = Stroke(width = w * 0.08f))
            val inner = Path().apply {
                moveTo(w * 0.10f, h * 0.38f)
                lineTo(w * 0.90f, h * 0.38f)
                moveTo(w * 0.50f, h * 0.08f)
                lineTo(w * 0.35f, h * 0.38f)
                lineTo(w * 0.50f, h * 0.92f)
                lineTo(w * 0.65f, h * 0.38f)
                close()
            }
            drawPath(path = inner, color = Color.White.copy(alpha = 0.85f), style = Stroke(width = w * 0.045f))
        }

        if (showText) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Diamond+",
                        color = Color.White,
                        fontSize = if (compact) 15.sp else 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.5).sp
                    )
                    if (showProBadge) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(DiamondProColors.GoldPrimary.copy(alpha = 0.18f))
                                .border(1.dp, DiamondProColors.GoldPrimary.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "PRO",
                                color = DiamondProColors.GoldPrimary,
                                fontSize = if (compact) 9.sp else 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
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
            .diamondFocusable(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "Fermer",
            tint = Color.White,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
fun DiamondSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    height: Dp = 42.dp
) {
    var containerFocused by remember { mutableStateOf(false) }
    var isEditing by remember { mutableStateOf(false) }
    var restoreFocusOnExit by remember { mutableStateOf(false) }
    var imeWasOpenDuringEdit by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val containerFocusRequester = remember { FocusRequester() }
    val textFieldFocusRequester = remember { FocusRequester() }
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    val shape = RoundedCornerShape(12.dp)

    // When entering editing mode, focus the BasicTextField and show keyboard.
    // When exiting editing mode via Back/IME-hide/Done, restore focus to the container after recomposition
    // so D-Pad Left/Right/Up/Down immediately navigate to neighboring buttons.
    LaunchedEffect(isEditing) {
        if (isEditing) {
            restoreFocusOnExit = true
            imeWasOpenDuringEdit = false
            delay(40)
            runCatching { textFieldFocusRequester.requestFocus() }
            keyboardController?.show()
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

    // Automatically exit editing mode & restore D-Pad navigation when the TV remote Back key hides the keyboard
    LaunchedEffect(isEditing, isImeVisible) {
        if (isEditing) {
            if (isImeVisible) {
                imeWasOpenDuringEdit = true
            } else if (imeWasOpenDuringEdit) {
                imeWasOpenDuringEdit = false
                restoreFocusOnExit = true
                isEditing = false
            }
        }
    }

    BackHandler(enabled = isEditing) {
        keyboardController?.hide()
        restoreFocusOnExit = true
        isEditing = false
    }

    val isHighlighted = containerFocused || isEditing

    Box(
        modifier = modifier
            .height(height)
            .clip(shape)
            .background(if (containerFocused && !isEditing) Color(0x3DF5A623) else DiamondProColors.SurfaceCard)
            .border(
                width = if (isHighlighted) 2.5.dp else 1.dp,
                color = if (isHighlighted) DiamondProColors.GoldPrimary else DiamondProColors.BorderLight,
                shape = shape
            )
            .focusRequester(containerFocusRequester)
            .onFocusChanged { state ->
                containerFocused = state.isFocused
                if (!state.hasFocus && isEditing) {
                    restoreFocusOnExit = false
                    isEditing = false
                    keyboardController?.hide()
                }
            }
            .onPreviewKeyEvent { event ->
                val code = event.nativeKeyEvent.keyCode
                if (!isEditing) {
                    // Navigation mode: OK / Enter enters typing mode; D-Pad arrows navigate freely!
                    val isSelectKey = code == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                        code == android.view.KeyEvent.KEYCODE_ENTER ||
                        code == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER
                    when {
                        isSelectKey && event.type == KeyEventType.KeyDown -> true
                        isSelectKey && event.type == KeyEventType.KeyUp -> {
                            isEditing = true
                            true
                        }
                        else -> false
                    }
                } else {
                    // Editing mode: Back / Up / Down (or Left/Right when keyboard is hidden) immediately exit edit mode & move focus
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
                if (!isEditing) {
                    Modifier.clickable { isEditing = true }
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = "Rechercher",
                tint = if (isHighlighted || query.isNotEmpty()) DiamondProColors.GoldPrimary else DiamondProColors.TextSecondary,
                modifier = Modifier.size(18.dp)
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (isEditing) {
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        cursorBrush = SolidColor(DiamondProColors.GoldPrimary),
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
                                        fontSize = 13.sp,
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
                        fontSize = 13.sp,
                        fontWeight = if (query.isEmpty()) FontWeight.Normal else FontWeight.Medium,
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
                        contentDescription = "Effacer",
                        tint = DiamondProColors.TextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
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
                    pixels[offset + x] = if (matrix.get(x, y)) 0xFF070912.toInt() else 0xFFFFFFFF.toInt()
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
    val norm = lang.trim().lowercase()
    return norm.startsWith("fr") || norm.contains("fran")
}

fun trLang(lang: String, en: String, fr: String): String {
    return if (isFrenchLanguage(lang)) fr else en
}

@Composable
fun tr(en: String, fr: String): String {
    return trLang(LocalAppLanguage.current, en, fr)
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
