package com.casio.fx991cnx.ui.keypad

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.casio.fx991cnx.engine.CalcSettings
import com.casio.fx991cnx.model.*
import com.casio.fx991cnx.ui.theme.FxChassisPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Authentic Casio fx-991CN X Header Bar with brand wordmark, model badge, and 4-cell solar panel.
 */
@Composable
fun Fx991CnxHeader(
    palette: FxChassisPalette,
    settings: CalcSettings,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "CASIO",
                    color = palette.brandText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.6.sp
                )
                Text(
                    text = "fx-991CN X",
                    color = palette.brandText.copy(alpha = 0.92f),
                    fontSize = 12.sp,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "CLASSWIZ",
                    color = palette.modelText,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.4.sp
                )
                Text(
                    text = settings.tr("中文版 · 自然书写显示", "CHINESE EDITION · NATURAL-V.P.A.M."),
                    color = palette.shiftLegend.copy(alpha = 0.85f),
                    fontSize = 7.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // Authentic 4-cell dark-amber Solar Panel
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "TWO WAY POWER",
                color = palette.modelText,
                fontSize = 6.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
            Spacer(Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .width(92.dp)
                    .height(20.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xFF151211))
                    .border(1.dp, palette.bezelInner, RoundedCornerShape(3.dp))
                    .padding(2.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            listOf(Color(0xFF533329), Color(0xFF392019), Color(0xFF472A21))
                        )
                    )
                    val cells = 4
                    val step = size.width / cells
                    for (i in 1 until cells) {
                        drawLine(
                            color = Color(0xFF8B6A58).copy(alpha = 0.7f),
                            start = Offset(i * step, 0f),
                            end = Offset(i * step, size.height),
                            strokeWidth = 1.4f
                        )
                    }
                    // Subtle glass specular highlight
                    drawLine(
                        color = Color.White.copy(alpha = 0.12f),
                        start = Offset(0f, 2f),
                        end = Offset(size.width, 2f),
                        strokeWidth = 1.5f
                    )
                }
            }
        }
    }
}

/**
 * Full 50-key physical Casio fx-991CN X keypad with exact ClassWiz proportions,
 * elliptical metallic 4-way D-pad, gold SHIFT / magenta ALPHA / purple Complex / blue Base-N legends.
 *
 * Layout is fully weight-based so the keypad scales proportionally to any screen height
 * instead of squeezing the numeric block on small phones.
 */
@Composable
fun Fx991CnxKeypad(
    palette: FxChassisPalette,
    hapticEnabled: Boolean,
    shiftActive: Boolean,
    alphaActive: Boolean,
    onKeyPress: (KeyId) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val currentOnKeyPress by rememberUpdatedState(onKeyPress)
    val currentHaptic by rememberUpdatedState(hapticEnabled)
    val trigger: (KeyId) -> Unit = remember(view) {
        { id ->
            if (currentHaptic) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            currentOnKeyPress(id)
        }
    }
    val legendMode = when {
        shiftActive -> LegendFocus.SHIFT
        alphaActive -> LegendFocus.ALPHA
        else -> LegendFocus.NONE
    }

    val rowGap = 4.dp

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        // ============================================================
        // TOP CONTROL CLUSTER (SHIFT/ALPHA + Metallic D-Pad + 菜单/开机)
        // ============================================================
        Row(
            modifier = Modifier.fillMaxWidth().weight(1.75f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Left column: Row 1 (SHIFT, ALPHA) + Row 2 (OPTN, CALC)
            Column(
                modifier = Modifier.weight(2f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(Modifier.fillMaxWidth().weight(0.92f), horizontalArrangement = Arrangement.spacedBy(rowGap)) {
                    FxKeyButton(
                        spec = Fx991CnxKeyLayout.topLeftRow1[0],
                        palette = palette,
                        legendFocus = legendMode,
                        highlighted = shiftActive,
                        highlightColor = palette.shiftLegend,
                        onClick = { trigger(KeyId.SHIFT) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    FxKeyButton(
                        spec = Fx991CnxKeyLayout.topLeftRow1[1],
                        palette = palette,
                        legendFocus = legendMode,
                        highlighted = alphaActive,
                        highlightColor = palette.alphaLegend,
                        onClick = { trigger(KeyId.ALPHA) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(rowGap)) {
                    Fx991CnxKeyLayout.topLeftRow2.forEach { spec ->
                        FxKeyButton(
                            spec = spec,
                            palette = palette,
                            legendFocus = legendMode,
                            onClick = { trigger(spec.id) },
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                }
            }

            // Center Metallic Elliptical 4-Way D-Pad
            MetallicDPad(
                palette = palette,
                onUp = { trigger(KeyId.UP) },
                onDown = { trigger(KeyId.DOWN) },
                onLeft = { trigger(KeyId.LEFT) },
                onRight = { trigger(KeyId.RIGHT) },
                modifier = Modifier.weight(1.5f).fillMaxHeight().padding(vertical = 2.dp)
            )

            // Right column: Row 1 (菜单, 开机) + Row 2 (∫□, x)
            Column(
                modifier = Modifier.weight(2f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(Modifier.fillMaxWidth().weight(0.92f), horizontalArrangement = Arrangement.spacedBy(rowGap)) {
                    FxKeyButton(
                        spec = Fx991CnxKeyLayout.topRightRow1[0],
                        palette = palette,
                        legendFocus = legendMode,
                        onClick = { trigger(KeyId.MENU) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    // Signature sunken ON button
                    FxKeyButton(
                        spec = Fx991CnxKeyLayout.topRightRow1[1],
                        palette = palette,
                        legendFocus = legendMode,
                        isSunkenOn = true,
                        onClick = { trigger(KeyId.ON) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(rowGap)) {
                    Fx991CnxKeyLayout.topRightRow2.forEach { spec ->
                        FxKeyButton(
                            spec = spec,
                            palette = palette,
                            legendFocus = legendMode,
                            onClick = { trigger(spec.id) },
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                }
            }
        }

        // ============================================================
        // SCIENTIFIC SECTION (3 rows × 6 keys)
        // ============================================================
        listOf(
            Fx991CnxKeyLayout.sciRow1,
            Fx991CnxKeyLayout.sciRow2,
            Fx991CnxKeyLayout.sciRow3
        ).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(rowGap)
            ) {
                row.forEach { spec ->
                    FxKeyButton(
                        spec = spec,
                        palette = palette,
                        legendFocus = legendMode,
                        onClick = { trigger(spec.id) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }
        }

        Spacer(Modifier.height(3.dp))

        // ============================================================
        // NUMERIC & OPERATOR SECTION (4 rows × 5 keys)
        // ============================================================
        Column(
            modifier = Modifier.fillMaxWidth().weight(4.6f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Fx991CnxKeyLayout.numRows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    row.forEach { spec ->
                        FxKeyButton(
                            spec = spec,
                            palette = palette,
                            legendFocus = legendMode,
                            repeatOnHold = spec.id == KeyId.DEL,
                            onClick = { trigger(spec.id) },
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                }
            }
        }
    }
}

/** Which silk-screen legend family should be emphasised (follows SHIFT / ALPHA state). */
private enum class LegendFocus { NONE, SHIFT, ALPHA }

/**
 * Fires [onClick] immediately on finger-down (snappy, like a real tactile key) and,
 * if [repeat] is true, auto-repeats while held (DEL / cursor keys).
 */
private fun Modifier.pressAndRepeat(
    repeat: Boolean,
    onPressedChange: (Boolean) -> Unit,
    onClick: () -> Unit
): Modifier = composed {
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnPressedChange by rememberUpdatedState(onPressedChange)
    val scope = rememberCoroutineScope()
    pointerInput(repeat) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            currentOnPressedChange(true)
            currentOnClick()
            val job = if (repeat) {
                scope.launch {
                    delay(420)
                    while (isActive) {
                        currentOnClick()
                        delay(75)
                    }
                }
            } else null
            waitForUpOrCancellation()
            job?.cancel()
            currentOnPressedChange(false)
        }
    }
}

@Composable
private fun MetallicDPad(
    palette: FxChassisPalette,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onLeft: () -> Unit,
    onRight: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pressedDir by remember { mutableStateOf<Int?>(null) } // 0=up 1=right 2=down 3=left
    val arrow = palette.dpadArrow
    val pressShade = Color.Black.copy(alpha = 0.16f)

    Box(
        modifier = modifier
            .shadow(5.dp, CircleShape)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    listOf(palette.dpadOuter, palette.dpadInner, palette.dpadOuter)
                )
            )
            .border(1.5.dp, Color.Black.copy(alpha = 0.35f), CircleShape)
            .drawWithCache {
                val w = size.width
                val h = size.height
                val cx = w / 2f
                val cy = h / 2f
                val tri = minOf(w, h) * 0.075f
                fun triangle(dir: Int): Path {
                    val p = Path()
                    when (dir) {
                        0 -> { val y = h * 0.16f; p.moveTo(cx, y); p.lineTo(cx - tri, y + tri * 1.1f); p.lineTo(cx + tri, y + tri * 1.1f) }
                        2 -> { val y = h * 0.84f; p.moveTo(cx, y); p.lineTo(cx - tri, y - tri * 1.1f); p.lineTo(cx + tri, y - tri * 1.1f) }
                        3 -> { val x = w * 0.12f; p.moveTo(x, cy); p.lineTo(x + tri * 1.1f, cy - tri); p.lineTo(x + tri * 1.1f, cy + tri) }
                        else -> { val x = w * 0.88f; p.moveTo(x, cy); p.lineTo(x - tri * 1.1f, cy - tri); p.lineTo(x - tri * 1.1f, cy + tri) }
                    }
                    p.close()
                    return p
                }
                val triangles = (0..3).map { triangle(it) }
                onDrawBehind {
                    // Concentric brushed-metal rings
                    for (i in 1..3) {
                        drawOval(
                            color = Color.White.copy(alpha = 0.06f * i),
                            topLeft = Offset(w * 0.04f * i, h * 0.04f * i),
                            size = Size(w * (1 - 0.08f * i), h * (1 - 0.08f * i)),
                            style = Stroke(width = 1f)
                        )
                    }
                    // Pressed quadrant shading
                    pressedDir?.let { d ->
                        drawArc(
                            color = pressShade,
                            startAngle = (d * 90f) - 135f,
                            sweepAngle = 90f,
                            useCenter = true
                        )
                    }
                    // Center dimple
                    val r = minOf(w, h) * 0.17f
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(palette.dpadInner, palette.dpadOuter),
                            center = Offset(cx, cy - r * 0.3f),
                            radius = r * 1.4f
                        ),
                        radius = r,
                        center = Offset(cx, cy)
                    )
                    drawCircle(Color.Black.copy(alpha = 0.18f), radius = r, center = Offset(cx, cy), style = Stroke(1.2f))
                    triangles.forEach { drawPath(it, arrow) }
                }
            }
    ) {
        // Invisible hit regions (quadrants) with hold-to-repeat
        val regions = listOf(
            Triple(Alignment.TopCenter, 0, onUp),
            Triple(Alignment.CenterEnd, 1, onRight),
            Triple(Alignment.BottomCenter, 2, onDown),
            Triple(Alignment.CenterStart, 3, onLeft)
        )
        regions.forEach { (align, dir, action) ->
            val vertical = dir % 2 == 0
            Box(
                modifier = Modifier
                    .align(align)
                    .fillMaxWidth(if (vertical) 0.6f else 0.4f)
                    .fillMaxHeight(if (vertical) 0.4f else 0.6f)
                    .semantics {
                        role = Role.Button
                        contentDescription = when (dir) { 0 -> "上"; 1 -> "右"; 2 -> "下"; else -> "左" }
                        onClick { action(); true }
                    }
                    .pressAndRepeat(
                        repeat = true,
                        onPressedChange = { p -> pressedDir = if (p) dir else null },
                        onClick = action
                    )
            )
        }
    }
}

private fun legendFontSize(text: String): TextUnit = when {
    text.length <= 3 -> 8.sp
    text.length <= 4 -> 7.5.sp
    text.length <= 5 -> 7.sp
    else -> 6.3.sp
}

@Composable
private fun FxKeyButton(
    spec: KeySpec,
    palette: FxChassisPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    legendFocus: LegendFocus = LegendFocus.NONE,
    highlighted: Boolean = false,
    highlightColor: Color = palette.shiftLegend,
    isSunkenOn: Boolean = false,
    repeatOnHold: Boolean = false
) {
    var pressed by remember { mutableStateOf(false) }
    val clickAction = onClick
    val elevation by animateDpAsState(
        if (pressed || isSunkenOn) 0.5.dp else 3.dp,
        animationSpec = tween(70),
        label = "elev"
    )
    val scale by animateFloatAsState(if (pressed) 0.955f else 1f, animationSpec = tween(70), label = "scale")

    val (topCol, botCol, txtCol) = when (spec.style) {
        KeyStyle.CONTROL_PILL -> Triple(palette.controlPillTop, palette.controlPillBottom, palette.controlPillText)
        KeyStyle.SCIENTIFIC_DARK -> Triple(palette.sciKeyTop, palette.sciKeyBottom, palette.sciKeyText)
        KeyStyle.NUMERIC_LIGHT -> Triple(palette.numKeyTop, palette.numKeyBottom, palette.numKeyText)
        KeyStyle.ACCENT_BLUE -> Triple(palette.accentKeyTop, palette.accentKeyBottom, palette.accentKeyText)
    }

    val isModifierKey = spec.id == KeyId.SHIFT || spec.id == KeyId.ALPHA
    val primaryBase = when (spec.id) {
        KeyId.SHIFT -> palette.shiftLegend
        KeyId.ALPHA -> palette.alphaLegend
        else -> txtCol
    }
    // When SHIFT/ALPHA is latched, dim the primary function so the active legend pops.
    val dimPrimary = !isModifierKey && legendFocus != LegendFocus.NONE &&
        (if (legendFocus == LegendFocus.SHIFT) spec.shiftLabel.isNotEmpty() else spec.alphaLabel.isNotEmpty())
    val primaryColor = if (dimPrimary) primaryBase.copy(alpha = 0.45f) else primaryBase

    val shiftAlpha = when (legendFocus) {
        LegendFocus.SHIFT -> 1f
        LegendFocus.ALPHA -> 0.35f
        LegendFocus.NONE -> 0.92f
    }
    val alphaAlpha = when (legendFocus) {
        LegendFocus.ALPHA -> 1f
        LegendFocus.SHIFT -> 0.35f
        LegendFocus.NONE -> 0.92f
    }

    val shape = when (spec.style) {
        KeyStyle.CONTROL_PILL -> RoundedCornerShape(50)
        KeyStyle.SCIENTIFIC_DARK -> RoundedCornerShape(6.dp)
        KeyStyle.NUMERIC_LIGHT, KeyStyle.ACCENT_BLUE -> RoundedCornerShape(8.dp)
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom
    ) {
        // Top Silk-Screen Legends (SHIFT gold left, ALPHA magenta right, or Special purple/blue)
        val rightText = spec.alphaLabel.ifEmpty { spec.specialLabel }
        run {
            Row(
                modifier = Modifier.fillMaxWidth().height(11.dp).padding(horizontal = 1.dp),
                horizontalArrangement = if (rightText.isEmpty()) Arrangement.Start else Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                if (spec.shiftLabel.isNotEmpty()) {
                    Text(
                        text = spec.shiftLabel,
                        color = palette.shiftLegend.copy(alpha = shiftAlpha),
                        fontSize = legendFontSize(spec.shiftLabel),
                        fontWeight = if (legendFocus == LegendFocus.SHIFT) FontWeight.ExtraBold else FontWeight.Bold,
                        lineHeight = 9.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                if (rightText.isNotEmpty()) {
                    val isAlpha = spec.alphaLabel.isNotEmpty()
                    val rightColor = when {
                        isAlpha -> palette.alphaLegend.copy(alpha = alphaAlpha)
                        spec.isComplexLegend -> palette.complexLegend
                        spec.isBaseNLegend -> palette.baseNLegend
                        else -> palette.alphaLegend
                    }
                    Spacer(Modifier.width(2.dp))
                    Text(
                        text = rightText,
                        color = rightColor,
                        fontSize = legendFontSize(rightText),
                        fontWeight = if (isAlpha && legendFocus == LegendFocus.ALPHA) FontWeight.ExtraBold else FontWeight.Bold,
                        lineHeight = 9.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip
                    )
                }
            }
            Spacer(Modifier.height(1.dp))
        }

        // Physical Keycap
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .shadow(
                    elevation = elevation,
                    shape = shape,
                    ambientColor = if (highlighted) highlightColor else Color.Black,
                    spotColor = if (highlighted) highlightColor else Color.Black
                )
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        if (pressed) listOf(botCol, topCol) else listOf(topCol, botCol)
                    )
                )
                .drawWithCache {
                    val hl = Color.White.copy(alpha = if (spec.style == KeyStyle.NUMERIC_LIGHT) 0.55f else 0.16f)
                    val sh = Color.Black.copy(alpha = 0.22f)
                    onDrawWithContent {
                        drawContent()
                        // Top bevel highlight + bottom lip shadow for a tactile 3D cap
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to hl, 0.18f to Color.Transparent,
                                0.82f to Color.Transparent, 1f to sh
                            )
                        )
                        if (pressed) drawRect(Color.Black.copy(alpha = 0.10f))
                    }
                }
                .border(
                    width = if (highlighted) 1.6.dp else if (isSunkenOn) 1.2.dp else 0.7.dp,
                    color = when {
                        highlighted -> highlightColor
                        isSunkenOn -> Color.Black.copy(alpha = 0.55f)
                        spec.style == KeyStyle.NUMERIC_LIGHT -> Color.Black.copy(alpha = 0.10f)
                        else -> Color.White.copy(alpha = 0.14f)
                    },
                    shape = shape
                )
                .semantics {
                    role = Role.Button
                    contentDescription = spec.primary
                    this.onClick(label = null) { clickAction(); true }
                }
                .pressAndRepeat(
                    repeat = repeatOnHold,
                    onPressedChange = { pressed = it },
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            val fontSize = when {
                spec.style == KeyStyle.NUMERIC_LIGHT && spec.primary.length == 1 -> 19.sp
                spec.style == KeyStyle.NUMERIC_LIGHT -> 13.sp
                spec.style == KeyStyle.ACCENT_BLUE -> 14.sp
                spec.style == KeyStyle.CONTROL_PILL -> 9.5.sp
                spec.primary.length <= 2 -> 13.sp
                spec.primary.length <= 3 -> 11.5.sp
                else -> 10.sp
            }
            Text(
                text = spec.primary,
                color = primaryColor,
                fontSize = fontSize,
                fontWeight = if (spec.style == KeyStyle.NUMERIC_LIGHT) FontWeight.Bold else FontWeight.SemiBold,
                fontFamily = if (spec.id == KeyId.VAR_X) FontFamily.Serif else FontFamily.SansSerif,
                fontStyle = if (spec.id == KeyId.VAR_X) FontStyle.Italic else FontStyle.Normal,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
