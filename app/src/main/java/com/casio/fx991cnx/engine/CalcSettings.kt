package com.casio.fx991cnx.engine

enum class AngleUnit(val shortLabel: String, val zhName: String, val enName: String) {
    DEG("D", "角度制 (Deg)", "Degree"),
    RAD("R", "弧度制 (Rad)", "Radian"),
    GRA("G", "百分度 (Gra)", "Gradian");

    fun toRadians(v: Double): Double = when (this) {
        DEG -> Math.toRadians(v)
        RAD -> v
        GRA -> v * Math.PI / 200.0
    }

    fun fromRadians(rad: Double): Double = when (this) {
        DEG -> Math.toDegrees(rad)
        RAD -> rad
        GRA -> rad * 200.0 / Math.PI
    }
}

enum class InputOutputFormat(val zhName: String, val enName: String, val isMathInput: Boolean, val isMathOutput: Boolean) {
    MATH_I_MATH_O("数学输入/数学输出", "MathI/MathO", true, true),
    MATH_I_DEC_O("数学输入/小数输出", "MathI/DecimalO", true, false),
    LINE_I_LINE_O("线性输入/线性输出", "LineI/LineO", false, true),
    LINE_I_DEC_O("线性输入/小数输出", "LineI/DecimalO", false, false)
}

enum class NumberFormatMode {
    NORM1, NORM2, FIX, SCI
}

enum class FractionDisplayMode(val zhName: String, val enName: String) {
    IMPROPER("假分数 (d/c)", "d/c"),
    MIXED("带分数 (a b/c)", "ab/c")
}

enum class ComplexDisplayMode(val zhName: String, val enName: String) {
    RECTANGULAR("a+bi", "a+bi"),
    POLAR("r∠θ", "r∠θ")
}

enum class LanguageMode(val zhName: String, val enName: String) {
    ZH("中文", "Chinese"),
    EN("English", "English")
}

enum class ChassisTheme(val zhName: String, val enName: String) {
    CLASSIC_BLACK("雅典黑", "Classic Black"),
    PEARL_WHITE("珍珠白", "Pearl White"),
    OCEAN_BLUE("海洋蓝", "Ocean Blue"),
    SAKURA_PINK("樱花粉", "Sakura Pink")
}

enum class CalcMode(
    val numberKey: String,
    val zhTitle: String,
    val enTitle: String,
    val iconSymbol: String
) {
    CALCULATE("1", "计算", "Calculate", "＋−\n×÷"),
    COMPLEX("2", "复数", "Complex", "i∠"),
    BASE_N("3", "基数", "Base-N", "10\n16"),
    MATRIX("4", "矩阵", "Matrix", "[□]"),
    VECTOR("5", "向量", "Vector", "→\nv"),
    STATISTICS("6", "统计", "Statistics", "∑x\nσ"),
    TABLE("7", "表格", "Table", "f(x)\ng(x)"),
    EQUATION("8", "方程/函数", "Equation", "xy=0"),
    INEQUALITY("9", "不等式", "Inequality", "x>0"),
    RATIO("0", "比例", "Ratio", "□:□")
}

data class CalcSettings(
    val ioFormat: InputOutputFormat = InputOutputFormat.MATH_I_MATH_O,
    val angleUnit: AngleUnit = AngleUnit.DEG,
    val numberFormat: NumberFormatMode = NumberFormatMode.NORM1,
    val fixDigits: Int = 3,
    val sciDigits: Int = 5,
    val engSymbol: Boolean = false,
    val fractionMode: FractionDisplayMode = FractionDisplayMode.IMPROPER,
    val complexMode: ComplexDisplayMode = ComplexDisplayMode.RECTANGULAR,
    val statFrequency: Boolean = false,
    val tableTwoFunctions: Boolean = true,
    val eqnComplexRoots: Boolean = true,
    val digitSeparator: Boolean = false,
    val language: LanguageMode = LanguageMode.ZH,
    val chassisTheme: ChassisTheme = ChassisTheme.CLASSIC_BLACK,
    val lcdContrast: Float = 0.5f,
    val hapticFeedback: Boolean = true
) {
    fun tr(zh: String, en: String): String = if (language == LanguageMode.ZH) zh else en
}
