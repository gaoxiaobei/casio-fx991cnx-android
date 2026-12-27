package com.casio.fx991cnx.ui.lcd

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.casio.fx991cnx.editor.*
import kotlinx.coroutines.delay

/**
 * True 2D Natural Textbook Display (自然书写显示) renderer for MathDocument.
 * Recursively renders stacked fractions, radicals with expanding vinculums,
 * powers, log bases, integrals, derivatives, summations, and blinking cursor.
 */
@Composable
fun NaturalMathView(
    document: MathDocument,
    inkColor: Color,
    showCursor: Boolean,
    baseFontSize: TextUnit = 19.sp,
    modifier: Modifier = Modifier
) {
    var cursorVisible by remember { mutableStateOf(true) }
    LaunchedEffect(showCursor, document.cursor) {
        if (!showCursor) {
            cursorVisible = false
            return@LaunchedEffect
        }
        cursorVisible = true
        while (true) {
            delay(520)
            cursorVisible = !cursorVisible
        }
    }

    MathRowView(
        row = document.root,
        currentPath = emptyList(),
        cursor = document.cursor,
        overwriteMode = document.overwriteMode,
        cursorVisible = showCursor && cursorVisible,
        inkColor = inkColor,
        fontSize = baseFontSize,
        isSlot = false,
        modifier = modifier
    )
}

@Composable
private fun MathRowView(
    row: MathRow,
    currentPath: List<PathStep>,
    cursor: CursorPos,
    overwriteMode: Boolean,
    cursorVisible: Boolean,
    inkColor: Color,
    fontSize: TextUnit,
    isSlot: Boolean,
    modifier: Modifier = Modifier
) {
    val isActiveRow = cursor.path == currentPath

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
        if (row.isEmpty) {
            if (isSlot) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(width = (fontSize.value * 0.62f).dp, height = (fontSize.value * 0.85f).dp)
                        .drawBehind {
                            drawRect(
                                color = inkColor.copy(alpha = 0.7f),
                                style = Stroke(
                                    width = 1.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 2f))
                                )
                            )
                        }
                ) {
                    if (isActiveRow && cursorVisible) {
                        CursorCaret(inkColor, fontSize, overwriteMode)
                    }
                }
            } else {
                if (isActiveRow && cursorVisible) {
                    CursorCaret(inkColor, fontSize, overwriteMode)
                } else {
                    Spacer(Modifier.width(2.dp).height((fontSize.value * 1.1f).dp))
                }
            }
            return@Row
        }

        row.nodes.forEachIndexed { idx, node ->
            if (isActiveRow && cursor.offset == idx) {
                if (cursorVisible) CursorCaret(inkColor, fontSize, overwriteMode)
                else Spacer(Modifier.width(1.5.dp))
            }

            MathNodeView(
                node = node,
                nodePathPrefix = currentPath,
                nodeIndex = idx,
                cursor = cursor,
                overwriteMode = overwriteMode,
                cursorVisible = cursorVisible,
                inkColor = inkColor,
                fontSize = fontSize
            )
        }

        if (isActiveRow && cursor.offset == row.nodes.size) {
            if (cursorVisible) CursorCaret(inkColor, fontSize, overwriteMode)
            else Spacer(Modifier.width(1.5.dp))
        }
    }
}

@Composable
private fun CursorCaret(inkColor: Color, fontSize: TextUnit, overwriteMode: Boolean) {
    val h = (fontSize.value * 1.05f).dp
    val w = if (overwriteMode) (fontSize.value * 0.45f).dp else 1.8.dp
    Box(
        modifier = Modifier
            .width(w)
            .height(h)
            .background(if (overwriteMode) inkColor.copy(alpha = 0.45f) else inkColor)
    )
}

@Composable
private fun MathNodeView(
    node: MathNode,
    nodePathPrefix: List<PathStep>,
    nodeIndex: Int,
    cursor: CursorPos,
    overwriteMode: Boolean,
    cursorVisible: Boolean,
    inkColor: Color,
    fontSize: TextUnit
) {
    val subSize = (fontSize.value * 0.76f).coerceAtLeast(10f).sp
    val tinySize = (fontSize.value * 0.62f).coerceAtLeast(9f).sp

    when (node) {
        is MathNode.Sym -> {
            val isItalicVar = node.display in setOf("x", "y", "i", "e", "A", "B", "C", "D", "E", "F", "M")
            Text(
                text = node.display,
                color = inkColor,
                fontSize = fontSize,
                fontFamily = if (isItalicVar) FontFamily.Serif else FontFamily.Monospace,
                fontStyle = if (isItalicVar) FontStyle.Italic else FontStyle.Normal,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }

        is MathNode.Fraction -> {
            StackedFraction(
                inkColor = inkColor,
                num = {
                    MathRowView(
                        row = node.num,
                        currentPath = nodePathPrefix + PathStep(nodeIndex, 0),
                        cursor = cursor,
                        overwriteMode = overwriteMode,
                        cursorVisible = cursorVisible,
                        inkColor = inkColor,
                        fontSize = subSize,
                        isSlot = true
                    )
                },
                den = {
                    MathRowView(
                        row = node.den,
                        currentPath = nodePathPrefix + PathStep(nodeIndex, 1),
                        cursor = cursor,
                        overwriteMode = overwriteMode,
                        cursorVisible = cursorVisible,
                        inkColor = inkColor,
                        fontSize = subSize,
                        isSlot = true
                    )
                }
            )
        }

        is MathNode.MixedFraction -> {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 2.dp)) {
                MathRowView(
                    row = node.whole,
                    currentPath = nodePathPrefix + PathStep(nodeIndex, 0),
                    cursor = cursor,
                    overwriteMode = overwriteMode,
                    cursorVisible = cursorVisible,
                    inkColor = inkColor,
                    fontSize = fontSize,
                    isSlot = true
                )
                Spacer(Modifier.width(2.dp))
                StackedFraction(
                    inkColor = inkColor,
                    num = {
                        MathRowView(
                            row = node.num,
                            currentPath = nodePathPrefix + PathStep(nodeIndex, 1),
                            cursor = cursor,
                            overwriteMode = overwriteMode,
                            cursorVisible = cursorVisible,
                            inkColor = inkColor,
                            fontSize = subSize,
                            isSlot = true
                        )
                    },
                    den = {
                        MathRowView(
                            row = node.den,
                            currentPath = nodePathPrefix + PathStep(nodeIndex, 2),
                            cursor = cursor,
                            overwriteMode = overwriteMode,
                            cursorVisible = cursorVisible,
                            inkColor = inkColor,
                            fontSize = subSize,
                            isSlot = true
                        )
                    }
                )
            }
        }

        is MathNode.Sqrt -> {
            RadicalContainer(inkColor = inkColor, indexSlot = null) {
                MathRowView(
                    row = node.inner,
                    currentPath = nodePathPrefix + PathStep(nodeIndex, 0),
                    cursor = cursor,
                    overwriteMode = overwriteMode,
                    cursorVisible = cursorVisible,
                    inkColor = inkColor,
                    fontSize = fontSize,
                    isSlot = true
                )
            }
        }

        is MathNode.NthRoot -> {
            RadicalContainer(
                inkColor = inkColor,
                indexSlot = {
                    MathRowView(
                        row = node.index,
                        currentPath = nodePathPrefix + PathStep(nodeIndex, 0),
                        cursor = cursor,
                        overwriteMode = overwriteMode,
                        cursorVisible = cursorVisible,
                        inkColor = inkColor,
                        fontSize = tinySize,
                        isSlot = true
                    )
                }
            ) {
                MathRowView(
                    row = node.inner,
                    currentPath = nodePathPrefix + PathStep(nodeIndex, 1),
                    cursor = cursor,
                    overwriteMode = overwriteMode,
                    cursorVisible = cursorVisible,
                    inkColor = inkColor,
                    fontSize = fontSize,
                    isSlot = true
                )
            }
        }

        is MathNode.Power -> {
            Box(modifier = Modifier.padding(bottom = (fontSize.value * 0.55f).dp)) {
                MathRowView(
                    row = node.exp,
                    currentPath = nodePathPrefix + PathStep(nodeIndex, 0),
                    cursor = cursor,
                    overwriteMode = overwriteMode,
                    cursorVisible = cursorVisible,
                    inkColor = inkColor,
                    fontSize = subSize,
                    isSlot = true
                )
            }
        }

        is MathNode.LogBase -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("log", color = inkColor, fontSize = fontSize, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)
                Box(modifier = Modifier.padding(top = (fontSize.value * 0.42f).dp)) {
                    MathRowView(
                        row = node.base,
                        currentPath = nodePathPrefix + PathStep(nodeIndex, 0),
                        cursor = cursor,
                        overwriteMode = overwriteMode,
                        cursorVisible = cursorVisible,
                        inkColor = inkColor,
                        fontSize = tinySize,
                        isSlot = true
                    )
                }
                Text("(", color = inkColor, fontSize = fontSize, fontFamily = FontFamily.Monospace)
                MathRowView(
                    row = node.arg,
                    currentPath = nodePathPrefix + PathStep(nodeIndex, 1),
                    cursor = cursor,
                    overwriteMode = overwriteMode,
                    cursorVisible = cursorVisible,
                    inkColor = inkColor,
                    fontSize = fontSize,
                    isSlot = true
                )
                Text(")", color = inkColor, fontSize = fontSize, fontFamily = FontFamily.Monospace)
            }
        }

        is MathNode.AbsBox -> {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 1.dp)) {
                Box(Modifier.width(1.4.dp).height((fontSize.value * 1.15f).dp).background(inkColor))
                Box(Modifier.padding(horizontal = 2.dp)) {
                    MathRowView(
                        row = node.inner,
                        currentPath = nodePathPrefix + PathStep(nodeIndex, 0),
                        cursor = cursor,
                        overwriteMode = overwriteMode,
                        cursorVisible = cursorVisible,
                        inkColor = inkColor,
                        fontSize = fontSize,
                        isSlot = true
                    )
                }
                Box(Modifier.width(1.4.dp).height((fontSize.value * 1.15f).dp).background(inkColor))
            }
        }

        is MathNode.Integral -> {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 1.dp)) {
                Text("∫", color = inkColor, fontSize = (fontSize.value * 1.45f).sp, fontFamily = FontFamily.Serif)
                Column(
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.Start,
                    modifier = Modifier.padding(end = 2.dp)
                ) {
                    MathRowView(
                        row = node.upper,
                        currentPath = nodePathPrefix + PathStep(nodeIndex, 2),
                        cursor = cursor,
                        overwriteMode = overwriteMode,
                        cursorVisible = cursorVisible,
                        inkColor = inkColor,
                        fontSize = tinySize,
                        isSlot = true
                    )
                    Spacer(Modifier.height(3.dp))
                    MathRowView(
                        row = node.lower,
                        currentPath = nodePathPrefix + PathStep(nodeIndex, 1),
                        cursor = cursor,
                        overwriteMode = overwriteMode,
                        cursorVisible = cursorVisible,
                        inkColor = inkColor,
                        fontSize = tinySize,
                        isSlot = true
                    )
                }
                Text("(", color = inkColor, fontSize = fontSize, fontFamily = FontFamily.Monospace)
                MathRowView(
                    row = node.body,
                    currentPath = nodePathPrefix + PathStep(nodeIndex, 0),
                    cursor = cursor,
                    overwriteMode = overwriteMode,
                    cursorVisible = cursorVisible,
                    inkColor = inkColor,
                    fontSize = fontSize,
                    isSlot = true
                )
                Text(")dx", color = inkColor, fontSize = subSize, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic)
            }
        }

        is MathNode.Derivative -> {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 1.dp)) {
                StackedFraction(
                    inkColor = inkColor,
                    num = { Text("d", color = inkColor, fontSize = tinySize, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic) },
                    den = { Text("dx", color = inkColor, fontSize = tinySize, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic) }
                )
                Text("(", color = inkColor, fontSize = fontSize, fontFamily = FontFamily.Monospace)
                MathRowView(
                    row = node.body,
                    currentPath = nodePathPrefix + PathStep(nodeIndex, 0),
                    cursor = cursor,
                    overwriteMode = overwriteMode,
                    cursorVisible = cursorVisible,
                    inkColor = inkColor,
                    fontSize = fontSize,
                    isSlot = true
                )
                Text(")|", color = inkColor, fontSize = fontSize, fontFamily = FontFamily.Monospace)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = (fontSize.value * 0.4f).dp)
                ) {
                    Text("x=", color = inkColor, fontSize = tinySize, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic)
                    MathRowView(
                        row = node.point,
                        currentPath = nodePathPrefix + PathStep(nodeIndex, 1),
                        cursor = cursor,
                        overwriteMode = overwriteMode,
                        cursorVisible = cursorVisible,
                        inkColor = inkColor,
                        fontSize = tinySize,
                        isSlot = true
                    )
                }
            }
        }

        is MathNode.Summation -> {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 1.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(end = 2.dp)) {
                    MathRowView(
                        row = node.upper,
                        currentPath = nodePathPrefix + PathStep(nodeIndex, 2),
                        cursor = cursor,
                        overwriteMode = overwriteMode,
                        cursorVisible = cursorVisible,
                        inkColor = inkColor,
                        fontSize = tinySize,
                        isSlot = true
                    )
                    Text("∑", color = inkColor, fontSize = (fontSize.value * 1.25f).sp, fontFamily = FontFamily.Serif)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("x=", color = inkColor, fontSize = tinySize, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic)
                        MathRowView(
                            row = node.lower,
                            currentPath = nodePathPrefix + PathStep(nodeIndex, 1),
                            cursor = cursor,
                            overwriteMode = overwriteMode,
                            cursorVisible = cursorVisible,
                            inkColor = inkColor,
                            fontSize = tinySize,
                            isSlot = true
                        )
                    }
                }
                Text("(", color = inkColor, fontSize = fontSize, fontFamily = FontFamily.Monospace)
                MathRowView(
                    row = node.body,
                    currentPath = nodePathPrefix + PathStep(nodeIndex, 0),
                    cursor = cursor,
                    overwriteMode = overwriteMode,
                    cursorVisible = cursorVisible,
                    inkColor = inkColor,
                    fontSize = fontSize,
                    isSlot = true
                )
                Text(")", color = inkColor, fontSize = fontSize, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

@Composable
private fun FractionBarRow(
    num: @Composable () -> Unit,
    den: @Composable () -> Unit,
    inkColor: Color,
    showOnlySecond: Boolean = false
) {
    // Clean stacked fraction replacing the placeholder above
    if (showOnlySecond) {
        // Rendered inside Fraction branch? Wait: avoid duplicating num!
        // Let's keep Fraction using StackedFraction cleanly.
        StackedFraction(inkColor, num, den)
    }
}

@Composable
private fun StackedFraction(
    inkColor: Color,
    num: @Composable () -> Unit,
    den: @Composable () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(IntrinsicSize.Max)
            .padding(horizontal = 2.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 2.dp)) {
            num()
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 1.5.dp)
                .height(1.4.dp)
                .background(inkColor)
        )
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 2.dp)) {
            den()
        }
    }
}

@Composable
private fun RadicalContainer(
    inkColor: Color,
    indexSlot: (@Composable () -> Unit)?,
    content: @Composable () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 1.dp)) {
        if (indexSlot != null) {
            Box(modifier = Modifier.padding(bottom = 8.dp, end = 1.dp)) {
                indexSlot()
            }
        }
        Box(
            modifier = Modifier
                .drawBehind {
                    val w = size.width
                    val h = size.height
                    val path = Path().apply {
                        moveTo(0f, h * 0.56f)
                        lineTo(3.dp.toPx(), h * 0.50f)
                        lineTo(6.5.dp.toPx(), h * 0.94f)
                        lineTo(10.5.dp.toPx(), 1.5.dp.toPx())
                        lineTo(w, 1.5.dp.toPx())
                    }
                    drawPath(path, color = inkColor, style = Stroke(width = 1.4.dp.toPx()))
                }
                .padding(start = 12.dp, top = 3.dp, end = 2.dp)
        ) {
            content()
        }
    }
}
