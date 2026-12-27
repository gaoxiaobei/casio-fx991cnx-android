package com.casio.fx991cnx.engine.modes

import com.casio.fx991cnx.engine.*
import kotlin.math.*

// =========================================================================
// Mode 7: 表格 (Table)
// =========================================================================
data class TableEntry(val x: Double, val fx: Double?, val gx: Double?)

// =========================================================================
// Mode 8: 方程/函数 (Equation / Function)
// =========================================================================
sealed class LinearSystemSolution {
    data class Unique(val values: List<Double>) : LinearSystemSolution()
    object NoSolution : LinearSystemSolution()
    object InfiniteSolutions : LinearSystemSolution()
}

data class PolyRoot(val re: Double, val im: Double) {
    val isReal: Boolean get() = abs(im) < 1e-9
}

data class PolynomialSolution(
    val roots: List<PolyRoot>,
    val quadraticVertex: Triple<String, Double, Double>? = null // ("极小值"/"极大值", xV, yV)
)

// =========================================================================
// Mode 9: 不等式 (Inequality)
// =========================================================================
enum class InequalityOp(val symbol: String) {
    GT("> 0"),
    LT("< 0"),
    GTE("≥ 0"),
    LTE("≤ 0")
}

// =========================================================================
// Mode 0: 比例 (Ratio)
// =========================================================================
enum class RatioForm(val label: String) {
    A_B_EQ_X_D("A : B = X : D"),
    A_B_EQ_C_X("A : B = C : X")
}

object EquationInequalityRatioEngine {

    /**
     * Mode 7: Generate function table for f(x) and optional g(x).
     */
    fun generateTable(
        fExpr: String,
        gExpr: String?,
        start: Double,
        end: Double,
        step: Double,
        evaluator: MathEvaluator
    ): List<TableEntry> {
        if (step == 0.0) throw ArithmeticException("Math ERROR")
        if ((end - start) / step < 0) throw ArithmeticException("Math ERROR")
        val count = floor((end - start) / step + 1e-9).toInt() + 1
        if (count > 45) throw ArithmeticException("Insufficient MEM") // Authentic Casio 45-row limit (or 30 for 2 funcs)
        val rows = mutableListOf<TableEntry>()
        for (i in 0 until count) {
            val x = start + i * step
            val cleanX = if (abs(x) < 1e-13) 0.0 else x
            val fx = try { evaluator.evaluateAtX(fExpr, cleanX) } catch (_: Exception) { null }
            val gx = if (!gExpr.isNullOrBlank()) {
                try { evaluator.evaluateAtX(gExpr, cleanX) } catch (_: Exception) { null }
            } else null
            rows.add(TableEntry(cleanX, fx, gx))
        }
        return rows
    }

    /**
     * Mode 8-1: Solve 2, 3, or 4 simultaneous linear equations via Gaussian elimination with partial pivoting.
     */
    fun solveLinearSystem(aMatrix: List<List<Double>>, bVec: List<Double>): LinearSystemSolution {
        val n = bVec.size
        require(n in 2..4 && aMatrix.size == n && aMatrix.all { it.size == n })
        val aug = Array(n) { r -> DoubleArray(n + 1) { c -> if (c < n) aMatrix[r][c] else bVec[r] } }

        var rank = 0
        for (col in 0 until n) {
            var pivot = rank
            for (r in rank + 1 until n) {
                if (abs(aug[r][col]) > abs(aug[pivot][col])) pivot = r
            }
            if (abs(aug[pivot][col]) < 1e-12) continue
            val tmp = aug[rank]; aug[rank] = aug[pivot]; aug[pivot] = tmp
            val pv = aug[rank][col]
            for (c in col..n) aug[rank][c] /= pv
            for (r in 0 until n) {
                if (r != rank) {
                    val factor = aug[r][col]
                    for (c in col..n) aug[r][c] -= factor * aug[rank][c]
                }
            }
            rank++
        }

        if (rank < n) {
            for (r in rank until n) {
                if (abs(aug[r][n]) > 1e-9) return LinearSystemSolution.NoSolution
            }
            return LinearSystemSolution.InfiniteSolutions
        }

        return LinearSystemSolution.Unique(List(n) { r ->
            val v = aug[r][n]
            if (abs(v) < 1e-13) 0.0 else v
        })
    }

    /**
     * Mode 8-2: Solve polynomial equation of degree 2, 3, or 4.
     * Coefficients given in descending order: [a_n, a_{n-1}, ..., a_0].
     */
    fun solvePolynomial(coeffs: List<Double>, includeComplex: Boolean = true): PolynomialSolution {
        require(coeffs.size in 3..5) { "Degree must be 2..4" }
        val a0 = coeffs[0]
        if (abs(a0) < 1e-14) throw ArithmeticException("Math ERROR")

        val degree = coeffs.size - 1
        val roots: List<PolyRoot> = when (degree) {
            2 -> solveQuadratic(coeffs[0], coeffs[1], coeffs[2])
            3 -> solveCubic(coeffs[0], coeffs[1], coeffs[2], coeffs[3])
            4 -> solveQuarticDurandKerner(coeffs)
            else -> emptyList()
        }

        val cleaned = roots.map { r ->
            val re = if (abs(r.re) < 1e-11) 0.0 else r.re
            val im = if (abs(r.im) < 1e-9) 0.0 else r.im
            PolyRoot(re, im)
        }.let { list ->
            if (includeComplex) list else list.filter { it.isReal }
        }

        val vertex = if (degree == 2) {
            val a = coeffs[0]; val b = coeffs[1]; val c = coeffs[2]
            val xv = -b / (2.0 * a)
            val yv = a * xv * xv + b * xv + c
            val kind = if (a > 0) "Min" else "Max"
            Triple(kind, if (abs(xv) < 1e-13) 0.0 else xv, if (abs(yv) < 1e-13) 0.0 else yv)
        } else null

        return PolynomialSolution(cleaned, vertex)
    }

    private fun solveQuadratic(a: Double, b: Double, c: Double): List<PolyRoot> {
        val disc = b * b - 4.0 * a * c
        return when {
            disc > 1e-12 -> {
                val s = sqrt(disc)
                listOf(PolyRoot((-b + s) / (2.0 * a), 0.0), PolyRoot((-b - s) / (2.0 * a), 0.0))
            }
            abs(disc) <= 1e-12 -> {
                val r = -b / (2.0 * a)
                listOf(PolyRoot(r, 0.0))
            }
            else -> {
                val re = -b / (2.0 * a)
                val im = sqrt(-disc) / (2.0 * a)
                listOf(PolyRoot(re, abs(im)), PolyRoot(re, -abs(im)))
            }
        }
    }

    private fun solveCubic(a: Double, b: Double, c: Double, d: Double): List<PolyRoot> {
        // Depressed cubic t^3 + p t + q = 0 where x = t - b/(3a)
        val p = (3.0 * a * c - b * b) / (3.0 * a * a)
        val q = (2.0 * b * b * b - 9.0 * a * b * c + 27.0 * a * a * d) / (27.0 * a * a * a)
        val shift = -b / (3.0 * a)
        val disc = (q * q) / 4.0 + (p * p * p) / 27.0

        return if (disc > 1e-12) {
            val sd = sqrt(disc)
            val u = cbrt(-q / 2.0 + sd)
            val v = cbrt(-q / 2.0 - sd)
            val r1 = u + v + shift
            val re = -(u + v) / 2.0 + shift
            val im = (u - v) * sqrt(3.0) / 2.0
            listOf(PolyRoot(r1, 0.0), PolyRoot(re, abs(im)), PolyRoot(re, -abs(im)))
        } else if (abs(disc) <= 1e-12) {
            val u = cbrt(-q / 2.0)
            val r1 = 2.0 * u + shift
            val r2 = -u + shift
            if (abs(r1 - r2) < 1e-10) listOf(PolyRoot(r1, 0.0))
            else listOf(PolyRoot(r1, 0.0), PolyRoot(r2, 0.0))
        } else {
            // Three distinct real roots (Casus irreducibilis via trigonometric method)
            val r = sqrt(-(p * p * p) / 27.0)
            val phi = acos((-q / (2.0 * r)).coerceIn(-1.0, 1.0))
            val m = 2.0 * cbrt(r)
            val x1 = m * cos(phi / 3.0) + shift
            val x2 = m * cos((phi + 2.0 * Math.PI) / 3.0) + shift
            val x3 = m * cos((phi + 4.0 * Math.PI) / 3.0) + shift
            listOf(x1, x2, x3).sortedDescending().map { PolyRoot(it, 0.0) }
        }
    }

    /**
     * Aberth-Ehrlich / Durand-Kerner simultaneous complex root finder for degree 4 (with monic normalization).
     */
    private fun solveQuarticDurandKerner(coeffs: List<Double>): List<PolyRoot> {
        val lead = coeffs[0]
        val p = coeffs.map { it / lead } // Monic: x^4 + p1 x^3 + p2 x^2 + p3 x + p4
        val n = 4

        fun evalPoly(zr: Double, zi: Double): Pair<Double, Double> {
            var rr = p[0]; var ri = 0.0
            for (k in 1..n) {
                val nr = rr * zr - ri * zi + p[k]
                val ni = rr * zi + ri * zr
                rr = nr; ri = ni
            }
            return rr to ri
        }

        // Cauchy bound radius for initial asymmetric circle guesses
        val radius = 1.0 + p.drop(1).maxOf { abs(it) }
        val zr = DoubleArray(n)
        val zi = DoubleArray(n)
        for (k in 0 until n) {
            val angle = 2.0 * Math.PI * k / n + 0.173
            zr[k] = radius * cos(angle)
            zi[k] = radius * sin(angle)
        }

        repeat(400) {
            var maxDelta = 0.0
            for (i in 0 until n) {
                val (pr, pi) = evalPoly(zr[i], zi[i])
                var dr = 1.0; var di = 0.0
                for (j in 0 until n) {
                    if (j != i) {
                        val diffR = zr[i] - zr[j]
                        val diffI = zi[i] - zi[j]
                        val nr = dr * diffR - di * diffI
                        val ni = dr * diffI + di * diffR
                        dr = nr; di = ni
                    }
                }
                val denom = dr * dr + di * di
                if (denom > 1e-30) {
                    val wr = (pr * dr + pi * di) / denom
                    val wi = (pi * dr - pr * di) / denom
                    zr[i] -= wr
                    zi[i] -= wi
                    maxDelta = max(maxDelta, hypot(wr, wi))
                }
            }
            if (maxDelta < 1e-13) return@repeat
        }

        return (0 until n).map { i -> PolyRoot(zr[i], zi[i]) }
            .sortedWith(compareByDescending<PolyRoot> { it.isReal }.thenByDescending { it.re })
    }

    /**
     * Mode 9: Solve polynomial inequality P(x) > 0, < 0, >= 0, <= 0 of degree 2, 3, or 4.
     * Returns authentic formatted solution string (e.g. "x < −2, 1 < x" or "−1 ≤ x ≤ 3").
     */
    fun solveInequality(
        coeffs: List<Double>,
        op: InequalityOp,
        settings: CalcSettings
    ): String {
        val polySol = solvePolynomial(coeffs, includeComplex = false)
        val realRoots = polySol.roots
            .filter { it.isReal }
            .map { it.re }
            .sorted()
            .fold(mutableListOf<Double>()) { acc, r ->
                if (acc.isEmpty() || abs(r - acc.last()) > 1e-6) acc.add(r)
                acc
            }

        fun evalP(x: Double): Double {
            var res = 0.0
            for (c in coeffs) res = res * x + c
            return res
        }

        fun satisfiesStrict(valP: Double): Boolean = when (op) {
            InequalityOp.GT, InequalityOp.GTE -> valP > 1e-11
            InequalityOp.LT, InequalityOp.LTE -> valP < -1e-11
        }

        val inclusive = op == InequalityOp.GTE || op == InequalityOp.LTE

        // Build test intervals separated by real roots
        val boundaries = listOf(Double.NEGATIVE_INFINITY) + realRoots + listOf(Double.POSITIVE_INFINITY)
        val intervalActive = BooleanArray(boundaries.size - 1) { idx ->
            val lo = boundaries[idx]
            val hi = boundaries[idx + 1]
            val sample = when {
                lo.isInfinite() && hi.isInfinite() -> 0.0
                lo.isInfinite() -> hi - 1.0
                hi.isInfinite() -> lo + 1.0
                else -> 0.5 * (lo + hi)
            }
            satisfiesStrict(evalP(sample))
        }

        val rootIncluded = BooleanArray(realRoots.size) { inclusive }

        // Merge adjacent active intervals if separating root is also included
        data class Seg(val lo: Double, val loInc: Boolean, val hi: Double, val hiInc: Boolean)
        val segments = mutableListOf<Seg>()
        var idx = 0
        while (idx < intervalActive.size) {
            if (intervalActive[idx]) {
                val startLo = boundaries[idx]
                val startInc = idx > 0 && rootIncluded[idx - 1]
                var endIdx = idx
                while (endIdx + 1 < intervalActive.size && intervalActive[endIdx + 1] && rootIncluded[endIdx]) {
                    endIdx++
                }
                val endHi = boundaries[endIdx + 1]
                val endInc = endIdx < realRoots.size && rootIncluded[endIdx]
                segments.add(Seg(startLo, startInc, endHi, endInc))
                idx = endIdx + 1
            } else {
                // Check isolated point if inclusive (e.g. x^2 <= 0 -> x = 0)
                if (idx < realRoots.size && rootIncluded[idx]) {
                    val prevActive = intervalActive[idx]
                    val nextActive = idx + 1 < intervalActive.size && intervalActive[idx + 1]
                    if (!prevActive && !nextActive) {
                        val r = realRoots[idx]
                        segments.add(Seg(r, true, r, true))
                    }
                }
                idx++
            }
        }

        if (segments.isEmpty()) {
            return settings.tr("无解", "No Solution")
        }
        if (segments.size == 1 && segments[0].lo.isInfinite() && segments[0].hi.isInfinite()) {
            return settings.tr("所有实数", "All Real Numbers")
        }

        val fmt: (Double) -> String = { CasioFormatter.formatDouble(it, settings) }
        return segments.joinToString(", ") { seg ->
            when {
                seg.lo == seg.hi -> "x = ${fmt(seg.lo)}"
                seg.lo.isInfinite() -> "x ${if (seg.hiInc) "≤" else "<"} ${fmt(seg.hi)}"
                seg.hi.isInfinite() -> "${fmt(seg.lo)} ${if (seg.loInc) "≤" else "<"} x"
                else -> "${fmt(seg.lo)} ${if (seg.loInc) "≤" else "<"} x ${if (seg.hiInc) "≤" else "<"} ${fmt(seg.hi)}"
            }
        }
    }

    /**
     * Mode 0: Ratio solver:
     * - A : B = X : D  =>  X = A * D / B
     * - A : B = C : X  =>  X = B * C / A
     */
    fun solveRatio(form: RatioForm, a: ExactReal, b: ExactReal, third: ExactReal): ExactReal {
        return when (form) {
            RatioForm.A_B_EQ_X_D -> (a * third) / b
            RatioForm.A_B_EQ_C_X -> (b * third) / a
        }
    }
}
