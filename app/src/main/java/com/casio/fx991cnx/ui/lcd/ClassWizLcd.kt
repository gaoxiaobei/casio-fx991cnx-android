package com.casio.fx991cnx.ui.lcd

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.casio.fx991cnx.engine.*
import com.casio.fx991cnx.engine.modes.*
import com.casio.fx991cnx.model.*
import com.casio.fx991cnx.ui.theme.FxChassisPalette

/**
 * Authentic Casio fx-991CN X High-Resolution (192x63 aesthetic) ClassWiz LCD Screen.
 */
@Composable
fun ClassWizLcd(
    state: CalculatorState,
    matrixStore: MatrixStore,
    vectorStore: VectorStore,
    palette: FxChassisPalette,
    onSelectMainMenuMode: (Int) -> Unit,
    onSelectListOption: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    // Classic Casio ClassWiz high-contrast monochrome LCD colors modulated by contrast setting
    val contrast = state.settings.lcdContrast.coerceIn(0.15f, 1f)
    val lcdBgTop = Color(0xFFCEDAC8)
    val lcdBgBottom = Color(0xFFBECA9D).copy(alpha = 0.25f).compositeOver(Color(0xFFC0CEB9))
    val inkColor = Color(0xFF141B15).copy(alpha = (0.65f + 0.35f * contrast).coerceIn(0f, 1f))
    val faintInk = inkColor.copy(alpha = 0.22f)

    // Metallic recessed outer bezel
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.verticalGradient(
                    listOf(palette.bezelInner, palette.bezelOuter, palette.bezelInner)
                )
            )
            .padding(3.5.dp)
    ) {
        // Dark inner LCD glass gasket
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(7.dp))
                .background(Color(0xFF1B1E21))
                .padding(5.dp)
        ) {
            // Actual LCD substrate with subtle dot-matrix texture
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(4.dp))
                    .background(Brush.verticalGradient(listOf(lcdBgTop, lcdBgBottom)))
                    .drawBehind {
                        // Subtle recessed inner shadow at top & left
                        drawLine(
                            color = Color.Black.copy(alpha = 0.14f),
                            start = Offset(0f, 1f),
                            end = Offset(size.width, 1f),
                            strokeWidth = 3f
                        )
                        drawLine(
                            color = Color.Black.copy(alpha = 0.08f),
                            start = Offset(1f, 0f),
                            end = Offset(1f, size.height),
                            strokeWidth = 2f
                        )
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                if (!state.isPoweredOn) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "CASIO",
                            color = faintInk,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 6.sp
                        )
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Top Status Indicator Bar (authentic ClassWiz badges)
                        LcdStatusBar(state = state, inkColor = inkColor)

                        Spacer(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                                .height(0.7.dp)
                                .background(inkColor.copy(alpha = 0.22f))
                        )

                        // Main LCD Body (Overlay takes precedence over Mode Workspace)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            when (val ov = state.overlay) {
                                is LcdOverlay.MainMenu -> MainMenuGrid(
                                    selectedIndex = ov.selectedIndex,
                                    settings = state.settings,
                                    inkColor = inkColor,
                                    lcdBg = lcdBgTop,
                                    onClickMode = onSelectMainMenuMode
                                )
                                is LcdOverlay.ListMenu -> ListMenuView(
                                    menu = ov,
                                    inkColor = inkColor,
                                    lcdBg = lcdBgTop,
                                    onSelect = onSelectListOption
                                )
                                is LcdOverlay.MemoryRecall -> MemoryRecallView(
                                    entries = ov.entries,
                                    settings = state.settings,
                                    inkColor = inkColor
                                )
                                is LcdOverlay.ConfirmDialog -> ConfirmDialogView(
                                    dialog = ov,
                                    settings = state.settings,
                                    inkColor = inkColor
                                )
                                is LcdOverlay.CalcPrompt -> CalcPromptView(
                                    prompt = ov,
                                    settings = state.settings,
                                    inkColor = inkColor
                                )
                                is LcdOverlay.SolvePrompt -> SolvePromptView(
                                    prompt = ov,
                                    settings = state.settings,
                                    inkColor = inkColor
                                )
                                is LcdOverlay.ErrorScreen -> ErrorScreenView(
                                    error = ov,
                                    settings = state.settings,
                                    inkColor = inkColor
                                )
                                LcdOverlay.None -> ModeWorkspaceView(
                                    state = state,
                                    matrixStore = matrixStore,
                                    vectorStore = vectorStore,
                                    inkColor = inkColor,
                                    lcdBg = lcdBgTop
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun Color.compositeOver(bg: Color): Color {
    val a = this.alpha
    return Color(
        red = this.red * a + bg.red * (1f - a),
        green = this.green * a + bg.green * (1f - a),
        blue = this.blue * a + bg.blue * (1f - a),
        alpha = 1f
    )
}

@Composable
private fun LcdStatusBar(state: CalculatorState, inkColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (state.shiftActive) InvertedBadge("S", inkColor)
        if (state.alphaActive) InvertedBadge("A", inkColor)
        if (state.hasMemoryM) StatusBadgeText("M", inkColor)
        if (state.stoActive) InvertedBadge("STO", inkColor)

        // Angle Unit badge (D / R / G)
        InvertedBadge(state.settings.angleUnit.shortLabel, inkColor)

        // Number format indicator (FIX / SCI)
        when (state.settings.numberFormat) {
            NumberFormatMode.FIX -> StatusBadgeText("FIX", inkColor)
            NumberFormatMode.SCI -> StatusBadgeText("SCI", inkColor)
            else -> {}
        }

        // MathI/MathO indicator
        if (state.settings.ioFormat.isMathInput) {
            StatusBadgeText("√", inkColor)
        }

        // Engineering symbol indicator
        if (state.settings.engSymbol) {
            StatusBadgeText("E", inkColor)
        }

        // Complex indicator (i or ∠)
        if (state.mode == CalcMode.COMPLEX || state.mode == CalcMode.EQUATION) {
            val sym = if (state.settings.complexMode == ComplexDisplayMode.RECTANGULAR) "i" else "∠"
            Text(
                text = sym,
                color = inkColor,
                fontSize = 10.sp,
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.weight(1f))

        // History replay / Mode label on right side of status bar
        if (state.history.isNotEmpty() && state.mode in setOf(CalcMode.CALCULATE, CalcMode.COMPLEX)) {
            Text(
                text = "▲▼",
                color = inkColor.copy(alpha = 0.75f),
                fontSize = 8.sp
            )
        }
        Text(
            text = state.settings.tr(state.mode.zhTitle, state.mode.enTitle),
            color = inkColor.copy(alpha = 0.85f),
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun InvertedBadge(text: String, inkColor: Color) {
    Box(
        modifier = Modifier
            .background(inkColor, RoundedCornerShape(2.dp))
            .padding(horizontal = 3.dp, vertical = 0.5.dp)
    ) {
        Text(
            text = text,
            color = Color(0xFFCEDAC8),
            fontSize = 8.5.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 9.sp
        )
    }
}

@Composable
private fun StatusBadgeText(text: String, inkColor: Color) {
    Text(
        text = text,
        color = inkColor,
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        lineHeight = 9.5.sp
    )
}

@Composable
private fun MainMenuGrid(
    selectedIndex: Int,
    settings: CalcSettings,
    inkColor: Color,
    lcdBg: Color,
    onClickMode: (Int) -> Unit
) {
    val modes = CalcMode.entries
    val selected = modes.getOrElse(selectedIndex) { CalcMode.CALCULATE }

    Column(modifier = Modifier.fillMaxSize()) {
        // Mode title banner at top (authentic fx-991CN X!)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${selected.numberKey}:${settings.tr(selected.zhTitle, selected.enTitle)}",
                color = inkColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = settings.tr("按[1-9,0]或[=]", "Press [1-9,0] or [=]"),
                color = inkColor.copy(alpha = 0.7f),
                fontSize = 9.sp
            )
        }
        Spacer(Modifier.height(2.dp))

        // 2 rows × 5 columns icon grid fitting all 10 Casio fx-991CN X modes crisply
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            for (rowIdx in 0..1) {
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    for (colIdx in 0..4) {
                        val idx = rowIdx * 5 + colIdx
                        val mode = modes[idx]
                        val isSel = idx == selectedIndex
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(3.dp))
                                .background(if (isSel) inkColor else Color.Transparent)
                                .border(1.dp, inkColor.copy(alpha = 0.55f), RoundedCornerShape(3.dp))
                                .clickable { onClickMode(idx) }
                                .padding(2.dp)
                        ) {
                            Text(
                                text = mode.iconSymbol,
                                color = if (isSel) lcdBg else inkColor,
                                fontSize = 9.sp,
                                lineHeight = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.align(Alignment.Center)
                            )
                            Text(
                                text = mode.numberKey,
                                color = if (isSel) lcdBg else inkColor,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.align(Alignment.BottomEnd)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ListMenuView(
    menu: LcdOverlay.ListMenu,
    inkColor: Color,
    lcdBg: Color,
    onSelect: (Int) -> Unit
) {
    val visibleCount = 4
    val start = menu.pageOffset.coerceIn(0, (menu.options.size - 1).coerceAtLeast(0))
    val end = (start + visibleCount).coerceAtMost(menu.options.size)

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = (if (menu.hasBack) "◄ " else "") + menu.title,
                color = inkColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (menu.options.size > visibleCount) {
                Text(
                    text = "${menu.selectedIndex + 1}/${menu.options.size} ▲▼",
                    color = inkColor.copy(alpha = 0.75f),
                    fontSize = 9.sp
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            for (i in start until end) {
                val opt = menu.options[i]
                val isSel = i == menu.selectedIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (isSel) inkColor else Color.Transparent)
                        .clickable { onSelect(i) }
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${opt.key}:${opt.title}",
                        color = if (isSel) lcdBg else inkColor,
                        fontSize = 11.5.sp,
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (opt.subtitle.isNotEmpty()) {
                        Text(
                            text = opt.subtitle,
                            color = if (isSel) lcdBg.copy(alpha = 0.9f) else inkColor.copy(alpha = 0.75f),
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryRecallView(
    entries: List<Pair<String, String>>,
    settings: CalcSettings,
    inkColor: Color
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = settings.tr("变量记忆 (按[AC]返回)", "RECALL Variables ([AC] Exit)"),
            color = inkColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(2.dp))
        // 3 columns × 3 rows grid for A..F, x, y, M
        val chunked = entries.chunked(3)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.SpaceEvenly) {
            chunked.forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { (k, v) ->
                        Text(
                            text = "$k=$v",
                            color = inkColor,
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfirmDialogView(
    dialog: LcdOverlay.ConfirmDialog,
    settings: CalcSettings,
    inkColor: Color
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(dialog.title, color = inkColor, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
        Text(dialog.message, color = inkColor, fontSize = 11.5.sp, textAlign = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Text(settings.tr("[=] : 是", "[=] : Yes"), color = inkColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(settings.tr("[AC] : 取消", "[AC] : Cancel"), color = inkColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun CalcPromptView(
    prompt: LcdOverlay.CalcPrompt,
    settings: CalcSettings,
    inkColor: Color
) {
    val currentVar = prompt.varNames.getOrElse(prompt.currentIdx) { "x" }
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        Text(
            text = "CALC (${prompt.currentIdx + 1}/${prompt.varNames.size})",
            color = inkColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "$currentVar = ${prompt.inputBuffer.ifEmpty { "?" }}",
            color = inkColor,
            fontSize = 20.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = settings.tr("输入数值后按[=]继续", "Enter value then press [=]"),
            color = inkColor.copy(alpha = 0.75f),
            fontSize = 10.sp
        )
    }
}

@Composable
private fun SolvePromptView(
    prompt: LcdOverlay.SolvePrompt,
    settings: CalcSettings,
    inkColor: Color
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        if (prompt.resultValue != null) {
            Text(
                text = "SOLVE  ${prompt.exprDoc.toLinearString()}",
                color = inkColor.copy(alpha = 0.8f),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Text("${prompt.resultVar} =", color = inkColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(prompt.resultValue, color = inkColor, fontSize = 20.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("L−R =", color = inkColor.copy(alpha = 0.8f), fontSize = 11.sp)
                Text(prompt.residualLR ?: "0", color = inkColor.copy(alpha = 0.8f), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
        } else {
            val targetVar = prompt.varNames.getOrElse(prompt.selectedVarIdx) { "x" }
            Text(
                text = settings.tr("SOLVE 牛顿法求解 ([▲▼]切换变量)", "SOLVE ([▲▼] pick variable)"),
                color = inkColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${settings.tr("初值", "Init")} $targetVar = ${prompt.inputBuffer.ifEmpty { "0" }}",
                color = inkColor,
                fontSize = 19.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = settings.tr("按[=]执行求解", "Press [=] to solve"),
                color = inkColor.copy(alpha = 0.75f),
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun ErrorScreenView(
    error: LcdOverlay.ErrorScreen,
    settings: CalcSettings,
    inkColor: Color
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(error.title, color = inkColor, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(10.dp))
        Text(
            text = settings.tr(error.hintZh, error.hintEn),
            color = inkColor.copy(alpha = 0.85f),
            fontSize = 11.sp
        )
    }
}

@Composable
private fun ModeWorkspaceView(
    state: CalculatorState,
    matrixStore: MatrixStore,
    vectorStore: VectorStore,
    inkColor: Color,
    lcdBg: Color
) {
    when (val ws = state.workspace) {
        ModeWorkspace.StandardExpr -> StandardExprScreen(state, inkColor)
        is ModeWorkspace.BaseN -> BaseNScreen(ws, inkColor)
        is ModeWorkspace.MatrixMode -> MatrixScreen(ws, matrixStore, state.settings, inkColor, lcdBg)
        is ModeWorkspace.VectorMode -> VectorScreen(ws, vectorStore, state.settings, inkColor, lcdBg)
        is ModeWorkspace.StatMode -> StatScreen(ws, state.settings, inkColor, lcdBg)
        is ModeWorkspace.TableMode -> TableScreen(ws, state.settings, inkColor, lcdBg)
        is ModeWorkspace.EquationMode -> EquationScreen(ws, state.settings, inkColor, lcdBg)
        is ModeWorkspace.InequalityMode -> InequalityScreen(ws, state.settings, inkColor, lcdBg)
        is ModeWorkspace.RatioMode -> RatioScreen(ws, state.settings, inkColor, lcdBg)
    }
}

@Composable
private fun StandardExprScreen(state: CalculatorState, inkColor: Color) {
    val exprScroll = rememberScrollState()
    val resScroll = rememberScrollState()
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        // Upper input region: 2D Natural Textbook Display or Linear Display
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .horizontalScroll(exprScroll),
            contentAlignment = Alignment.CenterStart
        ) {
            if (state.settings.ioFormat.isMathInput) {
                NaturalMathView(
                    document = state.document,
                    inkColor = inkColor,
                    showCursor = !state.justEvaluated,
                    baseFontSize = 18.sp
                )
            } else {
                Text(
                    text = state.document.toLinearString() + if (!state.justEvaluated) "│" else "",
                    color = inkColor,
                    fontSize = 17.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // Bottom right-aligned result line
        val formattedResult = state.lastResult?.let {
            CasioFormatter.formatValue(it, state.settings, state.resultDisplayMode, state.engShiftSteps)
        } ?: ""

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            if (state.statusToast != null) {
                Text(
                    text = state.statusToast,
                    color = inkColor.copy(alpha = 0.8f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            } else {
                Spacer(Modifier.width(1.dp))
            }

            Box(
                modifier = Modifier.horizontalScroll(resScroll),
                contentAlignment = Alignment.CenterEnd
            ) {
                Text(
                    text = formattedResult,
                    color = inkColor,
                    fontSize = 22.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun BaseNScreen(ws: ModeWorkspace.BaseN, inkColor: Color) {
    val engine = BaseNEngine()
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        Text(
            text = ws.expression + if (!ws.hasResult) "│" else "",
            color = inkColor,
            fontSize = 17.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            maxLines = 2
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = ws.base.label,
                color = inkColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = engine.format(ws.lastValue, ws.base),
                color = inkColor,
                fontSize = if (ws.base == NumberBase.BIN) 14.sp else 21.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.End
            )
        }
    }
}

@Composable
private fun MatrixScreen(
    ws: ModeWorkspace.MatrixMode,
    store: MatrixStore,
    settings: CalcSettings,
    inkColor: Color,
    lcdBg: Color
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        when (ws.subScreen) {
            ModeWorkspace.MatrixMode.SubScreen.PICK_DIM_ROWS -> {
                Text("${ws.editingName}", color = inkColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(settings.tr("行数? (按 1~4)", "Rows? (Press 1~4)"), color = inkColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("1~4", color = inkColor.copy(alpha = 0.7f), fontSize = 11.sp)
            }
            ModeWorkspace.MatrixMode.SubScreen.PICK_DIM_COLS -> {
                Text("${ws.editingName} (${ws.rows}×?)", color = inkColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(settings.tr("列数? (按 1~4)", "Columns? (Press 1~4)"), color = inkColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("1~4", color = inkColor.copy(alpha = 0.7f), fontSize = 11.sp)
            }
            ModeWorkspace.MatrixMode.SubScreen.EDIT_GRID -> {
                val mat = store.matrices[ws.editingName] ?: MatrixData.zeros(ws.rows, ws.cols)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${ws.editingName} (${mat.rows}×${mat.cols})", color = inkColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(settings.tr("[AC]去计算  [=]确认", "[AC]Calc [=]Set"), color = inkColor.copy(alpha = 0.75f), fontSize = 9.sp)
                }
                MatrixGridTable(mat, ws.cursorRow, ws.cursorCol, ws.cellInput, settings, inkColor, lcdBg, Modifier.weight(1f))
            }
            ModeWorkspace.MatrixMode.SubScreen.CALC -> {
                Text(
                    text = ws.calcExpr.ifEmpty { settings.tr("按[OPTN]调用矩阵/函数", "Press [OPTN] for Mat/Ops") } +
                        if (ws.calcExpr.isNotEmpty()) "│" else "",
                    color = inkColor,
                    fontSize = 15.sp,
                    fontFamily = FontFamily.Monospace
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(settings.tr("矩阵", "Matrix"), color = inkColor.copy(alpha = 0.8f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    if (ws.resultScalar != null) {
                        Text(
                            text = CasioFormatter.formatDouble(ws.resultScalar, settings),
                            color = inkColor,
                            fontSize = 20.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            ModeWorkspace.MatrixMode.SubScreen.RESULT_VIEW -> {
                val mat = ws.resultMatrix ?: MatrixData.identity(2)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("MatAns (${mat.rows}×${mat.cols})", color = inkColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = "[${ws.cursorRow + 1},${ws.cursorCol + 1}] = ${CasioFormatter.formatDouble(mat[ws.cursorRow.coerceIn(0, mat.rows - 1), ws.cursorCol.coerceIn(0, mat.cols - 1)], settings)}",
                        color = inkColor,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                MatrixGridTable(mat, ws.cursorRow, ws.cursorCol, "", settings, inkColor, lcdBg, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MatrixGridTable(
    mat: MatrixData,
    selR: Int,
    selC: Int,
    input: String,
    settings: CalcSettings,
    inkColor: Color,
    lcdBg: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (r in 0 until mat.rows) {
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for (c in 0 until mat.cols) {
                    val isSel = r == selR && c == selC
                    val cellText = if (isSel && input.isNotEmpty()) input + "│"
                    else CasioFormatter.formatDouble(mat[r, c], settings)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(if (isSel) inkColor else Color.Transparent, RoundedCornerShape(2.dp))
                            .border(0.6.dp, inkColor.copy(alpha = 0.4f), RoundedCornerShape(2.dp))
                            .padding(horizontal = 2.dp),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        Text(
                            text = cellText,
                            color = if (isSel) lcdBg else inkColor,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VectorScreen(
    ws: ModeWorkspace.VectorMode,
    store: VectorStore,
    settings: CalcSettings,
    inkColor: Color,
    lcdBg: Color
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        when (ws.subScreen) {
            ModeWorkspace.VectorMode.SubScreen.PICK_DIM -> {
                Text(ws.editingName, color = inkColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(settings.tr("维数? (按 2 或 3)", "Dimension? (2 or 3)"), color = inkColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("2 / 3", color = inkColor.copy(alpha = 0.7f), fontSize = 11.sp)
            }
            ModeWorkspace.VectorMode.SubScreen.EDIT_VEC -> {
                val vec = store.vectors[ws.editingName] ?: VectorData.zeros(ws.dim)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${ws.editingName} (${vec.dim}D)", color = inkColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(settings.tr("[AC]去计算  [=]确认", "[AC]Calc [=]Set"), color = inkColor.copy(alpha = 0.75f), fontSize = 9.sp)
                }
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    vec.components.forEachIndexed { idx, v ->
                        val isSel = idx == ws.cursorIdx
                        val txt = if (isSel && ws.cellInput.isNotEmpty()) ws.cellInput + "│"
                        else CasioFormatter.formatDouble(v, settings)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(if (isSel) inkColor else Color.Transparent, RoundedCornerShape(3.dp))
                                .border(0.8.dp, inkColor.copy(alpha = 0.5f), RoundedCornerShape(3.dp))
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(txt, color = if (isSel) lcdBg else inkColor, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
            ModeWorkspace.VectorMode.SubScreen.CALC -> {
                Text(
                    text = ws.calcExpr.ifEmpty { settings.tr("按[OPTN]调用向量/点积/夹角", "Press [OPTN] for Vct/Ops") } +
                        if (ws.calcExpr.isNotEmpty()) "│" else "",
                    color = inkColor,
                    fontSize = 15.sp,
                    fontFamily = FontFamily.Monospace
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(settings.tr("向量", "Vector"), color = inkColor.copy(alpha = 0.8f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    if (ws.resultScalar != null) {
                        Text(
                            text = CasioFormatter.formatDouble(ws.resultScalar, settings),
                            color = inkColor,
                            fontSize = 20.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            ModeWorkspace.VectorMode.SubScreen.RESULT_VIEW -> {
                val vec = ws.resultVector ?: VectorData.zeros(3)
                Text("VctAns (${vec.dim}D)", color = inkColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "[ " + vec.components.joinToString(", ") { CasioFormatter.formatDouble(it, settings) } + " ]",
                    color = inkColor,
                    fontSize = 15.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                Text(settings.tr("按[AC]继续计算", "Press [AC] for next calc"), color = inkColor.copy(alpha = 0.7f), fontSize = 9.5.sp)
            }
        }
    }
}

@Composable
private fun StatScreen(
    ws: ModeWorkspace.StatMode,
    settings: CalcSettings,
    inkColor: Color,
    lcdBg: Color
) {
    Column(modifier = Modifier.fillMaxSize()) {
        when (ws.subScreen) {
            ModeWorkspace.StatMode.SubScreen.SELECT_TYPE -> {
                Text(settings.tr("选择统计类型 (按1~8)", "Select Stat Type (1~8)"), color = inkColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                val types = StatType.entries
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.SpaceEvenly) {
                    types.chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            pair.forEach { t ->
                                Text(
                                    text = settings.tr(t.zhLabel, t.enLabel),
                                    color = inkColor,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
            ModeWorkspace.StatMode.SubScreen.EDIT_TABLE -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(settings.tr(ws.statType.zhLabel, ws.statType.enLabel), color = inkColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(settings.tr("[OPTN]计算  [=]下移", "[OPTN]Calc [=]Next"), color = inkColor.copy(alpha = 0.75f), fontSize = 9.sp)
                }
                // Header
                Row(Modifier.fillMaxWidth().background(inkColor.copy(alpha = 0.12f)).padding(horizontal = 2.dp)) {
                    Text("#", color = inkColor, fontSize = 9.sp, modifier = Modifier.width(18.dp))
                    Text("x", color = inkColor, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (ws.statType.isTwoVar) Text("y", color = inkColor, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (settings.statFrequency) Text("Freq", color = inkColor, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.7f))
                }
                val startRow = (ws.cursorRow - 2).coerceAtLeast(0)
                val endRow = (startRow + 3).coerceAtMost(ws.rows.size)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    for (r in startRow until endRow) {
                        val row = ws.rows[r]
                        Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Text("${r + 1}", color = inkColor.copy(alpha = 0.7f), fontSize = 9.sp, modifier = Modifier.width(18.dp))
                            StatCell(
                                text = if (r == ws.cursorRow && ws.cursorCol == 0 && ws.cellInput.isNotEmpty()) ws.cellInput + "│" else CasioFormatter.formatDouble(row.x, settings),
                                selected = r == ws.cursorRow && ws.cursorCol == 0,
                                inkColor = inkColor, lcdBg = lcdBg, modifier = Modifier.weight(1f)
                            )
                            if (ws.statType.isTwoVar) {
                                StatCell(
                                    text = if (r == ws.cursorRow && ws.cursorCol == 1 && ws.cellInput.isNotEmpty()) ws.cellInput + "│" else CasioFormatter.formatDouble(row.y, settings),
                                    selected = r == ws.cursorRow && ws.cursorCol == 1,
                                    inkColor = inkColor, lcdBg = lcdBg, modifier = Modifier.weight(1f)
                                )
                            }
                            if (settings.statFrequency) {
                                StatCell(
                                    text = if (r == ws.cursorRow && ws.cursorCol == 2 && ws.cellInput.isNotEmpty()) ws.cellInput + "│" else CasioFormatter.formatDouble(row.freq, settings),
                                    selected = r == ws.cursorRow && ws.cursorCol == 2,
                                    inkColor = inkColor, lcdBg = lcdBg, modifier = Modifier.weight(0.7f)
                                )
                            }
                        }
                    }
                }
            }
            ModeWorkspace.StatMode.SubScreen.SUMMARY -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(settings.tr("统计结果 ([▲▼]翻页)", "Stat Result ([▲▼]Scroll)"), color = inkColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("${ws.summaryScroll + 1}/${ws.summaryLines.size}", color = inkColor.copy(alpha = 0.7f), fontSize = 9.sp)
                }
                val start = ws.summaryScroll.coerceIn(0, (ws.summaryLines.size - 1).coerceAtLeast(0))
                val end = (start + 4).coerceAtMost(ws.summaryLines.size)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.SpaceEvenly) {
                    for (i in start until end) {
                        val (label, value) = ws.summaryLines[i]
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(label, color = inkColor, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            Text(value, color = inkColor, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCell(text: String, selected: Boolean, inkColor: Color, lcdBg: Color, modifier: Modifier) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .background(if (selected) inkColor else Color.Transparent, RoundedCornerShape(2.dp))
            .padding(horizontal = 3.dp),
        contentAlignment = Alignment.CenterEnd
    ) {
        Text(text, color = if (selected) lcdBg else inkColor, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
    }
}

@Composable
private fun TableScreen(
    ws: ModeWorkspace.TableMode,
    settings: CalcSettings,
    inkColor: Color,
    lcdBg: Color
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        when (ws.subScreen) {
            ModeWorkspace.TableMode.SubScreen.EDIT_FX -> {
                Text("f(x) =", color = inkColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                NaturalMathView(document = ws.fDoc, inkColor = inkColor, showCursor = true, baseFontSize = 17.sp)
                Text(settings.tr("输入 f(x) 后按 [=]", "Enter f(x) then [=]"), color = inkColor.copy(alpha = 0.7f), fontSize = 9.5.sp)
            }
            ModeWorkspace.TableMode.SubScreen.EDIT_GX -> {
                Text("g(x) =  " + settings.tr("(可留空跳过)", "(optional)"), color = inkColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                NaturalMathView(document = ws.gDoc, inkColor = inkColor, showCursor = true, baseFontSize = 17.sp)
                Text(settings.tr("按 [=] 设置范围", "Press [=] for Range"), color = inkColor.copy(alpha = 0.7f), fontSize = 9.5.sp)
            }
            ModeWorkspace.TableMode.SubScreen.RANGE -> {
                Text(settings.tr("表格范围设置", "Table Range"), color = inkColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                val labels = listOf(
                    settings.tr("开始 (Start)", "Start") to ws.startStr,
                    settings.tr("结束 (End)", "End") to ws.endStr,
                    settings.tr("步长 (Step)", "Step") to ws.stepStr
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.SpaceEvenly) {
                    labels.forEachIndexed { idx, (lbl, v) ->
                        val isSel = idx == ws.rangeField
                        val displayVal = if (isSel && ws.rangeInput.isNotEmpty()) ws.rangeInput + "│" else v
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(if (isSel) inkColor else Color.Transparent, RoundedCornerShape(2.dp))
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(lbl, color = if (isSel) lcdBg else inkColor, fontSize = 11.sp)
                            Text(displayVal, color = if (isSel) lcdBg else inkColor, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            ModeWorkspace.TableMode.SubScreen.RESULTS -> {
                Row(Modifier.fillMaxWidth().background(inkColor.copy(alpha = 0.14f)).padding(horizontal = 3.dp)) {
                    Text("x", color = inkColor, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.8f))
                    Text("f(x)", color = inkColor, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                    if (ws.entries.any { it.gx != null }) {
                        Text("g(x)", color = inkColor, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                    }
                }
                val start = ws.tableScroll.coerceIn(0, (ws.entries.size - 1).coerceAtLeast(0))
                val end = (start + 4).coerceAtMost(ws.entries.size)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.SpaceEvenly) {
                    for (i in start until end) {
                        val e = ws.entries[i]
                        Row(Modifier.fillMaxWidth().padding(horizontal = 3.dp)) {
                            Text(CasioFormatter.formatDouble(e.x, settings), color = inkColor, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(0.8f))
                            Text(e.fx?.let { CasioFormatter.formatDouble(it, settings) } ?: "ERR", color = inkColor, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                            if (ws.entries.any { it.gx != null }) {
                                Text(e.gx?.let { CasioFormatter.formatDouble(it, settings) } ?: "ERR", color = inkColor, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EquationScreen(
    ws: ModeWorkspace.EquationMode,
    settings: CalcSettings,
    inkColor: Color,
    lcdBg: Color
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        when (ws.subScreen) {
            ModeWorkspace.EquationMode.SubScreen.SELECT_KIND -> {
                Text(settings.tr("方程/函数", "Equation/Func"), color = inkColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(settings.tr("1 : 联立方程 (2~4元)", "1 : Simul Equation (2~4)"), color = inkColor, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text(settings.tr("2 : 多项式方程 (2~4次)", "2 : Polynomial (Deg 2~4)"), color = inkColor, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
            ModeWorkspace.EquationMode.SubScreen.SELECT_SIZE -> {
                val prompt = if (ws.isLinear) settings.tr("未知数个数? (按 2~4)", "Unknowns? (2~4)")
                else settings.tr("多项式次数? (按 2~4)", "Polynomial Degree? (2~4)")
                Text(prompt, color = inkColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("2  3  4", color = inkColor.copy(alpha = 0.75f), fontSize = 13.sp, fontFamily = FontFamily.Monospace)
            }
            ModeWorkspace.EquationMode.SubScreen.EDIT_COEFFS -> {
                val header = if (ws.isLinear) {
                    val row = ws.cursorIdx / (ws.size + 1) + 1
                    val col = ws.cursorIdx % (ws.size + 1)
                    val colLabel = if (col < ws.size) listOf("x", "y", "z", "t")[col] else "c"
                    settings.tr("联立方程${ws.size}元  第${row}式 $colLabel", "Simul ${ws.size}  Eq$row $colLabel")
                } else {
                    val deg = ws.size
                    val terms = (deg downTo 0).map { p ->
                        when (p) {
                            0 -> "c"
                            1 -> "x"
                            else -> "x${CasioFormatter.toSuperscript(p)}"
                        }
                    }
                    settings.tr("${deg}次多项式  系数 ${terms.getOrElse(ws.cursorIdx) { "" }}", "Poly deg $deg  coeff ${terms.getOrElse(ws.cursorIdx) { "" }}")
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(header, color = inkColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(settings.tr("[=]输入/求解", "[=]Enter/Solve"), color = inkColor.copy(alpha = 0.75f), fontSize = 9.sp)
                }
                // Show active row / polynomial terms cleanly
                if (ws.isLinear) {
                    val cols = ws.size + 1
                    val curR = ws.cursorIdx / cols
                    val vars = listOf("x", "y", "z", "t")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                        for (c in 0 until cols) {
                            val idx = curR * cols + c
                            val isSel = idx == ws.cursorIdx
                            val valStr = if (isSel && ws.cellInput.isNotEmpty()) ws.cellInput + "│"
                            else CasioFormatter.formatDouble(ws.coeffs.getOrElse(idx) { 0.0 }, settings)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(if (isSel) inkColor else Color.Transparent, RoundedCornerShape(2.dp))
                                    .border(0.6.dp, inkColor.copy(alpha = 0.4f), RoundedCornerShape(2.dp))
                                    .padding(3.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (c < ws.size) "${valStr}${vars[c]}" else "=$valStr",
                                    color = if (isSel) lcdBg else inkColor,
                                    fontSize = 10.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                        for (i in 0..ws.size) {
                            val isSel = i == ws.cursorIdx
                            val valStr = if (isSel && ws.cellInput.isNotEmpty()) ws.cellInput + "│"
                            else CasioFormatter.formatDouble(ws.coeffs.getOrElse(i) { 0.0 }, settings)
                            val p = ws.size - i
                            val suffix = when (p) { 0 -> ""; 1 -> "x"; else -> "x${CasioFormatter.toSuperscript(p)}" }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(if (isSel) inkColor else Color.Transparent, RoundedCornerShape(2.dp))
                                    .border(0.6.dp, inkColor.copy(alpha = 0.4f), RoundedCornerShape(2.dp))
                                    .padding(3.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$valStr$suffix",
                                    color = if (isSel) lcdBg else inkColor,
                                    fontSize = 10.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                Text(
                    text = "${ws.cursorIdx + 1}/${ws.coeffs.size}  [◄][►] " + settings.tr("切换系数", "move"),
                    color = inkColor.copy(alpha = 0.7f),
                    fontSize = 9.5.sp
                )
            }
            ModeWorkspace.EquationMode.SubScreen.RESULTS -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(settings.tr("方程解 ([▲▼]查看全部)", "Solutions ([▲▼]Scroll)"), color = inkColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("[AC] " + settings.tr("重输", "Edit"), color = inkColor.copy(alpha = 0.7f), fontSize = 9.sp)
                }
                val start = ws.resultScroll.coerceIn(0, (ws.resultLines.size - 1).coerceAtLeast(0))
                val end = (start + 3).coerceAtMost(ws.resultLines.size)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.SpaceEvenly) {
                    for (i in start until end) {
                        val (lbl, v) = ws.resultLines[i]
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(lbl, color = inkColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(v, color = inkColor, fontSize = 13.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InequalityScreen(
    ws: ModeWorkspace.InequalityMode,
    settings: CalcSettings,
    inkColor: Color,
    lcdBg: Color
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        when (ws.subScreen) {
            ModeWorkspace.InequalityMode.SubScreen.SELECT_DEGREE -> {
                Text(settings.tr("不等式次数? (按 2~4)", "Inequality Degree? (2~4)"), color = inkColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("2: ax²+bx+c   3: ax³+...   4: ax⁴+...", color = inkColor, fontSize = 11.sp)
            }
            ModeWorkspace.InequalityMode.SubScreen.SELECT_OP -> {
                Text(settings.tr("选择不等号类型", "Select Inequality Sign"), color = inkColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("1: P(x) > 0", color = inkColor, fontSize = 12.sp)
                    Text("2: P(x) < 0", color = inkColor, fontSize = 12.sp)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("3: P(x) ≥ 0", color = inkColor, fontSize = 12.sp)
                    Text("4: P(x) ≤ 0", color = inkColor, fontSize = 12.sp)
                }
            }
            ModeWorkspace.InequalityMode.SubScreen.EDIT_COEFFS -> {
                Text(
                    text = "${ws.degree}${settings.tr("次不等式", "° Ineq")} P(x) ${ws.op.symbol}",
                    color = inkColor,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (i in 0..ws.degree) {
                        val isSel = i == ws.cursorIdx
                        val valStr = if (isSel && ws.cellInput.isNotEmpty()) ws.cellInput + "│"
                        else CasioFormatter.formatDouble(ws.coeffs.getOrElse(i) { 0.0 }, settings)
                        val p = ws.degree - i
                        val suf = when (p) { 0 -> ""; 1 -> "x"; else -> "x${CasioFormatter.toSuperscript(p)}" }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(if (isSel) inkColor else Color.Transparent, RoundedCornerShape(2.dp))
                                .border(0.6.dp, inkColor.copy(alpha = 0.4f), RoundedCornerShape(2.dp))
                                .padding(3.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("$valStr$suf", color = if (isSel) lcdBg else inkColor, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
                Text(settings.tr("按 [=] 确认系数并求解", "Press [=] to enter & solve"), color = inkColor.copy(alpha = 0.7f), fontSize = 9.5.sp)
            }
            ModeWorkspace.InequalityMode.SubScreen.RESULTS -> {
                Text(settings.tr("不等式解集", "Inequality Solution"), color = inkColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(ws.solutionText, color = inkColor, fontSize = 15.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                Text(settings.tr("按 [AC] 重新输入", "Press [AC] to edit"), color = inkColor.copy(alpha = 0.7f), fontSize = 9.5.sp)
            }
        }
    }
}

@Composable
private fun RatioScreen(
    ws: ModeWorkspace.RatioMode,
    settings: CalcSettings,
    inkColor: Color,
    lcdBg: Color
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        when (ws.subScreen) {
            ModeWorkspace.RatioMode.SubScreen.SELECT_FORM -> {
                Text(settings.tr("比例计算", "Ratio"), color = inkColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("1 : A : B = X : D", color = inkColor, fontSize = 14.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                Text("2 : A : B = C : X", color = inkColor, fontSize = 14.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            }
            ModeWorkspace.RatioMode.SubScreen.EDIT_VALUES -> {
                Text(ws.form.label, color = inkColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                val labels = if (ws.form == RatioForm.A_B_EQ_X_D) listOf("A", "B", "D") else listOf("A", "B", "C")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    labels.forEachIndexed { idx, lbl ->
                        val isSel = idx == ws.cursorIdx
                        val vStr = if (isSel && ws.cellInput.isNotEmpty()) ws.cellInput + "│"
                        else CasioFormatter.formatDouble(ws.values.getOrElse(idx) { 1.0 }, settings)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(if (isSel) inkColor else Color.Transparent, RoundedCornerShape(3.dp))
                                .border(0.7.dp, inkColor.copy(alpha = 0.45f), RoundedCornerShape(3.dp))
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("$lbl=$vStr", color = if (isSel) lcdBg else inkColor, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
                Text(settings.tr("按 [=] 确认并求解 X", "Press [=] to compute X"), color = inkColor.copy(alpha = 0.7f), fontSize = 9.5.sp)
            }
            ModeWorkspace.RatioMode.SubScreen.RESULTS -> {
                Text(ws.form.label, color = inkColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                val resStr = ws.resultExact?.let {
                    CasioFormatter.formatReal(
                        it,
                        settings,
                        if (ws.showDecimal) ResultDisplayMode.DECIMAL else ResultDisplayMode.STANDARD
                    )
                } ?: ""
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                    Text("X =", color = inkColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(resStr, color = inkColor, fontSize = 21.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
                Text(settings.tr("[S⇔D] 切换分数/小数", "[S⇔D] Toggle Fraction/Decimal"), color = inkColor.copy(alpha = 0.7f), fontSize = 9.5.sp)
            }
        }
    }
}
