package com.casio.fx991cnx.model

import com.casio.fx991cnx.editor.MathDocument
import com.casio.fx991cnx.engine.*
import com.casio.fx991cnx.engine.modes.*

data class HistoryItem(
    val document: MathDocument,
    val result: CalcValue,
    val displayMode: ResultDisplayMode
)

data class MenuOption(
    val key: String,
    val title: String,
    val subtitle: String = "",
    val actionId: String
)

sealed class LcdOverlay {
    object None : LcdOverlay()

    /** 10-icon Main Menu (菜单) */
    data class MainMenu(val selectedIndex: Int) : LcdOverlay()

    /** Generic numbered ClassWiz list menu (SETUP, OPTN, CONST, CONV, RESET, etc.) */
    data class ListMenu(
        val title: String,
        val options: List<MenuOption>,
        val selectedIndex: Int = 0,
        val pageOffset: Int = 0,
        val hasBack: Boolean = false
    ) : LcdOverlay()

    /** Memory Recall overlay (SHIFT + STO) */
    data class MemoryRecall(val entries: List<Pair<String, String>>) : LcdOverlay()

    /** Reset confirmation dialog */
    data class ConfirmDialog(
        val title: String,
        val message: String,
        val confirmActionId: String
    ) : LcdOverlay()

    /** CALC interactive variable entry */
    data class CalcPrompt(
        val exprDoc: MathDocument,
        val varNames: List<String>,
        val currentIdx: Int,
        val inputBuffer: String
    ) : LcdOverlay()

    /** SOLVE interactive variable + initial guess prompt */
    data class SolvePrompt(
        val exprDoc: MathDocument,
        val varNames: List<String>,
        val selectedVarIdx: Int,
        val inputBuffer: String,
        val resultVar: String? = null,
        val resultValue: String? = null,
        val residualLR: String? = null
    ) : LcdOverlay()

    /** Error screen (Math ERROR / Syntax ERROR / Dimension ERROR) */
    data class ErrorScreen(
        val title: String,
        val hintZh: String = "[AC] : 取消   [◄][►] : 转到",
        val hintEn: String = "[AC] : Cancel   [◄][►] : Goto"
    ) : LcdOverlay()
}

/**
 * Mode-specific interactive LCD workspace state for Modes 3..10.
 */
sealed class ModeWorkspace {
    /** Mode 1 (Calculate) & Mode 2 (Complex) use the primary Natural Textbook Display */
    object StandardExpr : ModeWorkspace()

    /** Mode 3: Base-N */
    data class BaseN(
        val base: NumberBase = NumberBase.DEC,
        val expression: String = "",
        val lastValue: Int = 0,
        val hasResult: Boolean = false
    ) : ModeWorkspace()

    /** Mode 4: Matrix */
    data class MatrixMode(
        val subScreen: SubScreen = SubScreen.CALC,
        val editingName: String = "MatA",
        val rows: Int = 2,
        val cols: Int = 2,
        val cursorRow: Int = 0,
        val cursorCol: Int = 0,
        val cellInput: String = "",
        val calcExpr: String = "",
        val resultMatrix: MatrixData? = null,
        val resultScalar: Double? = null
    ) : ModeWorkspace() {
        enum class SubScreen { PICK_DIM_ROWS, PICK_DIM_COLS, EDIT_GRID, CALC, RESULT_VIEW }
    }

    /** Mode 5: Vector */
    data class VectorMode(
        val subScreen: SubScreen = SubScreen.CALC,
        val editingName: String = "VctA",
        val dim: Int = 3,
        val cursorIdx: Int = 0,
        val cellInput: String = "",
        val calcExpr: String = "",
        val resultVector: VectorData? = null,
        val resultScalar: Double? = null
    ) : ModeWorkspace() {
        enum class SubScreen { PICK_DIM, EDIT_VEC, CALC, RESULT_VIEW }
    }

    /** Mode 6: Statistics */
    data class StatMode(
        val subScreen: SubScreen = SubScreen.SELECT_TYPE,
        val statType: StatType = StatType.ONE_VAR,
        val rows: List<StatRow> = listOf(StatRow(0.0, 0.0, 1.0)),
        val cursorRow: Int = 0,
        val cursorCol: Int = 0, // 0=x, 1=y, 2=freq
        val cellInput: String = "",
        val summaryLines: List<Pair<String, String>> = emptyList(),
        val summaryScroll: Int = 0
    ) : ModeWorkspace() {
        enum class SubScreen { SELECT_TYPE, EDIT_TABLE, SUMMARY }
    }

    /** Mode 7: Table */
    data class TableMode(
        val subScreen: SubScreen = SubScreen.EDIT_FX,
        val fDoc: MathDocument = MathDocument(),
        val gDoc: MathDocument = MathDocument(),
        val startStr: String = "1",
        val endStr: String = "5",
        val stepStr: String = "1",
        val rangeField: Int = 0, // 0=start, 1=end, 2=step
        val rangeInput: String = "",
        val entries: List<TableEntry> = emptyList(),
        val tableScroll: Int = 0
    ) : ModeWorkspace() {
        enum class SubScreen { EDIT_FX, EDIT_GX, RANGE, RESULTS }
    }

    /** Mode 8: Equation / Function */
    data class EquationMode(
        val subScreen: SubScreen = SubScreen.SELECT_KIND,
        val isLinear: Boolean = true,
        val size: Int = 2, // unknowns (2..4) or degree (2..4)
        val coeffs: List<Double> = emptyList(),
        val cursorIdx: Int = 0,
        val cellInput: String = "",
        val resultLines: List<Pair<String, String>> = emptyList(),
        val resultScroll: Int = 0
    ) : ModeWorkspace() {
        enum class SubScreen { SELECT_KIND, SELECT_SIZE, EDIT_COEFFS, RESULTS }
    }

    /** Mode 9: Inequality */
    data class InequalityMode(
        val subScreen: SubScreen = SubScreen.SELECT_DEGREE,
        val degree: Int = 2,
        val op: InequalityOp = InequalityOp.GT,
        val coeffs: List<Double> = listOf(1.0, 0.0, 0.0),
        val cursorIdx: Int = 0,
        val cellInput: String = "",
        val solutionText: String = ""
    ) : ModeWorkspace() {
        enum class SubScreen { SELECT_DEGREE, SELECT_OP, EDIT_COEFFS, RESULTS }
    }

    /** Mode 0: Ratio */
    data class RatioMode(
        val subScreen: SubScreen = SubScreen.SELECT_FORM,
        val form: RatioForm = RatioForm.A_B_EQ_X_D,
        val values: List<Double> = listOf(1.0, 1.0, 1.0), // [A, B, D] or [A, B, C]
        val cursorIdx: Int = 0,
        val cellInput: String = "",
        val resultExact: ExactReal? = null,
        val showDecimal: Boolean = false
    ) : ModeWorkspace() {
        enum class SubScreen { SELECT_FORM, EDIT_VALUES, RESULTS }
    }
}

data class CalculatorState(
    val isPoweredOn: Boolean = true,
    val mode: CalcMode = CalcMode.CALCULATE,
    val settings: CalcSettings = CalcSettings(),
    val shiftActive: Boolean = false,
    val alphaActive: Boolean = false,
    val stoActive: Boolean = false,
    val document: MathDocument = MathDocument(),
    val lastResult: CalcValue? = null,
    val resultDisplayMode: ResultDisplayMode = ResultDisplayMode.STANDARD,
    val engShiftSteps: Int = 0,
    val justEvaluated: Boolean = false,
    val hasMemoryM: Boolean = false,
    val history: List<HistoryItem> = emptyList(),
    val historyIndex: Int = -1,
    val overlay: LcdOverlay = LcdOverlay.None,
    val workspace: ModeWorkspace = ModeWorkspace.StandardExpr,
    val statusToast: String? = null
)
