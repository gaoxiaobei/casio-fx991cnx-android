package com.casio.fx991cnx.controller

import com.casio.fx991cnx.editor.MathDocument
import com.casio.fx991cnx.editor.MathNode
import com.casio.fx991cnx.engine.*
import com.casio.fx991cnx.engine.modes.*
import com.casio.fx991cnx.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Full Casio fx-991CN X state controller handling all 50 keys,
 * 10 calculation modes, menus (MAIN, SETUP, OPTN, CONST, CONV, RESET, RECALL),
 * CALC / SOLVE interactive prompts, history replay, and multi-step UNDO.
 */
class CalculatorController(
    initialSettings: CalcSettings = CalcSettings(),
    private val onSettingsChanged: (CalcSettings) -> Unit = {}
) {
    private val _state = MutableStateFlow(CalculatorState(settings = initialSettings))
    val state: StateFlow<CalculatorState> = _state.asStateFlow()

    val variables = VariableStore()
    val matrixStore = MatrixStore()
    val vectorStore = VectorStore()
    private val baseNEngine = BaseNEngine()

    private val undoStack = ArrayDeque<MathDocument>()
    private val menuBackStack = ArrayDeque<LcdOverlay.ListMenu>()

    private fun pushUndo(doc: MathDocument) {
        if (undoStack.size >= 40) undoStack.removeFirst()
        undoStack.addLast(doc)
    }

    private fun updateSettings(transform: (CalcSettings) -> CalcSettings) {
        _state.update { s ->
            val updated = transform(s.settings)
            onSettingsChanged(updated)
            s.copy(settings = updated)
        }
    }

    fun selectMainMenuIndex(idx: Int) {
        val mode = CalcMode.entries.getOrElse(idx) { CalcMode.CALCULATE }
        enterMode(mode)
    }

    fun selectListOptionIndex(idx: Int) {
        val ov = _state.value.overlay
        if (ov is LcdOverlay.ListMenu && idx in ov.options.indices) {
            executeMenuAction(ov.options[idx].actionId)
        }
    }

    fun onKeyPress(key: KeyId) {
        val s = _state.value

        // When powered off, only ON wakes the calculator
        if (!s.isPoweredOn) {
            if (key == KeyId.ON) {
                _state.update {
                    it.copy(
                        isPoweredOn = true,
                        shiftActive = false,
                        alphaActive = false,
                        stoActive = false,
                        overlay = LcdOverlay.None,
                        statusToast = null
                    )
                }
            }
            return
        }

        // Power-off shortcuts: SHIFT + AC or SHIFT + ON
        if (s.shiftActive && (key == KeyId.AC || key == KeyId.ON)) {
            _state.update {
                it.copy(
                    isPoweredOn = false,
                    shiftActive = false,
                    alphaActive = false,
                    stoActive = false,
                    overlay = LcdOverlay.None
                )
            }
            return
        }

        // ON always returns cleanly to active mode screen (or AC)
        if (key == KeyId.ON) {
            menuBackStack.clear()
            _state.update {
                it.copy(
                    shiftActive = false,
                    alphaActive = false,
                    stoActive = false,
                    overlay = LcdOverlay.None,
                    document = MathDocument(),
                    lastResult = null,
                    justEvaluated = false,
                    statusToast = null
                )
            }
            return
        }

        // SHIFT / ALPHA toggles
        if (key == KeyId.SHIFT) {
            _state.update { it.copy(shiftActive = !it.shiftActive, alphaActive = false, stoActive = false) }
            return
        }
        if (key == KeyId.ALPHA) {
            _state.update { it.copy(alphaActive = !it.alphaActive, shiftActive = false, stoActive = false) }
            return
        }

        // Capture & consume SHIFT/ALPHA flags for this keypress
        val isShift = s.shiftActive
        val isAlpha = s.alphaActive
        if (isShift || isAlpha) {
            _state.update { it.copy(shiftActive = false, alphaActive = false, statusToast = null) }
        } else if (s.statusToast != null) {
            _state.update { it.copy(statusToast = null) }
        }

        // Global MENU / SETUP
        if (key == KeyId.MENU) {
            menuBackStack.clear()
            if (isShift) {
                openSetupMenu()
            } else {
                val curIdx = CalcMode.entries.indexOf(s.mode).coerceAtLeast(0)
                _state.update { it.copy(overlay = LcdOverlay.MainMenu(curIdx), stoActive = false) }
            }
            return
        }

        // Global RESET (SHIFT + 9)
        if (isShift && key == KeyId.D9) {
            openResetMenu()
            return
        }

        // Global Memory RECALL (SHIFT + STO)
        if (isShift && key == KeyId.STO) {
            openMemoryRecall()
            return
        }

        // Global CONST (SHIFT + 7) & CONV (SHIFT + 8) when in expression modes
        if (isShift && key == KeyId.D7 && s.overlay == LcdOverlay.None && s.mode in setOf(CalcMode.CALCULATE, CalcMode.COMPLEX, CalcMode.TABLE)) {
            openConstantsCategories()
            return
        }
        if (isShift && key == KeyId.D8 && s.overlay == LcdOverlay.None && s.mode in setOf(CalcMode.CALCULATE, CalcMode.COMPLEX)) {
            openConversionCategories()
            return
        }

        // Route to active overlay first
        when (val ov = _state.value.overlay) {
            is LcdOverlay.ErrorScreen -> {
                if (key == KeyId.AC || key == KeyId.LEFT || key == KeyId.RIGHT || key == KeyId.EQUALS) {
                    _state.update { it.copy(overlay = LcdOverlay.None, justEvaluated = false) }
                }
                return
            }
            is LcdOverlay.MemoryRecall -> {
                if (key == KeyId.AC || key == KeyId.EQUALS) {
                    _state.update { it.copy(overlay = LcdOverlay.None) }
                }
                return
            }
            is LcdOverlay.MainMenu -> {
                handleMainMenuKey(key, ov)
                return
            }
            is LcdOverlay.ListMenu -> {
                handleListMenuKey(key, ov)
                return
            }
            is LcdOverlay.ConfirmDialog -> {
                handleConfirmDialogKey(key, ov)
                return
            }
            is LcdOverlay.CalcPrompt -> {
                handleCalcPromptKey(key, ov)
                return
            }
            is LcdOverlay.SolvePrompt -> {
                handleSolvePromptKey(key, ov)
                return
            }
            LcdOverlay.None -> {}
        }

        // Route to active Mode Workspace
        when (val ws = _state.value.workspace) {
            ModeWorkspace.StandardExpr -> handleStandardModeKey(key, isShift, isAlpha)
            is ModeWorkspace.BaseN -> handleBaseNKey(key, isShift, isAlpha, ws)
            is ModeWorkspace.MatrixMode -> handleMatrixKey(key, isShift, isAlpha, ws)
            is ModeWorkspace.VectorMode -> handleVectorKey(key, isShift, isAlpha, ws)
            is ModeWorkspace.StatMode -> handleStatKey(key, isShift, isAlpha, ws)
            is ModeWorkspace.TableMode -> handleTableKey(key, isShift, isAlpha, ws)
            is ModeWorkspace.EquationMode -> handleEquationKey(key, isShift, isAlpha, ws)
            is ModeWorkspace.InequalityMode -> handleInequalityKey(key, isShift, isAlpha, ws)
            is ModeWorkspace.RatioMode -> handleRatioKey(key, isShift, isAlpha, ws)
        }
    }

    // =========================================================================
    // MAIN MENU & MODE SWITCHING
    // =========================================================================
    private fun handleMainMenuKey(key: KeyId, ov: LcdOverlay.MainMenu) {
        val count = CalcMode.entries.size
        when (key) {
            KeyId.AC -> _state.update { it.copy(overlay = LcdOverlay.None) }
            KeyId.LEFT -> _state.update { it.copy(overlay = ov.copy(selectedIndex = (ov.selectedIndex - 1 + count) % count)) }
            KeyId.RIGHT -> _state.update { it.copy(overlay = ov.copy(selectedIndex = (ov.selectedIndex + 1) % count)) }
            KeyId.UP -> _state.update { it.copy(overlay = ov.copy(selectedIndex = (ov.selectedIndex - 5 + count) % count)) }
            KeyId.DOWN -> _state.update { it.copy(overlay = ov.copy(selectedIndex = (ov.selectedIndex + 5) % count)) }
            KeyId.EQUALS -> selectMainMenuIndex(ov.selectedIndex)
            else -> {
                val digit = keyToDigit(key)
                if (digit != null) {
                    val idx = CalcMode.entries.indexOfFirst { it.numberKey == digit }
                    if (idx >= 0) selectMainMenuIndex(idx)
                }
            }
        }
    }

    private fun enterMode(mode: CalcMode) {
        menuBackStack.clear()
        val workspace: ModeWorkspace = when (mode) {
            CalcMode.CALCULATE, CalcMode.COMPLEX -> ModeWorkspace.StandardExpr
            CalcMode.BASE_N -> ModeWorkspace.BaseN()
            CalcMode.MATRIX -> ModeWorkspace.MatrixMode(subScreen = ModeWorkspace.MatrixMode.SubScreen.CALC)
            CalcMode.VECTOR -> ModeWorkspace.VectorMode(subScreen = ModeWorkspace.VectorMode.SubScreen.CALC)
            CalcMode.STATISTICS -> ModeWorkspace.StatMode(subScreen = ModeWorkspace.StatMode.SubScreen.SELECT_TYPE)
            CalcMode.TABLE -> ModeWorkspace.TableMode(subScreen = ModeWorkspace.TableMode.SubScreen.EDIT_FX)
            CalcMode.EQUATION -> ModeWorkspace.EquationMode(subScreen = ModeWorkspace.EquationMode.SubScreen.SELECT_KIND)
            CalcMode.INEQUALITY -> ModeWorkspace.InequalityMode(subScreen = ModeWorkspace.InequalityMode.SubScreen.SELECT_DEGREE)
            CalcMode.RATIO -> ModeWorkspace.RatioMode(subScreen = ModeWorkspace.RatioMode.SubScreen.SELECT_FORM)
        }
        _state.update {
            it.copy(
                mode = mode,
                overlay = LcdOverlay.None,
                workspace = workspace,
                document = MathDocument(),
                lastResult = null,
                justEvaluated = false,
                engShiftSteps = 0,
                stoActive = false,
                statusToast = null
            )
        }
    }

    // =========================================================================
    // MODE 1 (计算) & MODE 2 (复数)
    // =========================================================================
    private fun handleStandardModeKey(key: KeyId, isShift: Boolean, isAlpha: Boolean) {
        val s = _state.value

        // Handle STO variable target (e.g. STO then (-)[A])
        if (s.stoActive) {
            val targetVar = keyToVariableName(key)
            if (targetVar != null) {
                storeIntoVariable(targetVar)
                return
            } else {
                _state.update { it.copy(stoActive = false) }
            }
        }

        // OPTN menu
        if (key == KeyId.OPTN) {
            if (s.mode == CalcMode.COMPLEX) openComplexOptnMenu() else openCalcOptnMenu()
            return
        }

        // STO toggle
        if (key == KeyId.STO && !isShift && !isAlpha) {
            _state.update { it.copy(stoActive = true) }
            return
        }

        // CALC & SOLVE
        if (key == KeyId.CALC && !isAlpha) {
            if (isShift) startSolvePrompt() else startCalcPrompt()
            return
        }

        // History Replay Up/Down & 2D Cursor Navigation
        when (key) {
            KeyId.LEFT -> {
                _state.update { it.copy(document = it.document.moveLeft(), justEvaluated = false) }
                return
            }
            KeyId.RIGHT -> {
                _state.update { it.copy(document = it.document.moveRight(), justEvaluated = false) }
                return
            }
            KeyId.UP -> {
                if (!s.justEvaluated) {
                    val moved = s.document.moveUp()
                    if (moved != null) {
                        _state.update { it.copy(document = moved) }
                        return
                    }
                }
                if (s.history.isNotEmpty()) {
                    val nextIdx = if (s.historyIndex < 0) s.history.lastIndex else (s.historyIndex - 1).coerceAtLeast(0)
                    val item = s.history[nextIdx]
                    _state.update {
                        it.copy(
                            document = item.document,
                            lastResult = item.result,
                            resultDisplayMode = item.displayMode,
                            historyIndex = nextIdx,
                            justEvaluated = true
                        )
                    }
                }
                return
            }
            KeyId.DOWN -> {
                if (!s.justEvaluated) {
                    val moved = s.document.moveDown()
                    if (moved != null) {
                        _state.update { it.copy(document = moved) }
                        return
                    }
                }
                if (s.history.isNotEmpty() && s.historyIndex >= 0) {
                    val nextIdx = (s.historyIndex + 1).coerceAtMost(s.history.lastIndex)
                    val item = s.history[nextIdx]
                    _state.update {
                        it.copy(
                            document = item.document,
                            lastResult = item.result,
                            resultDisplayMode = item.displayMode,
                            historyIndex = nextIdx,
                            justEvaluated = true
                        )
                    }
                }
                return
            }
            else -> {}
        }

        // AC clears input
        if (key == KeyId.AC) {
            pushUndo(s.document)
            _state.update {
                it.copy(
                    document = MathDocument(),
                    lastResult = null,
                    justEvaluated = false,
                    engShiftSteps = 0,
                    historyIndex = -1
                )
            }
            return
        }

        // DEL / INS / UNDO
        if (key == KeyId.DEL) {
            when {
                isShift -> _state.update { it.copy(document = it.document.copy(overwriteMode = !it.document.overwriteMode)) }
                isAlpha -> {
                    if (undoStack.isNotEmpty()) {
                        val prev = undoStack.removeLast()
                        _state.update { it.copy(document = prev, justEvaluated = false) }
                    }
                }
                else -> {
                    pushUndo(s.document)
                    _state.update { it.copy(document = it.document.backspace(), justEvaluated = false) }
                }
            }
            return
        }

        // S<=>D & SHIFT+S<=>D (ab/c <=> d/c)
        if (key == KeyId.SD && !isAlpha) {
            val res = s.lastResult
            if (res != null) {
                val nextMode = if (isShift) {
                    if (s.resultDisplayMode == ResultDisplayMode.MIXED_FRACTION) ResultDisplayMode.STANDARD
                    else ResultDisplayMode.MIXED_FRACTION
                } else {
                    if (s.resultDisplayMode == ResultDisplayMode.DECIMAL) ResultDisplayMode.STANDARD
                    else ResultDisplayMode.DECIMAL
                }
                _state.update { it.copy(resultDisplayMode = nextMode, engShiftSteps = 0) }
            }
            return
        }

        // FACT (SHIFT + ° ' ") when result is shown
        if (key == KeyId.DMS && isShift && s.lastResult != null) {
            val res = s.lastResult
            if (res is CalcValue.Real) {
                val d = res.doubleValue
                val rounded = d.roundToLong()
                if (abs(d - rounded) < 1e-9 && rounded in 2L..9_999_999_999L) {
                    val toggled = if (s.resultDisplayMode == ResultDisplayMode.PRIME_FACTORS)
                        ResultDisplayMode.STANDARD else ResultDisplayMode.PRIME_FACTORS
                    _state.update { it.copy(resultDisplayMode = toggled) }
                }
            }
            return
        }

        // ° ' " toggle on result (when justEvaluated)
        if (key == KeyId.DMS && !isShift && !isAlpha && s.justEvaluated && s.lastResult is CalcValue.Real) {
            val toggled = if (s.resultDisplayMode == ResultDisplayMode.DMS)
                ResultDisplayMode.DECIMAL else ResultDisplayMode.DMS
            _state.update { it.copy(resultDisplayMode = toggled) }
            return
        }

        // ENG / SHIFT+ENG (←) on result (in Calculate mode)
        if (key == KeyId.ENG && !isAlpha && s.justEvaluated && s.lastResult != null && !(s.mode == CalcMode.COMPLEX && !isShift)) {
            val delta = if (isShift) 1 else -1
            _state.update {
                it.copy(
                    resultDisplayMode = ResultDisplayMode.ENGINEERING,
                    engShiftSteps = it.engShiftSteps + delta
                )
            }
            return
        }

        // M+ / M- (evaluates & adds/subtracts to M)
        if (key == KeyId.MPLUS && !isAlpha) {
            val evaluated = if (s.document.isEmpty) s.lastResult else tryEvaluateCurrent(s.document, forceDecimal = false)
            if (evaluated != null) {
                val curM = variables.getDouble("M")
                val delta = when (evaluated) {
                    is CalcValue.Real -> evaluated.doubleValue
                    is CalcValue.Complex -> evaluated.re
                    else -> 0.0
                }
                val newM = if (isShift) curM - delta else curM + delta
                variables.set("M", CalcValue.Real(ExactReal.Approx(newM)))
                _state.update {
                    it.copy(
                        hasMemoryM = variables.hasNonZeroM(),
                        statusToast = if (isShift) "M−" else "M+"
                    )
                }
            }
            return
        }

        // EQUALS (= or SHIFT ≈)
        if (key == KeyId.EQUALS) {
            if (s.document.isEmpty) return
            val valResult = tryEvaluateCurrent(s.document, forceDecimal = isShift) ?: return
            val prevAns = variables.get("Ans")
            variables.set("PreAns", prevAns)
            variables.set("Ans", valResult)
            val dispMode = if (isShift || !s.settings.ioFormat.isMathOutput) {
                ResultDisplayMode.DECIMAL
            } else {
                ResultDisplayMode.STANDARD
            }
            val newHist = (s.history + HistoryItem(s.document, valResult, dispMode)).takeLast(30)
            _state.update {
                it.copy(
                    lastResult = valResult,
                    resultDisplayMode = dispMode,
                    engShiftSteps = 0,
                    justEvaluated = true,
                    history = newHist,
                    historyIndex = -1
                )
            }
            return
        }

        // Insert symbol or 2D template into document
        insertStandardInput(key, isShift, isAlpha)
    }

    private fun insertStandardInput(key: KeyId, isShift: Boolean, isAlpha: Boolean) {
        val s = _state.value
        val isContinueOp = !isShift && !isAlpha && key in setOf(KeyId.PLUS, KeyId.MINUS, KeyId.MUL, KeyId.DIV, KeyId.X2, KeyId.XPOW, KeyId.XINV)
        val baseDoc = if (s.justEvaluated) {
            if (isContinueOp) MathDocument().insertSym("Ans") else MathDocument()
        } else {
            s.document
        }
        pushUndo(s.document)

        var doc = baseDoc
        var handled = true

        when {
            // ALPHA characters & variables
            isAlpha -> when (key) {
                KeyId.NEG -> doc = doc.insertSym("A")
                KeyId.DMS -> doc = doc.insertSym("B")
                KeyId.XINV -> doc = doc.insertSym("C")
                KeyId.SIN -> doc = doc.insertSym("D")
                KeyId.COS -> doc = doc.insertSym("E")
                KeyId.TAN -> doc = doc.insertSym("F")
                KeyId.RPAREN -> doc = doc.insertSym("x")
                KeyId.SD -> doc = doc.insertSym("y")
                KeyId.MPLUS -> doc = doc.insertSym("M")
                KeyId.CALC -> doc = doc.insertSym("=")
                KeyId.INTEGRAL -> doc = doc.insertSym(":")
                KeyId.EXP10 -> doc = doc.insertSym("e")
                KeyId.ANS -> doc = doc.insertSym("PreAns")
                KeyId.DOT -> doc = doc.insertSym("RanInt#(", "RanInt#(")
                else -> handled = false
            }

            // SHIFT secondary functions
            isShift -> when (key) {
                KeyId.INTEGRAL -> doc = doc.insertTemplate(MathNode.Derivative(), enterSlot = 0)
                KeyId.VAR_X -> doc = doc.insertTemplate(MathNode.Summation(), enterSlot = 0)
                KeyId.FRAC -> doc = doc.insertTemplate(MathNode.MixedFraction(), enterSlot = 0)
                KeyId.SQRT -> doc = doc.insertSym("³√(", "cbrt(")
                KeyId.X2 -> doc = doc.insertSym("³")
                KeyId.XPOW -> doc = doc.insertTemplate(MathNode.NthRoot(), enterSlot = 0)
                KeyId.LOG_BASE -> doc = doc.insertSym("10", "10").insertTemplate(MathNode.Power(), enterSlot = 0)
                KeyId.LN -> doc = doc.insertSym("e", "e").insertTemplate(MathNode.Power(), enterSlot = 0)
                KeyId.NEG -> doc = doc.insertSym("∠")
                KeyId.XINV -> doc = doc.insertSym("!")
                KeyId.SIN -> doc = doc.insertSym("sin⁻¹(", "asin(")
                KeyId.COS -> doc = doc.insertSym("cos⁻¹(", "acos(")
                KeyId.TAN -> doc = doc.insertSym("tan⁻¹(", "atan(")
                KeyId.LPAREN -> doc = doc.insertTemplate(MathNode.AbsBox(), enterSlot = 0)
                KeyId.RPAREN -> doc = doc.insertSym(",")
                KeyId.D6 -> doc = doc.insertSym("÷R")
                KeyId.MUL -> doc = doc.insertSym("P", "nPr")
                KeyId.DIV -> doc = doc.insertSym("C", "nCr")
                KeyId.PLUS -> doc = doc.insertSym("Pol(")
                KeyId.MINUS -> doc = doc.insertSym("Rec(")
                KeyId.D0 -> doc = doc.insertSym("Rnd(")
                KeyId.DOT -> doc = doc.insertSym("Ran#")
                KeyId.EXP10 -> doc = doc.insertSym("π")
                KeyId.ANS -> doc = doc.insertSym("%")
                else -> handled = false
            }

            // Primary keys
            else -> when (key) {
                KeyId.INTEGRAL -> doc = doc.insertTemplate(MathNode.Integral(), enterSlot = 0)
                KeyId.VAR_X -> doc = doc.insertSym("x")
                KeyId.FRAC -> doc = doc.insertSmartFraction()
                KeyId.SQRT -> doc = doc.insertTemplate(MathNode.Sqrt(), enterSlot = 0)
                KeyId.X2 -> doc = doc.insertSym("²")
                KeyId.XPOW -> doc = doc.insertTemplate(MathNode.Power(), enterSlot = 0)
                KeyId.LOG_BASE -> doc = doc.insertTemplate(MathNode.LogBase(), enterSlot = 0)
                KeyId.LN -> doc = doc.insertSym("ln(")
                KeyId.NEG -> doc = doc.insertSym("−", "-")
                KeyId.DMS -> doc = doc.insertSym("°")
                KeyId.XINV -> doc = doc.insertSym("⁻¹")
                KeyId.SIN -> doc = doc.insertSym("sin(")
                KeyId.COS -> doc = doc.insertSym("cos(")
                KeyId.TAN -> doc = doc.insertSym("tan(")
                KeyId.ENG -> {
                    if (s.mode == CalcMode.COMPLEX) doc = doc.insertSym("i")
                    else handled = false
                }
                KeyId.LPAREN -> doc = doc.insertSym("(")
                KeyId.RPAREN -> doc = doc.insertSym(")")
                KeyId.D0 -> doc = doc.insertSym("0")
                KeyId.D1 -> doc = doc.insertSym("1")
                KeyId.D2 -> doc = doc.insertSym("2")
                KeyId.D3 -> doc = doc.insertSym("3")
                KeyId.D4 -> doc = doc.insertSym("4")
                KeyId.D5 -> doc = doc.insertSym("5")
                KeyId.D6 -> doc = doc.insertSym("6")
                KeyId.D7 -> doc = doc.insertSym("7")
                KeyId.D8 -> doc = doc.insertSym("8")
                KeyId.D9 -> doc = doc.insertSym("9")
                KeyId.DOT -> doc = doc.insertSym(".")
                KeyId.PLUS -> doc = doc.insertSym("+")
                KeyId.MINUS -> doc = doc.insertSym("−", "-")
                KeyId.MUL -> doc = doc.insertSym("×")
                KeyId.DIV -> doc = doc.insertSym("÷")
                KeyId.EXP10 -> doc = doc.insertSym("×10", "×10").insertTemplate(MathNode.Power(), enterSlot = 0)
                KeyId.ANS -> doc = doc.insertSym("Ans")
                else -> handled = false
            }
        }

        if (handled) {
            _state.update { it.copy(document = doc, justEvaluated = false, historyIndex = -1) }
        }
    }

    private fun tryEvaluateCurrent(doc: MathDocument, forceDecimal: Boolean): CalcValue? {
        val s = _state.value
        val evalStr = doc.toEvalString()
        val evaluator = MathEvaluator(s.settings, variables, complexMode = (s.mode == CalcMode.COMPLEX))
        return try {
            val res = evaluator.evaluate(evalStr)
            if (forceDecimal && res is CalcValue.Real) {
                CalcValue.Real(ExactReal.Approx(res.doubleValue))
            } else res
        } catch (e: Exception) {
            _state.update { it.copy(overlay = LcdOverlay.ErrorScreen(e.message ?: "Math ERROR")) }
            null
        }
    }

    private fun storeIntoVariable(varName: String) {
        val s = _state.value
        val value = if (s.document.isEmpty) {
            s.lastResult ?: variables.get("Ans")
        } else {
            tryEvaluateCurrent(s.document, forceDecimal = false) ?: return
        }
        variables.set(varName, value)
        variables.set("Ans", value)
        _state.update {
            it.copy(
                stoActive = false,
                lastResult = value,
                justEvaluated = true,
                hasMemoryM = variables.hasNonZeroM(),
                statusToast = "Ans → $varName"
            )
        }
    }

    // =========================================================================
    // CALC & SOLVE INTERACTIVE PROMPTS
    // =========================================================================
    private fun startCalcPrompt() {
        val s = _state.value
        if (s.document.isEmpty) return
        val evaluator = MathEvaluator(s.settings, variables, complexMode = s.mode == CalcMode.COMPLEX)
        val vars = evaluator.extractVariables(s.document.toEvalString())
        if (vars.isEmpty()) {
            onKeyPress(KeyId.EQUALS)
            return
        }
        val firstVal = CasioFormatter.formatDouble(variables.getDouble(vars.first()), s.settings)
        _state.update {
            it.copy(overlay = LcdOverlay.CalcPrompt(s.document, vars, 0, firstVal))
        }
    }

    private fun handleCalcPromptKey(key: KeyId, ov: LcdOverlay.CalcPrompt) {
        when (key) {
            KeyId.AC -> _state.update { it.copy(overlay = LcdOverlay.None) }
            KeyId.DEL -> _state.update { it.copy(overlay = ov.copy(inputBuffer = ov.inputBuffer.dropLast(1))) }
            KeyId.EQUALS -> {
                val varName = ov.varNames[ov.currentIdx]
                val num = parseNumericInput(ov.inputBuffer) ?: 0.0
                variables.set(varName, CalcValue.Real(ExactReal.Approx(num)))
                if (ov.currentIdx + 1 < ov.varNames.size) {
                    val nextVar = ov.varNames[ov.currentIdx + 1]
                    val nextDefault = CasioFormatter.formatDouble(variables.getDouble(nextVar), _state.value.settings)
                    _state.update {
                        it.copy(overlay = ov.copy(currentIdx = ov.currentIdx + 1, inputBuffer = nextDefault))
                    }
                } else {
                    _state.update { it.copy(overlay = LcdOverlay.None, document = ov.exprDoc) }
                    val res = tryEvaluateCurrent(ov.exprDoc, forceDecimal = false)
                    if (res != null) {
                        variables.set("Ans", res)
                        _state.update { it.copy(lastResult = res, justEvaluated = true) }
                    }
                }
            }
            else -> {
                val ch = keyToSimpleNumChar(key)
                if (ch != null) _state.update { it.copy(overlay = ov.copy(inputBuffer = ov.inputBuffer + ch)) }
            }
        }
    }

    private fun startSolvePrompt() {
        val s = _state.value
        if (s.document.isEmpty) return
        val evaluator = MathEvaluator(s.settings, variables, complexMode = false)
        val vars = evaluator.extractVariables(s.document.toEvalString()).ifEmpty { listOf("x") }
        val initIdx = vars.indexOf("x").coerceAtLeast(0)
        _state.update {
            it.copy(overlay = LcdOverlay.SolvePrompt(s.document, vars, initIdx, "0"))
        }
    }

    private fun handleSolvePromptKey(key: KeyId, ov: LcdOverlay.SolvePrompt) {
        if (ov.resultValue != null) {
            if (key == KeyId.AC || key == KeyId.EQUALS) {
                _state.update { it.copy(overlay = LcdOverlay.None) }
            }
            return
        }
        when (key) {
            KeyId.AC -> _state.update { it.copy(overlay = LcdOverlay.None) }
            KeyId.UP -> {
                val idx = (ov.selectedVarIdx - 1 + ov.varNames.size) % ov.varNames.size
                _state.update { it.copy(overlay = ov.copy(selectedVarIdx = idx)) }
            }
            KeyId.DOWN -> {
                val idx = (ov.selectedVarIdx + 1) % ov.varNames.size
                _state.update { it.copy(overlay = ov.copy(selectedVarIdx = idx)) }
            }
            KeyId.DEL -> _state.update { it.copy(overlay = ov.copy(inputBuffer = ov.inputBuffer.dropLast(1))) }
            KeyId.EQUALS -> {
                val targetVar = ov.varNames[ov.selectedVarIdx]
                val guess = parseNumericInput(ov.inputBuffer) ?: 0.0
                val s = _state.value
                val evaluator = MathEvaluator(s.settings, variables, complexMode = false)
                try {
                    val sol = evaluator.solveEquation(ov.exprDoc.toEvalString(), targetVar, guess)
                    variables.set(targetVar, CalcValue.Real(ExactReal.Approx(sol.root)))
                    variables.set("Ans", CalcValue.Real(ExactReal.Approx(sol.root)))
                    _state.update {
                        it.copy(
                            overlay = ov.copy(
                                resultVar = targetVar,
                                resultValue = CasioFormatter.formatDouble(sol.root, s.settings),
                                residualLR = CasioFormatter.formatDouble(sol.residual, s.settings)
                            )
                        )
                    }
                } catch (e: Exception) {
                    _state.update { it.copy(overlay = LcdOverlay.ErrorScreen(e.message ?: "Can't Solve")) }
                }
            }
            else -> {
                val ch = keyToSimpleNumChar(key)
                if (ch != null) _state.update { it.copy(overlay = ov.copy(inputBuffer = ov.inputBuffer + ch)) }
            }
        }
    }

    // =========================================================================
    // MODE 3: BASE-N (基数)
    // =========================================================================
    private fun handleBaseNKey(key: KeyId, isShift: Boolean, isAlpha: Boolean, ws: ModeWorkspace.BaseN) {
        if (key == KeyId.OPTN) {
            openBaseNOptnMenu()
            return
        }
        // Base switches on x²(DEC), x^□(HEX), log(BIN), ln(OCT)
        val newBase = when (key) {
            KeyId.X2 -> NumberBase.DEC
            KeyId.XPOW -> NumberBase.HEX
            KeyId.LOG_BASE -> NumberBase.BIN
            KeyId.LN -> NumberBase.OCT
            else -> null
        }
        if (newBase != null && !isShift && !isAlpha) {
            _state.update { it.copy(workspace = ws.copy(base = newBase)) }
            return
        }

        when (key) {
            KeyId.AC -> _state.update { it.copy(workspace = ws.copy(expression = "", lastValue = 0, hasResult = false)) }
            KeyId.DEL -> _state.update { it.copy(workspace = ws.copy(expression = ws.expression.dropLast(1), hasResult = false)) }
            KeyId.EQUALS -> {
                try {
                    val v = baseNEngine.evaluate(ws.expression, ws.base)
                    _state.update { it.copy(workspace = ws.copy(lastValue = v, hasResult = true)) }
                } catch (e: Exception) {
                    _state.update { it.copy(overlay = LcdOverlay.ErrorScreen(e.message ?: "Syntax ERROR")) }
                }
            }
            else -> {
                val sym = when (key) {
                    KeyId.D0 -> "0"; KeyId.D1 -> "1"; KeyId.D2 -> "2"; KeyId.D3 -> "3"
                    KeyId.D4 -> "4"; KeyId.D5 -> "5"; KeyId.D6 -> "6"; KeyId.D7 -> "7"
                    KeyId.D8 -> "8"; KeyId.D9 -> "9"
                    KeyId.NEG -> if (ws.base == NumberBase.HEX) "A" else "−"
                    KeyId.DMS -> if (ws.base == NumberBase.HEX) "B" else null
                    KeyId.XINV -> if (ws.base == NumberBase.HEX) "C" else null
                    KeyId.SIN -> if (ws.base == NumberBase.HEX) "D" else null
                    KeyId.COS -> if (ws.base == NumberBase.HEX) "E" else null
                    KeyId.TAN -> if (ws.base == NumberBase.HEX) "F" else null
                    KeyId.PLUS -> "+"; KeyId.MINUS -> "−"; KeyId.MUL -> "×"; KeyId.DIV -> "÷"
                    KeyId.LPAREN -> "("; KeyId.RPAREN -> ")"
                    else -> null
                }
                if (sym != null) {
                    val startExpr = if (ws.hasResult) {
                        if (sym in setOf("+", "−", "×", "÷")) baseNEngine.format(ws.lastValue, ws.base).replace(" ", "") else ""
                    } else ws.expression
                    _state.update { it.copy(workspace = ws.copy(expression = startExpr + sym, hasResult = false)) }
                }
            }
        }
    }

    // =========================================================================
    // MODE 4: MATRIX (矩阵)
    // =========================================================================
    private fun handleMatrixKey(key: KeyId, isShift: Boolean, isAlpha: Boolean, ws: ModeWorkspace.MatrixMode) {
        if (key == KeyId.OPTN) {
            openMatrixOptnMenu()
            return
        }
        when (ws.subScreen) {
            ModeWorkspace.MatrixMode.SubScreen.PICK_DIM_ROWS -> {
                val d = keyToDigit(key)?.toIntOrNull()
                if (d != null && d in 1..4) {
                    _state.update { it.copy(workspace = ws.copy(rows = d, subScreen = ModeWorkspace.MatrixMode.SubScreen.PICK_DIM_COLS)) }
                } else if (key == KeyId.AC) {
                    _state.update { it.copy(workspace = ws.copy(subScreen = ModeWorkspace.MatrixMode.SubScreen.CALC)) }
                }
            }
            ModeWorkspace.MatrixMode.SubScreen.PICK_DIM_COLS -> {
                val d = keyToDigit(key)?.toIntOrNull()
                if (d != null && d in 1..4) {
                    matrixStore.set(ws.editingName, MatrixData.zeros(ws.rows, d))
                    _state.update {
                        it.copy(
                            workspace = ws.copy(
                                cols = d, cursorRow = 0, cursorCol = 0, cellInput = "",
                                subScreen = ModeWorkspace.MatrixMode.SubScreen.EDIT_GRID
                            )
                        )
                    }
                } else if (key == KeyId.AC) {
                    _state.update { it.copy(workspace = ws.copy(subScreen = ModeWorkspace.MatrixMode.SubScreen.CALC)) }
                }
            }
            ModeWorkspace.MatrixMode.SubScreen.EDIT_GRID -> {
                val mat = matrixStore.matrices[ws.editingName] ?: MatrixData.zeros(ws.rows, ws.cols)
                when (key) {
                    KeyId.AC -> _state.update { it.copy(workspace = ws.copy(subScreen = ModeWorkspace.MatrixMode.SubScreen.CALC, cellInput = "")) }
                    KeyId.DEL -> _state.update { it.copy(workspace = ws.copy(cellInput = ws.cellInput.dropLast(1))) }
                    KeyId.UP -> _state.update { it.copy(workspace = ws.copy(cursorRow = (ws.cursorRow - 1 + mat.rows) % mat.rows, cellInput = "")) }
                    KeyId.DOWN -> _state.update { it.copy(workspace = ws.copy(cursorRow = (ws.cursorRow + 1) % mat.rows, cellInput = "")) }
                    KeyId.LEFT -> _state.update { it.copy(workspace = ws.copy(cursorCol = (ws.cursorCol - 1 + mat.cols) % mat.cols, cellInput = "")) }
                    KeyId.RIGHT -> _state.update { it.copy(workspace = ws.copy(cursorCol = (ws.cursorCol + 1) % mat.cols, cellInput = "")) }
                    KeyId.EQUALS -> {
                        val v = if (ws.cellInput.isNotEmpty()) parseNumericInput(ws.cellInput) ?: 0.0 else mat[ws.cursorRow, ws.cursorCol]
                        matrixStore.set(ws.editingName, mat.withCell(ws.cursorRow, ws.cursorCol, v))
                        val nextFlat = (ws.cursorRow * mat.cols + ws.cursorCol + 1) % (mat.rows * mat.cols)
                        _state.update {
                            it.copy(
                                workspace = ws.copy(
                                    cursorRow = nextFlat / mat.cols,
                                    cursorCol = nextFlat % mat.cols,
                                    cellInput = ""
                                )
                            )
                        }
                    }
                    else -> {
                        val ch = keyToSimpleNumChar(key)
                        if (ch != null) _state.update { it.copy(workspace = ws.copy(cellInput = ws.cellInput + ch)) }
                    }
                }
            }
            ModeWorkspace.MatrixMode.SubScreen.CALC -> {
                when (key) {
                    KeyId.AC -> _state.update { it.copy(workspace = ws.copy(calcExpr = "", resultScalar = null, resultMatrix = null)) }
                    KeyId.DEL -> _state.update { it.copy(workspace = ws.copy(calcExpr = ws.calcExpr.dropLast(1))) }
                    KeyId.EQUALS -> {
                        try {
                            val res = MatrixExpressionEvaluator(matrixStore).evaluate(ws.calcExpr)
                            when (res) {
                                is MatrixEvalResult.Mat -> _state.update {
                                    it.copy(
                                        workspace = ws.copy(
                                            resultMatrix = res.matrix,
                                            resultScalar = null,
                                            cursorRow = 0,
                                            cursorCol = 0,
                                            subScreen = ModeWorkspace.MatrixMode.SubScreen.RESULT_VIEW
                                        )
                                    )
                                }
                                is MatrixEvalResult.Scalar -> _state.update {
                                    it.copy(workspace = ws.copy(resultScalar = res.value, resultMatrix = null))
                                }
                            }
                        } catch (e: Exception) {
                            _state.update { it.copy(overlay = LcdOverlay.ErrorScreen(e.message ?: "Dimension ERROR")) }
                        }
                    }
                    else -> {
                        val sym = when {
                            isShift && key == KeyId.X2 -> "³"
                            key == KeyId.X2 -> "²"
                            key == KeyId.XINV -> "⁻¹"
                            key == KeyId.PLUS -> "+"
                            key == KeyId.MINUS || key == KeyId.NEG -> "−"
                            key == KeyId.MUL -> "×"
                            key == KeyId.DIV -> "÷"
                            key == KeyId.LPAREN -> "("
                            key == KeyId.RPAREN -> ")"
                            else -> keyToSimpleNumChar(key)
                        }
                        if (sym != null) _state.update { it.copy(workspace = ws.copy(calcExpr = ws.calcExpr + sym)) }
                    }
                }
            }
            ModeWorkspace.MatrixMode.SubScreen.RESULT_VIEW -> {
                val mat = ws.resultMatrix ?: MatrixData.identity(2)
                when (key) {
                    KeyId.AC -> _state.update { it.copy(workspace = ws.copy(subScreen = ModeWorkspace.MatrixMode.SubScreen.CALC)) }
                    KeyId.UP -> _state.update { it.copy(workspace = ws.copy(cursorRow = (ws.cursorRow - 1 + mat.rows) % mat.rows)) }
                    KeyId.DOWN -> _state.update { it.copy(workspace = ws.copy(cursorRow = (ws.cursorRow + 1) % mat.rows)) }
                    KeyId.LEFT -> _state.update { it.copy(workspace = ws.copy(cursorCol = (ws.cursorCol - 1 + mat.cols) % mat.cols)) }
                    KeyId.RIGHT -> _state.update { it.copy(workspace = ws.copy(cursorCol = (ws.cursorCol + 1) % mat.cols)) }
                    else -> {}
                }
            }
        }
    }

    // =========================================================================
    // MODE 5: VECTOR (向量)
    // =========================================================================
    private fun handleVectorKey(key: KeyId, isShift: Boolean, isAlpha: Boolean, ws: ModeWorkspace.VectorMode) {
        if (key == KeyId.OPTN) {
            openVectorOptnMenu()
            return
        }
        when (ws.subScreen) {
            ModeWorkspace.VectorMode.SubScreen.PICK_DIM -> {
                val d = keyToDigit(key)?.toIntOrNull()
                if (d == 2 || d == 3) {
                    vectorStore.set(ws.editingName, VectorData.zeros(d))
                    _state.update {
                        it.copy(
                            workspace = ws.copy(
                                dim = d, cursorIdx = 0, cellInput = "",
                                subScreen = ModeWorkspace.VectorMode.SubScreen.EDIT_VEC
                            )
                        )
                    }
                } else if (key == KeyId.AC) {
                    _state.update { it.copy(workspace = ws.copy(subScreen = ModeWorkspace.VectorMode.SubScreen.CALC)) }
                }
            }
            ModeWorkspace.VectorMode.SubScreen.EDIT_VEC -> {
                val vec = vectorStore.vectors[ws.editingName] ?: VectorData.zeros(ws.dim)
                when (key) {
                    KeyId.AC -> _state.update { it.copy(workspace = ws.copy(subScreen = ModeWorkspace.VectorMode.SubScreen.CALC, cellInput = "")) }
                    KeyId.DEL -> _state.update { it.copy(workspace = ws.copy(cellInput = ws.cellInput.dropLast(1))) }
                    KeyId.LEFT, KeyId.UP -> _state.update { it.copy(workspace = ws.copy(cursorIdx = (ws.cursorIdx - 1 + vec.dim) % vec.dim, cellInput = "")) }
                    KeyId.RIGHT, KeyId.DOWN -> _state.update { it.copy(workspace = ws.copy(cursorIdx = (ws.cursorIdx + 1) % vec.dim, cellInput = "")) }
                    KeyId.EQUALS -> {
                        val v = if (ws.cellInput.isNotEmpty()) parseNumericInput(ws.cellInput) ?: 0.0 else vec.components[ws.cursorIdx]
                        vectorStore.set(ws.editingName, vec.withComponent(ws.cursorIdx, v))
                        _state.update { it.copy(workspace = ws.copy(cursorIdx = (ws.cursorIdx + 1) % vec.dim, cellInput = "")) }
                    }
                    else -> {
                        val ch = keyToSimpleNumChar(key)
                        if (ch != null) _state.update { it.copy(workspace = ws.copy(cellInput = ws.cellInput + ch)) }
                    }
                }
            }
            ModeWorkspace.VectorMode.SubScreen.CALC -> {
                when (key) {
                    KeyId.AC -> _state.update { it.copy(workspace = ws.copy(calcExpr = "", resultScalar = null, resultVector = null)) }
                    KeyId.DEL -> _state.update { it.copy(workspace = ws.copy(calcExpr = ws.calcExpr.dropLast(1))) }
                    KeyId.EQUALS -> {
                        try {
                            val res = VectorExpressionEvaluator(vectorStore, _state.value.settings.angleUnit).evaluate(ws.calcExpr)
                            when (res) {
                                is VectorEvalResult.Vec -> _state.update {
                                    it.copy(
                                        workspace = ws.copy(
                                            resultVector = res.vector, resultScalar = null,
                                            subScreen = ModeWorkspace.VectorMode.SubScreen.RESULT_VIEW
                                        )
                                    )
                                }
                                is VectorEvalResult.Scalar -> _state.update {
                                    it.copy(workspace = ws.copy(resultScalar = res.value, resultVector = null))
                                }
                            }
                        } catch (e: Exception) {
                            _state.update { it.copy(overlay = LcdOverlay.ErrorScreen(e.message ?: "Dimension ERROR")) }
                        }
                    }
                    else -> {
                        val sym = when {
                            isShift && key == KeyId.LPAREN -> "Abs("
                            isShift && key == KeyId.RPAREN -> ","
                            key == KeyId.PLUS -> "+"
                            key == KeyId.MINUS || key == KeyId.NEG -> "−"
                            key == KeyId.MUL -> "×"
                            key == KeyId.DIV -> "÷"
                            key == KeyId.LPAREN -> "("
                            key == KeyId.RPAREN -> ")"
                            else -> keyToSimpleNumChar(key)
                        }
                        if (sym != null) _state.update { it.copy(workspace = ws.copy(calcExpr = ws.calcExpr + sym)) }
                    }
                }
            }
            ModeWorkspace.VectorMode.SubScreen.RESULT_VIEW -> {
                if (key == KeyId.AC || key == KeyId.EQUALS) {
                    _state.update { it.copy(workspace = ws.copy(subScreen = ModeWorkspace.VectorMode.SubScreen.CALC)) }
                }
            }
        }
    }

    // =========================================================================
    // MODE 6: STATISTICS (统计)
    // =========================================================================
    private fun handleStatKey(key: KeyId, isShift: Boolean, isAlpha: Boolean, ws: ModeWorkspace.StatMode) {
        if (key == KeyId.OPTN) {
            openStatOptnMenu(ws)
            return
        }
        when (ws.subScreen) {
            ModeWorkspace.StatMode.SubScreen.SELECT_TYPE -> {
                val d = keyToDigit(key)?.toIntOrNull()
                val chosen = StatType.entries.firstOrNull { it.number == d }
                if (chosen != null) {
                    _state.update {
                        it.copy(
                            workspace = ModeWorkspace.StatMode(
                                subScreen = ModeWorkspace.StatMode.SubScreen.EDIT_TABLE,
                                statType = chosen,
                                rows = listOf(StatRow(0.0, 0.0, 1.0))
                            )
                        )
                    }
                }
            }
            ModeWorkspace.StatMode.SubScreen.EDIT_TABLE -> {
                val maxCol = when {
                    _state.value.settings.statFrequency -> 2
                    ws.statType.isTwoVar -> 1
                    else -> 0
                }
                when (key) {
                    KeyId.DEL -> {
                        if (ws.cellInput.isNotEmpty()) {
                            _state.update { it.copy(workspace = ws.copy(cellInput = ws.cellInput.dropLast(1))) }
                        } else if (ws.rows.size > 1) {
                            val updated = ws.rows.toMutableList().apply { removeAt(ws.cursorRow) }
                            _state.update {
                                it.copy(workspace = ws.copy(rows = updated, cursorRow = ws.cursorRow.coerceAtMost(updated.lastIndex)))
                            }
                        }
                    }
                    KeyId.UP -> _state.update { it.copy(workspace = ws.copy(cursorRow = (ws.cursorRow - 1).coerceAtLeast(0), cellInput = "")) }
                    KeyId.DOWN -> _state.update { it.copy(workspace = ws.copy(cursorRow = (ws.cursorRow + 1).coerceAtMost(ws.rows.lastIndex), cellInput = "")) }
                    KeyId.LEFT -> _state.update {
                        val prevCol = if (ws.cursorCol == 2 && !ws.statType.isTwoVar) 0 else (ws.cursorCol - 1).coerceAtLeast(0)
                        it.copy(workspace = ws.copy(cursorCol = prevCol, cellInput = ""))
                    }
                    KeyId.RIGHT -> _state.update {
                        val nextCol = if (ws.cursorCol == 0 && !ws.statType.isTwoVar && _state.value.settings.statFrequency) 2
                        else (ws.cursorCol + 1).coerceAtMost(maxCol)
                        it.copy(workspace = ws.copy(cursorCol = nextCol, cellInput = ""))
                    }
                    KeyId.EQUALS -> {
                        val v = if (ws.cellInput.isNotEmpty()) parseNumericInput(ws.cellInput) ?: 0.0 else when (ws.cursorCol) {
                            0 -> ws.rows[ws.cursorRow].x
                            1 -> ws.rows[ws.cursorRow].y
                            else -> ws.rows[ws.cursorRow].freq
                        }
                        val updated = ws.rows.toMutableList()
                        val cur = updated[ws.cursorRow]
                        updated[ws.cursorRow] = when (ws.cursorCol) {
                            0 -> cur.copy(x = v)
                            1 -> cur.copy(y = v)
                            else -> cur.copy(freq = v)
                        }
                        val nextRow = ws.cursorRow + 1
                        if (nextRow >= updated.size && updated.size < 80) {
                            updated.add(StatRow(0.0, 0.0, 1.0))
                        }
                        _state.update {
                            it.copy(workspace = ws.copy(rows = updated, cursorRow = nextRow.coerceAtMost(updated.lastIndex), cellInput = ""))
                        }
                    }
                    KeyId.AC -> computeAndShowStatSummary(ws)
                    else -> {
                        val ch = keyToSimpleNumChar(key)
                        if (ch != null) _state.update { it.copy(workspace = ws.copy(cellInput = ws.cellInput + ch)) }
                    }
                }
            }
            ModeWorkspace.StatMode.SubScreen.SUMMARY -> {
                when (key) {
                    KeyId.UP -> _state.update { it.copy(workspace = ws.copy(summaryScroll = (ws.summaryScroll - 1).coerceAtLeast(0))) }
                    KeyId.DOWN -> _state.update { it.copy(workspace = ws.copy(summaryScroll = (ws.summaryScroll + 1).coerceAtMost((ws.summaryLines.size - 1).coerceAtLeast(0)))) }
                    KeyId.AC -> _state.update { it.copy(workspace = ws.copy(subScreen = ModeWorkspace.StatMode.SubScreen.EDIT_TABLE)) }
                    else -> {}
                }
            }
        }
    }

    private fun computeAndShowStatSummary(ws: ModeWorkspace.StatMode) {
        val settings = _state.value.settings
        val validRows = if (ws.rows.size > 1 && ws.rows.last().x == 0.0 && ws.rows.last().y == 0.0 && ws.cellInput.isEmpty()) {
            ws.rows.dropLast(1)
        } else ws.rows
        val fmt: (Double) -> String = { CasioFormatter.formatDouble(it, settings) }
        try {
            val lines = if (!ws.statType.isTwoVar) {
                val s = StatisticsEngine.computeOneVar(validRows, settings.statFrequency)
                listOf(
                    "x̄" to fmt(s.meanX),
                    "Σx" to fmt(s.sumX),
                    "Σx²" to fmt(s.sumX2),
                    "σ²x" to fmt(s.popVarX),
                    "σx" to fmt(s.popStdX),
                    "s²x" to fmt(s.sampleVarX),
                    "sx" to fmt(s.sampleStdX),
                    "n" to fmt(s.n),
                    "min(x)" to fmt(s.minX),
                    "Q1" to fmt(s.q1),
                    "Med" to fmt(s.median),
                    "Q3" to fmt(s.q3),
                    "max(x)" to fmt(s.maxX)
                )
            } else {
                val reg = StatisticsEngine.computeRegression(ws.statType, validRows, settings.statFrequency)
                buildList {
                    add("a" to fmt(reg.a))
                    add("b" to fmt(reg.b))
                    reg.c?.let { add("c" to fmt(it)) }
                    reg.r?.let { add("r" to fmt(it)) }
                    reg.r2?.let { add("r²" to fmt(it)) }
                    add("x̄" to fmt(reg.meanX))
                    add("ȳ" to fmt(reg.meanY))
                    add("Σx" to fmt(reg.sumX))
                    add("Σy" to fmt(reg.sumY))
                    add("Σxy" to fmt(reg.sumXY))
                }
            }
            _state.update {
                it.copy(
                    workspace = ws.copy(
                        subScreen = ModeWorkspace.StatMode.SubScreen.SUMMARY,
                        summaryLines = lines,
                        summaryScroll = 0
                    )
                )
            }
        } catch (e: Exception) {
            _state.update { it.copy(overlay = LcdOverlay.ErrorScreen(e.message ?: "Math ERROR")) }
        }
    }

    // =========================================================================
    // MODE 7: TABLE (表格)
    // =========================================================================
    private fun handleTableKey(key: KeyId, isShift: Boolean, isAlpha: Boolean, ws: ModeWorkspace.TableMode) {
        when (ws.subScreen) {
            ModeWorkspace.TableMode.SubScreen.EDIT_FX, ModeWorkspace.TableMode.SubScreen.EDIT_GX -> {
                val isFx = ws.subScreen == ModeWorkspace.TableMode.SubScreen.EDIT_FX
                val curDoc = if (isFx) ws.fDoc else ws.gDoc
                when (key) {
                    KeyId.AC -> _state.update {
                        it.copy(workspace = if (isFx) ws.copy(fDoc = MathDocument()) else ws.copy(gDoc = MathDocument()))
                    }
                    KeyId.DEL -> _state.update {
                        val updated = curDoc.backspace()
                        it.copy(workspace = if (isFx) ws.copy(fDoc = updated) else ws.copy(gDoc = updated))
                    }
                    KeyId.LEFT -> _state.update {
                        val updated = curDoc.moveLeft()
                        it.copy(workspace = if (isFx) ws.copy(fDoc = updated) else ws.copy(gDoc = updated))
                    }
                    KeyId.RIGHT -> _state.update {
                        val updated = curDoc.moveRight()
                        it.copy(workspace = if (isFx) ws.copy(fDoc = updated) else ws.copy(gDoc = updated))
                    }
                    KeyId.EQUALS -> {
                        if (isFx && _state.value.settings.tableTwoFunctions) {
                            _state.update { it.copy(workspace = ws.copy(subScreen = ModeWorkspace.TableMode.SubScreen.EDIT_GX)) }
                        } else {
                            _state.update {
                                it.copy(workspace = ws.copy(subScreen = ModeWorkspace.TableMode.SubScreen.RANGE, rangeField = 0, rangeInput = ""))
                            }
                        }
                    }
                    else -> {
                        // Reuse Standard AST insertion on curDoc
                        val temp = editMathDocWithKey(curDoc, key, isShift, isAlpha)
                        if (temp != null) {
                            _state.update { it.copy(workspace = if (isFx) ws.copy(fDoc = temp) else ws.copy(gDoc = temp)) }
                        }
                    }
                }
            }
            ModeWorkspace.TableMode.SubScreen.RANGE -> {
                when (key) {
                    KeyId.AC -> _state.update { it.copy(workspace = ws.copy(subScreen = ModeWorkspace.TableMode.SubScreen.EDIT_FX)) }
                    KeyId.DEL -> _state.update { it.copy(workspace = ws.copy(rangeInput = ws.rangeInput.dropLast(1))) }
                    KeyId.UP -> _state.update { it.copy(workspace = ws.copy(rangeField = (ws.rangeField + 2) % 3, rangeInput = "")) }
                    KeyId.DOWN -> _state.update { it.copy(workspace = ws.copy(rangeField = (ws.rangeField + 1) % 3, rangeInput = "")) }
                    KeyId.EQUALS -> {
                        val updated = when (ws.rangeField) {
                            0 -> ws.copy(startStr = ws.rangeInput.ifEmpty { ws.startStr }, rangeField = 1, rangeInput = "")
                            1 -> ws.copy(endStr = ws.rangeInput.ifEmpty { ws.endStr }, rangeField = 2, rangeInput = "")
                            else -> ws.copy(stepStr = ws.rangeInput.ifEmpty { ws.stepStr }, rangeInput = "")
                        }
                        if (ws.rangeField < 2) {
                            _state.update { it.copy(workspace = updated) }
                        } else {
                            try {
                                val start = parseNumericInput(updated.startStr) ?: 1.0
                                val end = parseNumericInput(updated.endStr) ?: 5.0
                                val step = parseNumericInput(updated.stepStr) ?: 1.0
                                val evaluator = MathEvaluator(_state.value.settings, variables, complexMode = false)
                                val rows = EquationInequalityRatioEngine.generateTable(
                                    fExpr = updated.fDoc.toEvalString(),
                                    gExpr = updated.gDoc.toEvalString().takeIf { it.isNotBlank() },
                                    start = start, end = end, step = step, evaluator = evaluator
                                )
                                _state.update {
                                    it.copy(
                                        workspace = updated.copy(
                                            entries = rows, tableScroll = 0,
                                            subScreen = ModeWorkspace.TableMode.SubScreen.RESULTS
                                        )
                                    )
                                }
                            } catch (e: Exception) {
                                _state.update { it.copy(overlay = LcdOverlay.ErrorScreen(e.message ?: "Math ERROR")) }
                            }
                        }
                    }
                    else -> {
                        val ch = keyToSimpleNumChar(key)
                        if (ch != null) _state.update { it.copy(workspace = ws.copy(rangeInput = ws.rangeInput + ch)) }
                    }
                }
            }
            ModeWorkspace.TableMode.SubScreen.RESULTS -> {
                when (key) {
                    KeyId.UP -> _state.update { it.copy(workspace = ws.copy(tableScroll = (ws.tableScroll - 1).coerceAtLeast(0))) }
                    KeyId.DOWN -> _state.update { it.copy(workspace = ws.copy(tableScroll = (ws.tableScroll + 1).coerceAtMost((ws.entries.size - 1).coerceAtLeast(0)))) }
                    KeyId.AC -> _state.update { it.copy(workspace = ws.copy(subScreen = ModeWorkspace.TableMode.SubScreen.EDIT_FX)) }
                    else -> {}
                }
            }
        }
    }

    // =========================================================================
    // MODE 8: EQUATION / FUNCTION (方程/函数)
    // =========================================================================
    private fun handleEquationKey(key: KeyId, isShift: Boolean, isAlpha: Boolean, ws: ModeWorkspace.EquationMode) {
        when (ws.subScreen) {
            ModeWorkspace.EquationMode.SubScreen.SELECT_KIND -> {
                when (key) {
                    KeyId.D1 -> _state.update { it.copy(workspace = ws.copy(isLinear = true, subScreen = ModeWorkspace.EquationMode.SubScreen.SELECT_SIZE)) }
                    KeyId.D2 -> _state.update { it.copy(workspace = ws.copy(isLinear = false, subScreen = ModeWorkspace.EquationMode.SubScreen.SELECT_SIZE)) }
                    else -> {}
                }
            }
            ModeWorkspace.EquationMode.SubScreen.SELECT_SIZE -> {
                val n = keyToDigit(key)?.toIntOrNull()
                if (n != null && n in 2..4) {
                    val total = if (ws.isLinear) n * (n + 1) else n + 1
                    val initCoeffs = List(total) { idx -> if (!ws.isLinear && idx == 0) 1.0 else 0.0 }
                    _state.update {
                        it.copy(
                            workspace = ws.copy(
                                size = n, coeffs = initCoeffs, cursorIdx = 0, cellInput = "",
                                subScreen = ModeWorkspace.EquationMode.SubScreen.EDIT_COEFFS
                            )
                        )
                    }
                } else if (key == KeyId.AC) {
                    _state.update { it.copy(workspace = ws.copy(subScreen = ModeWorkspace.EquationMode.SubScreen.SELECT_KIND)) }
                }
            }
            ModeWorkspace.EquationMode.SubScreen.EDIT_COEFFS -> {
                when (key) {
                    KeyId.AC -> _state.update { it.copy(workspace = ws.copy(subScreen = ModeWorkspace.EquationMode.SubScreen.SELECT_KIND, cellInput = "")) }
                    KeyId.DEL -> _state.update { it.copy(workspace = ws.copy(cellInput = ws.cellInput.dropLast(1))) }
                    KeyId.LEFT -> _state.update { it.copy(workspace = ws.copy(cursorIdx = (ws.cursorIdx - 1 + ws.coeffs.size) % ws.coeffs.size, cellInput = "")) }
                    KeyId.RIGHT -> _state.update { it.copy(workspace = ws.copy(cursorIdx = (ws.cursorIdx + 1) % ws.coeffs.size, cellInput = "")) }
                    KeyId.EQUALS -> {
                        val updated = ws.coeffs.toMutableList()
                        if (ws.cellInput.isNotEmpty()) {
                            updated[ws.cursorIdx] = parseNumericInput(ws.cellInput) ?: 0.0
                        }
                        if (ws.cursorIdx + 1 < updated.size) {
                            _state.update { it.copy(workspace = ws.copy(coeffs = updated, cursorIdx = ws.cursorIdx + 1, cellInput = "")) }
                        } else {
                            solveEquationWorkspace(ws.copy(coeffs = updated, cellInput = ""))
                        }
                    }
                    else -> {
                        val ch = keyToSimpleNumChar(key)
                        if (ch != null) _state.update { it.copy(workspace = ws.copy(cellInput = ws.cellInput + ch)) }
                    }
                }
            }
            ModeWorkspace.EquationMode.SubScreen.RESULTS -> {
                when (key) {
                    KeyId.UP -> _state.update { it.copy(workspace = ws.copy(resultScroll = (ws.resultScroll - 1).coerceAtLeast(0))) }
                    KeyId.DOWN, KeyId.EQUALS -> _state.update {
                        it.copy(workspace = ws.copy(resultScroll = (ws.resultScroll + 1).coerceAtMost((ws.resultLines.size - 1).coerceAtLeast(0))))
                    }
                    KeyId.AC -> _state.update { it.copy(workspace = ws.copy(subScreen = ModeWorkspace.EquationMode.SubScreen.EDIT_COEFFS, cursorIdx = 0)) }
                    else -> {}
                }
            }
        }
    }

    private fun solveEquationWorkspace(ws: ModeWorkspace.EquationMode) {
        val settings = _state.value.settings
        val fmt: (Double) -> String = { CasioFormatter.formatDouble(it, settings) }
        try {
            val lines: List<Pair<String, String>> = if (ws.isLinear) {
                val n = ws.size
                val aMat = List(n) { r -> List(n) { c -> ws.coeffs[r * (n + 1) + c] } }
                val bVec = List(n) { r -> ws.coeffs[r * (n + 1) + n] }
                when (val sol = EquationInequalityRatioEngine.solveLinearSystem(aMat, bVec)) {
                    is LinearSystemSolution.Unique -> {
                        val names = listOf("x", "y", "z", "t")
                        sol.values.mapIndexed { idx, v -> "${names[idx]} =" to fmt(v) }
                    }
                    LinearSystemSolution.NoSolution -> listOf(settings.tr("结果", "Result") to settings.tr("无解", "No Solution"))
                    LinearSystemSolution.InfiniteSolutions -> listOf(settings.tr("结果", "Result") to settings.tr("无穷多解", "Infinite Sol"))
                }
            } else {
                val sol = EquationInequalityRatioEngine.solvePolynomial(ws.coeffs, includeComplex = settings.eqnComplexRoots)
                buildList {
                    if (sol.roots.isEmpty()) {
                        add(settings.tr("结果", "Result") to settings.tr("无实根", "No Real Root"))
                    } else {
                        sol.roots.forEachIndexed { idx, r ->
                            val str = if (r.isReal) fmt(r.re)
                            else CasioFormatter.formatComplex(CalcValue.Complex(r.re, r.im), settings, ResultDisplayMode.DECIMAL)
                            add("x${idx + 1} =" to str)
                        }
                    }
                    sol.quadraticVertex?.let { (kind, xv, yv) ->
                        val labelX = if (kind == "Min") settings.tr("极小值 x=", "Min x=") else settings.tr("极大值 x=", "Max x=")
                        val labelY = if (kind == "Min") settings.tr("极小值 y=", "Min y=") else settings.tr("极大值 y=", "Max y=")
                        add(labelX to fmt(xv))
                        add(labelY to fmt(yv))
                    }
                }
            }
            _state.update {
                it.copy(
                    workspace = ws.copy(
                        subScreen = ModeWorkspace.EquationMode.SubScreen.RESULTS,
                        resultLines = lines,
                        resultScroll = 0
                    )
                )
            }
        } catch (e: Exception) {
            _state.update { it.copy(overlay = LcdOverlay.ErrorScreen(e.message ?: "Math ERROR")) }
        }
    }

    // =========================================================================
    // MODE 9: INEQUALITY (不等式)
    // =========================================================================
    private fun handleInequalityKey(key: KeyId, isShift: Boolean, isAlpha: Boolean, ws: ModeWorkspace.InequalityMode) {
        when (ws.subScreen) {
            ModeWorkspace.InequalityMode.SubScreen.SELECT_DEGREE -> {
                val d = keyToDigit(key)?.toIntOrNull()
                if (d != null && d in 2..4) {
                    val init = List(d + 1) { if (it == 0) 1.0 else 0.0 }
                    _state.update { it.copy(workspace = ws.copy(degree = d, coeffs = init, subScreen = ModeWorkspace.InequalityMode.SubScreen.SELECT_OP)) }
                }
            }
            ModeWorkspace.InequalityMode.SubScreen.SELECT_OP -> {
                val op = when (key) {
                    KeyId.D1 -> InequalityOp.GT
                    KeyId.D2 -> InequalityOp.LT
                    KeyId.D3 -> InequalityOp.GTE
                    KeyId.D4 -> InequalityOp.LTE
                    else -> null
                }
                if (op != null) {
                    _state.update {
                        it.copy(workspace = ws.copy(op = op, cursorIdx = 0, cellInput = "", subScreen = ModeWorkspace.InequalityMode.SubScreen.EDIT_COEFFS))
                    }
                } else if (key == KeyId.AC) {
                    _state.update { it.copy(workspace = ws.copy(subScreen = ModeWorkspace.InequalityMode.SubScreen.SELECT_DEGREE)) }
                }
            }
            ModeWorkspace.InequalityMode.SubScreen.EDIT_COEFFS -> {
                when (key) {
                    KeyId.AC -> _state.update { it.copy(workspace = ws.copy(subScreen = ModeWorkspace.InequalityMode.SubScreen.SELECT_DEGREE, cellInput = "")) }
                    KeyId.DEL -> _state.update { it.copy(workspace = ws.copy(cellInput = ws.cellInput.dropLast(1))) }
                    KeyId.LEFT -> _state.update { it.copy(workspace = ws.copy(cursorIdx = (ws.cursorIdx - 1 + ws.coeffs.size) % ws.coeffs.size, cellInput = "")) }
                    KeyId.RIGHT -> _state.update { it.copy(workspace = ws.copy(cursorIdx = (ws.cursorIdx + 1) % ws.coeffs.size, cellInput = "")) }
                    KeyId.EQUALS -> {
                        val updated = ws.coeffs.toMutableList()
                        if (ws.cellInput.isNotEmpty()) updated[ws.cursorIdx] = parseNumericInput(ws.cellInput) ?: 0.0
                        if (ws.cursorIdx + 1 < updated.size) {
                            _state.update { it.copy(workspace = ws.copy(coeffs = updated, cursorIdx = ws.cursorIdx + 1, cellInput = "")) }
                        } else {
                            try {
                                val sol = EquationInequalityRatioEngine.solveInequality(updated, ws.op, _state.value.settings)
                                _state.update {
                                    it.copy(
                                        workspace = ws.copy(
                                            coeffs = updated, cellInput = "", solutionText = sol,
                                            subScreen = ModeWorkspace.InequalityMode.SubScreen.RESULTS
                                        )
                                    )
                                }
                            } catch (e: Exception) {
                                _state.update { it.copy(overlay = LcdOverlay.ErrorScreen(e.message ?: "Math ERROR")) }
                            }
                        }
                    }
                    else -> {
                        val ch = keyToSimpleNumChar(key)
                        if (ch != null) _state.update { it.copy(workspace = ws.copy(cellInput = ws.cellInput + ch)) }
                    }
                }
            }
            ModeWorkspace.InequalityMode.SubScreen.RESULTS -> {
                if (key == KeyId.AC || key == KeyId.EQUALS) {
                    _state.update { it.copy(workspace = ws.copy(subScreen = ModeWorkspace.InequalityMode.SubScreen.EDIT_COEFFS, cursorIdx = 0)) }
                }
            }
        }
    }

    // =========================================================================
    // MODE 0: RATIO (比例)
    // =========================================================================
    private fun handleRatioKey(key: KeyId, isShift: Boolean, isAlpha: Boolean, ws: ModeWorkspace.RatioMode) {
        when (ws.subScreen) {
            ModeWorkspace.RatioMode.SubScreen.SELECT_FORM -> {
                when (key) {
                    KeyId.D1 -> _state.update {
                        it.copy(workspace = ws.copy(form = RatioForm.A_B_EQ_X_D, cursorIdx = 0, cellInput = "", subScreen = ModeWorkspace.RatioMode.SubScreen.EDIT_VALUES))
                    }
                    KeyId.D2 -> _state.update {
                        it.copy(workspace = ws.copy(form = RatioForm.A_B_EQ_C_X, cursorIdx = 0, cellInput = "", subScreen = ModeWorkspace.RatioMode.SubScreen.EDIT_VALUES))
                    }
                    else -> {}
                }
            }
            ModeWorkspace.RatioMode.SubScreen.EDIT_VALUES -> {
                when (key) {
                    KeyId.AC -> _state.update { it.copy(workspace = ws.copy(subScreen = ModeWorkspace.RatioMode.SubScreen.SELECT_FORM, cellInput = "")) }
                    KeyId.DEL -> _state.update { it.copy(workspace = ws.copy(cellInput = ws.cellInput.dropLast(1))) }
                    KeyId.LEFT -> _state.update { it.copy(workspace = ws.copy(cursorIdx = (ws.cursorIdx + 2) % 3, cellInput = "")) }
                    KeyId.RIGHT -> _state.update { it.copy(workspace = ws.copy(cursorIdx = (ws.cursorIdx + 1) % 3, cellInput = "")) }
                    KeyId.EQUALS -> {
                        val updated = ws.values.toMutableList()
                        if (ws.cellInput.isNotEmpty()) updated[ws.cursorIdx] = parseNumericInput(ws.cellInput) ?: 1.0
                        if (ws.cursorIdx < 2) {
                            _state.update { it.copy(workspace = ws.copy(values = updated, cursorIdx = ws.cursorIdx + 1, cellInput = "")) }
                        } else {
                            try {
                                val exactVals = updated.map { v ->
                                    Rational.fromDecimalString(v.toString())?.let { ExactReal.Rat(it) } ?: ExactReal.Approx(v)
                                }
                                val res = EquationInequalityRatioEngine.solveRatio(ws.form, exactVals[0], exactVals[1], exactVals[2])
                                _state.update {
                                    it.copy(
                                        workspace = ws.copy(
                                            values = updated, cellInput = "", resultExact = res, showDecimal = false,
                                            subScreen = ModeWorkspace.RatioMode.SubScreen.RESULTS
                                        )
                                    )
                                }
                            } catch (e: Exception) {
                                _state.update { it.copy(overlay = LcdOverlay.ErrorScreen(e.message ?: "Math ERROR")) }
                            }
                        }
                    }
                    else -> {
                        val ch = keyToSimpleNumChar(key)
                        if (ch != null) _state.update { it.copy(workspace = ws.copy(cellInput = ws.cellInput + ch)) }
                    }
                }
            }
            ModeWorkspace.RatioMode.SubScreen.RESULTS -> {
                when (key) {
                    KeyId.SD -> _state.update { it.copy(workspace = ws.copy(showDecimal = !ws.showDecimal)) }
                    KeyId.AC, KeyId.EQUALS -> _state.update {
                        it.copy(workspace = ws.copy(subScreen = ModeWorkspace.RatioMode.SubScreen.EDIT_VALUES, cursorIdx = 0))
                    }
                    else -> {}
                }
            }
        }
    }

    // =========================================================================
    // MENUS (SETUP, OPTN, CONST, CONV, RESET, RECALL)
    // =========================================================================
    private fun pushSubMenu(menu: LcdOverlay.ListMenu) {
        val cur = _state.value.overlay
        if (cur is LcdOverlay.ListMenu) menuBackStack.addLast(cur)
        _state.update { it.copy(overlay = menu) }
    }

    private fun handleListMenuKey(key: KeyId, ov: LcdOverlay.ListMenu) {
        when (key) {
            KeyId.AC -> {
                menuBackStack.clear()
                _state.update { it.copy(overlay = LcdOverlay.None) }
            }
            KeyId.LEFT -> {
                if (menuBackStack.isNotEmpty()) {
                    _state.update { it.copy(overlay = menuBackStack.removeLast()) }
                } else {
                    _state.update { it.copy(overlay = LcdOverlay.None) }
                }
            }
            KeyId.UP -> {
                val next = (ov.selectedIndex - 1 + ov.options.size) % ov.options.size
                val page = when {
                    next < ov.pageOffset -> next
                    next >= ov.pageOffset + 4 -> (next - 3).coerceAtLeast(0)
                    else -> ov.pageOffset
                }
                _state.update { it.copy(overlay = ov.copy(selectedIndex = next, pageOffset = page)) }
            }
            KeyId.DOWN -> {
                val next = (ov.selectedIndex + 1) % ov.options.size
                val page = when {
                    next < ov.pageOffset -> next
                    next >= ov.pageOffset + 4 -> next - 3
                    else -> ov.pageOffset
                }
                _state.update { it.copy(overlay = ov.copy(selectedIndex = next, pageOffset = page)) }
            }
            KeyId.EQUALS -> {
                val opt = ov.options.getOrNull(ov.selectedIndex) ?: return
                executeMenuAction(opt.actionId)
            }
            else -> {
                val d = keyToDigit(key)
                if (d != null) {
                    val opt = ov.options.firstOrNull { it.key == d }
                    if (opt != null) executeMenuAction(opt.actionId)
                }
            }
        }
    }

    private fun handleConfirmDialogKey(key: KeyId, ov: LcdOverlay.ConfirmDialog) {
        when (key) {
            KeyId.AC -> _state.update { it.copy(overlay = LcdOverlay.None) }
            KeyId.EQUALS -> {
                when (ov.confirmActionId) {
                    "reset_setup" -> updateSettings { CalcSettings(language = it.language, chassisTheme = it.chassisTheme) }
                    "reset_memory" -> {
                        variables.resetMemory()
                        matrixStore.clear()
                        vectorStore.clear()
                    }
                    "reset_all" -> {
                        variables.resetMemory()
                        matrixStore.clear()
                        vectorStore.clear()
                        updateSettings { CalcSettings(language = it.language, chassisTheme = it.chassisTheme) }
                        enterMode(CalcMode.CALCULATE)
                    }
                }
                _state.update {
                    it.copy(
                        overlay = LcdOverlay.None,
                        hasMemoryM = variables.hasNonZeroM(),
                        statusToast = it.settings.tr("已完成初始化", "Initialized")
                    )
                }
            }
            else -> {}
        }
    }

    private fun openSetupMenu() {
        val st = _state.value.settings
        val opts = listOf(
            MenuOption("1", st.tr("输入/输出", "Input/Output"), st.tr(st.ioFormat.zhName, st.ioFormat.enName), "setup_io"),
            MenuOption("2", st.tr("角度单位", "Angle Unit"), st.angleUnit.shortLabel, "setup_angle"),
            MenuOption("3", st.tr("数字格式", "Number Format"), st.numberFormat.name, "setup_numfmt"),
            MenuOption("4", st.tr("工学符号", "Engineer Symbol"), if (st.engSymbol) "ON" else "OFF", "setup_eng"),
            MenuOption("5", st.tr("分数结果", "Fraction Result"), st.tr(st.fractionMode.zhName, st.fractionMode.enName), "setup_frac"),
            MenuOption("6", st.tr("复数格式", "Complex Format"), st.complexMode.enName, "setup_cmplx"),
            MenuOption("7", st.tr("统计频率", "Stat Frequency"), if (st.statFrequency) "ON" else "OFF", "setup_freq"),
            MenuOption("8", st.tr("表格双函数", "Table f(x),g(x)"), if (st.tableTwoFunctions) "f,g" else "f", "setup_table"),
            MenuOption("9", st.tr("数字分隔符", "Digit Separator"), if (st.digitSeparator) "ON" else "OFF", "setup_sep"),
            MenuOption("0", st.tr("语言/外观/对比度", "Lang/Theme/LCD"), st.language.zhName, "setup_ui")
        )
        _state.update { it.copy(overlay = LcdOverlay.ListMenu(st.tr("设置 (SETUP)", "SETUP"), opts)) }
    }

    private fun openResetMenu() {
        val st = _state.value.settings
        val opts = listOf(
            MenuOption("1", st.tr("设置数据", "Setup Data"), "", "ask_reset_setup"),
            MenuOption("2", st.tr("记忆数据", "Memory"), "", "ask_reset_memory"),
            MenuOption("3", st.tr("全部初始化", "Initialize All"), "", "ask_reset_all")
        )
        _state.update { it.copy(overlay = LcdOverlay.ListMenu(st.tr("重设 (RESET)", "RESET"), opts)) }
    }

    private fun openMemoryRecall() {
        val st = _state.value.settings
        val names = listOf("A", "B", "C", "D", "E", "F", "x", "y", "M")
        val entries = names.map { k -> k to CasioFormatter.formatValue(variables.get(k), st, ResultDisplayMode.DECIMAL) }
        _state.update { it.copy(overlay = LcdOverlay.MemoryRecall(entries)) }
    }

    private fun openCalcOptnMenu() {
        val st = _state.value.settings
        val opts = listOf(
            MenuOption("1", st.tr("双曲函数", "Hyperbolic Func"), "sinh..", "optn_hyp"),
            MenuOption("2", st.tr("角度单位符号", "Angle Unit"), "° r g", "optn_angunit"),
            MenuOption("3", st.tr("工学词头符号", "Engineer Symbol"), "m μ k M", "optn_engsym"),
            MenuOption("4", st.tr("取整/最大公约数", "Int / GCD / LCM"), "", "optn_numfunc")
        )
        _state.update { it.copy(overlay = LcdOverlay.ListMenu("OPTN", opts)) }
    }

    private fun openComplexOptnMenu() {
        val st = _state.value.settings
        val opts = listOf(
            MenuOption("1", st.tr("幅角 arg(", "Argument arg("), "", "ins_arg("),
            MenuOption("2", st.tr("共轭 Conjg(", "Conjugate Conjg("), "", "ins_Conjg("),
            MenuOption("3", st.tr("实部 ReP(", "Real Part ReP("), "", "ins_ReP("),
            MenuOption("4", st.tr("虚部 ImP(", "Imag Part ImP("), "", "ins_ImP("),
            MenuOption("5", st.tr("转为极坐标 ▶r∠θ", "To Polar ▶r∠θ"), "", "cmplx_polar"),
            MenuOption("6", st.tr("转为代数式 ▶a+bi", "To Rect ▶a+bi"), "", "cmplx_rect")
        )
        _state.update { it.copy(overlay = LcdOverlay.ListMenu(st.tr("复数 OPTN", "Complex OPTN"), opts)) }
    }

    private fun openBaseNOptnMenu() {
        val opts = listOf(
            MenuOption("1", "and", "Bitwise AND", "basen_ and "),
            MenuOption("2", "or", "Bitwise OR", "basen_ or "),
            MenuOption("3", "xor", "Bitwise XOR", "basen_ xor "),
            MenuOption("4", "xnor", "Bitwise XNOR", "basen_ xnor "),
            MenuOption("5", "Not(", "Bitwise NOT", "basen_Not("),
            MenuOption("6", "Neg(", "2's Negate", "basen_Neg("),
            MenuOption("7", "d (Dec)", "Dec prefix", "basen_d"),
            MenuOption("8", "h (Hex)", "Hex prefix", "basen_h"),
            MenuOption("9", "b (Bin)", "Bin prefix", "basen_b"),
            MenuOption("0", "o (Oct)", "Oct prefix", "basen_o")
        )
        _state.update { it.copy(overlay = LcdOverlay.ListMenu("Base-N OPTN", opts)) }
    }

    private fun openMatrixOptnMenu() {
        val st = _state.value.settings
        val opts = listOf(
            MenuOption("1", st.tr("定义矩阵", "Define Matrix"), "MatA~D", "mat_define_menu"),
            MenuOption("2", st.tr("编辑矩阵", "Edit Matrix"), "MatA~D", "mat_edit_menu"),
            MenuOption("3", "MatA", "", "mat_ins_MatA"),
            MenuOption("4", "MatB", "", "mat_ins_MatB"),
            MenuOption("5", "MatC", "", "mat_ins_MatC"),
            MenuOption("6", "MatD", "", "mat_ins_MatD"),
            MenuOption("7", "MatAns", "", "mat_ins_MatAns"),
            MenuOption("8", st.tr("行列式 Det(", "Determinant Det("), "", "mat_ins_Det("),
            MenuOption("9", st.tr("转置 Trn(", "Transpose Trn("), "", "mat_ins_Trn("),
            MenuOption("0", st.tr("单位阵 Identity(", "Identity("), "", "mat_ins_Identity(")
        )
        _state.update { it.copy(overlay = LcdOverlay.ListMenu(st.tr("矩阵 OPTN", "Matrix OPTN"), opts)) }
    }

    private fun openVectorOptnMenu() {
        val st = _state.value.settings
        val opts = listOf(
            MenuOption("1", st.tr("定义向量", "Define Vector"), "VctA~D", "vct_define_menu"),
            MenuOption("2", st.tr("编辑向量", "Edit Vector"), "VctA~D", "vct_edit_menu"),
            MenuOption("3", "VctA", "", "vct_ins_VctA"),
            MenuOption("4", "VctB", "", "vct_ins_VctB"),
            MenuOption("5", "VctC", "", "vct_ins_VctC"),
            MenuOption("6", "VctD", "", "vct_ins_VctD"),
            MenuOption("7", "VctAns", "", "vct_ins_VctAns"),
            MenuOption("8", st.tr("点积 (·)", "Dot Product ·"), "", "vct_ins_·"),
            MenuOption("9", st.tr("向量夹角 Angle(", "Angle("), "", "vct_ins_Angle("),
            MenuOption("0", st.tr("单位向量 UnitV(", "UnitV("), "", "vct_ins_UnitV(")
        )
        _state.update { it.copy(overlay = LcdOverlay.ListMenu(st.tr("向量 OPTN", "Vector OPTN"), opts)) }
    }

    private fun openStatOptnMenu(ws: ModeWorkspace.StatMode) {
        val st = _state.value.settings
        val opts = listOf(
            MenuOption("1", st.tr("选择统计类型", "Select Type"), "", "stat_select_type"),
            MenuOption("2", st.tr("数据编辑器", "Data Editor"), "", "stat_edit_data"),
            MenuOption("3", st.tr("统计/回归计算", "Calc Summary"), "", "stat_compute")
        )
        _state.update { it.copy(overlay = LcdOverlay.ListMenu(st.tr("统计 OPTN", "Stat OPTN"), opts)) }
    }

    private fun openConstantsCategories() {
        val st = _state.value.settings
        val opts = ConstantCategory.entries.mapIndexed { idx, cat ->
            MenuOption((idx + 1).toString(), st.tr(cat.zhName.substringAfter(":"), cat.enName.substringAfter(":")), "", "const_cat_${cat.name}")
        }
        _state.update { it.copy(overlay = LcdOverlay.ListMenu(st.tr("科学常数 (47项)", "Sci Constants (47)"), opts)) }
    }

    private fun openConversionCategories() {
        val st = _state.value.settings
        val opts = ConversionCategory.entries.mapIndexed { idx, cat ->
            MenuOption((idx + 1).toString(), st.tr(cat.zhName.substringAfter(":"), cat.enName.substringAfter(":")), "", "conv_cat_${cat.name}")
        }
        _state.update { it.copy(overlay = LcdOverlay.ListMenu(st.tr("单位转换 (40项)", "Conversions (40)"), opts)) }
    }

    private fun executeMenuAction(action: String) {
        val st = _state.value.settings
        when {
            // SETUP submenus
            action == "setup_io" -> pushSubMenu(
                LcdOverlay.ListMenu(
                    st.tr("输入/输出", "Input/Output"),
                    InputOutputFormat.entries.mapIndexed { i, f -> MenuOption("${i + 1}", st.tr(f.zhName, f.enName), "", "set_io_${f.name}") },
                    hasBack = true
                )
            )
            action.startsWith("set_io_") -> {
                val f = InputOutputFormat.valueOf(action.removePrefix("set_io_"))
                updateSettings { it.copy(ioFormat = f) }
                closeMenus()
            }
            action == "setup_angle" -> pushSubMenu(
                LcdOverlay.ListMenu(
                    st.tr("角度单位", "Angle Unit"),
                    AngleUnit.entries.mapIndexed { i, u -> MenuOption("${i + 1}", st.tr(u.zhName, u.enName), u.shortLabel, "set_ang_${u.name}") },
                    hasBack = true
                )
            )
            action.startsWith("set_ang_") -> {
                val u = AngleUnit.valueOf(action.removePrefix("set_ang_"))
                updateSettings { it.copy(angleUnit = u) }
                closeMenus()
            }
            action == "setup_numfmt" -> pushSubMenu(
                LcdOverlay.ListMenu(
                    st.tr("数字格式", "Number Format"),
                    listOf(
                        MenuOption("1", "Fix (0~9)", st.fixDigits.toString(), "setup_fix_pick"),
                        MenuOption("2", "Sci (1~9)", st.sciDigits.toString(), "setup_sci_pick"),
                        MenuOption("3", "Norm 1 (10⁻²)", "", "set_norm1"),
                        MenuOption("4", "Norm 2 (10⁻⁹)", "", "set_norm2")
                    ),
                    hasBack = true
                )
            )
            action == "setup_fix_pick" -> pushSubMenu(
                LcdOverlay.ListMenu(
                    "Fix (0~9)",
                    (0..9).map { d -> MenuOption(d.toString(), "Fix $d", "", "set_fix_$d") },
                    hasBack = true
                )
            )
            action.startsWith("set_fix_") -> {
                val d = action.removePrefix("set_fix_").toInt()
                updateSettings { it.copy(numberFormat = NumberFormatMode.FIX, fixDigits = d) }
                closeMenus()
            }
            action == "setup_sci_pick" -> pushSubMenu(
                LcdOverlay.ListMenu(
                    "Sci (1~9)",
                    (1..9).map { d -> MenuOption(d.toString(), "Sci $d", "", "set_sci_$d") },
                    hasBack = true
                )
            )
            action.startsWith("set_sci_") -> {
                val d = action.removePrefix("set_sci_").toInt()
                updateSettings { it.copy(numberFormat = NumberFormatMode.SCI, sciDigits = d) }
                closeMenus()
            }
            action == "set_norm1" -> { updateSettings { it.copy(numberFormat = NumberFormatMode.NORM1) }; closeMenus() }
            action == "set_norm2" -> { updateSettings { it.copy(numberFormat = NumberFormatMode.NORM2) }; closeMenus() }
            action == "setup_eng" -> { updateSettings { it.copy(engSymbol = !it.engSymbol) }; closeMenus() }
            action == "setup_frac" -> {
                updateSettings {
                    it.copy(fractionMode = if (it.fractionMode == FractionDisplayMode.IMPROPER) FractionDisplayMode.MIXED else FractionDisplayMode.IMPROPER)
                }
                closeMenus()
            }
            action == "setup_cmplx" -> {
                updateSettings {
                    it.copy(complexMode = if (it.complexMode == ComplexDisplayMode.RECTANGULAR) ComplexDisplayMode.POLAR else ComplexDisplayMode.RECTANGULAR)
                }
                closeMenus()
            }
            action == "setup_freq" -> { updateSettings { it.copy(statFrequency = !it.statFrequency) }; closeMenus() }
            action == "setup_table" -> { updateSettings { it.copy(tableTwoFunctions = !it.tableTwoFunctions) }; closeMenus() }
            action == "setup_sep" -> { updateSettings { it.copy(digitSeparator = !it.digitSeparator) }; closeMenus() }
            action == "setup_ui" -> pushSubMenu(
                LcdOverlay.ListMenu(
                    st.tr("外观与偏好", "UI & Preferences"),
                    listOf(
                        MenuOption("1", st.tr("切换语言", "Language"), st.language.zhName, "toggle_lang"),
                        MenuOption("2", st.tr("外观配色", "Chassis Theme"), st.tr(st.chassisTheme.zhName, st.chassisTheme.enName), "setup_theme"),
                        MenuOption("3", st.tr("调高对比度", "Contrast +"), "${(st.lcdContrast * 100).toInt()}%", "contrast_up"),
                        MenuOption("4", st.tr("调低对比度", "Contrast −"), "${(st.lcdContrast * 100).toInt()}%", "contrast_down"),
                        MenuOption("5", st.tr("按键震动反馈", "Haptic"), if (st.hapticFeedback) "ON" else "OFF", "toggle_haptic")
                    ),
                    hasBack = true
                )
            )
            action == "toggle_lang" -> {
                updateSettings { it.copy(language = if (it.language == LanguageMode.ZH) LanguageMode.EN else LanguageMode.ZH) }
                closeMenus()
            }
            action == "setup_theme" -> pushSubMenu(
                LcdOverlay.ListMenu(
                    st.tr("卡西欧机身配色", "Chassis Colorway"),
                    ChassisTheme.entries.mapIndexed { i, t -> MenuOption("${i + 1}", st.tr(t.zhName, t.enName), "", "set_theme_${t.name}") },
                    hasBack = true
                )
            )
            action.startsWith("set_theme_") -> {
                val t = ChassisTheme.valueOf(action.removePrefix("set_theme_"))
                updateSettings { it.copy(chassisTheme = t) }
                closeMenus()
            }
            action == "contrast_up" -> { updateSettings { it.copy(lcdContrast = (it.lcdContrast + 0.15f).coerceAtMost(1f)) }; closeMenus() }
            action == "contrast_down" -> { updateSettings { it.copy(lcdContrast = (it.lcdContrast - 0.15f).coerceAtLeast(0.2f)) }; closeMenus() }
            action == "toggle_haptic" -> { updateSettings { it.copy(hapticFeedback = !it.hapticFeedback) }; closeMenus() }

            // RESET dialogs
            action.startsWith("ask_reset_") -> {
                val realAction = action.removePrefix("ask_")
                _state.update {
                    it.copy(
                        overlay = LcdOverlay.ConfirmDialog(
                            title = st.tr("确认初始化?", "Initialize?"),
                            message = st.tr("此操作不可撤销", "This cannot be undone"),
                            confirmActionId = realAction
                        )
                    )
                }
            }

            // CALC OPTN submenus
            action == "optn_hyp" -> pushSubMenu(
                LcdOverlay.ListMenu(
                    st.tr("双曲函数", "Hyperbolic"),
                    listOf(
                        MenuOption("1", "sinh(", "", "ins_sinh("),
                        MenuOption("2", "cosh(", "", "ins_cosh("),
                        MenuOption("3", "tanh(", "", "ins_tanh("),
                        MenuOption("4", "sinh⁻¹(", "", "ins_asinh("),
                        MenuOption("5", "cosh⁻¹(", "", "ins_acosh("),
                        MenuOption("6", "tanh⁻¹(", "", "ins_atanh(")
                    ),
                    hasBack = true
                )
            )
            action == "optn_angunit" -> pushSubMenu(
                LcdOverlay.ListMenu(
                    st.tr("角度单位符号", "Angle Symbols"),
                    listOf(
                        MenuOption("1", "° (度)", "", "ins_°"),
                        MenuOption("2", "ʳ (弧度)", "", "ins_ʳ"),
                        MenuOption("3", "ᵍ (百分度)", "", "ins_ᵍ")
                    ),
                    hasBack = true
                )
            )
            action == "optn_engsym" -> pushSubMenu(
                LcdOverlay.ListMenu(
                    st.tr("工学词头", "SI Prefixes"),
                    listOf(
                        MenuOption("1", "m (10⁻³)", "", "ins_×10^-3"),
                        MenuOption("2", "μ (10⁻⁶)", "", "ins_×10^-6"),
                        MenuOption("3", "n (10⁻⁹)", "", "ins_×10^-9"),
                        MenuOption("4", "p (10⁻¹²)", "", "ins_×10^-12"),
                        MenuOption("5", "k (10³)", "", "ins_×10^3"),
                        MenuOption("6", "M (10⁶)", "", "ins_×10^6"),
                        MenuOption("7", "G (10⁹)", "", "ins_×10^9"),
                        MenuOption("8", "T (10¹²)", "", "ins_×10^12")
                    ),
                    hasBack = true
                )
            )
            action == "optn_numfunc" -> pushSubMenu(
                LcdOverlay.ListMenu(
                    st.tr("数值函数", "Numeric Functions"),
                    listOf(
                        MenuOption("1", "Int(", st.tr("截断取整", "Truncate"), "ins_Int("),
                        MenuOption("2", "Intg(", st.tr("向下取整", "Floor"), "ins_Intg("),
                        MenuOption("3", "GCD(", st.tr("最大公约数", "GCD"), "ins_GCD("),
                        MenuOption("4", "LCM(", st.tr("最小公倍数", "LCM"), "ins_LCM(")
                    ),
                    hasBack = true
                )
            )

            // Complex polar/rect instant toggle
            action == "cmplx_polar" -> {
                updateSettings { it.copy(complexMode = ComplexDisplayMode.POLAR) }
                closeMenus()
            }
            action == "cmplx_rect" -> {
                updateSettings { it.copy(complexMode = ComplexDisplayMode.RECTANGULAR) }
                closeMenus()
            }

            // Insert expression token from OPTN
            action.startsWith("ins_") -> {
                val tok = action.removePrefix("ins_")
                closeMenus()
                insertTokenIntoActiveDoc(tok, tok)
            }

            // Base-N OPTN insert
            action.startsWith("basen_") -> {
                val tok = action.removePrefix("basen_")
                closeMenus()
                val ws = _state.value.workspace
                if (ws is ModeWorkspace.BaseN) {
                    _state.update { it.copy(workspace = ws.copy(expression = ws.expression + tok, hasResult = false)) }
                }
            }

            // Matrix OPTN actions
            action == "mat_define_menu" || action == "mat_edit_menu" -> {
                val isDefine = action == "mat_define_menu"
                val prefix = if (isDefine) "mat_def_" else "mat_ed_"
                val names = listOf("MatA", "MatB", "MatC", "MatD")
                pushSubMenu(
                    LcdOverlay.ListMenu(
                        if (isDefine) st.tr("定义矩阵", "Define Matrix") else st.tr("编辑矩阵", "Edit Matrix"),
                        names.mapIndexed { i, nm ->
                            val dim = matrixStore.matrices[nm]?.let { "${it.rows}×${it.cols}" } ?: st.tr("未定义", "None")
                            MenuOption("${i + 1}", nm, dim, "$prefix$nm")
                        },
                        hasBack = true
                    )
                )
            }
            action.startsWith("mat_def_") -> {
                val nm = action.removePrefix("mat_def_")
                closeMenus()
                val ws = _state.value.workspace as? ModeWorkspace.MatrixMode ?: ModeWorkspace.MatrixMode()
                _state.update {
                    it.copy(workspace = ws.copy(editingName = nm, subScreen = ModeWorkspace.MatrixMode.SubScreen.PICK_DIM_ROWS))
                }
            }
            action.startsWith("mat_ed_") -> {
                val nm = action.removePrefix("mat_ed_")
                closeMenus()
                val existing = matrixStore.matrices[nm]
                val ws = _state.value.workspace as? ModeWorkspace.MatrixMode ?: ModeWorkspace.MatrixMode()
                if (existing == null) {
                    _state.update { it.copy(workspace = ws.copy(editingName = nm, subScreen = ModeWorkspace.MatrixMode.SubScreen.PICK_DIM_ROWS)) }
                } else {
                    _state.update {
                        it.copy(
                            workspace = ws.copy(
                                editingName = nm, rows = existing.rows, cols = existing.cols,
                                cursorRow = 0, cursorCol = 0, cellInput = "",
                                subScreen = ModeWorkspace.MatrixMode.SubScreen.EDIT_GRID
                            )
                        )
                    }
                }
            }
            action.startsWith("mat_ins_") -> {
                val tok = action.removePrefix("mat_ins_")
                closeMenus()
                val ws = _state.value.workspace as? ModeWorkspace.MatrixMode ?: ModeWorkspace.MatrixMode()
                _state.update {
                    it.copy(workspace = ws.copy(subScreen = ModeWorkspace.MatrixMode.SubScreen.CALC, calcExpr = ws.calcExpr + tok))
                }
            }

            // Vector OPTN actions
            action == "vct_define_menu" || action == "vct_edit_menu" -> {
                val isDefine = action == "vct_define_menu"
                val prefix = if (isDefine) "vct_def_" else "vct_ed_"
                val names = listOf("VctA", "VctB", "VctC", "VctD")
                pushSubMenu(
                    LcdOverlay.ListMenu(
                        if (isDefine) st.tr("定义向量", "Define Vector") else st.tr("编辑向量", "Edit Vector"),
                        names.mapIndexed { i, nm ->
                            val dim = vectorStore.vectors[nm]?.let { "${it.dim}D" } ?: st.tr("未定义", "None")
                            MenuOption("${i + 1}", nm, dim, "$prefix$nm")
                        },
                        hasBack = true
                    )
                )
            }
            action.startsWith("vct_def_") -> {
                val nm = action.removePrefix("vct_def_")
                closeMenus()
                val ws = _state.value.workspace as? ModeWorkspace.VectorMode ?: ModeWorkspace.VectorMode()
                _state.update { it.copy(workspace = ws.copy(editingName = nm, subScreen = ModeWorkspace.VectorMode.SubScreen.PICK_DIM)) }
            }
            action.startsWith("vct_ed_") -> {
                val nm = action.removePrefix("vct_ed_")
                closeMenus()
                val existing = vectorStore.vectors[nm]
                val ws = _state.value.workspace as? ModeWorkspace.VectorMode ?: ModeWorkspace.VectorMode()
                if (existing == null) {
                    _state.update { it.copy(workspace = ws.copy(editingName = nm, subScreen = ModeWorkspace.VectorMode.SubScreen.PICK_DIM)) }
                } else {
                    _state.update {
                        it.copy(
                            workspace = ws.copy(
                                editingName = nm, dim = existing.dim, cursorIdx = 0, cellInput = "",
                                subScreen = ModeWorkspace.VectorMode.SubScreen.EDIT_VEC
                            )
                        )
                    }
                }
            }
            action.startsWith("vct_ins_") -> {
                val tok = action.removePrefix("vct_ins_")
                closeMenus()
                val ws = _state.value.workspace as? ModeWorkspace.VectorMode ?: ModeWorkspace.VectorMode()
                _state.update {
                    it.copy(workspace = ws.copy(subScreen = ModeWorkspace.VectorMode.SubScreen.CALC, calcExpr = ws.calcExpr + tok))
                }
            }

            // Statistics OPTN actions
            action == "stat_select_type" -> {
                closeMenus()
                _state.update { it.copy(workspace = ModeWorkspace.StatMode(subScreen = ModeWorkspace.StatMode.SubScreen.SELECT_TYPE)) }
            }
            action == "stat_edit_data" -> {
                closeMenus()
                val ws = _state.value.workspace as? ModeWorkspace.StatMode ?: return
                _state.update { it.copy(workspace = ws.copy(subScreen = ModeWorkspace.StatMode.SubScreen.EDIT_TABLE)) }
            }
            action == "stat_compute" -> {
                closeMenus()
                val ws = _state.value.workspace as? ModeWorkspace.StatMode ?: return
                computeAndShowStatSummary(ws)
            }

            // Constants & Conversions
            action.startsWith("const_cat_") -> {
                val cat = ConstantCategory.valueOf(action.removePrefix("const_cat_"))
                val items = ConstantsAndConversions.constantsByCategory(cat)
                pushSubMenu(
                    LcdOverlay.ListMenu(
                        st.tr(cat.zhName, cat.enName),
                        items.mapIndexed { idx, c ->
                            MenuOption(((idx + 1) % 10).toString(), "${c.symbol}  ${st.tr(c.zhName, c.enName)}", c.unit, "ins_const_${c.id}")
                        },
                        hasBack = true
                    )
                )
            }
            action.startsWith("ins_const_") -> {
                val id = action.removePrefix("ins_const_").toInt()
                val c = ConstantsAndConversions.constants.first { it.id == id }
                closeMenus()
                insertTokenIntoActiveDoc(c.symbol, "const(${c.id})")
            }
            action.startsWith("conv_cat_") -> {
                val cat = ConversionCategory.valueOf(action.removePrefix("conv_cat_"))
                val items = ConstantsAndConversions.conversionsByCategory(cat)
                pushSubMenu(
                    LcdOverlay.ListMenu(
                        st.tr(cat.zhName, cat.enName),
                        items.mapIndexed { idx, c ->
                            MenuOption(((idx + 1) % 10).toString(), c.label, "", "ins_conv_${c.id}")
                        },
                        hasBack = true
                    )
                )
            }
            action.startsWith("ins_conv_") -> {
                val id = action.removePrefix("ins_conv_").toInt()
                val c = ConstantsAndConversions.conversions.first { it.id == id }
                closeMenus()
                insertTokenIntoActiveDoc(c.label, "▶conv_${c.id}")
            }
        }
    }

    private fun closeMenus() {
        menuBackStack.clear()
        _state.update { it.copy(overlay = LcdOverlay.None) }
    }

    private fun insertTokenIntoActiveDoc(display: String, eval: String) {
        val s = _state.value
        val ws = s.workspace
        if (ws is ModeWorkspace.TableMode) {
            if (ws.subScreen == ModeWorkspace.TableMode.SubScreen.EDIT_FX) {
                _state.update { it.copy(workspace = ws.copy(fDoc = ws.fDoc.insertSym(display, eval))) }
            } else if (ws.subScreen == ModeWorkspace.TableMode.SubScreen.EDIT_GX) {
                _state.update { it.copy(workspace = ws.copy(gDoc = ws.gDoc.insertSym(display, eval))) }
            }
        } else {
            val base = if (s.justEvaluated) {
                if (eval.startsWith("▶")) MathDocument().insertSym("Ans") else MathDocument()
            } else s.document
            pushUndo(s.document)
            _state.update { it.copy(document = base.insertSym(display, eval), justEvaluated = false) }
        }
    }

    private fun editMathDocWithKey(doc: MathDocument, key: KeyId, isShift: Boolean, isAlpha: Boolean): MathDocument? {
        return when {
            isAlpha -> when (key) {
                KeyId.RPAREN -> doc.insertSym("x")
                KeyId.EXP10 -> doc.insertSym("e")
                else -> null
            }
            isShift -> when (key) {
                KeyId.SQRT -> doc.insertSym("³√(", "cbrt(")
                KeyId.X2 -> doc.insertSym("³")
                KeyId.XPOW -> doc.insertTemplate(MathNode.NthRoot(), 0)
                KeyId.LOG_BASE -> doc.insertSym("10", "10").insertTemplate(MathNode.Power(), 0)
                KeyId.LN -> doc.insertSym("e", "e").insertTemplate(MathNode.Power(), 0)
                KeyId.SIN -> doc.insertSym("sin⁻¹(", "asin(")
                KeyId.COS -> doc.insertSym("cos⁻¹(", "acos(")
                KeyId.TAN -> doc.insertSym("tan⁻¹(", "atan(")
                KeyId.LPAREN -> doc.insertTemplate(MathNode.AbsBox(), 0)
                KeyId.EXP10 -> doc.insertSym("π")
                else -> null
            }
            else -> when (key) {
                KeyId.VAR_X -> doc.insertSym("x")
                KeyId.FRAC -> doc.insertSmartFraction()
                KeyId.SQRT -> doc.insertTemplate(MathNode.Sqrt(), 0)
                KeyId.X2 -> doc.insertSym("²")
                KeyId.XPOW -> doc.insertTemplate(MathNode.Power(), 0)
                KeyId.LOG_BASE -> doc.insertTemplate(MathNode.LogBase(), 0)
                KeyId.LN -> doc.insertSym("ln(")
                KeyId.SIN -> doc.insertSym("sin(")
                KeyId.COS -> doc.insertSym("cos(")
                KeyId.TAN -> doc.insertSym("tan(")
                KeyId.LPAREN -> doc.insertSym("(")
                KeyId.RPAREN -> doc.insertSym(")")
                KeyId.PLUS -> doc.insertSym("+")
                KeyId.MINUS, KeyId.NEG -> doc.insertSym("−", "-")
                KeyId.MUL -> doc.insertSym("×")
                KeyId.DIV -> doc.insertSym("÷")
                KeyId.D0 -> doc.insertSym("0"); KeyId.D1 -> doc.insertSym("1"); KeyId.D2 -> doc.insertSym("2")
                KeyId.D3 -> doc.insertSym("3"); KeyId.D4 -> doc.insertSym("4"); KeyId.D5 -> doc.insertSym("5")
                KeyId.D6 -> doc.insertSym("6"); KeyId.D7 -> doc.insertSym("7"); KeyId.D8 -> doc.insertSym("8")
                KeyId.D9 -> doc.insertSym("9"); KeyId.DOT -> doc.insertSym(".")
                else -> null
            }
        }
    }

    private fun parseNumericInput(s: String): Double? {
        val clean = s.trim().replace('−', '-')
        if (clean.isEmpty()) return null
        clean.toDoubleOrNull()?.let { return it }
        return try {
            val ev = MathEvaluator(_state.value.settings, variables, complexMode = false)
            when (val r = ev.evaluate(clean)) {
                is CalcValue.Real -> r.doubleValue
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun keyToDigit(key: KeyId): String? = when (key) {
        KeyId.D0 -> "0"; KeyId.D1 -> "1"; KeyId.D2 -> "2"; KeyId.D3 -> "3"; KeyId.D4 -> "4"
        KeyId.D5 -> "5"; KeyId.D6 -> "6"; KeyId.D7 -> "7"; KeyId.D8 -> "8"; KeyId.D9 -> "9"
        else -> null
    }

    private fun keyToSimpleNumChar(key: KeyId): String? = when (key) {
        KeyId.D0 -> "0"; KeyId.D1 -> "1"; KeyId.D2 -> "2"; KeyId.D3 -> "3"; KeyId.D4 -> "4"
        KeyId.D5 -> "5"; KeyId.D6 -> "6"; KeyId.D7 -> "7"; KeyId.D8 -> "8"; KeyId.D9 -> "9"
        KeyId.DOT -> "."
        KeyId.NEG, KeyId.MINUS -> "−"
        else -> null
    }

    private fun keyToVariableName(key: KeyId): String? = when (key) {
        KeyId.NEG -> "A"
        KeyId.DMS -> "B"
        KeyId.XINV -> "C"
        KeyId.SIN -> "D"
        KeyId.COS -> "E"
        KeyId.TAN -> "F"
        KeyId.RPAREN, KeyId.VAR_X -> "x"
        KeyId.SD -> "y"
        KeyId.MPLUS -> "M"
        else -> null
    }
}
