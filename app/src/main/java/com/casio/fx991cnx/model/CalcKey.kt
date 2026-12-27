package com.casio.fx991cnx.model

/**
 * Every physical button on the Casio fx-991CN X (46 keys + 4-way D-pad = 50 inputs).
 */
enum class KeyId {
    // Top control cluster
    SHIFT, ALPHA, MENU, ON,
    UP, DOWN, LEFT, RIGHT,
    OPTN, CALC, INTEGRAL, VAR_X,

    // Scientific row 1 (6 keys)
    FRAC, SQRT, X2, XPOW, LOG_BASE, LN,

    // Scientific row 2 (6 keys)
    NEG, DMS, XINV, SIN, COS, TAN,

    // Scientific row 3 (6 keys)
    STO, ENG, LPAREN, RPAREN, SD, MPLUS,

    // Numeric & operator block (4 rows × 5 keys = 20 keys)
    D7, D8, D9, DEL, AC,
    D4, D5, D6, MUL, DIV,
    D1, D2, D3, PLUS, MINUS,
    D0, DOT, EXP10, ANS, EQUALS
}

enum class KeyStyle {
    CONTROL_PILL,      // SHIFT, ALPHA, MENU, ON
    SCIENTIFIC_DARK,   // OPTN..M+
    NUMERIC_LIGHT,     // 0-9, ., ×10^x, Ans, =, +, -, ×, ÷
    ACCENT_BLUE        // DEL, AC (signature ClassWiz metallic blue)
}

data class KeySpec(
    val id: KeyId,
    val primary: String,
    val shiftLabel: String = "",
    val alphaLabel: String = "",
    val specialLabel: String = "",      // Purple (Complex) or Blue (Base-N) sub-legend
    val isComplexLegend: Boolean = false,
    val isBaseNLegend: Boolean = false,
    val style: KeyStyle
)

object Fx991CnxKeyLayout {

    val topLeftRow1 = listOf(
        KeySpec(KeyId.SHIFT, "SHIFT", style = KeyStyle.CONTROL_PILL),
        KeySpec(KeyId.ALPHA, "ALPHA", style = KeyStyle.CONTROL_PILL)
    )

    val topRightRow1 = listOf(
        KeySpec(KeyId.MENU, "菜单", shiftLabel = "设置", style = KeyStyle.CONTROL_PILL),
        KeySpec(KeyId.ON, "开机", style = KeyStyle.CONTROL_PILL)
    )

    val topLeftRow2 = listOf(
        KeySpec(KeyId.OPTN, "OPTN", style = KeyStyle.SCIENTIFIC_DARK),
        KeySpec(KeyId.CALC, "CALC", shiftLabel = "SOLVE", alphaLabel = "=", style = KeyStyle.SCIENTIFIC_DARK)
    )

    val topRightRow2 = listOf(
        KeySpec(KeyId.INTEGRAL, "∫□", shiftLabel = "d/dx", alphaLabel = ":", style = KeyStyle.SCIENTIFIC_DARK),
        KeySpec(KeyId.VAR_X, "x", shiftLabel = "∑", style = KeyStyle.SCIENTIFIC_DARK)
    )

    val sciRow1 = listOf(
        KeySpec(KeyId.FRAC, "■/□", shiftLabel = "□■/□", style = KeyStyle.SCIENTIFIC_DARK),
        KeySpec(KeyId.SQRT, "√□", shiftLabel = "³√□", style = KeyStyle.SCIENTIFIC_DARK),
        KeySpec(KeyId.X2, "x²", shiftLabel = "x³", specialLabel = "DEC", isBaseNLegend = true, style = KeyStyle.SCIENTIFIC_DARK),
        KeySpec(KeyId.XPOW, "x^□", shiftLabel = "□√□", specialLabel = "HEX", isBaseNLegend = true, style = KeyStyle.SCIENTIFIC_DARK),
        KeySpec(KeyId.LOG_BASE, "log□□", shiftLabel = "10^□", specialLabel = "BIN", isBaseNLegend = true, style = KeyStyle.SCIENTIFIC_DARK),
        KeySpec(KeyId.LN, "ln", shiftLabel = "e^□", specialLabel = "OCT", isBaseNLegend = true, style = KeyStyle.SCIENTIFIC_DARK)
    )

    val sciRow2 = listOf(
        KeySpec(KeyId.NEG, "(−)", shiftLabel = "∠", alphaLabel = "A", style = KeyStyle.SCIENTIFIC_DARK),
        KeySpec(KeyId.DMS, "°'″", shiftLabel = "FACT", alphaLabel = "B", style = KeyStyle.SCIENTIFIC_DARK),
        KeySpec(KeyId.XINV, "x⁻¹", shiftLabel = "x!", alphaLabel = "C", style = KeyStyle.SCIENTIFIC_DARK),
        KeySpec(KeyId.SIN, "sin", shiftLabel = "sin⁻¹", alphaLabel = "D", style = KeyStyle.SCIENTIFIC_DARK),
        KeySpec(KeyId.COS, "cos", shiftLabel = "cos⁻¹", alphaLabel = "E", style = KeyStyle.SCIENTIFIC_DARK),
        KeySpec(KeyId.TAN, "tan", shiftLabel = "tan⁻¹", alphaLabel = "F", style = KeyStyle.SCIENTIFIC_DARK)
    )

    val sciRow3 = listOf(
        KeySpec(KeyId.STO, "STO", shiftLabel = "RECALL", style = KeyStyle.SCIENTIFIC_DARK),
        KeySpec(KeyId.ENG, "ENG", shiftLabel = "←", specialLabel = "i", isComplexLegend = true, style = KeyStyle.SCIENTIFIC_DARK),
        KeySpec(KeyId.LPAREN, "(", shiftLabel = "Abs", style = KeyStyle.SCIENTIFIC_DARK),
        KeySpec(KeyId.RPAREN, ")", shiftLabel = ",", alphaLabel = "x", style = KeyStyle.SCIENTIFIC_DARK),
        KeySpec(KeyId.SD, "S⇔D", shiftLabel = "ab/c⇔", alphaLabel = "y", style = KeyStyle.SCIENTIFIC_DARK),
        KeySpec(KeyId.MPLUS, "M+", shiftLabel = "M−", alphaLabel = "M", style = KeyStyle.SCIENTIFIC_DARK)
    )

    val numRows = listOf(
        listOf(
            KeySpec(KeyId.D7, "7", shiftLabel = "常数", style = KeyStyle.NUMERIC_LIGHT),
            KeySpec(KeyId.D8, "8", shiftLabel = "转换", style = KeyStyle.NUMERIC_LIGHT),
            KeySpec(KeyId.D9, "9", shiftLabel = "重设", style = KeyStyle.NUMERIC_LIGHT),
            KeySpec(KeyId.DEL, "DEL", shiftLabel = "INS", alphaLabel = "撤销", style = KeyStyle.ACCENT_BLUE),
            KeySpec(KeyId.AC, "AC", shiftLabel = "关机", style = KeyStyle.ACCENT_BLUE)
        ),
        listOf(
            KeySpec(KeyId.D4, "4", style = KeyStyle.NUMERIC_LIGHT),
            KeySpec(KeyId.D5, "5", style = KeyStyle.NUMERIC_LIGHT),
            KeySpec(KeyId.D6, "6", shiftLabel = "÷R", style = KeyStyle.NUMERIC_LIGHT),
            KeySpec(KeyId.MUL, "×", shiftLabel = "nPr", style = KeyStyle.NUMERIC_LIGHT),
            KeySpec(KeyId.DIV, "÷", shiftLabel = "nCr", style = KeyStyle.NUMERIC_LIGHT)
        ),
        listOf(
            KeySpec(KeyId.D1, "1", style = KeyStyle.NUMERIC_LIGHT),
            KeySpec(KeyId.D2, "2", style = KeyStyle.NUMERIC_LIGHT),
            KeySpec(KeyId.D3, "3", style = KeyStyle.NUMERIC_LIGHT),
            KeySpec(KeyId.PLUS, "+", shiftLabel = "Pol", style = KeyStyle.NUMERIC_LIGHT),
            KeySpec(KeyId.MINUS, "−", shiftLabel = "Rec", style = KeyStyle.NUMERIC_LIGHT)
        ),
        listOf(
            KeySpec(KeyId.D0, "0", shiftLabel = "Rnd", style = KeyStyle.NUMERIC_LIGHT),
            KeySpec(KeyId.DOT, ".", shiftLabel = "Ran#", alphaLabel = "RanInt", style = KeyStyle.NUMERIC_LIGHT),
            KeySpec(KeyId.EXP10, "×10ˣ", shiftLabel = "π", alphaLabel = "e", style = KeyStyle.NUMERIC_LIGHT),
            KeySpec(KeyId.ANS, "Ans", shiftLabel = "%", alphaLabel = "PreAns", style = KeyStyle.NUMERIC_LIGHT),
            KeySpec(KeyId.EQUALS, "=", shiftLabel = "≈", style = KeyStyle.NUMERIC_LIGHT)
        )
    )
}
