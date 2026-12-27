package com.casio.fx991cnx.engine

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.*

/**
 * Exact rational number a/b in lowest terms with b > 0.
 */
data class Rational(val num: BigInteger, val den: BigInteger = BigInteger.ONE) : Comparable<Rational> {
    init {
        require(den != BigInteger.ZERO) { "Division by zero" }
    }

    companion object {
        val ZERO = Rational(BigInteger.ZERO, BigInteger.ONE)
        val ONE = Rational(BigInteger.ONE, BigInteger.ONE)
        val MINUS_ONE = Rational(BigInteger.valueOf(-1), BigInteger.ONE)
        val HALF = Rational(BigInteger.ONE, BigInteger.valueOf(2))
        private val MAX_DEN = BigInteger.valueOf(10_000_000L)

        fun of(n: Long, d: Long = 1L): Rational = create(BigInteger.valueOf(n), BigInteger.valueOf(d))

        fun create(n: BigInteger, d: BigInteger = BigInteger.ONE): Rational {
            if (d == BigInteger.ZERO) throw ArithmeticException("Math ERROR")
            if (n == BigInteger.ZERO) return ZERO
            val sign = if (d < BigInteger.ZERO) -1 else 1
            val nn = if (sign < 0) n.negate() else n
            val dd = if (sign < 0) d.negate() else d
            val g = nn.abs().gcd(dd)
            return Rational(nn / g, dd / g)
        }

        /** Convert decimal string like "0.125" into exact Rational 1/8. */
        fun fromDecimalString(s: String): Rational? {
            val cleaned = s.trim()
            if (cleaned.isEmpty()) return null
            return try {
                val bd = BigDecimal(cleaned)
                val scale = bd.scale()
                if (scale <= 0) {
                    val unscaled = bd.unscaledValue().multiply(BigInteger.TEN.pow(-scale))
                    if (unscaled.bitLength() > 64) return null
                    create(unscaled, BigInteger.ONE)
                } else {
                    if (scale > 12) return null
                    val den = BigInteger.TEN.pow(scale)
                    val num = bd.unscaledValue()
                    val r = create(num, den)
                    if (r.den > MAX_DEN) null else r
                }
            } catch (_: Exception) {
                null
            }
        }

        /** Best rational approximation via continued fractions (for Casio S<=>D). */
        fun approximate(x: Double, maxDen: Long = 99999L, tol: Double = 1e-11): Rational? {
            if (!x.isFinite()) return null
            if (abs(x) > 1e12) return null
            if (abs(x) < 1e-14) return ZERO
            val sign = if (x < 0) -1L else 1L
            var v = abs(x)
            var h1 = 1L
            var h2 = 0L
            var k1 = 0L
            var k2 = 1L
            var b = v
            repeat(24) {
                val a = floor(b).toLong()
                val h = a * h1 + h2
                val k = a * k1 + k2
                if (k > maxDen || abs(h) > 1_000_000_000_000L) {
                    return if (k1 > 0 && abs(v - h1.toDouble() / k1.toDouble()) <= tol * max(1.0, v)) {
                        of(sign * h1, k1)
                    } else null
                }
                h2 = h1; h1 = h
                k2 = k1; k1 = k
                if (abs(v - h1.toDouble() / k1.toDouble()) <= tol * max(1.0, v)) {
                    return of(sign * h1, k1)
                }
                val frac = b - a
                if (frac < 1e-13) return of(sign * h1, k1)
                b = 1.0 / frac
            }
            return null
        }
    }

    val isZero: Boolean get() = num == BigInteger.ZERO
    val isOne: Boolean get() = num == BigInteger.ONE && den == BigInteger.ONE
    val isInteger: Boolean get() = den == BigInteger.ONE
    val isNegative: Boolean get() = num < BigInteger.ZERO
    val isDisplayable: Boolean get() = num.abs() < BigInteger.valueOf(10_000_000_000L) && den < BigInteger.valueOf(100_000_000L)

    fun toDouble(): Double {
        return try {
            BigDecimal(num).divide(BigDecimal(den), MathContext.DECIMAL128).toDouble()
        } catch (_: Exception) {
            num.toDouble() / den.toDouble()
        }
    }

    operator fun unaryMinus(): Rational = Rational(num.negate(), den)
    operator fun plus(o: Rational): Rational = create(num * o.den + o.num * den, den * o.den)
    operator fun minus(o: Rational): Rational = create(num * o.den - o.num * den, den * o.den)
    operator fun times(o: Rational): Rational = create(num * o.num, den * o.den)
    operator fun div(o: Rational): Rational {
        if (o.isZero) throw ArithmeticException("Math ERROR")
        return create(num * o.den, den * o.num)
    }

    fun pow(exp: Int): Rational {
        if (exp == 0) return ONE
        return if (exp > 0) {
            create(num.pow(exp), den.pow(exp))
        } else {
            if (isZero) throw ArithmeticException("Math ERROR")
            create(den.pow(-exp), num.pow(-exp))
        }
    }

    fun abs(): Rational = if (isNegative) -this else this

    override fun compareTo(other: Rational): Int = (num * other.den).compareTo(other.num * den)

    fun formatImproper(): String = if (isInteger) num.toString() else "$num/$den"

    fun formatMixed(): String {
        if (isInteger) return num.toString()
        val absNum = num.abs()
        if (absNum < den) return "$num/$den"
        val whole = absNum / den
        val rem = absNum % den
        val signStr = if (isNegative) "−" else ""
        return "$signStr$whole $rem/$den"
    }
}

/**
 * Exact real number representation matching Casio ClassWiz natural symbolic output:
 * - Pure rational (a/b)
 * - Quadratic surd: p + q*sqrt(r) where p, q are Rational and r > 1 is square-free (e.g., (1+sqrt(5))/2, 2*sqrt(6))
 * - Rational multiple of pi: k*pi (e.g., pi/6, 2*pi/3)
 * - Fallback Double for transcendental results.
 */
sealed class ExactReal {
    abstract fun toDouble(): Double

    data class Rat(val r: Rational) : ExactReal() {
        override fun toDouble(): Double = r.toDouble()
    }

    /** Represents rational + coeff * sqrt(radicand), with radicand > 1 square-free and coeff != 0. */
    data class Surd(val rational: Rational, val coeff: Rational, val radicand: Long) : ExactReal() {
        override fun toDouble(): Double = rational.toDouble() + coeff.toDouble() * sqrt(radicand.toDouble())
    }

    /** Represents coeff * pi, with coeff != 0. */
    data class PiMult(val coeff: Rational) : ExactReal() {
        override fun toDouble(): Double = coeff.toDouble() * Math.PI
    }

    data class Approx(val value: Double) : ExactReal() {
        override fun toDouble(): Double = value
    }

    companion object {
        val ZERO: ExactReal = Rat(Rational.ZERO)
        val ONE: ExactReal = Rat(Rational.ONE)
        val PI: ExactReal = PiMult(Rational.ONE)

        fun fromDouble(d: Double): ExactReal {
            if (!d.isFinite()) throw ArithmeticException("Math ERROR")
            return Approx(d)
        }

        fun simplifySquareFree(n: Long): Pair<Long, Long> {
            var outside = 1L
            var inside = n
            var d = 2L
            while (d * d <= inside) {
                while (inside % (d * d) == 0L) {
                    outside *= d
                    inside /= (d * d)
                }
                d += if (d == 2L) 1L else 2L
            }
            return outside to inside
        }

        fun sqrtOf(x: ExactReal): ExactReal {
            val dv = x.toDouble()
            if (dv < -1e-15) throw ArithmeticException("Math ERROR")
            if (abs(dv) < 1e-15) return ZERO
            if (x is Rat && !x.r.isNegative) {
                val nLong = x.r.num.toLong()
                val dLong = x.r.den.toLong()
                if (x.r.num == BigInteger.valueOf(nLong) && x.r.den == BigInteger.valueOf(dLong)
                    && nLong <= 1_000_000L && dLong <= 1_000_000L
                ) {
                    // sqrt(n/d) = sqrt(n*d) / d
                    val prod = nLong * dLong
                    if (prod in 1L..10_000_000L) {
                        val (out, ins) = simplifySquareFree(prod)
                        val coeff = Rational.of(out, dLong)
                        return if (ins == 1L) Rat(coeff) else Surd(Rational.ZERO, coeff, ins)
                    }
                }
            }
            return Approx(sqrt(max(0.0, dv)))
        }

        fun normalizeSurd(rat: Rational, coeff: Rational, rad: Long): ExactReal {
            if (coeff.isZero || rad == 0L) return Rat(rat)
            if (rad == 1L) return Rat(rat + coeff)
            if (!rat.isDisplayable || !coeff.isDisplayable || rad > 100_000L) {
                return Approx(rat.toDouble() + coeff.toDouble() * sqrt(rad.toDouble()))
            }
            return Surd(rat, coeff, rad)
        }

        fun exactTrigSin(angle: ExactReal, unit: AngleUnit): ExactReal? {
            // Compute exact degrees if possible
            val degRat: Rational = when (unit) {
                AngleUnit.DEG -> (angle as? Rat)?.r ?: return null
                AngleUnit.RAD -> when (angle) {
                    is PiMult -> angle.coeff * Rational.of(180)
                    is Rat -> if (angle.r.isZero) Rational.ZERO else return null
                    else -> return null
                }
                AngleUnit.GRA -> ((angle as? Rat)?.r ?: return null) * Rational.of(9, 10)
            }
            // Reduce modulo 360
            val d = degRat.toDouble()
            val mod = ((d % 360.0) + 360.0) % 360.0
            val rounded = mod.roundToInt()
            if (abs(mod - rounded) > 1e-9) return null
            val norm = ((rounded % 360) + 360) % 360
            val sign = if (norm > 180) -1 else 1
            val ref = when {
                norm <= 90 -> norm
                norm <= 180 -> 180 - norm
                norm <= 270 -> norm - 180
                else -> 360 - norm
            }
            val base: ExactReal = when (ref) {
                0 -> ZERO
                30 -> Rat(Rational.HALF)
                45 -> Surd(Rational.ZERO, Rational.HALF, 2)
                60 -> Surd(Rational.ZERO, Rational.HALF, 3)
                90 -> ONE
                else -> return null
            }
            return if (sign < 0) base.negate() else base
        }

        fun exactTrigCos(angle: ExactReal, unit: AngleUnit): ExactReal? {
            val shift = when (unit) {
                AngleUnit.DEG -> Rat(Rational.of(90))
                AngleUnit.RAD -> PiMult(Rational.HALF)
                AngleUnit.GRA -> Rat(Rational.of(100))
            }
            return exactTrigSin(shift.minus(angle), unit)
        }

        fun exactTrigTan(angle: ExactReal, unit: AngleUnit): ExactReal? {
            val s = exactTrigSin(angle, unit) ?: return null
            val c = exactTrigCos(angle, unit) ?: return null
            if (abs(c.toDouble()) < 1e-15) throw ArithmeticException("Math ERROR")
            return s.div(c)
        }

        fun exactAsin(x: ExactReal, unit: AngleUnit): ExactReal? {
            val v = x.toDouble()
            val deg: Int = when {
                abs(v) < 1e-12 -> 0
                abs(v - 0.5) < 1e-12 -> 30
                abs(v + 0.5) < 1e-12 -> -30
                abs(v - sqrt(2.0) / 2.0) < 1e-12 -> 45
                abs(v + sqrt(2.0) / 2.0) < 1e-12 -> -45
                abs(v - sqrt(3.0) / 2.0) < 1e-12 -> 60
                abs(v + sqrt(3.0) / 2.0) < 1e-12 -> -60
                abs(v - 1.0) < 1e-12 -> 90
                abs(v + 1.0) < 1e-12 -> -90
                else -> return null
            }
            return angleFromDegrees(deg, unit)
        }

        fun exactAcos(x: ExactReal, unit: AngleUnit): ExactReal? {
            val v = x.toDouble()
            val deg: Int = when {
                abs(v - 1.0) < 1e-12 -> 0
                abs(v - sqrt(3.0) / 2.0) < 1e-12 -> 30
                abs(v - sqrt(2.0) / 2.0) < 1e-12 -> 45
                abs(v - 0.5) < 1e-12 -> 60
                abs(v) < 1e-12 -> 90
                abs(v + 0.5) < 1e-12 -> 120
                abs(v + sqrt(2.0) / 2.0) < 1e-12 -> 135
                abs(v + sqrt(3.0) / 2.0) < 1e-12 -> 150
                abs(v + 1.0) < 1e-12 -> 180
                else -> return null
            }
            return angleFromDegrees(deg, unit)
        }

        fun exactAtan(x: ExactReal, unit: AngleUnit): ExactReal? {
            val v = x.toDouble()
            val deg: Int = when {
                abs(v) < 1e-12 -> 0
                abs(v - sqrt(3.0) / 3.0) < 1e-12 -> 30
                abs(v + sqrt(3.0) / 3.0) < 1e-12 -> -30
                abs(v - 1.0) < 1e-12 -> 45
                abs(v + 1.0) < 1e-12 -> -45
                abs(v - sqrt(3.0)) < 1e-12 -> 60
                abs(v + sqrt(3.0)) < 1e-12 -> -60
                else -> return null
            }
            return angleFromDegrees(deg, unit)
        }

        private fun angleFromDegrees(deg: Int, unit: AngleUnit): ExactReal = when (unit) {
            AngleUnit.DEG -> Rat(Rational.of(deg.toLong()))
            AngleUnit.RAD -> if (deg == 0) ZERO else PiMult(Rational.of(deg.toLong(), 180L))
            AngleUnit.GRA -> Rat(Rational.of(deg.toLong() * 10L, 9L))
        }
    }

    fun negate(): ExactReal = when (this) {
        is Rat -> Rat(-r)
        is Surd -> Surd(-rational, -coeff, radicand)
        is PiMult -> PiMult(-coeff)
        is Approx -> Approx(-value)
    }

    operator fun plus(o: ExactReal): ExactReal {
        return when {
            this is Rat && o is Rat -> {
                val res = r + o.r
                if (res.isDisplayable) Rat(res) else Approx(res.toDouble())
            }
            this is Rat && o is Surd -> normalizeSurd(r + o.rational, o.coeff, o.radicand)
            this is Surd && o is Rat -> normalizeSurd(rational + o.r, coeff, radicand)
            this is Surd && o is Surd && radicand == o.radicand ->
                normalizeSurd(rational + o.rational, coeff + o.coeff, radicand)
            this is PiMult && o is PiMult -> {
                val c = coeff + o.coeff
                if (c.isZero) ZERO else if (c.isDisplayable) PiMult(c) else Approx(c.toDouble() * Math.PI)
            }
            this is Rat && r.isZero -> o
            o is Rat && o.r.isZero -> this
            else -> Approx(toDouble() + o.toDouble())
        }
    }

    operator fun minus(o: ExactReal): ExactReal = plus(o.negate())

    operator fun times(o: ExactReal): ExactReal {
        if ((this is Rat && r.isZero) || (o is Rat && o.r.isZero)) return ZERO
        return when {
            this is Rat && o is Rat -> {
                val res = r * o.r
                if (res.isDisplayable) Rat(res) else Approx(res.toDouble())
            }
            this is Rat && o is Surd -> normalizeSurd(r * o.rational, r * o.coeff, o.radicand)
            this is Surd && o is Rat -> normalizeSurd(rational * o.r, coeff * o.r, radicand)
            this is Surd && o is Surd && radicand == o.radicand -> {
                // (a + b√r)(c + d√r) = (ac + bdr) + (ad + bc)√r
                val newRat = rational * o.rational + coeff * o.coeff * Rational.of(radicand)
                val newCoeff = rational * o.coeff + coeff * o.rational
                normalizeSurd(newRat, newCoeff, radicand)
            }
            this is Surd && o is Surd && rational.isZero && o.rational.isZero -> {
                // (b√r1)(d√r2) = bd√(r1*r2)
                val prod = radicand * o.radicand
                if (prod in 1L..10_000_000L) {
                    val (out, ins) = simplifySquareFree(prod)
                    normalizeSurd(Rational.ZERO, coeff * o.coeff * Rational.of(out), ins)
                } else Approx(toDouble() * o.toDouble())
            }
            this is Rat && o is PiMult -> {
                val c = r * o.coeff
                if (c.isDisplayable) PiMult(c) else Approx(c.toDouble() * Math.PI)
            }
            this is PiMult && o is Rat -> {
                val c = coeff * o.r
                if (c.isDisplayable) PiMult(c) else Approx(c.toDouble() * Math.PI)
            }
            else -> Approx(toDouble() * o.toDouble())
        }
    }

    operator fun div(o: ExactReal): ExactReal {
        val od = o.toDouble()
        if (abs(od) < 1e-300) throw ArithmeticException("Math ERROR")
        if (this is Rat && r.isZero) return ZERO
        return when {
            this is Rat && o is Rat -> {
                val res = r / o.r
                if (res.isDisplayable) Rat(res) else Approx(res.toDouble())
            }
            this is Surd && o is Rat -> normalizeSurd(rational / o.r, coeff / o.r, radicand)
            this is Rat && o is Surd -> {
                // Rationalize denominator: x / (a + b√r) = x(a - b√r) / (a² - b²r)
                val denom = o.rational * o.rational - o.coeff * o.coeff * Rational.of(o.radicand)
                if (denom.isZero) throw ArithmeticException("Math ERROR")
                val inv = normalizeSurd(o.rational / denom, (-o.coeff) / denom, o.radicand)
                this * inv
            }
            this is Surd && o is Surd -> {
                val denom = o.rational * o.rational - o.coeff * o.coeff * Rational.of(o.radicand)
                if (denom.isZero) throw ArithmeticException("Math ERROR")
                val inv = normalizeSurd(o.rational / denom, (-o.coeff) / denom, o.radicand)
                this * inv
            }
            this is PiMult && o is Rat -> {
                val c = coeff / o.r
                if (c.isDisplayable) PiMult(c) else Approx(c.toDouble() * Math.PI)
            }
            this is PiMult && o is PiMult -> {
                val res = coeff / o.coeff
                if (res.isDisplayable) Rat(res) else Approx(res.toDouble())
            }
            else -> Approx(toDouble() / od)
        }
    }

    fun pow(exp: ExactReal): ExactReal {
        val expD = exp.toDouble()
        if (exp is Rat && exp.r.isInteger && exp.r.num.abs() <= BigInteger.valueOf(12)) {
            val n = exp.r.num.toInt()
            if (n == 0) {
                if (abs(toDouble()) < 1e-300) throw ArithmeticException("Math ERROR")
                return ONE
            }
            if (this is Rat) {
                val res = r.pow(n)
                return if (res.isDisplayable) Rat(res) else Approx(res.toDouble())
            }
            if (this is Surd && abs(n) <= 5) {
                var acc: ExactReal = ONE
                val base = if (n > 0) this else (ONE / this)
                repeat(abs(n)) { acc *= base }
                return acc
            }
        }
        if (exp is Rat && exp.r == Rational.HALF) {
            return sqrtOf(this)
        }
        val baseD = toDouble()
        if (baseD < 0.0 && abs(expD - expD.roundToLong()) > 1e-12) {
            // Check odd denominator like x^(1/3)
            val approxExp = Rational.approximate(expD, 1000L, 1e-10)
            if (approxExp != null && approxExp.den.toLong() % 2L == 1L) {
                val mag = (-baseD).pow(expD)
                val sign = if (approxExp.num.toLong() % 2L == 0L) 1.0 else -1.0
                return Approx(sign * mag)
            }
            throw ArithmeticException("Math ERROR")
        }
        val res = baseD.pow(expD)
        if (!res.isFinite()) throw ArithmeticException("Math ERROR")
        return Approx(res)
    }

    fun isExactSymbolic(): Boolean = when (this) {
        is Rat -> !r.isInteger
        is Surd -> true
        is PiMult -> true
        is Approx -> false
    }
}

/**
 * Full calculation result value across all fx-991CN X modes.
 */
sealed class CalcValue {
    data class Real(val exact: ExactReal) : CalcValue() {
        val doubleValue: Double get() = exact.toDouble()
    }

    data class Complex(val re: Double, val im: Double, val exactRe: ExactReal? = null, val exactIm: ExactReal? = null) : CalcValue() {
        val abs: Double get() = hypot(re, im)
        fun arg(unit: AngleUnit): Double = unit.fromRadians(atan2(im, re))
        fun isReal(): Boolean = kotlin.math.abs(im) < 1e-12 * max(1.0, kotlin.math.abs(re))
    }

    data class Remainder(val quotient: BigInteger, val remainder: BigInteger) : CalcValue()

    data class PrimeFactorization(val original: Long, val factors: List<Pair<Long, Int>>) : CalcValue()

    data class PolarRecPair(val label1: String, val val1: Double, val label2: String, val val2: Double) : CalcValue()
}

/**
 * Result display toggle modes (S<=>D, SHIFT+S<=>D, ° ' ", FACT, ENG).
 */
enum class ResultDisplayMode {
    STANDARD,        // Natural exact output (fraction / surd / pi)
    DECIMAL,         // Pure decimal
    MIXED_FRACTION,  // a b/c
    DMS,             // Degrees-Minutes-Seconds ° ' "
    PRIME_FACTORS,   // Prime factorization
    ENGINEERING      // Engineering exponent shift
}

/**
 * Authentic Casio fx-991CN X number formatter supporting Norm1/Norm2/Fix/Sci,
 * Engineering SI suffixes, Digit Separator, Exact fractions/surds/pi, DMS, Complex.
 */
object CasioFormatter {
    private val SI_PREFIXES = mapOf(
        -15 to "f", -12 to "p", -9 to "n", -6 to "μ", -3 to "m",
        0 to "", 3 to "k", 6 to "M", 9 to "G", 12 to "T", 15 to "P", 18 to "E"
    )

    fun formatValue(
        value: CalcValue,
        settings: CalcSettings,
        displayMode: ResultDisplayMode = if (settings.ioFormat.isMathOutput) ResultDisplayMode.STANDARD else ResultDisplayMode.DECIMAL,
        engShiftSteps: Int = 0
    ): String {
        return when (value) {
            is CalcValue.Remainder -> "Q=${value.quotient}, R=${value.remainder}"
            is CalcValue.PrimeFactorization -> formatPrimeFactors(value)
            is CalcValue.PolarRecPair -> {
                val v1 = formatDouble(value.val1, settings, engShiftSteps)
                val v2 = formatDouble(value.val2, settings, engShiftSteps)
                "${value.label1}=$v1, ${value.label2}=$v2"
            }
            is CalcValue.Complex -> formatComplex(value, settings, displayMode, engShiftSteps)
            is CalcValue.Real -> formatReal(value.exact, settings, displayMode, engShiftSteps)
        }
    }

    fun formatReal(
        exact: ExactReal,
        settings: CalcSettings,
        displayMode: ResultDisplayMode,
        engShiftSteps: Int = 0
    ): String {
        val d = exact.toDouble()
        if (displayMode == ResultDisplayMode.DMS) {
            return formatDMS(d)
        }
        if (displayMode == ResultDisplayMode.PRIME_FACTORS) {
            val rounded = d.roundToLong()
            if (abs(d - rounded) < 1e-9 && rounded in 2L..9_999_999_999L) {
                return formatPrimeFactors(factorize(rounded))
            }
        }
        if (displayMode == ResultDisplayMode.ENGINEERING || engShiftSteps != 0 || settings.engSymbol) {
            if (displayMode == ResultDisplayMode.ENGINEERING || engShiftSteps != 0 ||
                (settings.engSymbol && (abs(d) >= 1000.0 || (abs(d) > 0.0 && abs(d) < 1.0)))
            ) {
                return formatEngineering(d, settings, engShiftSteps)
            }
        }
        if (displayMode == ResultDisplayMode.MIXED_FRACTION) {
            val rat = (exact as? ExactReal.Rat)?.r ?: Rational.approximate(d)
            if (rat != null && !rat.isInteger) {
                return rat.formatMixed()
            }
        }
        if (displayMode == ResultDisplayMode.STANDARD) {
            when (exact) {
                is ExactReal.Rat -> {
                    if (exact.r.isInteger) return formatDouble(d, settings)
                    return if (settings.fractionMode == FractionDisplayMode.MIXED) {
                        exact.r.formatMixed()
                    } else {
                        exact.r.formatImproper()
                    }
                }
                is ExactReal.Surd -> return formatSurd(exact)
                is ExactReal.PiMult -> return formatPiMult(exact)
                is ExactReal.Approx -> {
                    // Check if clean fraction exists when MathO is active
                    return formatDouble(d, settings)
                }
            }
        }
        return formatDouble(d, settings)
    }

    private fun formatSurd(s: ExactReal.Surd): String {
        // Combine over common denominator: (a + b√r) / d
        val denLcm = lcm(s.rational.den, s.coeff.den)
        val a = s.rational.num * (denLcm / s.rational.den)
        val b = s.coeff.num * (denLcm / s.coeff.den)
        val sb = StringBuilder()
        val aZero = a == BigInteger.ZERO
        if (!aZero) {
            sb.append(a.toString().replace('-', '−'))
        }
        val bNeg = b < BigInteger.ZERO
        val bAbs = b.abs()
        if (!aZero) {
            sb.append(if (bNeg) "−" else "+")
        } else if (bNeg) {
            sb.append("−")
        }
        if (bAbs != BigInteger.ONE) {
            sb.append(bAbs.toString())
        }
        sb.append("√(${s.radicand})")
        val numeratorStr = sb.toString()
        return if (denLcm == BigInteger.ONE) {
            numeratorStr
        } else if (aZero) {
            "$numeratorStr/$denLcm"
        } else {
            "($numeratorStr)/$denLcm"
        }
    }

    private fun formatPiMult(p: ExactReal.PiMult): String {
        val n = p.coeff.num
        val d = p.coeff.den
        val sign = if (n < BigInteger.ZERO) "−" else ""
        val nAbs = n.abs()
        val numPart = when (nAbs) {
            BigInteger.ONE -> "${sign}π"
            else -> "${sign}${nAbs}π"
        }
        return if (d == BigInteger.ONE) numPart else "$numPart/$d"
    }

    fun formatComplex(
        c: CalcValue.Complex,
        settings: CalcSettings,
        displayMode: ResultDisplayMode,
        engShiftSteps: Int = 0
    ): String {
        val re = if (abs(c.re) < 1e-13) 0.0 else c.re
        val im = if (abs(c.im) < 1e-13) 0.0 else c.im
        if (settings.complexMode == ComplexDisplayMode.POLAR) {
            val r = hypot(re, im)
            val theta = c.arg(settings.angleUnit)
            return "${formatDouble(r, settings, engShiftSteps)}∠${formatDouble(theta, settings)}"
        }
        if (abs(im) < 1e-12 * max(1.0, abs(re))) {
            return if (c.exactRe != null && displayMode == ResultDisplayMode.STANDARD) {
                formatReal(c.exactRe, settings, displayMode, engShiftSteps)
            } else {
                formatDouble(re, settings, engShiftSteps)
            }
        }
        val reStr = if (abs(re) < 1e-12 * max(1.0, abs(im))) "" else formatDouble(re, settings)
        val imAbs = abs(im)
        val imStr = if (abs(imAbs - 1.0) < 1e-12) "i" else "${formatDouble(imAbs, settings)}i"
        return when {
            reStr.isEmpty() -> if (im < 0) "−$imStr" else imStr
            im < 0 -> "$reStr−$imStr"
            else -> "$reStr+$imStr"
        }
    }

    fun formatDouble(raw: Double, settings: CalcSettings, engShiftSteps: Int = 0): String {
        if (raw.isNaN() || raw.isInfinite()) return "Math ERROR"
        val v = if (abs(raw) < 1e-14) 0.0 else raw
        if (engShiftSteps != 0) return formatEngineering(v, settings, engShiftSteps)

        val formatted = when (settings.numberFormat) {
            NumberFormatMode.FIX -> {
                val bd = BigDecimal.valueOf(v).setScale(settings.fixDigits, RoundingMode.HALF_UP)
                addDigitSeparator(bd.toPlainString(), settings.digitSeparator)
            }
            NumberFormatMode.SCI -> {
                formatScientific(v, settings.sciDigits.coerceIn(1, 10))
            }
            NumberFormatMode.NORM1, NumberFormatMode.NORM2 -> {
                val lowThreshold = if (settings.numberFormat == NumberFormatMode.NORM1) 1e-2 else 1e-9
                val absV = abs(v)
                if (absV == 0.0) {
                    "0"
                } else if (absV >= 1e10 || absV < lowThreshold) {
                    formatScientific(v, 10, stripTrailingZeros = true)
                } else {
                    val bd = BigDecimal(v, MathContext(10, RoundingMode.HALF_UP)).stripTrailingZeros()
                    val plain = bd.toPlainString()
                    addDigitSeparator(plain, settings.digitSeparator)
                }
            }
        }
        return formatted.replace('-', '−')
    }

    private fun formatScientific(v: Double, sigDigits: Int, stripTrailingZeros: Boolean = false): String {
        if (v == 0.0) return if (stripTrailingZeros) "0" else "0." + "0".repeat(max(0, sigDigits - 1)) + "×10⁰"
        val sign = if (v < 0) "−" else ""
        val absV = abs(v)
        val exp = floor(log10(absV)).toInt()
        val mantissa = absV / 10.0.pow(exp.toDouble())
        var bd = BigDecimal(mantissa, MathContext(sigDigits, RoundingMode.HALF_UP))
        var adjExp = exp
        if (bd >= BigDecimal.TEN) {
            bd = bd.divide(BigDecimal.TEN, MathContext(sigDigits, RoundingMode.HALF_UP))
            adjExp += 1
        }
        val mStr = if (stripTrailingZeros) bd.stripTrailingZeros().toPlainString() else bd.toPlainString()
        return "$sign$mStr×10${toSuperscript(adjExp)}"
    }

    fun formatEngineering(v: Double, settings: CalcSettings, shiftSteps: Int = 0): String {
        if (v == 0.0) return "0"
        val sign = if (v < 0) "−" else ""
        val absV = abs(v)
        val rawExp = floor(log10(absV)).toInt()
        var engExp = floor(rawExp / 3.0).toInt() * 3
        engExp += shiftSteps * 3
        val mantissa = absV / 10.0.pow(engExp.toDouble())
        val bd = BigDecimal(mantissa, MathContext(10, RoundingMode.HALF_UP)).stripTrailingZeros()
        val mStr = addDigitSeparator(bd.toPlainString(), settings.digitSeparator)
        if (settings.engSymbol && SI_PREFIXES.containsKey(engExp)) {
            return "$sign$mStr${SI_PREFIXES[engExp]}"
        }
        return "$sign$mStr×10${toSuperscript(engExp)}"
    }

    fun formatDMS(v: Double): String {
        val sign = if (v < 0) "−" else ""
        val absV = abs(v)
        val deg = floor(absV).toLong()
        val remMin = (absV - deg) * 60.0
        val min = floor(remMin).toLong()
        val sec = (remMin - min) * 60.0
        val secRounded = (sec * 100.0).roundToLong() / 100.0
        val secStr = if (abs(secRounded - secRounded.roundToLong()) < 1e-6) {
            secRounded.roundToLong().toString()
        } else {
            String.format("%.2f", secRounded)
        }
        return "$sign${deg}°${min}′${secStr}″"
    }

    fun factorize(n: Long): CalcValue.PrimeFactorization {
        var rem = n
        val factors = mutableListOf<Pair<Long, Int>>()
        var d = 2L
        while (d * d <= rem) {
            var cnt = 0
            while (rem % d == 0L) {
                rem /= d
                cnt++
            }
            if (cnt > 0) factors.add(d to cnt)
            d += if (d == 2L) 1L else 2L
        }
        if (rem > 1L) factors.add(rem to 1)
        return CalcValue.PrimeFactorization(n, factors)
    }

    fun formatPrimeFactors(pf: CalcValue.PrimeFactorization): String {
        if (pf.factors.isEmpty()) return pf.original.toString()
        return pf.factors.joinToString("×") { (p, e) ->
            if (e == 1) "$p" else "$p${toSuperscript(e)}"
        }
    }

    fun toSuperscript(n: Int): String {
        val map = mapOf(
            '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
            '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹', '-' to '⁻'
        )
        return n.toString().map { map[it] ?: it }.joinToString("")
    }

    private fun addDigitSeparator(s: String, enabled: Boolean): String {
        if (!enabled) return s
        val neg = s.startsWith("-")
        val body = if (neg) s.substring(1) else s
        val parts = body.split(".")
        val intPart = parts[0]
        val grouped = intPart.reversed().chunked(3).joinToString(" ").reversed()
        val prefix = if (neg) "-" else ""
        return if (parts.size > 1) "$prefix$grouped.${parts[1]}" else "$prefix$grouped"
    }

    private fun lcm(a: BigInteger, b: BigInteger): BigInteger = (a * b).abs() / a.gcd(b)
}
