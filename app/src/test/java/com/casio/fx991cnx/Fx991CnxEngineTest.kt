package com.casio.fx991cnx

import com.casio.fx991cnx.controller.CalculatorController
import com.casio.fx991cnx.editor.MathDocument
import com.casio.fx991cnx.editor.MathNode
import com.casio.fx991cnx.engine.*
import com.casio.fx991cnx.engine.modes.*
import com.casio.fx991cnx.model.KeyId
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sqrt

class Fx991CnxEngineTest {

    private fun evalReal(expr: String, settings: CalcSettings = CalcSettings()): CalcValue {
        return MathEvaluator(settings, VariableStore(), complexMode = false).evaluate(expr)
    }

    private fun evalComplex(expr: String, settings: CalcSettings = CalcSettings()): CalcValue {
        return MathEvaluator(settings, VariableStore(), complexMode = true).evaluate(expr)
    }

    @Test
    fun testExactRationalsAndSurds() {
        val settings = CalcSettings()
        val fracSum = evalReal("frac(1,3)+frac(1,6)", settings)
        assertEquals("1/2", CasioFormatter.formatValue(fracSum, settings, ResultDisplayMode.STANDARD))
        assertEquals("0.5", CasioFormatter.formatValue(fracSum, settings, ResultDisplayMode.DECIMAL))

        val mixed = evalReal("frac(7,3)", settings)
        assertEquals("2 1/3", CasioFormatter.formatValue(mixed, settings, ResultDisplayMode.MIXED_FRACTION))

        val sqrt24 = evalReal("sqrt(24)", settings)
        assertEquals("2√(6)", CasioFormatter.formatValue(sqrt24, settings, ResultDisplayMode.STANDARD))

        val rationalized = evalReal("frac(1,sqrt(2)+1)", settings)
        assertEquals("−1+√(2)", CasioFormatter.formatValue(rationalized, settings, ResultDisplayMode.STANDARD))
    }

    @Test
    fun testExactTrigonometryAndAngleUnits() {
        val degSettings = CalcSettings(angleUnit = AngleUnit.DEG)
        assertEquals("√(2)/2", CasioFormatter.formatValue(evalReal("sin(45)", degSettings), degSettings, ResultDisplayMode.STANDARD))
        assertEquals("√(3)/2", CasioFormatter.formatValue(evalReal("cos(30)", degSettings), degSettings, ResultDisplayMode.STANDARD))
        assertEquals("√(3)", CasioFormatter.formatValue(evalReal("tan(60)", degSettings), degSettings, ResultDisplayMode.STANDARD))
        assertEquals("30", CasioFormatter.formatValue(evalReal("asin(0.5)", degSettings), degSettings, ResultDisplayMode.STANDARD))

        val radSettings = CalcSettings(angleUnit = AngleUnit.RAD)
        assertEquals("π/4", CasioFormatter.formatValue(evalReal("atan(1)", radSettings), radSettings, ResultDisplayMode.STANDARD))
        assertEquals("1/2", CasioFormatter.formatValue(evalReal("sin(frac(π,6))", radSettings), radSettings, ResultDisplayMode.STANDARD))
    }

    @Test
    fun testPrecedenceCombinatoricsDivRAndFact() {
        val settings = CalcSettings()
        // Right-associative power: 2^3^2 = 512
        assertEquals("512", CasioFormatter.formatValue(evalReal("2^3^2", settings), settings))
        // Implicit multiplication: 2(3+4) = 14
        assertEquals("14", CasioFormatter.formatValue(evalReal("2(3+4)", settings), settings))
        // Factorials, nPr, nCr
        assertEquals("120", CasioFormatter.formatValue(evalReal("5!", settings), settings))
        assertEquals("60", CasioFormatter.formatValue(evalReal("5nPr3", settings), settings))
        assertEquals("10", CasioFormatter.formatValue(evalReal("5nCr3", settings), settings))
        // Half-integer factorial (0.5)! = sqrt(pi)/2
        val halfFact = (evalReal("0.5!", settings) as CalcValue.Real).doubleValue
        assertEquals(sqrt(PI) / 2.0, halfFact, 1e-9)
        // Euclidean division ÷R
        assertEquals("Q=3, R=2", CasioFormatter.formatValue(evalReal("17÷R5", settings), settings))
        // Prime factorization FACT
        val pf = CasioFormatter.factorize(360)
        assertEquals("2³×3²×5", CasioFormatter.formatPrimeFactors(pf))
        // DMS input
        assertEquals(30.5, (evalReal("30°30°0°", settings) as CalcValue.Real).doubleValue, 1e-9)
    }

    @Test
    fun testNumericalCalculusAndSolve() {
        val radSettings = CalcSettings(angleUnit = AngleUnit.RAD)
        // Definite integral ∫_0^1 x^2 dx = 1/3
        val integral = (evalReal("∫(x^2,0,1)", radSettings) as CalcValue.Real).doubleValue
        assertEquals(1.0 / 3.0, integral, 1e-9)

        // Numerical derivative d/dx(x^3)|_{x=2} = 12
        val deriv = (evalReal("d/dx(x^3,2)", radSettings) as CalcValue.Real).doubleValue
        assertEquals(12.0, deriv, 1e-7)

        // Summation Σ_{x=1}^{100} x = 5050
        assertEquals("5050", CasioFormatter.formatValue(evalReal("Σ(x,1,100)", radSettings), radSettings))

        // SOLVE cos(x) = x in RAD -> 0.7390851332
        val ev = MathEvaluator(radSettings, VariableStore(), complexMode = false)
        val sol = ev.solveEquation("cos(x)=x", "x", 0.5)
        assertEquals(0.7390851332, sol.root, 1e-7)
        assertTrue(abs(sol.residual) < 1e-7)
    }

    @Test
    fun testComplexNumbersMode2() {
        val degSettings = CalcSettings(angleUnit = AngleUnit.DEG)
        val prod = evalComplex("(1+i)(2-i)", degSettings) as CalcValue.Complex
        assertEquals(3.0, prod.re, 1e-9)
        assertEquals(1.0, prod.im, 1e-9)

        val polar = evalComplex("2∠60", degSettings) as CalcValue.Complex
        assertEquals(1.0, polar.re, 1e-9)
        assertEquals(sqrt(3.0), polar.im, 1e-9)

        val argVal = (evalComplex("arg(1+i)", degSettings) as CalcValue.Real).doubleValue
        assertEquals(45.0, argVal, 1e-9)

        val conj = evalComplex("Conjg(3+4i)", degSettings) as CalcValue.Complex
        assertEquals(3.0, conj.re, 1e-9)
        assertEquals(-4.0, conj.im, 1e-9)
    }

    @Test
    fun testBaseNMode3() {
        val engine = BaseNEngine()
        assertEquals(256, engine.evaluate("FF+1", NumberBase.HEX))
        assertEquals("100", engine.format(256, NumberBase.HEX))
        assertEquals(0b1010 and 0b1100, engine.evaluate("1010 and 1100", NumberBase.BIN))
        assertEquals(-1, engine.evaluate("Not(0)", NumberBase.DEC))
        assertEquals(10, engine.evaluate("d10", NumberBase.HEX))
    }

    @Test
    fun testMatrixMode4AndVectorMode5() {
        val mStore = MatrixStore()
        val matA = MatrixData(2, 2, listOf(listOf(4.0, 7.0), listOf(2.0, 6.0)))
        mStore.set("MatA", matA)
        val mEval = MatrixExpressionEvaluator(mStore)
        assertEquals(10.0, (mEval.evaluate("Det(MatA)") as MatrixEvalResult.Scalar).value, 1e-9)
        val prodId = (mEval.evaluate("MatA×MatA⁻¹") as MatrixEvalResult.Mat).matrix
        assertEquals(1.0, prodId[0, 0], 1e-9)
        assertEquals(0.0, prodId[0, 1], 1e-9)
        assertEquals(1.0, prodId[1, 1], 1e-9)

        val vStore = VectorStore()
        vStore.set("VctA", VectorData(listOf(1.0, 0.0, 0.0)))
        vStore.set("VctB", VectorData(listOf(0.0, 1.0, 0.0)))
        val vEval = VectorExpressionEvaluator(vStore, AngleUnit.DEG)
        assertEquals(0.0, (vEval.evaluate("VctA·VctB") as VectorEvalResult.Scalar).value, 1e-9)
        assertEquals(90.0, (vEval.evaluate("Angle(VctA,VctB)") as VectorEvalResult.Scalar).value, 1e-9)
        val cross = (vEval.evaluate("VctA×VctB") as VectorEvalResult.Vec).vector
        assertEquals(listOf(0.0, 0.0, 1.0), cross.components)
    }

    @Test
    fun testStatisticsMode6() {
        val rows = listOf(StatRow(10.0), StatRow(20.0), StatRow(30.0), StatRow(40.0), StatRow(50.0))
        val s1 = StatisticsEngine.computeOneVar(rows, useFreq = false)
        assertEquals(30.0, s1.meanX, 1e-9)
        assertEquals(30.0, s1.median, 1e-9)
        assertEquals(15.0, s1.q1, 1e-9)
        assertEquals(45.0, s1.q3, 1e-9)
        assertEquals(sqrt(200.0), s1.popStdX, 1e-9)

        val regRows = listOf(StatRow(1.0, 3.0), StatRow(2.0, 5.0), StatRow(3.0, 7.0))
        val lin = StatisticsEngine.computeRegression(StatType.LINEAR, regRows, useFreq = false)
        assertEquals(1.0, lin.a, 1e-9)
        assertEquals(2.0, lin.b, 1e-9)
        assertEquals(1.0, lin.r!!, 1e-9)
    }

    @Test
    fun testEquationInequalityTableAndRatioModes7To10() {
        val settings = CalcSettings()
        // Mode 7: Table
        val ev = MathEvaluator(settings, VariableStore())
        val tbl = EquationInequalityRatioEngine.generateTable("x^2", "2x", 1.0, 3.0, 1.0, ev)
        assertEquals(3, tbl.size)
        assertEquals(9.0, tbl[2].fx!!, 1e-9)
        assertEquals(6.0, tbl[2].gx!!, 1e-9)

        // Mode 8: 2x2 Linear System: x+y=5, x-y=1 => x=3, y=2
        val lin = EquationInequalityRatioEngine.solveLinearSystem(
            listOf(listOf(1.0, 1.0), listOf(1.0, -1.0)),
            listOf(5.0, 1.0)
        ) as LinearSystemSolution.Unique
        assertEquals(3.0, lin.values[0], 1e-9)
        assertEquals(2.0, lin.values[1], 1e-9)

        // Mode 8: Quadratic x^2 - 5x + 6 = 0 => roots 3, 2, Min vertex (2.5, -0.25)
        val quad = EquationInequalityRatioEngine.solvePolynomial(listOf(1.0, -5.0, 6.0))
        assertEquals(3.0, quad.roots[0].re, 1e-9)
        assertEquals(2.0, quad.roots[1].re, 1e-9)
        assertEquals(2.5, quad.quadraticVertex!!.second, 1e-9)
        assertEquals(-0.25, quad.quadraticVertex!!.third, 1e-9)

        // Mode 8: Quartic (x-1)(x-2)(x-3)(x-4) = x^4 - 10x^3 + 35x^2 - 50x + 24 = 0
        val quart = EquationInequalityRatioEngine.solvePolynomial(listOf(1.0, -10.0, 35.0, -50.0, 24.0))
        val sortedRoots = quart.roots.map { it.re }.sorted()
        assertEquals(1.0, sortedRoots[0], 1e-6)
        assertEquals(2.0, sortedRoots[1], 1e-6)
        assertEquals(3.0, sortedRoots[2], 1e-6)
        assertEquals(4.0, sortedRoots[3], 1e-6)

        // Mode 9: Inequalities
        val ineq1 = EquationInequalityRatioEngine.solveInequality(listOf(1.0, -3.0, 2.0), InequalityOp.GT, settings)
        assertEquals("x < 1, 2 < x", ineq1)
        val ineq2 = EquationInequalityRatioEngine.solveInequality(listOf(1.0, 0.0, -4.0), InequalityOp.LTE, settings)
        assertEquals("−2 ≤ x ≤ 2", ineq2)

        // Mode 0: Ratio 2:3 = X:12 => X = 8
        val ratio = EquationInequalityRatioEngine.solveRatio(
            RatioForm.A_B_EQ_X_D,
            ExactReal.Rat(Rational.of(2)),
            ExactReal.Rat(Rational.of(3)),
            ExactReal.Rat(Rational.of(12))
        )
        assertEquals(8.0, ratio.toDouble(), 1e-9)
    }

    @Test
    fun testConstantsAndConversions() {
        assertEquals(47, ConstantsAndConversions.constants.size)
        assertEquals(40, ConstantsAndConversions.conversions.size)
        val cToF = ConstantsAndConversions.conversions.first { it.label == "°C▶°F" }
        assertEquals(212.0, cToF.convert(100.0), 1e-9)
        val inToCm = ConstantsAndConversions.conversions.first { it.label == "in▶cm" }
        assertEquals(25.4, inToCm.convert(10.0), 1e-9)
    }

    @Test
    fun test2DAstAndControllerEndToEnd() {
        val ctrl = CalculatorController()
        // Enter 1 [■/□] 2 [►] + 1 [■/□] 3 [=] => 5/6
        listOf(
            KeyId.D1, KeyId.FRAC, KeyId.D2, KeyId.RIGHT,
            KeyId.PLUS,
            KeyId.D1, KeyId.FRAC, KeyId.D3,
            KeyId.EQUALS
        ).forEach { ctrl.onKeyPress(it) }

        val st = ctrl.state.value
        assertNotNull(st.lastResult)
        assertEquals("5/6", CasioFormatter.formatValue(st.lastResult!!, st.settings, st.resultDisplayMode))

        // Press S<=>D => decimal
        ctrl.onKeyPress(KeyId.SD)
        val stDec = ctrl.state.value
        assertEquals("0.8333333333", CasioFormatter.formatValue(stDec.lastResult!!, stDec.settings, stDec.resultDisplayMode))

        // Smart AST smart-fraction lifting check
        val doc = MathDocument().insertSym("5").insertSmartFraction().insertSym("2")
        assertEquals("frac(5,2)", doc.toEvalString())
        assertTrue(doc.root.nodes.first() is MathNode.Fraction)
    }
}
