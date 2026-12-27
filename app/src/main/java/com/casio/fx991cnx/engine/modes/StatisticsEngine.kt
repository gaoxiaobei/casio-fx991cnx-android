package com.casio.fx991cnx.engine.modes

import kotlin.math.*

enum class StatType(val number: Int, val zhLabel: String, val enLabel: String, val isTwoVar: Boolean) {
    ONE_VAR(1, "1: 1-变量", "1: 1-Variable", false),
    LINEAR(2, "2: y=a+bx", "2: y=a+bx", true),
    QUADRATIC(3, "3: y=a+bx+cx²", "3: y=a+bx+cx²", true),
    LOGARITHMIC(4, "4: y=a+b·ln(x)", "4: y=a+b·ln(x)", true),
    E_EXPONENTIAL(5, "5: y=a·e^(bx)", "5: y=a·e^(bx)", true),
    AB_EXPONENTIAL(6, "6: y=a·b^x", "6: y=a·b^x", true),
    POWER(7, "7: y=a·x^b", "7: y=a·x^b", true),
    INVERSE(8, "8: y=a+b/x", "8: y=a+b/x", true)
}

data class StatRow(val x: Double, val y: Double = 0.0, val freq: Double = 1.0)

data class OneVarSummary(
    val n: Double,
    val meanX: Double,
    val sumX: Double,
    val sumX2: Double,
    val popVarX: Double,
    val popStdX: Double,
    val sampleVarX: Double,
    val sampleStdX: Double,
    val minX: Double,
    val q1: Double,
    val median: Double,
    val q3: Double,
    val maxX: Double
)

data class RegressionSummary(
    val a: Double,
    val b: Double,
    val c: Double? = null,
    val r: Double? = null,
    val r2: Double? = null,
    val meanX: Double,
    val meanY: Double,
    val sumX: Double,
    val sumY: Double,
    val sumXY: Double
)

/**
 * Mode 6: 统计 (Statistics) Engine supporting 1-variable summary (13 metrics)
 * and all 7 ClassWiz regression models.
 */
object StatisticsEngine {

    fun computeOneVar(rows: List<StatRow>, useFreq: Boolean): OneVarSummary {
        if (rows.isEmpty()) throw ArithmeticException("Data Empty")
        var n = 0.0
        var sumX = 0.0
        var sumX2 = 0.0
        val expanded = mutableListOf<Double>()

        for (r in rows) {
            val f = if (useFreq) r.freq else 1.0
            if (f <= 0) continue
            n += f
            sumX += r.x * f
            sumX2 += r.x * r.x * f
            val intF = f.roundToInt().coerceIn(1, 1000)
            repeat(intF) { expanded.add(r.x) }
        }
        if (n <= 0.0 || expanded.isEmpty()) throw ArithmeticException("Math ERROR")

        val mean = sumX / n
        val popVar = max(0.0, sumX2 / n - mean * mean)
        val popStd = sqrt(popVar)
        val sampleVar = if (n > 1.0) max(0.0, (sumX2 - n * mean * mean) / (n - 1.0)) else Double.NaN
        val sampleStd = if (sampleVar.isFinite()) sqrt(sampleVar) else Double.NaN

        expanded.sort()
        val med = medianOf(expanded)
        val lower = if (expanded.size % 2 == 0) {
            expanded.subList(0, expanded.size / 2)
        } else {
            expanded.subList(0, expanded.size / 2)
        }
        val upper = if (expanded.size % 2 == 0) {
            expanded.subList(expanded.size / 2, expanded.size)
        } else {
            expanded.subList(expanded.size / 2 + 1, expanded.size)
        }
        val q1 = if (lower.isEmpty()) expanded.first() else medianOf(lower)
        val q3 = if (upper.isEmpty()) expanded.last() else medianOf(upper)

        return OneVarSummary(
            n = n,
            meanX = mean,
            sumX = sumX,
            sumX2 = sumX2,
            popVarX = popVar,
            popStdX = popStd,
            sampleVarX = sampleVar,
            sampleStdX = sampleStd,
            minX = expanded.first(),
            q1 = q1,
            median = med,
            q3 = q3,
            maxX = expanded.last()
        )
    }

    private fun medianOf(sorted: List<Double>): Double {
        val m = sorted.size
        return if (m % 2 == 1) sorted[m / 2] else 0.5 * (sorted[m / 2 - 1] + sorted[m / 2])
    }

    fun computeRegression(type: StatType, rows: List<StatRow>, useFreq: Boolean): RegressionSummary {
        if (rows.size < 2) throw ArithmeticException("Math ERROR")
        val rawN = rows.sumOf { if (useFreq) it.freq else 1.0 }
        val rawSumX = rows.sumOf { it.x * (if (useFreq) it.freq else 1.0) }
        val rawSumY = rows.sumOf { it.y * (if (useFreq) it.freq else 1.0) }
        val rawSumXY = rows.sumOf { it.x * it.y * (if (useFreq) it.freq else 1.0) }

        if (type == StatType.QUADRATIC) {
            return computeQuadraticRegression(rows, useFreq, rawN, rawSumX, rawSumY, rawSumXY)
        }

        // Linearize (x, y) -> (X, Y) according to regression model
        val transformed = rows.map { r ->
            val f = if (useFreq) r.freq else 1.0
            val tx = when (type) {
                StatType.LINEAR, StatType.E_EXPONENTIAL, StatType.AB_EXPONENTIAL -> r.x
                StatType.LOGARITHMIC, StatType.POWER -> {
                    if (r.x <= 0) throw ArithmeticException("Math ERROR")
                    ln(r.x)
                }
                StatType.INVERSE -> {
                    if (abs(r.x) < 1e-15) throw ArithmeticException("Math ERROR")
                    1.0 / r.x
                }
                else -> r.x
            }
            val ty = when (type) {
                StatType.E_EXPONENTIAL, StatType.AB_EXPONENTIAL, StatType.POWER -> {
                    if (r.y <= 0) throw ArithmeticException("Math ERROR")
                    ln(r.y)
                }
                else -> r.y
            }
            Triple(tx, ty, f)
        }

        var n = 0.0; var sx = 0.0; var sy = 0.0; var sxx = 0.0; var syy = 0.0; var sxy = 0.0
        for ((x, y, f) in transformed) {
            n += f; sx += x * f; sy += y * f
            sxx += x * x * f; syy += y * y * f; sxy += x * y * f
        }
        val denomX = n * sxx - sx * sx
        if (abs(denomX) < 1e-14) throw ArithmeticException("Math ERROR")
        val B = (n * sxy - sx * sy) / denomX
        val A = (sy - B * sx) / n
        val denomY = n * syy - sy * sy
        val r = if (denomY > 1e-14) (n * sxy - sx * sy) / sqrt(denomX * denomY) else 1.0

        val (finalA, finalB) = when (type) {
            StatType.E_EXPONENTIAL, StatType.POWER -> exp(A) to B
            StatType.AB_EXPONENTIAL -> exp(A) to exp(B)
            else -> A to B
        }
        return RegressionSummary(
            a = finalA,
            b = finalB,
            c = null,
            r = r,
            r2 = r * r,
            meanX = rawSumX / rawN,
            meanY = rawSumY / rawN,
            sumX = rawSumX,
            sumY = rawSumY,
            sumXY = rawSumXY
        )
    }

    private fun computeQuadraticRegression(
        rows: List<StatRow>,
        useFreq: Boolean,
        rawN: Double,
        rawSumX: Double,
        rawSumY: Double,
        rawSumXY: Double
    ): RegressionSummary {
        if (rows.size < 3) throw ArithmeticException("Math ERROR")
        var s0 = 0.0; var s1 = 0.0; var s2 = 0.0; var s3 = 0.0; var s4 = 0.0
        var t0 = 0.0; var t1 = 0.0; var t2 = 0.0
        for (r in rows) {
            val f = if (useFreq) r.freq else 1.0
            val x = r.x; val x2 = x * x
            s0 += f; s1 += f * x; s2 += f * x2; s3 += f * x2 * x; s4 += f * x2 * x2
            t0 += f * r.y; t1 += f * x * r.y; t2 += f * x2 * r.y
        }
        val sol = EquationInequalityRatioEngine.solveLinearSystem(
            listOf(
                listOf(s0, s1, s2),
                listOf(s1, s2, s3),
                listOf(s2, s3, s4)
            ),
            listOf(t0, t1, t2)
        )
        if (sol !is LinearSystemSolution.Unique) throw ArithmeticException("Math ERROR")
        val a = sol.values[0]; val b = sol.values[1]; val c = sol.values[2]
        val yMean = rawSumY / rawN
        var ssTot = 0.0; var ssRes = 0.0
        for (r in rows) {
            val f = if (useFreq) r.freq else 1.0
            val pred = a + b * r.x + c * r.x * r.x
            ssRes += f * (r.y - pred).pow(2)
            ssTot += f * (r.y - yMean).pow(2)
        }
        val r2 = if (ssTot > 1e-14) 1.0 - ssRes / ssTot else 1.0
        return RegressionSummary(
            a = a, b = b, c = c, r = null, r2 = r2,
            meanX = rawSumX / rawN, meanY = yMean,
            sumX = rawSumX, sumY = rawSumY, sumXY = rawSumXY
        )
    }

    fun predictY(type: StatType, reg: RegressionSummary, x: Double): Double = when (type) {
        StatType.LINEAR -> reg.a + reg.b * x
        StatType.QUADRATIC -> reg.a + reg.b * x + (reg.c ?: 0.0) * x * x
        StatType.LOGARITHMIC -> reg.a + reg.b * ln(x)
        StatType.E_EXPONENTIAL -> reg.a * exp(reg.b * x)
        StatType.AB_EXPONENTIAL -> reg.a * reg.b.pow(x)
        StatType.POWER -> reg.a * x.pow(reg.b)
        StatType.INVERSE -> reg.a + reg.b / x
        StatType.ONE_VAR -> Double.NaN
    }
}
