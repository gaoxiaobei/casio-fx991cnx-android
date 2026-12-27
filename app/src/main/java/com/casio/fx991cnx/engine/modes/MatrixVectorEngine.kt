package com.casio.fx991cnx.engine.modes

import com.casio.fx991cnx.engine.AngleUnit
import kotlin.math.*

/**
 * Mode 4: 矩阵 (Matrix) Engine supporting up to 4x4 matrices (MatA..MatD, MatAns).
 */
data class MatrixData(val rows: Int, val cols: Int, val data: List<List<Double>>) {
    init {
        require(rows in 1..4 && cols in 1..4) { "Dimension ERROR" }
        require(data.size == rows && data.all { it.size == cols }) { "Dimension ERROR" }
    }

    operator fun get(r: Int, c: Int): Double = data[r][c]

    fun withCell(r: Int, c: Int, value: Double): MatrixData {
        val copy = data.map { it.toMutableList() }.toMutableList()
        copy[r][c] = value
        return MatrixData(rows, cols, copy)
    }

    operator fun plus(o: MatrixData): MatrixData {
        if (rows != o.rows || cols != o.cols) throw IllegalArgumentException("Dimension ERROR")
        return MatrixData(rows, cols, List(rows) { r -> List(cols) { c -> this[r, c] + o[r, c] } })
    }

    operator fun minus(o: MatrixData): MatrixData {
        if (rows != o.rows || cols != o.cols) throw IllegalArgumentException("Dimension ERROR")
        return MatrixData(rows, cols, List(rows) { r -> List(cols) { c -> this[r, c] - o[r, c] } })
    }

    operator fun times(scalar: Double): MatrixData =
        MatrixData(rows, cols, List(rows) { r -> List(cols) { c -> this[r, c] * scalar } })

    operator fun times(o: MatrixData): MatrixData {
        if (cols != o.rows) throw IllegalArgumentException("Dimension ERROR")
        return MatrixData(rows, o.cols, List(rows) { r ->
            List(o.cols) { c ->
                var s = 0.0
                for (k in 0 until cols) s += this[r, k] * o[k, c]
                s
            }
        })
    }

    fun transpose(): MatrixData =
        MatrixData(cols, rows, List(cols) { r -> List(rows) { c -> this[c, r] } })

    fun determinant(): Double {
        if (rows != cols) throw IllegalArgumentException("Dimension ERROR")
        val n = rows
        val a = Array(n) { r -> DoubleArray(n) { c -> this[r, c] } }
        var det = 1.0
        for (i in 0 until n) {
            var pivot = i
            for (r in i + 1 until n) {
                if (abs(a[r][i]) > abs(a[pivot][i])) pivot = r
            }
            if (abs(a[pivot][i]) < 1e-13) return 0.0
            if (pivot != i) {
                val tmp = a[i]; a[i] = a[pivot]; a[pivot] = tmp
                det = -det
            }
            det *= a[i][i]
            for (r in i + 1 until n) {
                val factor = a[r][i] / a[i][i]
                for (c in i until n) a[r][c] -= factor * a[i][c]
            }
        }
        return det
    }

    fun inverse(): MatrixData {
        if (rows != cols) throw IllegalArgumentException("Dimension ERROR")
        val n = rows
        val aug = Array(n) { r ->
            DoubleArray(2 * n) { c ->
                if (c < n) this[r, c] else if (c - n == r) 1.0 else 0.0
            }
        }
        for (i in 0 until n) {
            var pivot = i
            for (r in i + 1 until n) {
                if (abs(aug[r][i]) > abs(aug[pivot][i])) pivot = r
            }
            if (abs(aug[pivot][i]) < 1e-12) throw ArithmeticException("Math ERROR")
            if (pivot != i) {
                val tmp = aug[i]; aug[i] = aug[pivot]; aug[pivot] = tmp
            }
            val div = aug[i][i]
            for (c in 0 until 2 * n) aug[i][c] /= div
            for (r in 0 until n) {
                if (r != i) {
                    val factor = aug[r][i]
                    for (c in 0 until 2 * n) aug[r][c] -= factor * aug[i][c]
                }
            }
        }
        return MatrixData(n, n, List(n) { r -> List(n) { c ->
            val v = aug[r][c + n]
            if (abs(v) < 1e-13) 0.0 else v
        } })
    }

    fun pow(exp: Int): MatrixData {
        if (rows != cols) throw IllegalArgumentException("Dimension ERROR")
        return when (exp) {
            -1 -> inverse()
            0 -> identity(rows)
            1 -> this
            2 -> this * this
            3 -> this * this * this
            else -> throw ArithmeticException("Math ERROR")
        }
    }

    companion object {
        fun zeros(r: Int, c: Int): MatrixData = MatrixData(r, c, List(r) { List(c) { 0.0 } })
        fun identity(n: Int): MatrixData {
            if (n !in 1..4) throw IllegalArgumentException("Dimension ERROR")
            return MatrixData(n, n, List(n) { r -> List(n) { c -> if (r == c) 1.0 else 0.0 } })
        }
    }
}

sealed class MatrixEvalResult {
    data class Mat(val matrix: MatrixData) : MatrixEvalResult()
    data class Scalar(val value: Double) : MatrixEvalResult()
}

class MatrixStore {
    val matrices = mutableMapOf<String, MatrixData>()
    var matAns: MatrixData? = null

    fun get(name: String): MatrixData =
        (if (name == "MatAns") matAns else matrices[name])
            ?: throw IllegalArgumentException("Dimension ERROR")

    fun set(name: String, m: MatrixData) {
        if (name == "MatAns") matAns = m else matrices[name] = m
    }

    fun clear() {
        matrices.clear()
        matAns = null
    }
}

class MatrixExpressionEvaluator(private val store: MatrixStore) {
    private sealed class T {
        data class Num(val v: Double) : T()
        data class Ident(val s: String) : T()
        data class Op(val s: String) : T()
        object LP : T()
        object RP : T()
        object EOF : T()
    }

    fun evaluate(expr: String): MatrixEvalResult {
        val tokens = tokenize(expr)
        val p = Parser(tokens)
        val res = p.parseAddSub()
        if (p.peek() != T.EOF) throw IllegalArgumentException("Syntax ERROR")
        if (res is MatrixEvalResult.Mat) store.matAns = res.matrix
        return res
    }

    private fun tokenize(input: String): List<T> {
        val out = mutableListOf<T>()
        var i = 0
        val n = input.length
        while (i < n) {
            val ch = input[i]
            when {
                ch.isWhitespace() -> i++
                ch == '(' -> { out.add(T.LP); i++ }
                ch == ')' -> { out.add(T.RP); i++ }
                ch == '+' -> { out.add(T.Op("+")); i++ }
                ch == '-' || ch == '−' -> { out.add(T.Op("-")); i++ }
                ch == '×' || ch == '*' -> { out.add(T.Op("×")); i++ }
                ch == '÷' || ch == '/' -> { out.add(T.Op("÷")); i++ }
                ch == '²' -> { out.add(T.Op("²")); i++ }
                ch == '³' -> { out.add(T.Op("³")); i++ }
                ch == '⁻' && i + 1 < n && input[i + 1] == '¹' -> { out.add(T.Op("⁻¹")); i += 2 }
                ch.isDigit() || ch == '.' -> {
                    val s = i
                    while (i < n && (input[i].isDigit() || input[i] == '.')) i++
                    out.add(T.Num(input.substring(s, i).toDouble()))
                }
                ch.isLetter() -> {
                    val s = i
                    while (i < n && input[i].isLetter()) i++
                    out.add(T.Ident(input.substring(s, i)))
                }
                else -> throw IllegalArgumentException("Syntax ERROR")
            }
        }
        out.add(T.EOF)
        return out
    }

    private inner class Parser(private val toks: List<T>) {
        private var pos = 0
        fun peek(): T = toks.getOrElse(pos) { T.EOF }
        private fun consume(): T = toks[pos++]

        fun parseAddSub(): MatrixEvalResult {
            var left = parseMulDiv()
            while (peek() is T.Op && (peek() as T.Op).s in setOf("+", "-")) {
                val op = (consume() as T.Op).s
                val right = parseMulDiv()
                left = when {
                    left is MatrixEvalResult.Mat && right is MatrixEvalResult.Mat ->
                        MatrixEvalResult.Mat(if (op == "+") left.matrix + right.matrix else left.matrix - right.matrix)
                    left is MatrixEvalResult.Scalar && right is MatrixEvalResult.Scalar ->
                        MatrixEvalResult.Scalar(if (op == "+") left.value + right.value else left.value - right.value)
                    else -> throw IllegalArgumentException("Dimension ERROR")
                }
            }
            return left
        }

        private fun parseMulDiv(): MatrixEvalResult {
            var left = parseUnary()
            while (true) {
                val t = peek()
                if (t is T.Op && (t.s == "×" || t.s == "÷")) {
                    consume()
                    val right = parseUnary()
                    left = if (t.s == "×") mul(left, right) else div(left, right)
                } else if (t is T.Ident || t is T.LP) {
                    left = mul(left, parseUnary())
                } else break
            }
            return left
        }

        private fun mul(a: MatrixEvalResult, b: MatrixEvalResult): MatrixEvalResult = when {
            a is MatrixEvalResult.Mat && b is MatrixEvalResult.Mat -> MatrixEvalResult.Mat(a.matrix * b.matrix)
            a is MatrixEvalResult.Scalar && b is MatrixEvalResult.Mat -> MatrixEvalResult.Mat(b.matrix * a.value)
            a is MatrixEvalResult.Mat && b is MatrixEvalResult.Scalar -> MatrixEvalResult.Mat(a.matrix * b.value)
            a is MatrixEvalResult.Scalar && b is MatrixEvalResult.Scalar -> MatrixEvalResult.Scalar(a.value * b.value)
            else -> throw IllegalArgumentException("Dimension ERROR")
        }

        private fun div(a: MatrixEvalResult, b: MatrixEvalResult): MatrixEvalResult = when {
            a is MatrixEvalResult.Mat && b is MatrixEvalResult.Scalar -> {
                if (abs(b.value) < 1e-15) throw ArithmeticException("Math ERROR")
                MatrixEvalResult.Mat(a.matrix * (1.0 / b.value))
            }
            a is MatrixEvalResult.Scalar && b is MatrixEvalResult.Scalar -> {
                if (abs(b.value) < 1e-15) throw ArithmeticException("Math ERROR")
                MatrixEvalResult.Scalar(a.value / b.value)
            }
            else -> throw IllegalArgumentException("Dimension ERROR")
        }

        private fun parseUnary(): MatrixEvalResult {
            if (peek() is T.Op && (peek() as T.Op).s == "-") {
                consume()
                return when (val v = parsePostfix()) {
                    is MatrixEvalResult.Mat -> MatrixEvalResult.Mat(v.matrix * -1.0)
                    is MatrixEvalResult.Scalar -> MatrixEvalResult.Scalar(-v.value)
                }
            }
            return parsePostfix()
        }

        private fun parsePostfix(): MatrixEvalResult {
            var v = parsePrimary()
            while (peek() is T.Op && (peek() as T.Op).s in setOf("²", "³", "⁻¹")) {
                val op = (consume() as T.Op).s
                v = when (v) {
                    is MatrixEvalResult.Mat -> when (op) {
                        "²" -> MatrixEvalResult.Mat(v.matrix.pow(2))
                        "³" -> MatrixEvalResult.Mat(v.matrix.pow(3))
                        "⁻¹" -> MatrixEvalResult.Mat(v.matrix.inverse())
                        else -> v
                    }
                    is MatrixEvalResult.Scalar -> when (op) {
                        "²" -> MatrixEvalResult.Scalar(v.value * v.value)
                        "³" -> MatrixEvalResult.Scalar(v.value * v.value * v.value)
                        "⁻¹" -> MatrixEvalResult.Scalar(1.0 / v.value)
                        else -> v
                    }
                }
            }
            return v
        }

        private fun parsePrimary(): MatrixEvalResult = when (val t = peek()) {
            is T.Num -> { consume(); MatrixEvalResult.Scalar(t.v) }
            is T.LP -> {
                consume()
                val inner = parseAddSub()
                if (peek() == T.RP) consume()
                inner
            }
            is T.Ident -> {
                consume()
                when (t.s) {
                    "MatA", "MatB", "MatC", "MatD", "MatAns" -> MatrixEvalResult.Mat(store.get(t.s))
                    "Det" -> {
                        val arg = parseFuncArg() as? MatrixEvalResult.Mat
                            ?: throw IllegalArgumentException("Dimension ERROR")
                        MatrixEvalResult.Scalar(arg.matrix.determinant())
                    }
                    "Trn" -> {
                        val arg = parseFuncArg() as? MatrixEvalResult.Mat
                            ?: throw IllegalArgumentException("Dimension ERROR")
                        MatrixEvalResult.Mat(arg.matrix.transpose())
                    }
                    "Identity" -> {
                        val arg = parseFuncArg() as? MatrixEvalResult.Scalar
                            ?: throw IllegalArgumentException("Syntax ERROR")
                        MatrixEvalResult.Mat(MatrixData.identity(arg.value.roundToInt()))
                    }
                    "Abs" -> {
                        val arg = parseFuncArg() as? MatrixEvalResult.Scalar
                            ?: throw IllegalArgumentException("Syntax ERROR")
                        MatrixEvalResult.Scalar(abs(arg.value))
                    }
                    else -> throw IllegalArgumentException("Syntax ERROR")
                }
            }
            else -> throw IllegalArgumentException("Syntax ERROR")
        }

        private fun parseFuncArg(): MatrixEvalResult {
            if (peek() == T.LP) {
                consume()
                val inner = parseAddSub()
                if (peek() == T.RP) consume()
                return inner
            }
            return parseUnary()
        }
    }
}

/**
 * Mode 5: 向量 (Vector) Engine supporting 2D and 3D vectors (VctA..VctD, VctAns).
 */
data class VectorData(val components: List<Double>) {
    val dim: Int get() = components.size

    init {
        require(components.size in 2..3) { "Dimension ERROR" }
    }

    fun withComponent(idx: Int, value: Double): VectorData {
        val m = components.toMutableList()
        m[idx] = value
        return VectorData(m)
    }

    operator fun plus(o: VectorData): VectorData {
        if (dim != o.dim) throw IllegalArgumentException("Dimension ERROR")
        return VectorData(components.zip(o.components) { a, b -> a + b })
    }

    operator fun minus(o: VectorData): VectorData {
        if (dim != o.dim) throw IllegalArgumentException("Dimension ERROR")
        return VectorData(components.zip(o.components) { a, b -> a - b })
    }

    operator fun times(scalar: Double): VectorData = VectorData(components.map { it * scalar })

    fun dot(o: VectorData): Double {
        if (dim != o.dim) throw IllegalArgumentException("Dimension ERROR")
        return components.zip(o.components) { a, b -> a * b }.sum()
    }

    fun cross(o: VectorData): VectorData {
        val a = if (dim == 2) listOf(components[0], components[1], 0.0) else components
        val b = if (o.dim == 2) listOf(o.components[0], o.components[1], 0.0) else o.components
        return VectorData(
            listOf(
                a[1] * b[2] - a[2] * b[1],
                a[2] * b[0] - a[0] * b[2],
                a[0] * b[1] - a[1] * b[0]
            )
        )
    }

    fun magnitude(): Double = sqrt(components.sumOf { it * it })

    fun unit(): VectorData {
        val m = magnitude()
        if (m < 1e-15) throw ArithmeticException("Math ERROR")
        return VectorData(components.map { it / m })
    }

    fun angleTo(o: VectorData, angleUnit: AngleUnit): Double {
        val denom = magnitude() * o.magnitude()
        if (denom < 1e-15) throw ArithmeticException("Math ERROR")
        val cosTheta = (dot(o) / denom).coerceIn(-1.0, 1.0)
        return angleUnit.fromRadians(acos(cosTheta))
    }

    companion object {
        fun zeros(dim: Int): VectorData = VectorData(List(dim) { 0.0 })
    }
}

sealed class VectorEvalResult {
    data class Vec(val vector: VectorData) : VectorEvalResult()
    data class Scalar(val value: Double) : VectorEvalResult()
}

class VectorStore {
    val vectors = mutableMapOf<String, VectorData>()
    var vctAns: VectorData? = null

    fun get(name: String): VectorData =
        (if (name == "VctAns") vctAns else vectors[name])
            ?: throw IllegalArgumentException("Dimension ERROR")

    fun set(name: String, v: VectorData) {
        if (name == "VctAns") vctAns = v else vectors[name] = v
    }

    fun clear() {
        vectors.clear()
        vctAns = null
    }
}

class VectorExpressionEvaluator(
    private val store: VectorStore,
    private val angleUnit: AngleUnit
) {
    private sealed class T {
        data class Num(val v: Double) : T()
        data class Ident(val s: String) : T()
        data class Op(val s: String) : T()
        object LP : T()
        object RP : T()
        object Comma : T()
        object EOF : T()
    }

    fun evaluate(expr: String): VectorEvalResult {
        val toks = tokenize(expr)
        val p = Parser(toks)
        val res = p.parseAddSub()
        if (p.peek() != T.EOF) throw IllegalArgumentException("Syntax ERROR")
        if (res is VectorEvalResult.Vec) store.vctAns = res.vector
        return res
    }

    private fun tokenize(input: String): List<T> {
        val out = mutableListOf<T>()
        var i = 0
        val n = input.length
        while (i < n) {
            val ch = input[i]
            when {
                ch.isWhitespace() -> i++
                ch == '(' -> { out.add(T.LP); i++ }
                ch == ')' -> { out.add(T.RP); i++ }
                ch == ',' -> { out.add(T.Comma); i++ }
                ch == '+' -> { out.add(T.Op("+")); i++ }
                ch == '-' || ch == '−' -> { out.add(T.Op("-")); i++ }
                ch == '×' || ch == '*' -> { out.add(T.Op("×")); i++ }
                ch == '·' || ch == '•' -> { out.add(T.Op("·")); i++ }
                ch == '÷' || ch == '/' -> { out.add(T.Op("÷")); i++ }
                ch.isDigit() || ch == '.' -> {
                    val s = i
                    while (i < n && (input[i].isDigit() || input[i] == '.')) i++
                    out.add(T.Num(input.substring(s, i).toDouble()))
                }
                ch.isLetter() -> {
                    val s = i
                    while (i < n && input[i].isLetter()) i++
                    out.add(T.Ident(input.substring(s, i)))
                }
                else -> throw IllegalArgumentException("Syntax ERROR")
            }
        }
        out.add(T.EOF)
        return out
    }

    private inner class Parser(private val toks: List<T>) {
        private var pos = 0
        fun peek(): T = toks.getOrElse(pos) { T.EOF }
        private fun consume(): T = toks[pos++]

        fun parseAddSub(): VectorEvalResult {
            var left = parseMulDiv()
            while (peek() is T.Op && (peek() as T.Op).s in setOf("+", "-")) {
                val op = (consume() as T.Op).s
                val right = parseMulDiv()
                left = when {
                    left is VectorEvalResult.Vec && right is VectorEvalResult.Vec ->
                        VectorEvalResult.Vec(if (op == "+") left.vector + right.vector else left.vector - right.vector)
                    left is VectorEvalResult.Scalar && right is VectorEvalResult.Scalar ->
                        VectorEvalResult.Scalar(if (op == "+") left.value + right.value else left.value - right.value)
                    else -> throw IllegalArgumentException("Dimension ERROR")
                }
            }
            return left
        }

        private fun parseMulDiv(): VectorEvalResult {
            var left = parseUnary()
            while (true) {
                val t = peek()
                if (t is T.Op && t.s in setOf("×", "·", "÷")) {
                    consume()
                    val right = parseUnary()
                    left = when (t.s) {
                        "·" -> {
                            val va = (left as? VectorEvalResult.Vec)?.vector ?: throw IllegalArgumentException("Syntax ERROR")
                            val vb = (right as? VectorEvalResult.Vec)?.vector ?: throw IllegalArgumentException("Syntax ERROR")
                            VectorEvalResult.Scalar(va.dot(vb))
                        }
                        "×" -> when {
                            left is VectorEvalResult.Vec && right is VectorEvalResult.Vec ->
                                VectorEvalResult.Vec(left.vector.cross(right.vector))
                            left is VectorEvalResult.Scalar && right is VectorEvalResult.Vec ->
                                VectorEvalResult.Vec(right.vector * left.value)
                            left is VectorEvalResult.Vec && right is VectorEvalResult.Scalar ->
                                VectorEvalResult.Vec(left.vector * right.value)
                            left is VectorEvalResult.Scalar && right is VectorEvalResult.Scalar ->
                                VectorEvalResult.Scalar(left.value * right.value)
                            else -> throw IllegalArgumentException("Syntax ERROR")
                        }
                        "÷" -> when {
                            left is VectorEvalResult.Vec && right is VectorEvalResult.Scalar -> {
                                if (abs(right.value) < 1e-15) throw ArithmeticException("Math ERROR")
                                VectorEvalResult.Vec(left.vector * (1.0 / right.value))
                            }
                            left is VectorEvalResult.Scalar && right is VectorEvalResult.Scalar -> {
                                if (abs(right.value) < 1e-15) throw ArithmeticException("Math ERROR")
                                VectorEvalResult.Scalar(left.value / right.value)
                            }
                            else -> throw IllegalArgumentException("Syntax ERROR")
                        }
                        else -> left
                    }
                } else if (t is T.Ident && left is VectorEvalResult.Scalar) {
                    val right = parseUnary()
                    left = if (right is VectorEvalResult.Vec) VectorEvalResult.Vec(right.vector * left.value)
                    else VectorEvalResult.Scalar(left.value * (right as VectorEvalResult.Scalar).value)
                } else break
            }
            return left
        }

        private fun parseUnary(): VectorEvalResult {
            if (peek() is T.Op && (peek() as T.Op).s == "-") {
                consume()
                return when (val v = parsePrimary()) {
                    is VectorEvalResult.Vec -> VectorEvalResult.Vec(v.vector * -1.0)
                    is VectorEvalResult.Scalar -> VectorEvalResult.Scalar(-v.value)
                }
            }
            return parsePrimary()
        }

        private fun parsePrimary(): VectorEvalResult = when (val t = peek()) {
            is T.Num -> { consume(); VectorEvalResult.Scalar(t.v) }
            is T.LP -> {
                consume()
                val inner = parseAddSub()
                if (peek() == T.RP) consume()
                inner
            }
            is T.Ident -> {
                consume()
                when (t.s) {
                    "VctA", "VctB", "VctC", "VctD", "VctAns" -> VectorEvalResult.Vec(store.get(t.s))
                    "Abs" -> {
                        val arg = parseOneArg()
                        when (arg) {
                            is VectorEvalResult.Vec -> VectorEvalResult.Scalar(arg.vector.magnitude())
                            is VectorEvalResult.Scalar -> VectorEvalResult.Scalar(abs(arg.value))
                        }
                    }
                    "UnitV" -> {
                        val arg = parseOneArg() as? VectorEvalResult.Vec
                            ?: throw IllegalArgumentException("Syntax ERROR")
                        VectorEvalResult.Vec(arg.vector.unit())
                    }
                    "Angle" -> {
                        if (consume() != T.LP) throw IllegalArgumentException("Syntax ERROR")
                        val a = parseAddSub() as? VectorEvalResult.Vec ?: throw IllegalArgumentException("Syntax ERROR")
                        if (consume() != T.Comma) throw IllegalArgumentException("Syntax ERROR")
                        val b = parseAddSub() as? VectorEvalResult.Vec ?: throw IllegalArgumentException("Syntax ERROR")
                        if (peek() == T.RP) consume()
                        VectorEvalResult.Scalar(a.vector.angleTo(b.vector, angleUnit))
                    }
                    else -> throw IllegalArgumentException("Syntax ERROR")
                }
            }
            else -> throw IllegalArgumentException("Syntax ERROR")
        }

        private fun parseOneArg(): VectorEvalResult {
            if (peek() == T.LP) {
                consume()
                val v = parseAddSub()
                if (peek() == T.RP) consume()
                return v
            }
            return parseUnary()
        }
    }
}
