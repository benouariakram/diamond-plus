package com.diamondplus.player.ui.theme

import android.app.UiModeManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
 * High-contrast Android TV D-Pad Focus Modifier ("DiamondPlus Neon Dark"):
 * - Scales the item when focused
 * - Emits a Neon Cyan glow shadow (0 0 15px rgba(0, 229, 255, 0.35))
 * - Renders a translucent Neon Cyan overlay (`drawWithContent`) AND a 3dp `#00E5FF` border
 *   so the user always sees clearly which item, poster, or button is focused on TV in the dark.
 */
fun Modifier.diamondFocusable(
    shape: Shape = RoundedCornerShape(14.dp),
    focusedScale: Float = 1.03f,
    focusedBorderColor: Color = DiamondProColors.NeonCyan,
    focusedOverlayColor: Color = Color.Transparent,
    focusedBorderWidth: Dp = 2.5.dp,
    showFocusGlow: Boolean = false
): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    this
        .scale(if (focused) focusedScale else 1f)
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
 * on focus, plus explicit D-Pad OK / Center / Enter key handling and touch click support.
 */
fun Modifier.tvFocusableClickable(
    shape: Shape = RoundedCornerShape(14.dp),
    focusedScale: Float = 1.03f,
    focusedBorderColor: Color = DiamondProColors.NeonCyan,
    focusedOverlayColor: Color = Color.Transparent,
    focusedBorderWidth: Dp = 2.5.dp,
    showFocusGlow: Boolean = false,
    onClick: () -> Unit
): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    this
        .scale(if (focused) focusedScale else 1f)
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

object DiamondProColors {
    // DiamondPlus Neon Dark Palette
    val BgMidnight = Color(0xFF070B14)          // Deep Midnight Navy (#070B14)
    val BgDeepPanel = Color(0xFF0A1020)
    val SurfaceCard = Color(0xCC0F172A)         // Glassmorphism 80% Surface (#0F172A @ 80%)
    val SurfaceElevated = Color(0xE6162036)
    val BorderSubtle = Color(0xFF1E293B)        // Thin Glass Border (#1E293B)
    val BorderLight = Color(0xFF334155)

    // Primary & Secondary Neon Accents
    val NeonCyan = Color(0xFF00E5FF)            // Primary Neon Cyan (#00E5FF)
    val NeonIndigo = Color(0xFF6366F1)          // Gradient Mid Indigo (#6366F1)
    val NeonPurple = Color(0xFFA855F7)          // Secondary Violet (#A855F7)
    val NeonFuchsia = Color(0xFFD946EF)         // Signature Gradient End (#D946EF)
    val NeonMagenta = Color(0xFFEC4899)         // Secondary Magenta (#EC4899)
    val FocusOverlay = Color.Transparent        // Clean transparent interior on focus (border only)

    // Semantic aliases preserved for all screens (mapped to Neon Cyan / Signature Gradient)
    val GoldPrimary = NeonCyan
    val GoldGradientStart = NeonCyan
    val GoldGradientEnd = NeonFuchsia
    val GoldTint = Color.Transparent
    val GoldBorder = Color(0xB300E5FF)

    val Emerald = Color(0xFF10B981)
    val EmeraldTint = Color(0x1E10B981)
    val EmeraldBorder = Color(0x6610B981)

    val Crimson = Color(0xFFEC4899)
    val CrimsonDark = Color(0xFFDB2777)
    val CrimsonTint = Color(0x26EC4899)
    val CrimsonBorder = Color(0x66EC4899)

    val TextPrimary = Color(0xFFFFFFFF)         // Pure White (#FFFFFF)
    val TextSecondary = Color(0xFF94A3B8)       // Soft Slate Blue-Gray (#94A3B8)
    val TextMuted = Color(0xFF64748B)

    // Signature Gradient: linear-gradient(135deg, #00E5FF 0%, #6366F1 50%, #D946EF 100%)
    val SignatureGradientBrush = Brush.linearGradient(
        colors = listOf(NeonCyan, NeonIndigo, NeonFuchsia)
    )
    val SecondaryNeonBrush = Brush.linearGradient(
        colors = listOf(NeonPurple, NeonMagenta)
    )
    val GoldPanelBrush = SignatureGradientBrush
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
            contentDescription = "Fermer",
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
    height: Dp = 44.dp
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
    val shape = RoundedCornerShape(12.dp)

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
                color = if (isHighlighted) DiamondProColors.NeonCyan else DiamondProColors.BorderSubtle,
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
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = "Search",
                tint = if (isHighlighted || query.isNotEmpty()) DiamondProColors.NeonCyan else DiamondProColors.TextSecondary,
                modifier = Modifier.size(18.dp)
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
                            fontSize = 13.sp,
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
    var draft by remember { mutableStateOf(initialQuery) }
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
