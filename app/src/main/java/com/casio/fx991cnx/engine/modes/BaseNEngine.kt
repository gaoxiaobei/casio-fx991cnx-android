package com.casio.fx991cnx.engine.modes

enum class NumberBase(val radix: Int, val label: String, val prefix: String) {
    DEC(10, "Dec", "d"),
    HEX(16, "Hex", "h"),
    BIN(2, "Bin", "b"),
    OCT(8, "Oct", "o")
}

/**
 * Mode 3: 基数 (Base-N) 32-bit signed integer calculator matching Casio fx-991CN X.
 * Supports DEC, HEX, BIN, OCT, arithmetic (+, -, ×, ÷), and bitwise operators
 * (and, or, xor, xnor, Not, Neg).
 */
class BaseNEngine {
    private sealed class Tok {
        data class Num(val value: Int) : Tok()
        data class Op(val op: String) : Tok()
        object LParen : Tok()
        object RParen : Tok()
        object EOF : Tok()
    }

    fun evaluate(expr: String, currentBase: NumberBase): Int {
        val trimmed = expr.trim()
        if (trimmed.isEmpty()) return 0
        val tokens = tokenize(trimmed, currentBase)
        val parser = Parser(tokens)
        val res = parser.parseXorOr()
        if (parser.peek() != Tok.EOF) throw IllegalArgumentException("Syntax ERROR")
        return res
    }

    fun format(value: Int, base: NumberBase): String = when (base) {
        NumberBase.DEC -> value.toString().replace('-', '−')
        NumberBase.HEX -> Integer.toHexString(value).uppercase()
        NumberBase.OCT -> Integer.toOctalString(value)
        NumberBase.BIN -> {
            val raw = Integer.toBinaryString(value)
            val paddedLen = ((raw.length + 3) / 4) * 4
            raw.padStart(paddedLen, '0').chunked(4).joinToString(" ")
        }
    }

    private fun tokenize(input: String, defaultBase: NumberBase): List<Tok> {
        val res = mutableListOf<Tok>()
        var i = 0
        val n = input.length

        while (i < n) {
            val ch = input[i]
            when {
                ch.isWhitespace() -> i++
                ch == '(' -> { res.add(Tok.LParen); i++ }
                ch == ')' -> { res.add(Tok.RParen); i++ }
                ch == '+' -> { res.add(Tok.Op("+")); i++ }
                ch == '-' || ch == '−' -> { res.add(Tok.Op("-")); i++ }
                ch == '×' || ch == '*' -> { res.add(Tok.Op("×")); i++ }
                ch == '÷' || ch == '/' -> { res.add(Tok.Op("÷")); i++ }
                else -> {
                    val rem = input.substring(i)
                    val kw = listOf("xnor", "xor", "and", "or", "Not", "Neg")
                        .firstOrNull { rem.startsWith(it, ignoreCase = false) }
                    if (kw != null) {
                        res.add(Tok.Op(kw))
                        i += kw.length
                    } else if ((ch == 'd' || ch == 'h' || ch == 'b' || ch == 'o') &&
                        i + 1 < n && isDigitInRadix(input[i + 1], radixOfPrefix(ch))
                    ) {
                        val r = radixOfPrefix(ch)
                        i++
                        val start = i
                        while (i < n && isDigitInRadix(input[i], r)) i++
                        val parsed = parseUnsigned32(input.substring(start, i), r)
                        res.add(Tok.Num(parsed))
                    } else if (isDigitInRadix(ch, defaultBase.radix)) {
                        val start = i
                        while (i < n && isDigitInRadix(input[i], defaultBase.radix)) i++
                        val parsed = parseUnsigned32(input.substring(start, i), defaultBase.radix)
                        res.add(Tok.Num(parsed))
                    } else {
                        throw IllegalArgumentException("Syntax ERROR")
                    }
                }
            }
        }
        res.add(Tok.EOF)
        return res
    }

    private fun radixOfPrefix(c: Char): Int = when (c) {
        'd' -> 10
        'h' -> 16
        'b' -> 2
        'o' -> 8
        else -> 10
    }

    private fun isDigitInRadix(c: Char, radix: Int): Boolean {
        val v = when (c) {
            in '0'..'9' -> c - '0'
            in 'A'..'F' -> c - 'A' + 10
            else -> -1
        }
        return v in 0 until radix
    }

    private fun parseUnsigned32(s: String, radix: Int): Int {
        return try {
            if (radix == 10) {
                val lv = s.toLong(10)
                if (lv > Int.MAX_VALUE || lv < Int.MIN_VALUE) throw ArithmeticException("Math ERROR")
                lv.toInt()
            } else {
                Integer.parseUnsignedInt(s, radix)
            }
        } catch (_: Exception) {
            throw ArithmeticException("Math ERROR")
        }
    }

    private inner class Parser(private val tokens: List<Tok>) {
        private var pos = 0
        fun peek(): Tok = tokens.getOrElse(pos) { Tok.EOF }
        private fun consume(): Tok = tokens[pos++]

        // Casio precedence: or, xor, xnor (lowest) -> and -> +, - -> ×, ÷ -> Not, Neg, unary -
        fun parseXorOr(): Int {
            var left = parseAnd()
            while (peek() is Tok.Op && (peek() as Tok.Op).op in setOf("or", "xor", "xnor")) {
                val op = (consume() as Tok.Op).op
                val right = parseAnd()
                left = when (op) {
                    "or" -> left or right
                    "xor" -> left xor right
                    "xnor" -> (left xor right).inv()
                    else -> left
                }
            }
            return left
        }

        private fun parseAnd(): Int {
            var left = parseAddSub()
            while (peek() is Tok.Op && (peek() as Tok.Op).op == "and") {
                consume()
                left = left and parseAddSub()
            }
            return left
        }

        private fun parseAddSub(): Int {
            var left = parseMulDiv()
            while (peek() is Tok.Op && (peek() as Tok.Op).op in setOf("+", "-")) {
                val op = (consume() as Tok.Op).op
                val right = parseMulDiv()
                left = if (op == "+") left + right else left - right
            }
            return left
        }

        private fun parseMulDiv(): Int {
            var left = parseUnary()
            while (peek() is Tok.Op && (peek() as Tok.Op).op in setOf("×", "÷")) {
                val op = (consume() as Tok.Op).op
                val right = parseUnary()
                left = if (op == "×") {
                    left * right
                } else {
                    if (right == 0) throw ArithmeticException("Math ERROR")
                    left / right
                }
            }
            return left
        }

        private fun parseUnary(): Int {
            val t = peek()
            if (t is Tok.Op) {
                when (t.op) {
                    "-" -> { consume(); return -parseUnary() }
                    "+" -> { consume(); return parseUnary() }
                    "Neg" -> { consume(); return -parseUnary() }
                    "Not" -> { consume(); return parseUnary().inv() }
                }
            }
            return parsePrimary()
        }

        private fun parsePrimary(): Int = when (val t = peek()) {
            is Tok.Num -> { consume(); t.value }
            is Tok.LParen -> {
                consume()
                val v = parseXorOr()
                if (peek() == Tok.RParen) consume()
                v
            }
            else -> throw IllegalArgumentException("Syntax ERROR")
        }
    }
}
