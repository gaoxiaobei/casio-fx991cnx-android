package com.casio.fx991cnx.ui.keypad

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.casio.fx991cnx.engine.CalcSettings
import com.casio.fx991cnx.model.*
import com.casio.fx991cnx.ui.theme.FxChassisPalette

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
    val haptic = LocalHapticFeedback.current
    val trigger: (KeyId) -> Unit = { id ->
        if (hapticEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onKeyPress(id)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        // ============================================================
        // TOP CONTROL CLUSTER (SHIFT/ALPHA + Metallic D-Pad + 菜单/开机)
        // ============================================================
        Row(
            modifier = Modifier.fillMaxWidth().height(92.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Left column: Row 1 (SHIFT, ALPHA) + Row 2 (OPTN, CALC)
            Column(
                modifier = Modifier.weight(2f).fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FxKeyButton(
                        spec = Fx991CnxKeyLayout.topLeftRow1[0],
                        palette = palette,
                        highlighted = shiftActive,
                        highlightColor = palette.shiftLegend,
                        onClick = { trigger(KeyId.SHIFT) },
                        keyHeight = 25.dp,
                        modifier = Modifier.weight(1f)
                    )
                    FxKeyButton(
                        spec = Fx991CnxKeyLayout.topLeftRow1[1],
                        palette = palette,
                        highlighted = alphaActive,
                        highlightColor = palette.alphaLegend,
                        onClick = { trigger(KeyId.ALPHA) },
                        keyHeight = 25.dp,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Fx991CnxKeyLayout.topLeftRow2.forEach { spec ->
                        FxKeyButton(
                            spec = spec,
                            palette = palette,
                            onClick = { trigger(spec.id) },
                            keyHeight = 27.dp,
                            modifier = Modifier.weight(1f)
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
                modifier = Modifier.weight(1.45f).fillMaxHeight().padding(vertical = 2.dp)
            )

            // Right column: Row 1 (菜单, 开机) + Row 2 (∫□, x)
            Column(
                modifier = Modifier.weight(2f).fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FxKeyButton(
                        spec = Fx991CnxKeyLayout.topRightRow1[0],
                        palette = palette,
                        onClick = { trigger(KeyId.MENU) },
                        keyHeight = 25.dp,
                        modifier = Modifier.weight(1f)
                    )
                    // Signature sunken ON button
                    FxKeyButton(
                        spec = Fx991CnxKeyLayout.topRightRow1[1],
                        palette = palette,
                        isSunkenOn = true,
                        onClick = { trigger(KeyId.ON) },
                        keyHeight = 25.dp,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Fx991CnxKeyLayout.topRightRow2.forEach { spec ->
                        FxKeyButton(
                            spec = spec,
                            palette = palette,
                            onClick = { trigger(spec.id) },
                            keyHeight = 27.dp,
                            modifier = Modifier.weight(1f)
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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                row.forEach { spec ->
                    FxKeyButton(
                        spec = spec,
                        palette = palette,
                        onClick = { trigger(spec.id) },
                        keyHeight = 29.dp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Spacer(Modifier.height(2.dp))

        // ============================================================
        // NUMERIC & OPERATOR SECTION (4 rows × 5 keys)
        // ============================================================
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Fx991CnxKeyLayout.numRows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    row.forEach { spec ->
                        FxKeyButton(
                            spec = spec,
                            palette = palette,
                            onClick = { trigger(spec.id) },
                            keyHeight = 40.dp,
                            fillHeight = true,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                }
            }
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
    Box(
        modifier = modifier
            .shadow(4.dp, CircleShape)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    listOf(palette.dpadOuter, palette.dpadInner, palette.dpadOuter)
                )
            )
            .border(1.5.dp, Color.Black.copy(alpha = 0.35f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        // Inner metallic dimple
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(palette.dpadInner.copy(alpha = 0.65f))
                .border(0.8.dp, Color.Black.copy(alpha = 0.2f), CircleShape)
        )

        // UP
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(0.55f)
                .fillMaxHeight(0.36f)
                .clickable(onClick = onUp),
            contentAlignment = Alignment.Center
        ) {
            Text("▲", color = palette.dpadArrow, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        // DOWN
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(0.55f)
                .fillMaxHeight(0.36f)
                .clickable(onClick = onDown),
            contentAlignment = Alignment.Center
        ) {
            Text("▼", color = palette.dpadArrow, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        // LEFT
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth(0.38f)
                .fillMaxHeight(0.55f)
                .clickable(onClick = onLeft),
            contentAlignment = Alignment.Center
        ) {
            Text("◄", color = palette.dpadArrow, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        // RIGHT
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxWidth(0.38f)
                .fillMaxHeight(0.55f)
                .clickable(onClick = onRight),
            contentAlignment = Alignment.Center
        ) {
            Text("►", color = palette.dpadArrow, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun FxKeyButton(
    spec: KeySpec,
    palette: FxChassisPalette,
    onClick: () -> Unit,
    keyHeight: Dp,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    highlightColor: Color = palette.shiftLegend,
    isSunkenOn: Boolean = false,
    fillHeight: Boolean = false
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val elevation by animateDpAsState(if (pressed || isSunkenOn) 0.5.dp else 2.5.dp, label = "elev")

    val (topCol, botCol, txtCol) = when (spec.style) {
        KeyStyle.CONTROL_PILL -> Triple(palette.controlPillTop, palette.controlPillBottom, palette.controlPillText)
        KeyStyle.SCIENTIFIC_DARK -> Triple(palette.sciKeyTop, palette.sciKeyBottom, palette.sciKeyText)
        KeyStyle.NUMERIC_LIGHT -> Triple(palette.numKeyTop, palette.numKeyBottom, palette.numKeyText)
        KeyStyle.ACCENT_BLUE -> Triple(palette.accentKeyTop, palette.accentKeyBottom, palette.accentKeyText)
    }

    val primaryColor = when (spec.id) {
        KeyId.SHIFT -> palette.shiftLegend
        KeyId.ALPHA -> palette.alphaLegend
        else -> txtCol
    }

    val shape = when (spec.style) {
        KeyStyle.CONTROL_PILL -> RoundedCornerShape(12.dp)
        KeyStyle.SCIENTIFIC_DARK -> RoundedCornerShape(5.dp)
        KeyStyle.NUMERIC_LIGHT, KeyStyle.ACCENT_BLUE -> RoundedCornerShape(7.dp)
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom
    ) {
        // Top Silk-Screen Legends (SHIFT gold left, ALPHA magenta right, or Special purple/blue)
        Row(
            modifier = Modifier.fillMaxWidth().height(12.dp).padding(horizontal = 1.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = spec.shiftLabel,
                color = palette.shiftLegend,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 9.sp,
                maxLines = 1
            )
            val rightText = spec.alphaLabel.ifEmpty { spec.specialLabel }
            val rightColor = when {
                spec.alphaLabel.isNotEmpty() -> palette.alphaLegend
                spec.isComplexLegend -> palette.complexLegend
                spec.isBaseNLegend -> palette.baseNLegend
                else -> palette.alphaLegend
            }
            Text(
                text = rightText,
                color = rightColor,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 9.sp,
                maxLines = 1
            )
        }

        Spacer(Modifier.height(1.dp))

        // Physical Keycap
        val capModifier = if (fillHeight) {
            Modifier.fillMaxWidth().weight(1f)
        } else {
            Modifier.fillMaxWidth().height(keyHeight)
        }

        Box(
            modifier = capModifier
                .shadow(elevation, shape)
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        if (pressed) listOf(botCol, topCol) else listOf(topCol, botCol)
                    )
                )
                .border(
                    width = if (highlighted) 1.5.dp else if (isSunkenOn) 1.2.dp else 0.7.dp,
                    color = when {
                        highlighted -> highlightColor
                        isSunkenOn -> Color.Black.copy(alpha = 0.55f)
                        else -> Color.White.copy(alpha = 0.14f)
                    },
                    shape = shape
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            val fontSize = when {
                spec.style == KeyStyle.NUMERIC_LIGHT && spec.primary.length == 1 -> 17.sp
                spec.style == KeyStyle.NUMERIC_LIGHT -> 12.sp
                spec.style == KeyStyle.ACCENT_BLUE -> 13.sp
                spec.style == KeyStyle.CONTROL_PILL -> 9.5.sp
                spec.primary.length <= 2 -> 12.sp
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
                maxLines = 1
            )
        }
    }
}
