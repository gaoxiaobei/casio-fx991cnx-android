package com.casio.fx991cnx.engine

import java.math.BigInteger
import kotlin.math.*
import kotlin.random.Random

/**
 * Calculator variable memory bank (A-F, x, y, M, Ans, PreAns).
 */
data class VariableStore(
    val vars: MutableMap<String, CalcValue> = mutableMapOf(
        "A" to CalcValue.Real(ExactReal.ZERO),
        "B" to CalcValue.Real(ExactReal.ZERO),
        "C" to CalcValue.Real(ExactReal.ZERO),
        "D" to CalcValue.Real(ExactReal.ZERO),
        "E" to CalcValue.Real(ExactReal.ZERO),
        "F" to CalcValue.Real(ExactReal.ZERO),
        "x" to CalcValue.Real(ExactReal.ZERO),
        "y" to CalcValue.Real(ExactReal.ZERO),
        "M" to CalcValue.Real(ExactReal.ZERO),
        "Ans" to CalcValue.Real(ExactReal.ZERO),
        "PreAns" to CalcValue.Real(ExactReal.ZERO)
    )
) {
    fun get(name: String): CalcValue = vars[name] ?: CalcValue.Real(ExactReal.ZERO)
    fun set(name: String, value: CalcValue) {
        vars[name] = value
    }

    fun getDouble(name: String): Double = when (val v = get(name)) {
        is CalcValue.Real -> v.doubleValue
        is CalcValue.Complex -> v.re
        is CalcValue.Remainder -> v.quotient.toDouble()
        is CalcValue.PrimeFactorization -> v.original.toDouble()
        is CalcValue.PolarRecPair -> v.val1
    }

    fun hasNonZeroM(): Boolean = abs(getDouble("M")) > 1e-15

    fun resetMemory() {
        vars.keys.forEach { vars[it] = CalcValue.Real(ExactReal.ZERO) }
    }

    fun copy(): VariableStore = VariableStore(vars.toMutableMap())
}

/**
 * Recursive-descent expression parser & evaluator with authentic Casio fx-991CN X
 * operator precedence, implicit multiplication, exact symbolic arithmetic (rationals/surds/pi),
 * full complex numbers, numerical calculus (∫, d/dx, Σ), and SOLVE support.
 */
class MathEvaluator(
    private val settings: CalcSettings,
    private val variables: VariableStore,
    private val complexMode: Boolean = false
) {
    private sealed class Token {
        data class Number(val text: String) : Token()
        data class Ident(val name: String) : Token()
        data class Op(val op: String) : Token()
        object LParen : Token()
        object RParen : Token()
        object Comma : Token()
        object Colon : Token()
        object Equals : Token()
        object EOF : Token()
    }

    fun evaluate(expression: String): CalcValue {
        val trimmed = expression.trim()
        if (trimmed.isEmpty()) return CalcValue.Real(ExactReal.ZERO)

        // Multi-statement support with ':'
        val statements = splitTopLevel(trimmed, ':')
        var lastVal: CalcValue = CalcValue.Real(ExactReal.ZERO)
        for (stmt in statements) {
            if (stmt.isNotBlank()) {
                lastVal = evaluateSingle(stmt.trim())
            }
        }
        return lastVal
    }

    /**
     * Find all user variables (A-F, x, y, M) referenced in an expression (for CALC / SOLVE).
     */
    fun extractVariables(expression: String): List<String> {
        val tokens = tokenize(expression)
        val valid = setOf("A", "B", "C", "D", "E", "F", "x", "y", "M")
        val found = linkedSetOf<String>()
        for (t in tokens) {
            if (t is Token.Ident && t.name in valid) {
                found.add(t.name)
            }
        }
        return found.toList()
    }

    /**
     * Solve equation `LHS = RHS` (or `expr = 0` if no `=`) for `targetVar` starting at `initialGuess`.
     */
    fun solveEquation(expression: String, targetVar: String, initialGuess: Double): NumericalCalculus.SolveResult {
        val parts = splitTopLevel(expression, '=')
        val lhsExpr = parts[0].trim()
        val rhsExpr = if (parts.size > 1) parts[1].trim() else "0"
        if (lhsExpr.isEmpty()) throw IllegalArgumentException("Syntax ERROR")

        val localVars = variables.copy()
        val localEval = MathEvaluator(settings, localVars, complexMode = false)

        return NumericalCalculus.solve(initialGuess) { xVal ->
            localVars.set(targetVar, CalcValue.Real(ExactReal.Approx(xVal)))
            val lv = toDouble(localEval.evaluateSingle(lhsExpr))
            val rv = toDouble(localEval.evaluateSingle(rhsExpr))
            lv - rv
        }
    }

    /**
     * Evaluate expression as a Double for a specific value of `x` (used in Table, Integral, Derivative, Sum).
     */
    fun evaluateAtX(expression: String, xVal: Double): Double {
        val localVars = variables.copy()
        localVars.set("x", CalcValue.Real(ExactReal.Approx(xVal)))
        val localEval = MathEvaluator(settings, localVars, complexMode = false)
        return toDouble(localEval.evaluateSingle(expression))
    }

    private fun evaluateSingle(expression: String): CalcValue {
        // Handle top-level calculus templates directly with balanced argument extraction
        val tokens = tokenize(expression)
        val parser = Parser(tokens, expression)
        val result = parser.parseExpression()
        if (parser.peek() != Token.EOF) {
            throw IllegalArgumentException("Syntax ERROR")
        }
        return result
    }

    private fun splitTopLevel(s: String, delim: Char): List<String> {
        val res = mutableListOf<String>()
        var depth = 0
        var start = 0
        for (i in s.indices) {
            when (s[i]) {
                '(' -> depth++
                ')' -> depth = max(0, depth - 1)
                delim -> if (depth == 0) {
                    res.add(s.substring(start, i))
                    start = i + 1
                }
            }
        }
        res.add(s.substring(start))
        return res
    }

    private fun tokenize(input: String): List<Token> {
        val tokens = mutableListOf<Token>()
        var i = 0
        val n = input.length

        while (i < n) {
            val ch = input[i]
            when {
                ch.isWhitespace() -> i++
                ch == '(' -> { tokens.add(Token.LParen); i++ }
                ch == ')' -> { tokens.add(Token.RParen); i++ }
                ch == ',' -> { tokens.add(Token.Comma); i++ }
                ch == ':' -> { tokens.add(Token.Colon); i++ }
                ch == '=' -> { tokens.add(Token.Equals); i++ }
                ch == '+' -> { tokens.add(Token.Op("+")); i++ }
                ch == '-' || ch == '−' -> { tokens.add(Token.Op("-")); i++ }
                ch == '×' || ch == '*' -> { tokens.add(Token.Op("×")); i++ }
                ch == '÷' -> {
                    if (i + 1 < n && input[i + 1] == 'R') {
                        tokens.add(Token.Op("÷R")); i += 2
                    } else {
                        tokens.add(Token.Op("÷")); i++
                    }
                }
                ch == '/' -> { tokens.add(Token.Op("/")); i++ }
                ch == '^' -> { tokens.add(Token.Op("^")); i++ }
                ch == '!' -> { tokens.add(Token.Op("!")); i++ }
                ch == '%' -> { tokens.add(Token.Op("%")); i++ }
                ch == '∠' -> { tokens.add(Token.Op("∠")); i++ }
                ch == '²' -> { tokens.add(Token.Op("²")); i++ }
                ch == '³' && i + 1 < n && input[i + 1] == '√' -> {
                    tokens.add(Token.Ident("cbrt")); i += 2
                }
                ch == '³' -> { tokens.add(Token.Op("³")); i++ }
                ch == '°' || ch == '′' || ch == '″' -> { tokens.add(Token.Op("°")); i++ }
                ch == 'ʳ' -> { tokens.add(Token.Op("ʳ")); i++ }
                ch == 'ᵍ' -> { tokens.add(Token.Op("ᵍ")); i++ }
                ch == '√' -> { tokens.add(Token.Ident("sqrt")); i++ }
                ch == 'π' -> { tokens.add(Token.Ident("π")); i++ }
                ch == '∫' -> { tokens.add(Token.Ident("∫")); i++ }
                ch == 'Σ' || ch == '∑' -> { tokens.add(Token.Ident("Σ")); i++ }
                ch == '▶' -> {
                    // Unit conversion or polar/rect conversion suffix like ▶r∠θ, ▶a+bi, ▶conv_1
                    val start = i
                    i++
                    while (i < n && (input[i].isLetterOrDigit() || input[i] in "_∠+°/²·()")) i++
                    tokens.add(Token.Op(input.substring(start, i)))
                }
                ch == '⁻' && i + 1 < n && input[i + 1] == '¹' -> {
                    tokens.add(Token.Op("⁻¹")); i += 2
                }
                ch.isDigit() || ch == '.' -> {
                    val start = i
                    while (i < n && (input[i].isDigit() || input[i] == '.')) i++
                    // Scientific E notation inside literals (e.g., 1.5E-3)
                    if (i < n && (input[i] == 'E' || input[i] == 'ᴇ') &&
                        (i + 1 < n && (input[i + 1].isDigit() || input[i + 1] == '+' || input[i + 1] == '-' || input[i + 1] == '−'))
                    ) {
                        val saved = i
                        i++
                        if (i < n && (input[i] == '+' || input[i] == '-' || input[i] == '−')) i++
                        val expStart = i
                        while (i < n && input[i].isDigit()) i++
                        if (i == expStart) {
                            i = saved // E was variable E, not exponent
                        }
                    }
                    tokens.add(Token.Number(input.substring(start, i).replace('−', '-').replace('ᴇ', 'E')))
                }
                ch.isLetter() || ch == '_' -> {
                    val start = i
                    // Match multi-char known functions / symbols first
                    val rem = input.substring(i)
                    val matched = matchKnownIdent(rem)
                    if (matched != null) {
                        if (matched == "nPr" || matched == "nCr" || matched == "P" || matched == "C") {
                            // Only treat single 'P'/'C' as operator when preceded by value and followed by value
                            if (matched == "nPr" || matched == "nCr") {
                                tokens.add(Token.Op(matched))
                            } else {
                                tokens.add(Token.Ident(matched))
                            }
                        } else {
                            tokens.add(Token.Ident(matched))
                        }
                        i += matched.length
                    } else {
                        // Single variable letter (supports implicit multiplication like 2xy -> 2 * x * y)
                        tokens.add(Token.Ident(ch.toString()))
                        i++
                    }
                }
                else -> throw IllegalArgumentException("Syntax ERROR")
            }
        }
        tokens.add(Token.EOF)
        return tokens
    }

    private val KNOWN_IDENTS = listOf(
        "d/dx", "RanInt#", "RanInt", "Ran#", "PreAns", "Ans",
        "logbase", "nthroot", "mixed", "frac", "const", "conv",
        "asinh", "acosh", "atanh", "sinh⁻¹", "cosh⁻¹", "tanh⁻¹",
        "sinh", "cosh", "tanh",
        "asin", "acos", "atan", "sin⁻¹", "cos⁻¹", "tan⁻¹",
        "sin", "cos", "tan",
        "cbrt", "sqrt", "Conjg", "ReP", "ImP", "arg",
        "Abs", "abs", "log", "ln", "Pol", "Rec", "Rnd", "Intg", "Int",
        "GCD", "LCM", "nPr", "nCr", "tenPow", "exp"
    ).sortedByDescending { it.length }

    private fun matchKnownIdent(rem: String): String? {
        for (id in KNOWN_IDENTS) {
            if (rem.startsWith(id)) {
                // Ensure we don't partially match a longer word
                val afterIdx = id.length
                if (id.last().isLetter() && afterIdx < rem.length && rem[afterIdx].isLowerCase() && id.length > 1) {
                    continue
                }
                return id
            }
        }
        return null
    }

    private inner class Parser(private val tokens: List<Token>, private val rawExpr: String) {
        private var pos = 0

        fun peek(offset: Int = 0): Token = tokens.getOrElse(pos + offset) { Token.EOF }
        private fun consume(): Token = tokens[pos++]
        private fun expect(t: Token) {
            if (consume() != t) throw IllegalArgumentException("Syntax ERROR")
        }

        // Level 1: Polar/Rect/Unit conversion suffix (lowest)
        fun parseExpression(): CalcValue {
            var left = parseAddSub()
            while (peek() is Token.Op && (peek() as Token.Op).op.startsWith("▶")) {
                val op = (consume() as Token.Op).op
                left = applyConversionSuffix(left, op)
            }
            return left
        }

        // Level 2: + and -
        private fun parseAddSub(): CalcValue {
            var left = parseMulDiv()
            while (true) {
                val t = peek()
                if (t is Token.Op && (t.op == "+" || t.op == "-")) {
                    consume()
                    val right = parseMulDiv()
                    left = if (t.op == "+") addValues(left, right) else subValues(left, right)
                } else break
            }
            return left
        }

        // Level 3: ×, ÷, /, ÷R, and implicit multiplication
        private fun parseMulDiv(): CalcValue {
            var left = parseCombinatorics()
            while (true) {
                val t = peek()
                when {
                    t is Token.Op && (t.op == "×" || t.op == "÷" || t.op == "/" || t.op == "÷R") -> {
                        consume()
                        val right = parseCombinatorics()
                        left = when (t.op) {
                            "×" -> mulValues(left, right)
                            "÷", "/" -> divValues(left, right)
                            "÷R" -> divRemainder(left, right)
                            else -> left
                        }
                    }
                    canStartImplicitMul(t) -> {
                        val right = parseCombinatorics()
                        left = mulValues(left, right)
                    }
                    else -> break
                }
            }
            return left
        }

        private fun canStartImplicitMul(t: Token): Boolean = when (t) {
            is Token.LParen -> true
            is Token.Ident -> true
            else -> false
        }

        // Level 4: nPr, nCr, Polar angle ∠
        private fun parseCombinatorics(): CalcValue {
            var left = parseUnary()
            while (true) {
                val t = peek()
                if (t is Token.Op && (t.op == "nPr" || t.op == "nCr" || t.op == "∠")) {
                    consume()
                    val right = parseUnary()
                    left = when (t.op) {
                        "nPr" -> CalcValue.Real(ExactReal.Rat(permutation(toLongInt(left), toLongInt(right))))
                        "nCr" -> CalcValue.Real(ExactReal.Rat(combination(toLongInt(left), toLongInt(right))))
                        "∠" -> makePolarComplex(toDouble(left), toDouble(right))
                        else -> left
                    }
                } else break
            }
            return left
        }

        // Level 5: Unary +, -
        private fun parseUnary(): CalcValue {
            val t = peek()
            if (t is Token.Op && t.op == "+") {
                consume()
                return parseUnary()
            }
            if (t is Token.Op && t.op == "-") {
                consume()
                val operand = parsePower()
                return negateValue(operand)
            }
            return parsePower()
        }

        // Level 6: Power ^ (right-associative: 2^3^2 = 512)
        private fun parsePower(): CalcValue {
            var base = parsePostfix()
            if (peek() is Token.Op && (peek() as Token.Op).op == "^") {
                consume()
                val exp = parseUnary()
                base = powValues(base, exp)
            }
            return base
        }

        // Level 7: Postfix (!, %, ², ³, ⁻¹, ° ' ", ʳ, ᵍ)
        private fun parsePostfix(): CalcValue {
            var v = parsePrimary()
            while (true) {
                val t = peek()
                if (t is Token.Op) {
                    when (t.op) {
                        "!" -> { consume(); v = factorialValue(v) }
                        "%" -> { consume(); v = divValues(v, CalcValue.Real(ExactReal.Rat(Rational.of(100)))) }
                        "²" -> { consume(); v = powValues(v, CalcValue.Real(ExactReal.Rat(Rational.of(2)))) }
                        "³" -> { consume(); v = powValues(v, CalcValue.Real(ExactReal.Rat(Rational.of(3)))) }
                        "⁻¹" -> { consume(); v = divValues(CalcValue.Real(ExactReal.ONE), v) }
                        "°" -> {
                            // DMS chain: deg° [min° [sec°]]
                            consume()
                            val deg = toDouble(v)
                            val sign = if (deg < 0) -1.0 else 1.0
                            var total = abs(deg)
                            if (peek() is Token.Number) {
                                val minVal = (consume() as Token.Number).text.toDouble()
                                if (peek() is Token.Op && (peek() as Token.Op).op == "°") consume()
                                total += minVal / 60.0
                                if (peek() is Token.Number) {
                                    val secVal = (consume() as Token.Number).text.toDouble()
                                    if (peek() is Token.Op && (peek() as Token.Op).op == "°") consume()
                                    total += secVal / 3600.0
                                }
                            }
                            v = CalcValue.Real(ExactReal.Approx(sign * total))
                        }
                        "ʳ" -> {
                            consume()
                            val rad = toDouble(v)
                            v = CalcValue.Real(ExactReal.Approx(settings.angleUnit.fromRadians(rad)))
                        }
                        "ᵍ" -> {
                            consume()
                            val grad = toDouble(v)
                            val rad = grad * Math.PI / 200.0
                            v = CalcValue.Real(ExactReal.Approx(settings.angleUnit.fromRadians(rad)))
                        }
                        else -> break
                    }
                } else break
            }
            return v
        }

        // Level 8: Primaries (numbers, constants, variables, parentheses, functions)
        private fun parsePrimary(): CalcValue {
            return when (val t = peek()) {
                is Token.Number -> {
                    consume()
                    val txt = t.text
                    if (!txt.contains('E') && !txt.contains('e')) {
                        val rat = Rational.fromDecimalString(txt)
                        if (rat != null) return CalcValue.Real(ExactReal.Rat(rat))
                    }
                    val d = txt.toDoubleOrNull() ?: throw IllegalArgumentException("Syntax ERROR")
                    CalcValue.Real(ExactReal.fromDouble(d))
                }
                is Token.LParen -> {
                    consume()
                    val inner = parseExpression()
                    if (peek() == Token.RParen) consume() // Casio allows omitting trailing ')' at EOF
                    inner
                }
                is Token.Ident -> {
                    consume()
                    evaluateIdentOrFunction(t.name)
                }
                else -> throw IllegalArgumentException("Syntax ERROR")
            }
        }

        private fun evaluateIdentOrFunction(name: String): CalcValue {
            // Special calculus operators that need raw sub-expression tokens
            if (name == "∫" || name == "d/dx" || name == "Σ") {
                return parseCalculusTemplate(name)
            }
            // Constants & variables
            when (name) {
                "π" -> return CalcValue.Real(ExactReal.PI)
                "e" -> return CalcValue.Real(ExactReal.Approx(Math.E))
                "i" -> {
                    if (!complexMode) throw ArithmeticException("Math ERROR")
                    return CalcValue.Complex(0.0, 1.0, ExactReal.ZERO, ExactReal.ONE)
                }
                "Ran#" -> return CalcValue.Real(ExactReal.Approx(Random.nextDouble()))
                "Ans", "PreAns", "A", "B", "C", "D", "E", "F", "x", "y", "M" -> return variables.get(name)
            }

            // Multi-argument or parenthesized functions
            if (name in setOf("frac", "mixed", "logbase", "nthroot", "Pol", "Rec", "RanInt#", "RanInt", "GCD", "LCM", "const", "conv")) {
                return parseMultiArgFunction(name)
            }

            // Unary functions: accept either f(arg) or f arg (like Casio sin 30, √2, ln 5)
            val arg = if (peek() == Token.LParen) {
                consume()
                val inner = parseExpression()
                if (peek() == Token.RParen) consume()
                inner
            } else {
                parseUnary()
            }

            return applyUnaryFunction(name, arg)
        }

        private fun parseMultiArgFunction(name: String): CalcValue {
            expect(Token.LParen)
            val args = mutableListOf<CalcValue>()
            if (peek() != Token.RParen) {
                args.add(parseExpression())
                while (peek() == Token.Comma) {
                    consume()
                    args.add(parseExpression())
                }
            }
            if (peek() == Token.RParen) consume()

            return when (name) {
                "frac" -> {
                    if (args.size != 2) throw IllegalArgumentException("Syntax ERROR")
                    divValues(args[0], args[1])
                }
                "mixed" -> {
                    if (args.size != 3) throw IllegalArgumentException("Syntax ERROR")
                    val whole = args[0]
                    val frac = divValues(args[1], args[2])
                    val isNeg = toDouble(whole) < 0
                    if (isNeg) subValues(whole, frac) else addValues(whole, frac)
                }
                "logbase" -> {
                    if (args.size != 2) throw IllegalArgumentException("Syntax ERROR")
                    val b = toDouble(args[0])
                    val x = toDouble(args[1])
                    if (b <= 0.0 || b == 1.0 || x <= 0.0) throw ArithmeticException("Math ERROR")
                    val res = ln(x) / ln(b)
                    val rounded = res.roundToLong()
                    if (abs(res - rounded) < 1e-11 && abs(b.pow(rounded.toDouble()) - x) < 1e-9 * max(1.0, x)) {
                        CalcValue.Real(ExactReal.Rat(Rational.of(rounded)))
                    } else {
                        CalcValue.Real(ExactReal.Approx(res))
                    }
                }
                "nthroot" -> {
                    if (args.size != 2) throw IllegalArgumentException("Syntax ERROR")
                    val nVal = toDouble(args[0])
                    val xVal = args[1]
                    if (abs(nVal) < 1e-15) throw ArithmeticException("Math ERROR")
                    if (abs(nVal - 2.0) < 1e-12 && xVal is CalcValue.Real) {
                        CalcValue.Real(ExactReal.sqrtOf(xVal.exact))
                    } else {
                        val xd = toDouble(xVal)
                        if (xd < 0) {
                            val nInt = nVal.roundToLong()
                            if (abs(nVal - nInt) < 1e-12 && nInt % 2L != 0L) {
                                CalcValue.Real(ExactReal.Approx(-(-xd).pow(1.0 / nVal)))
                            } else throw ArithmeticException("Math ERROR")
                        } else {
                            CalcValue.Real(ExactReal.Approx(xd.pow(1.0 / nVal)))
                        }
                    }
                }
                "Pol" -> {
                    if (args.size != 2) throw IllegalArgumentException("Syntax ERROR")
                    val x = toDouble(args[0])
                    val y = toDouble(args[1])
                    val r = hypot(x, y)
                    val theta = settings.angleUnit.fromRadians(atan2(y, x))
                    variables.set("x", CalcValue.Real(ExactReal.Approx(r)))
                    variables.set("y", CalcValue.Real(ExactReal.Approx(theta)))
                    CalcValue.PolarRecPair("r", r, "θ", theta)
                }
                "Rec" -> {
                    if (args.size != 2) throw IllegalArgumentException("Syntax ERROR")
                    val r = toDouble(args[0])
                    val thetaRad = settings.angleUnit.toRadians(toDouble(args[1]))
                    val x = r * cos(thetaRad)
                    val y = r * sin(thetaRad)
                    variables.set("x", CalcValue.Real(ExactReal.Approx(x)))
                    variables.set("y", CalcValue.Real(ExactReal.Approx(y)))
                    CalcValue.PolarRecPair("x", x, "y", y)
                }
                "RanInt#", "RanInt" -> {
                    if (args.size != 2) throw IllegalArgumentException("Syntax ERROR")
                    val lo = toLongInt(args[0])
                    val hi = toLongInt(args[1])
                    if (lo > hi) throw ArithmeticException("Math ERROR")
                    val pick = Random.nextLong(lo, hi + 1)
                    CalcValue.Real(ExactReal.Rat(Rational.of(pick)))
                }
                "GCD" -> {
                    if (args.size != 2) throw IllegalArgumentException("Syntax ERROR")
                    val a = BigInteger.valueOf(abs(toLongInt(args[0])))
                    val b = BigInteger.valueOf(abs(toLongInt(args[1])))
                    CalcValue.Real(ExactReal.Rat(Rational.create(a.gcd(b))))
                }
                "LCM" -> {
                    if (args.size != 2) throw IllegalArgumentException("Syntax ERROR")
                    val a = BigInteger.valueOf(abs(toLongInt(args[0])))
                    val b = BigInteger.valueOf(abs(toLongInt(args[1])))
                    val g = a.gcd(b)
                    val l = if (g == BigInteger.ZERO) BigInteger.ZERO else (a * b) / g
                    CalcValue.Real(ExactReal.Rat(Rational.create(l)))
                }
                "const" -> {
                    if (args.size != 1) throw IllegalArgumentException("Syntax ERROR")
                    val id = toLongInt(args[0]).toInt()
                    val c = ConstantsAndConversions.constants.firstOrNull { it.id == id }
                        ?: throw IllegalArgumentException("Syntax ERROR")
                    CalcValue.Real(ExactReal.Approx(c.value))
                }
                "conv" -> {
                    if (args.size != 2) throw IllegalArgumentException("Syntax ERROR")
                    val id = toLongInt(args[0]).toInt()
                    val v = toDouble(args[1])
                    val conv = ConstantsAndConversions.conversions.firstOrNull { it.id == id }
                        ?: throw IllegalArgumentException("Syntax ERROR")
                    CalcValue.Real(ExactReal.Approx(conv.convert(v)))
                }
                else -> throw IllegalArgumentException("Syntax ERROR")
            }
        }

        /**
         * Parse calculus templates:
         * - ∫(expr, a, b)
         * - d/dx(expr, a)
         * - Σ(expr, a, b)
         * Captures raw tokens of the inner expression so it can be re-evaluated at any x.
         */
        private fun parseCalculusTemplate(opName: String): CalcValue {
            expect(Token.LParen)
            val argTokenLists = mutableListOf<List<Token>>()
            var current = mutableListOf<Token>()
            var depth = 0
            while (peek() != Token.EOF) {
                val t = consume()
                when {
                    t == Token.LParen -> { depth++; current.add(t) }
                    t == Token.RParen -> {
                        if (depth == 0) {
                            argTokenLists.add(current + Token.EOF)
                            break
                        } else {
                            depth--; current.add(t)
                        }
                    }
                    t == Token.Comma && depth == 0 -> {
                        argTokenLists.add(current + Token.EOF)
                        current = mutableListOf()
                    }
                    else -> current.add(t)
                }
            }
            if (argTokenLists.isEmpty()) throw IllegalArgumentException("Syntax ERROR")

            val exprTokens = argTokenLists[0]
            fun evalBodyAt(xVal: Double): Double {
                val localVars = variables.copy()
                localVars.set("x", CalcValue.Real(ExactReal.Approx(xVal)))
                val localEval = MathEvaluator(settings, localVars, complexMode = false)
                val p = localEval.Parser(exprTokens, rawExpr)
                return toDouble(p.parseExpression())
            }

            fun evalArg(idx: Int): Double {
                val p = Parser(argTokenLists[idx], rawExpr)
                return toDouble(p.parseExpression())
            }

            return when (opName) {
                "∫" -> {
                    if (argTokenLists.size != 3) throw IllegalArgumentException("Syntax ERROR")
                    val a = evalArg(1)
                    val b = evalArg(2)
                    CalcValue.Real(ExactReal.Approx(NumericalCalculus.integrate(a, b, ::evalBodyAt)))
                }
                "d/dx" -> {
                    if (argTokenLists.size != 2) throw IllegalArgumentException("Syntax ERROR")
                    val x0 = evalArg(1)
                    CalcValue.Real(ExactReal.Approx(NumericalCalculus.differentiate(x0, ::evalBodyAt)))
                }
                "Σ" -> {
                    if (argTokenLists.size != 3) throw IllegalArgumentException("Syntax ERROR")
                    val start = evalArg(1).roundToLong()
                    val end = evalArg(2).roundToLong()
                    val sum = NumericalCalculus.summation(start, end) { k -> evalBodyAt(k.toDouble()) }
                    val approxRat = Rational.approximate(sum, 10000L, 1e-11)
                    if (approxRat != null && abs(sum - sum.roundToLong()) < 1e-11) {
                        CalcValue.Real(ExactReal.Rat(Rational.of(sum.roundToLong())))
                    } else {
                        CalcValue.Real(ExactReal.Approx(sum))
                    }
                }
                else -> throw IllegalArgumentException("Syntax ERROR")
            }
        }
    }

    private fun applyUnaryFunction(name: String, arg: CalcValue): CalcValue {
        // Complex-specific operators
        when (name) {
            "arg" -> {
                val c = toComplex(arg)
                return CalcValue.Real(ExactReal.Approx(c.arg(settings.angleUnit)))
            }
            "Conjg" -> {
                val c = toComplex(arg)
                return CalcValue.Complex(c.re, -c.im, c.exactRe, c.exactIm?.negate())
            }
            "ReP" -> {
                val c = toComplex(arg)
                return CalcValue.Real(c.exactRe ?: ExactReal.Approx(c.re))
            }
            "ImP" -> {
                val c = toComplex(arg)
                return CalcValue.Real(c.exactIm ?: ExactReal.Approx(c.im))
            }
            "Abs", "abs" -> {
                return if (arg is CalcValue.Complex) {
                    CalcValue.Real(ExactReal.Approx(arg.abs))
                } else {
                    val r = (arg as? CalcValue.Real)?.exact ?: ExactReal.Approx(toDouble(arg))
                    if (r.toDouble() < 0) CalcValue.Real(r.negate()) else CalcValue.Real(r)
                }
            }
        }

        // Complex-valued transcendental functions when in Complex mode & argument is complex
        if (complexMode && arg is CalcValue.Complex && !arg.isReal()) {
            return applyComplexFunction(name, arg)
        }

        val realExact = (arg as? CalcValue.Real)?.exact ?: ExactReal.Approx(toDouble(arg))
        val d = realExact.toDouble()

        return when (name) {
            "sqrt" -> {
                if (d < -1e-15 && complexMode) {
                    CalcValue.Complex(0.0, sqrt(-d))
                } else {
                    CalcValue.Real(ExactReal.sqrtOf(realExact))
                }
            }
            "cbrt" -> CalcValue.Real(ExactReal.Approx(cbrt(d)))
            "sin" -> {
                val exact = ExactReal.exactTrigSin(realExact, settings.angleUnit)
                CalcValue.Real(exact ?: ExactReal.Approx(sin(settings.angleUnit.toRadians(d))))
            }
            "cos" -> {
                val exact = ExactReal.exactTrigCos(realExact, settings.angleUnit)
                CalcValue.Real(exact ?: ExactReal.Approx(cos(settings.angleUnit.toRadians(d))))
            }
            "tan" -> {
                val exact = ExactReal.exactTrigTan(realExact, settings.angleUnit)
                if (exact != null) return CalcValue.Real(exact)
                val rad = settings.angleUnit.toRadians(d)
                if (abs(cos(rad)) < 1e-14) throw ArithmeticException("Math ERROR")
                CalcValue.Real(ExactReal.Approx(tan(rad)))
            }
            "asin", "sin⁻¹" -> {
                if (d < -1.0 - 1e-12 || d > 1.0 + 1e-12) throw ArithmeticException("Math ERROR")
                val clamped = d.coerceIn(-1.0, 1.0)
                val exact = ExactReal.exactAsin(realExact, settings.angleUnit)
                CalcValue.Real(exact ?: ExactReal.Approx(settings.angleUnit.fromRadians(asin(clamped))))
            }
            "acos", "cos⁻¹" -> {
                if (d < -1.0 - 1e-12 || d > 1.0 + 1e-12) throw ArithmeticException("Math ERROR")
                val clamped = d.coerceIn(-1.0, 1.0)
                val exact = ExactReal.exactAcos(realExact, settings.angleUnit)
                CalcValue.Real(exact ?: ExactReal.Approx(settings.angleUnit.fromRadians(acos(clamped))))
            }
            "atan", "tan⁻¹" -> {
                val exact = ExactReal.exactAtan(realExact, settings.angleUnit)
                CalcValue.Real(exact ?: ExactReal.Approx(settings.angleUnit.fromRadians(atan(d))))
            }
            "sinh" -> CalcValue.Real(ExactReal.fromDouble(sinh(d)))
            "cosh" -> CalcValue.Real(ExactReal.fromDouble(cosh(d)))
            "tanh" -> CalcValue.Real(ExactReal.fromDouble(tanh(d)))
            "asinh", "sinh⁻¹" -> CalcValue.Real(ExactReal.fromDouble(asinh(d)))
            "acosh", "cosh⁻¹" -> {
                if (d < 1.0) throw ArithmeticException("Math ERROR")
                CalcValue.Real(ExactReal.fromDouble(acosh(d)))
            }
            "atanh", "tanh⁻¹" -> {
                if (abs(d) >= 1.0) throw ArithmeticException("Math ERROR")
                CalcValue.Real(ExactReal.fromDouble(atanh(d)))
            }
            "log" -> {
                if (d <= 0.0) throw ArithmeticException("Math ERROR")
                val res = log10(d)
                val rounded = res.roundToLong()
                if (abs(res - rounded) < 1e-12 && abs(10.0.pow(rounded.toDouble()) - d) < 1e-9 * max(1.0, d)) {
                    CalcValue.Real(ExactReal.Rat(Rational.of(rounded)))
                } else CalcValue.Real(ExactReal.Approx(res))
            }
            "ln" -> {
                if (d <= 0.0) throw ArithmeticException("Math ERROR")
                if (abs(d - 1.0) < 1e-15) CalcValue.Real(ExactReal.ZERO)
                else if (abs(d - Math.E) < 1e-14) CalcValue.Real(ExactReal.ONE)
                else CalcValue.Real(ExactReal.Approx(ln(d)))
            }
            "tenPow" -> {
                val r = realExact.toDouble()
                val rounded = r.roundToLong()
                if (abs(r - rounded) < 1e-12 && rounded in -9L..9L) {
                    CalcValue.Real(ExactReal.Rat(Rational.of(10).pow(rounded.toInt())))
                } else CalcValue.Real(ExactReal.fromDouble(10.0.pow(r)))
            }
            "exp" -> CalcValue.Real(ExactReal.fromDouble(exp(d)))
            "Int" -> CalcValue.Real(ExactReal.Rat(Rational.of(truncate(d).toLong())))
            "Intg" -> CalcValue.Real(ExactReal.Rat(Rational.of(floor(d).toLong())))
            "Rnd" -> {
                val scale = if (settings.numberFormat == NumberFormatMode.FIX) settings.fixDigits else 10
                val factor = 10.0.pow(scale.toDouble())
                CalcValue.Real(ExactReal.Approx(round(d * factor) / factor))
            }
            else -> throw IllegalArgumentException("Syntax ERROR")
        }
    }

    private fun applyComplexFunction(name: String, z: CalcValue.Complex): CalcValue {
        val a = z.re
        val b = z.im
        return when (name) {
            "sqrt" -> {
                val r = hypot(a, b)
                val re = sqrt((r + a) / 2.0)
                val im = (if (b >= 0) 1.0 else -1.0) * sqrt(max(0.0, (r - a) / 2.0))
                CalcValue.Complex(re, im)
            }
            "exp" -> {
                val ea = exp(a)
                CalcValue.Complex(ea * cos(b), ea * sin(b))
            }
            "ln" -> {
                val r = hypot(a, b)
                if (r < 1e-300) throw ArithmeticException("Math ERROR")
                CalcValue.Complex(ln(r), atan2(b, a))
            }
            "sin" -> CalcValue.Complex(sin(a) * cosh(b), cos(a) * sinh(b))
            "cos" -> CalcValue.Complex(cos(a) * cosh(b), -sin(a) * sinh(b))
            "tan" -> {
                val s = CalcValue.Complex(sin(a) * cosh(b), cos(a) * sinh(b))
                val c = CalcValue.Complex(cos(a) * cosh(b), -sin(a) * sinh(b))
                divValues(s, c)
            }
            else -> throw ArithmeticException("Math ERROR")
        }
    }

    private fun applyConversionSuffix(v: CalcValue, op: String): CalcValue {
        if (op == "▶r∠θ" || op == "▶a+bi") {
            return toComplex(v)
        }
        if (op.startsWith("▶conv_")) {
            val id = op.removePrefix("▶conv_").toIntOrNull() ?: throw IllegalArgumentException("Syntax ERROR")
            val conv = ConstantsAndConversions.conversions.firstOrNull { it.id == id }
                ?: throw IllegalArgumentException("Syntax ERROR")
            return CalcValue.Real(ExactReal.Approx(conv.convert(toDouble(v))))
        }
        throw IllegalArgumentException("Syntax ERROR")
    }

    private fun addValues(a: CalcValue, b: CalcValue): CalcValue {
        if (a is CalcValue.Complex || b is CalcValue.Complex) {
            val ca = toComplex(a)
            val cb = toComplex(b)
            return CalcValue.Complex(ca.re + cb.re, ca.im + cb.im)
        }
        return CalcValue.Real(toExact(a) + toExact(b))
    }

    private fun subValues(a: CalcValue, b: CalcValue): CalcValue {
        if (a is CalcValue.Complex || b is CalcValue.Complex) {
            val ca = toComplex(a)
            val cb = toComplex(b)
            return CalcValue.Complex(ca.re - cb.re, ca.im - cb.im)
        }
        return CalcValue.Real(toExact(a) - toExact(b))
    }

    private fun mulValues(a: CalcValue, b: CalcValue): CalcValue {
        if (a is CalcValue.Complex || b is CalcValue.Complex) {
            val ca = toComplex(a)
            val cb = toComplex(b)
            return CalcValue.Complex(ca.re * cb.re - ca.im * cb.im, ca.re * cb.im + ca.im * cb.re)
        }
        return CalcValue.Real(toExact(a) * toExact(b))
    }

    private fun divValues(a: CalcValue, b: CalcValue): CalcValue {
        if (a is CalcValue.Complex || b is CalcValue.Complex) {
            val ca = toComplex(a)
            val cb = toComplex(b)
            val denom = cb.re * cb.re + cb.im * cb.im
            if (denom < 1e-300) throw ArithmeticException("Math ERROR")
            return CalcValue.Complex(
                (ca.re * cb.re + ca.im * cb.im) / denom,
                (ca.im * cb.re - ca.re * cb.im) / denom
            )
        }
        return CalcValue.Real(toExact(a) / toExact(b))
    }

    private fun powValues(base: CalcValue, exp: CalcValue): CalcValue {
        if (base is CalcValue.Complex || exp is CalcValue.Complex) {
            val zb = toComplex(base)
            val ze = toComplex(exp)
            val r = zb.abs
            if (r < 1e-300) {
                if (ze.re > 0 && abs(ze.im) < 1e-14) return CalcValue.Complex(0.0, 0.0)
                throw ArithmeticException("Math ERROR")
            }
            val theta = atan2(zb.im, zb.re)
            val lnR = ln(r)
            val realPart = ze.re * lnR - ze.im * theta
            val imagPart = ze.im * lnR + ze.re * theta
            val mag = exp(realPart)
            return CalcValue.Complex(mag * cos(imagPart), mag * sin(imagPart))
        }
        return CalcValue.Real(toExact(base).pow(toExact(exp)))
    }

    private fun negateValue(a: CalcValue): CalcValue = when (a) {
        is CalcValue.Complex -> CalcValue.Complex(-a.re, -a.im, a.exactRe?.negate(), a.exactIm?.negate())
        else -> CalcValue.Real(toExact(a).negate())
    }

    private fun makePolarComplex(r: Double, angle: Double): CalcValue {
        val rad = settings.angleUnit.toRadians(angle)
        return CalcValue.Complex(r * cos(rad), r * sin(rad))
    }

    private fun divRemainder(a: CalcValue, b: CalcValue): CalcValue {
        val dividend = BigInteger.valueOf(toLongInt(a))
        val divisor = BigInteger.valueOf(toLongInt(b))
        if (divisor == BigInteger.ZERO) throw ArithmeticException("Math ERROR")
        val (q, r) = dividend.divideAndRemainder(divisor)
        return CalcValue.Remainder(q, r)
    }

    private fun factorialValue(v: CalcValue): CalcValue {
        val d = toDouble(v)
        if (d < 0 && abs(d - d.roundToLong()) < 1e-12) throw ArithmeticException("Math ERROR")
        val nInt = d.roundToLong()
        if (abs(d - nInt) < 1e-12 && nInt in 0L..69L) {
            if (nInt <= 20L) {
                var acc = BigInteger.ONE
                for (k in 2L..nInt) acc = acc.multiply(BigInteger.valueOf(k))
                val r = Rational.create(acc)
                return if (r.isDisplayable) CalcValue.Real(ExactReal.Rat(r)) else CalcValue.Real(ExactReal.Approx(acc.toDouble()))
            }
            var acc = 1.0
            for (k in 2..nInt.toInt()) acc *= k
            return CalcValue.Real(ExactReal.fromDouble(acc))
        }
        // Lanczos Gamma(d + 1) extension for half-integers (like Casio (0.5)! = √π/2)
        if (d > 69.0) throw ArithmeticException("Math ERROR")
        return CalcValue.Real(ExactReal.fromDouble(gamma(d + 1.0)))
    }

    private fun gamma(z: Double): Double {
        if (z < 0.5) return Math.PI / (sin(Math.PI * z) * gamma(1.0 - z))
        val p = doubleArrayOf(
            676.5203681218851, -1259.1392167224028, 771.3234287776531,
            -176.6150291621406, 12.507343278686905, -0.13857109526572012,
            9.984369578019572e-6, 1.5056327351493116e-7
        )
        val zm = z - 1.0
        var x = 0.9999999999998099
        for (i in p.indices) x += p[i] / (zm + i + 1.0)
        val t = zm + p.size - 0.5
        return sqrt(2.0 * Math.PI) * t.pow(zm + 0.5) * exp(-t) * x
    }

    private fun permutation(n: Long, r: Long): Rational {
        if (n < 0 || r < 0 || r > n || n > 100) throw ArithmeticException("Math ERROR")
        var acc = BigInteger.ONE
        for (k in 0L until r) acc = acc.multiply(BigInteger.valueOf(n - k))
        return Rational.create(acc)
    }

    private fun combination(n: Long, r: Long): Rational {
        if (n < 0 || r < 0 || r > n || n > 100) throw ArithmeticException("Math ERROR")
        val k = min(r, n - r)
        var acc = BigInteger.ONE
        for (i in 1L..k) {
            acc = acc.multiply(BigInteger.valueOf(n - k + i)).divide(BigInteger.valueOf(i))
        }
        return Rational.create(acc)
    }

    private fun toExact(v: CalcValue): ExactReal = when (v) {
        is CalcValue.Real -> v.exact
        is CalcValue.Complex -> if (v.isReal()) (v.exactRe ?: ExactReal.Approx(v.re)) else throw ArithmeticException("Math ERROR")
        is CalcValue.Remainder -> ExactReal.Rat(Rational.create(v.quotient))
        is CalcValue.PrimeFactorization -> ExactReal.Rat(Rational.of(v.original))
        is CalcValue.PolarRecPair -> ExactReal.Approx(v.val1)
    }

    private fun toComplex(v: CalcValue): CalcValue.Complex = when (v) {
        is CalcValue.Complex -> v
        is CalcValue.Real -> CalcValue.Complex(v.doubleValue, 0.0, v.exact, ExactReal.ZERO)
        else -> CalcValue.Complex(toDouble(v), 0.0)
    }

    private fun toDouble(v: CalcValue): Double = when (v) {
        is CalcValue.Real -> v.doubleValue
        is CalcValue.Complex -> if (v.isReal()) v.re else throw ArithmeticException("Math ERROR")
        is CalcValue.Remainder -> v.quotient.toDouble()
        is CalcValue.PrimeFactorization -> v.original.toDouble()
        is CalcValue.PolarRecPair -> v.val1
    }

    private fun toLongInt(v: CalcValue): Long {
        val d = toDouble(v)
        val r = d.roundToLong()
        if (abs(d - r) > 1e-9) throw ArithmeticException("Math ERROR")
        return r
    }
}
