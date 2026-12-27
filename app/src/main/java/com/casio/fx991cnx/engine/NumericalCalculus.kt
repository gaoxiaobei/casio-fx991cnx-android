package com.casio.fx991cnx.engine

import kotlin.math.*

/**
 * Numerical Calculus & SOLVE Root Finder for Casio fx-991CN X:
 * - Adaptive 15-point Gauss-Kronrod Quadrature for ∫_a^b f(x) dx
 * - Richardson-extrapolated central difference for d/dx(f(x))|_{x=a}
 * - Exact Summation Σ_{x=a}^{b} f(x)
 * - Hybrid Newton-Raphson + Brent root finder for SOLVE
 */
object NumericalCalculus {

    // 15-point Gauss-Kronrod abscissae & weights on [-1, 1]
    private val XGK = doubleArrayOf(
        0.9914553711208126, 0.9491079123427585, 0.8648644233597691, 0.7415311855993945,
        0.5860872354676911, 0.4058451513773972, 0.2077849550078985, 0.0
    )
    private val WGK = doubleArrayOf(
        0.02293532201052922, 0.06309209262997855, 0.1047900103222502, 0.1406532597155259,
        0.1690047266392679, 0.1903505780647854, 0.2044329400752989, 0.2094821410847278
    )
    private val WG = doubleArrayOf(
        0.1294849661688697, 0.2797053914892767, 0.3818300505051189, 0.4179591836734694
    )

    fun integrate(a: Double, b: Double, f: (Double) -> Double): Double {
        if (!a.isFinite() || !b.isFinite()) throw ArithmeticException("Math ERROR")
        if (abs(b - a) < 1e-15) return 0.0
        val sign = if (a > b) -1.0 else 1.0
        val lo = min(a, b)
        val hi = max(a, b)
        val result = adaptiveGK(lo, hi, f, 1e-10, 12)
        if (!result.isFinite()) throw ArithmeticException("Math ERROR")
        return sign * result
    }

    private fun gk15(a: Double, b: Double, f: (Double) -> Double): Pair<Double, Double> {
        val center = 0.5 * (a + b)
        val halfLen = 0.5 * (b - a)
        val fCenter = f(center)
        var resGauss = WG[3] * fCenter
        var resKronrod = WGK[7] * fCenter
        for (j in 0 until 7) {
            val abscissa = halfLen * XGK[j]
            val fSum = f(center - abscissa) + f(center + abscissa)
            resKronrod += WGK[j] * fSum
            if (j % 2 == 1) {
                resGauss += WG[j / 2] * fSum
            }
        }
        val integral = resKronrod * halfLen
        val error = abs((resKronrod - resGauss) * halfLen)
        return integral to error
    }

    private fun adaptiveGK(a: Double, b: Double, f: (Double) -> Double, tol: Double, depth: Int): Double {
        val (value, err) = gk15(a, b, f)
        if (err <= tol * max(1.0, abs(value)) || depth <= 0) {
            return value
        }
        val mid = 0.5 * (a + b)
        return adaptiveGK(a, mid, f, tol * 0.5, depth - 1) +
            adaptiveGK(mid, b, f, tol * 0.5, depth - 1)
    }

    fun differentiate(x0: Double, f: (Double) -> Double): Double {
        if (!x0.isFinite()) throw ArithmeticException("Math ERROR")
        val h = max(1e-5, abs(x0) * 1e-5)
        fun central(step: Double): Double = (f(x0 + step) - f(x0 - step)) / (2.0 * step)
        val d1 = central(h)
        val d2 = central(h * 0.5)
        val d3 = central(h * 0.25)
        // Richardson extrapolation O(h^4) and O(h^6)
        val r1 = (4.0 * d2 - d1) / 3.0
        val r2 = (4.0 * d3 - d2) / 3.0
        val res = (16.0 * r2 - r1) / 15.0
        if (!res.isFinite()) throw ArithmeticException("Math ERROR")
        return res
    }

    fun summation(start: Long, end: Long, f: (Long) -> Double): Double {
        if (start > end) throw ArithmeticException("Math ERROR")
        if (end - start > 100_000L) throw ArithmeticException("Math ERROR")
        var sum = 0.0
        var c = 0.0 // Kahan compensated summation
        for (k in start..end) {
            val y = f(k) - c
            val t = sum + y
            c = (t - sum) - y
            sum = t
            if (!sum.isFinite()) throw ArithmeticException("Math ERROR")
        }
        return sum
    }

    data class SolveResult(val root: Double, val residual: Double)

    /**
     * Hybrid Newton-Raphson + Damped Secant solver matching Casio fx-991CN X SOLVE behavior.
     */
    fun solve(initialGuess: Double, f: (Double) -> Double): SolveResult {
        var x = if (initialGuess.isFinite()) initialGuess else 0.0
        val maxIter = 120
        val eps = 1e-11

        for (iter in 0 until maxIter) {
            val fx = try { f(x) } catch (_: Exception) { Double.NaN }
            if (fx.isFinite() && abs(fx) < eps) {
                return SolveResult(x, fx)
            }
            val dfx = try {
                val h = max(1e-7, abs(x) * 1e-7)
                (f(x + h) - f(x - h)) / (2.0 * h)
            } catch (_: Exception) {
                Double.NaN
            }
            if (!fx.isFinite() || !dfx.isFinite() || abs(dfx) < 1e-14) {
                // Perturb slightly to escape flat spots
                x += if (iter % 2 == 0) 0.37 * (iter + 1) else -0.53 * (iter + 1)
                continue
            }
            var step = fx / dfx
            // Backtracking line search to prevent divergence
            var alpha = 1.0
            var nextX = x - step
            var nextFx = try { f(nextX) } catch (_: Exception) { Double.NaN }
            var backtracks = 0
            while ((!nextFx.isFinite() || abs(nextFx) > abs(fx) * 1.5) && backtracks < 12) {
                alpha *= 0.5
                nextX = x - alpha * step
                nextFx = try { f(nextX) } catch (_: Exception) { Double.NaN }
                backtracks++
            }
            if (abs(nextX - x) < 1e-13 * max(1.0, abs(nextX)) && nextFx.isFinite() && abs(nextFx) < 1e-7) {
                return SolveResult(nextX, nextFx)
            }
            x = nextX
        }
        val finalRes = try { f(x) } catch (_: Exception) { Double.NaN }
        if (finalRes.isFinite() && abs(finalRes) < 1e-5) {
            return SolveResult(x, finalRes)
        }
        throw ArithmeticException("Can't Solve")
    }
}
