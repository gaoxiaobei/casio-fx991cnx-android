package com.casio.fx991cnx.editor

/**
 * 2D Natural Textbook Display (自然书写显示) AST & Cursor Editor
 * replicating Casio fx-991CN X template entry, smart fraction lifting,
 * 4-way cursor navigation, backspace unwrapping, and evaluator serialization.
 */
data class MathRow(val nodes: List<MathNode> = emptyList()) {
    val isEmpty: Boolean get() = nodes.isEmpty()

    fun toEvalString(): String = buildString {
        for (node in nodes) append(node.toEvalString())
    }

    fun toLinearString(): String = buildString {
        for (node in nodes) append(node.toLinearString())
    }
}

sealed class MathNode {
    abstract fun slots(): List<MathRow>
    abstract fun withSlot(slotIndex: Int, newRow: MathRow): MathNode
    abstract fun toEvalString(): String
    abstract fun toLinearString(): String

    data class Sym(val display: String, val eval: String = display) : MathNode() {
        override fun slots(): List<MathRow> = emptyList()
        override fun withSlot(slotIndex: Int, newRow: MathRow): MathNode = this
        override fun toEvalString(): String = eval
        override fun toLinearString(): String = display
    }

    data class Fraction(val num: MathRow = MathRow(), val den: MathRow = MathRow()) : MathNode() {
        override fun slots(): List<MathRow> = listOf(num, den)
        override fun withSlot(slotIndex: Int, newRow: MathRow): MathNode =
            if (slotIndex == 0) copy(num = newRow) else copy(den = newRow)
        override fun toEvalString(): String = "frac(${num.toEvalString()},${den.toEvalString()})"
        override fun toLinearString(): String = "(${num.toLinearString()})⌟(${den.toLinearString()})"
    }

    data class MixedFraction(
        val whole: MathRow = MathRow(),
        val num: MathRow = MathRow(),
        val den: MathRow = MathRow()
    ) : MathNode() {
        override fun slots(): List<MathRow> = listOf(whole, num, den)
        override fun withSlot(slotIndex: Int, newRow: MathRow): MathNode = when (slotIndex) {
            0 -> copy(whole = newRow)
            1 -> copy(num = newRow)
            else -> copy(den = newRow)
        }
        override fun toEvalString(): String =
            "mixed(${whole.toEvalString()},${num.toEvalString()},${den.toEvalString()})"
        override fun toLinearString(): String =
            "${whole.toLinearString()}⌟${num.toLinearString()}⌟${den.toLinearString()}"
    }

    data class Sqrt(val inner: MathRow = MathRow()) : MathNode() {
        override fun slots(): List<MathRow> = listOf(inner)
        override fun withSlot(slotIndex: Int, newRow: MathRow): MathNode = copy(inner = newRow)
        override fun toEvalString(): String = "sqrt(${inner.toEvalString()})"
        override fun toLinearString(): String = "√(${inner.toLinearString()})"
    }

    data class NthRoot(val index: MathRow = MathRow(), val inner: MathRow = MathRow()) : MathNode() {
        override fun slots(): List<MathRow> = listOf(index, inner)
        override fun withSlot(slotIndex: Int, newRow: MathRow): MathNode =
            if (slotIndex == 0) copy(index = newRow) else copy(inner = newRow)
        override fun toEvalString(): String = "nthroot(${index.toEvalString()},${inner.toEvalString()})"
        override fun toLinearString(): String = "${index.toLinearString()}√(${inner.toLinearString()})"
    }

    data class Power(val exp: MathRow = MathRow()) : MathNode() {
        override fun slots(): List<MathRow> = listOf(exp)
        override fun withSlot(slotIndex: Int, newRow: MathRow): MathNode = copy(exp = newRow)
        override fun toEvalString(): String = "^(${exp.toEvalString()})"
        override fun toLinearString(): String = "^(${exp.toLinearString()})"
    }

    data class LogBase(val base: MathRow = MathRow(), val arg: MathRow = MathRow()) : MathNode() {
        override fun slots(): List<MathRow> = listOf(base, arg)
        override fun withSlot(slotIndex: Int, newRow: MathRow): MathNode =
            if (slotIndex == 0) copy(base = newRow) else copy(arg = newRow)
        override fun toEvalString(): String = "logbase(${base.toEvalString()},${arg.toEvalString()})"
        override fun toLinearString(): String = "log(${base.toLinearString()},${arg.toLinearString()})"
    }

    data class AbsBox(val inner: MathRow = MathRow()) : MathNode() {
        override fun slots(): List<MathRow> = listOf(inner)
        override fun withSlot(slotIndex: Int, newRow: MathRow): MathNode = copy(inner = newRow)
        override fun toEvalString(): String = "Abs(${inner.toEvalString()})"
        override fun toLinearString(): String = "Abs(${inner.toLinearString()})"
    }

    data class Integral(
        val body: MathRow = MathRow(),
        val lower: MathRow = MathRow(),
        val upper: MathRow = MathRow()
    ) : MathNode() {
        override fun slots(): List<MathRow> = listOf(body, lower, upper)
        override fun withSlot(slotIndex: Int, newRow: MathRow): MathNode = when (slotIndex) {
            0 -> copy(body = newRow)
            1 -> copy(lower = newRow)
            else -> copy(upper = newRow)
        }
        override fun toEvalString(): String =
            "∫(${body.toEvalString()},${lower.toEvalString()},${upper.toEvalString()})"
        override fun toLinearString(): String =
            "∫(${body.toLinearString()},${lower.toLinearString()},${upper.toLinearString()})"
    }

    data class Derivative(
        val body: MathRow = MathRow(),
        val point: MathRow = MathRow()
    ) : MathNode() {
        override fun slots(): List<MathRow> = listOf(body, point)
        override fun withSlot(slotIndex: Int, newRow: MathRow): MathNode =
            if (slotIndex == 0) copy(body = newRow) else copy(point = newRow)
        override fun toEvalString(): String = "d/dx(${body.toEvalString()},${point.toEvalString()})"
        override fun toLinearString(): String = "d/dx(${body.toLinearString()},${point.toLinearString()})"
    }

    data class Summation(
        val body: MathRow = MathRow(),
        val lower: MathRow = MathRow(),
        val upper: MathRow = MathRow()
    ) : MathNode() {
        override fun slots(): List<MathRow> = listOf(body, lower, upper)
        override fun withSlot(slotIndex: Int, newRow: MathRow): MathNode = when (slotIndex) {
            0 -> copy(body = newRow)
            1 -> copy(lower = newRow)
            else -> copy(upper = newRow)
        }
        override fun toEvalString(): String =
            "Σ(${body.toEvalString()},${lower.toEvalString()},${upper.toEvalString()})"
        override fun toLinearString(): String =
            "Σ(${body.toLinearString()},${lower.toLinearString()},${upper.toLinearString()})"
    }
}

data class PathStep(val nodeIndex: Int, val slotIndex: Int)

data class CursorPos(
    val path: List<PathStep> = emptyList(),
    val offset: Int = 0
)

/**
 * Immutable 2D math document supporting authentic Casio ClassWiz editing operations.
 */
data class MathDocument(
    val root: MathRow = MathRow(),
    val cursor: CursorPos = CursorPos(),
    val overwriteMode: Boolean = false
) {
    val isEmpty: Boolean get() = root.isEmpty

    fun toEvalString(): String = root.toEvalString()
    fun toLinearString(): String = root.toLinearString()

    fun currentRow(): MathRow = rowAt(root, cursor.path)

    private fun rowAt(row: MathRow, path: List<PathStep>): MathRow {
        var cur = row
        for (step in path) {
            val node = cur.nodes.getOrNull(step.nodeIndex) ?: return cur
            cur = node.slots().getOrNull(step.slotIndex) ?: return cur
        }
        return cur
    }

    private fun replaceRowAt(row: MathRow, path: List<PathStep>, transform: (MathRow) -> MathRow): MathRow {
        if (path.isEmpty()) return transform(row)
        val head = path.first()
        val node = row.nodes.getOrNull(head.nodeIndex) ?: return row
        val slot = node.slots().getOrNull(head.slotIndex) ?: return row
        val updatedSlot = replaceRowAt(slot, path.drop(1), transform)
        val updatedNode = node.withSlot(head.slotIndex, updatedSlot)
        val mutable = row.nodes.toMutableList()
        mutable[head.nodeIndex] = updatedNode
        return MathRow(mutable)
    }

    fun insertSym(display: String, eval: String = display): MathDocument {
        val node = MathNode.Sym(display, eval)
        return insertNode(node, enterSlot = null)
    }

    fun insertTemplate(node: MathNode, enterSlot: Int = 0): MathDocument =
        insertNode(node, enterSlot = enterSlot)

    /**
     * Authentic Casio smart fraction key: if digits/variable immediately precede the cursor,
     * lift them into the numerator and place cursor in the denominator!
     */
    fun insertSmartFraction(): MathDocument {
        val row = currentRow()
        val off = cursor.offset.coerceIn(0, row.nodes.size)
        var start = off
        while (start > 0) {
            val prev = row.nodes[start - 1]
            if (prev is MathNode.Sym && isLiftableForFraction(prev.display)) {
                start--
            } else break
        }
        return if (start < off) {
            val lifted = row.nodes.subList(start, off)
            val frac = MathNode.Fraction(num = MathRow(lifted), den = MathRow())
            val newRoot = replaceRowAt(root, cursor.path) { r ->
                val list = r.nodes.toMutableList()
                list.subList(start, off).clear()
                list.add(start, frac)
                MathRow(list)
            }
            copy(
                root = newRoot,
                cursor = CursorPos(cursor.path + PathStep(start, 1), 0)
            )
        } else {
            insertNode(MathNode.Fraction(), enterSlot = 0)
        }
    }

    private fun isLiftableForFraction(s: String): Boolean {
        if (s.length == 1 && (s[0].isDigit() || s[0] == '.' || s[0] == 'π' || s[0] == 'e' || s[0] == 'x' || s[0] == 'y' || s[0] == 'i')) {
            return true
        }
        return s in setOf("Ans", "PreAns", "A", "B", "C", "D", "E", "F", "M")
    }

    private fun insertNode(node: MathNode, enterSlot: Int?): MathDocument {
        val row = currentRow()
        val off = cursor.offset.coerceIn(0, row.nodes.size)
        val newRoot = replaceRowAt(root, cursor.path) { r ->
            val list = r.nodes.toMutableList()
            if (overwriteMode && off < list.size && enterSlot == null && list[off] is MathNode.Sym) {
                list[off] = node
            } else {
                list.add(off, node)
            }
            MathRow(list)
        }
        val newCursor = if (enterSlot != null && node.slots().isNotEmpty()) {
            CursorPos(cursor.path + PathStep(off, enterSlot), 0)
        } else {
            CursorPos(cursor.path, off + 1)
        }
        return copy(root = newRoot, cursor = newCursor)
    }

    fun moveLeft(): MathDocument {
        val row = currentRow()
        val off = cursor.offset.coerceIn(0, row.nodes.size)
        if (off > 0) {
            val prevNode = row.nodes[off - 1]
            val slots = prevNode.slots()
            return if (slots.isNotEmpty()) {
                val lastSlot = slots.lastIndex
                copy(cursor = CursorPos(cursor.path + PathStep(off - 1, lastSlot), slots[lastSlot].nodes.size))
            } else {
                copy(cursor = CursorPos(cursor.path, off - 1))
            }
        }
        // At start of current row: step to previous sibling slot or exit parent node on the left
        if (cursor.path.isNotEmpty()) {
            val lastStep = cursor.path.last()
            val parentPath = cursor.path.dropLast(1)
            val parentRow = rowAt(root, parentPath)
            val parentNode = parentRow.nodes[lastStep.nodeIndex]
            return if (lastStep.slotIndex > 0) {
                val prevSlotIdx = lastStep.slotIndex - 1
                val prevSlotRow = parentNode.slots()[prevSlotIdx]
                copy(cursor = CursorPos(parentPath + PathStep(lastStep.nodeIndex, prevSlotIdx), prevSlotRow.nodes.size))
            } else {
                copy(cursor = CursorPos(parentPath, lastStep.nodeIndex))
            }
        }
        // Wrap to end of document (Casio ClassWiz behavior!)
        return copy(cursor = CursorPos(emptyList(), root.nodes.size))
    }

    fun moveRight(): MathDocument {
        val row = currentRow()
        val off = cursor.offset.coerceIn(0, row.nodes.size)
        if (off < row.nodes.size) {
            val nextNode = row.nodes[off]
            val slots = nextNode.slots()
            return if (slots.isNotEmpty()) {
                copy(cursor = CursorPos(cursor.path + PathStep(off, 0), 0))
            } else {
                copy(cursor = CursorPos(cursor.path, off + 1))
            }
        }
        // At end of current row: step to next sibling slot or exit parent node on the right
        if (cursor.path.isNotEmpty()) {
            val lastStep = cursor.path.last()
            val parentPath = cursor.path.dropLast(1)
            val parentRow = rowAt(root, parentPath)
            val parentNode = parentRow.nodes[lastStep.nodeIndex]
            val slotCount = parentNode.slots().size
            return if (lastStep.slotIndex + 1 < slotCount) {
                val nextSlotIdx = lastStep.slotIndex + 1
                copy(cursor = CursorPos(parentPath + PathStep(lastStep.nodeIndex, nextSlotIdx), 0))
            } else {
                copy(cursor = CursorPos(parentPath, lastStep.nodeIndex + 1))
            }
        }
        // Wrap to start of document (Casio ClassWiz behavior!)
        return copy(cursor = CursorPos(emptyList(), 0))
    }

    fun moveUp(): MathDocument? {
        // Walk up the path to find a 2D template where UP moves to an upper slot
        for (idx in cursor.path.indices.reversed()) {
            val step = cursor.path[idx]
            val parentPath = cursor.path.take(idx)
            val parentNode = rowAt(root, parentPath).nodes[step.nodeIndex]
            val targetSlot: Int? = when (parentNode) {
                is MathNode.Fraction -> if (step.slotIndex == 1) 0 else null
                is MathNode.MixedFraction -> if (step.slotIndex == 2) 1 else null
                is MathNode.Integral -> if (step.slotIndex == 1) 2 else null
                is MathNode.Summation -> if (step.slotIndex == 1) 2 else null
                else -> null
            }
            if (targetSlot != null) {
                val targetRow = parentNode.slots()[targetSlot]
                return copy(cursor = CursorPos(parentPath + PathStep(step.nodeIndex, targetSlot), targetRow.nodes.size))
            }
        }
        return null // Allows caller to trigger Replay History Up!
    }

    fun moveDown(): MathDocument? {
        for (idx in cursor.path.indices.reversed()) {
            val step = cursor.path[idx]
            val parentPath = cursor.path.take(idx)
            val parentNode = rowAt(root, parentPath).nodes[step.nodeIndex]
            val targetSlot: Int? = when (parentNode) {
                is MathNode.Fraction -> if (step.slotIndex == 0) 1 else null
                is MathNode.MixedFraction -> if (step.slotIndex == 1) 2 else null
                is MathNode.Integral -> if (step.slotIndex == 2) 1 else null
                is MathNode.Summation -> if (step.slotIndex == 2) 1 else null
                is MathNode.Power -> {
                    // Exit exponent to the right
                    return copy(cursor = CursorPos(parentPath, step.nodeIndex + 1))
                }
                else -> null
            }
            if (targetSlot != null) {
                val targetRow = parentNode.slots()[targetSlot]
                return copy(cursor = CursorPos(parentPath + PathStep(step.nodeIndex, targetSlot), targetRow.nodes.size))
            }
        }
        return null // Allows caller to trigger Replay History Down!
    }

    fun backspace(): MathDocument {
        val row = currentRow()
        val off = cursor.offset.coerceIn(0, row.nodes.size)
        if (off > 0) {
            val target = row.nodes[off - 1]
            val slots = target.slots()
            if (slots.isEmpty() || slots.all { it.isEmpty }) {
                // Delete simple symbol or empty template
                val newRoot = replaceRowAt(root, cursor.path) { r ->
                    val list = r.nodes.toMutableList()
                    list.removeAt(off - 1)
                    MathRow(list)
                }
                return copy(root = newRoot, cursor = CursorPos(cursor.path, off - 1))
            } else {
                // Enter last slot so user can delete inside it
                val lastSlot = slots.lastIndex
                return copy(cursor = CursorPos(cursor.path + PathStep(off - 1, lastSlot), slots[lastSlot].nodes.size))
            }
        }
        // At start of a slot: unwrap template if in first slot, or jump to previous slot
        if (cursor.path.isNotEmpty()) {
            val lastStep = cursor.path.last()
            val parentPath = cursor.path.dropLast(1)
            val parentRow = rowAt(root, parentPath)
            val parentNode = parentRow.nodes[lastStep.nodeIndex]
            return if (lastStep.slotIndex == 0) {
                // Unwrap node, keeping contents of slot 0
                val kept = parentNode.slots().first().nodes
                val newRoot = replaceRowAt(root, parentPath) { r ->
                    val list = r.nodes.toMutableList()
                    list.removeAt(lastStep.nodeIndex)
                    list.addAll(lastStep.nodeIndex, kept)
                    MathRow(list)
                }
                copy(root = newRoot, cursor = CursorPos(parentPath, lastStep.nodeIndex))
            } else {
                val prevSlot = lastStep.slotIndex - 1
                val prevRow = parentNode.slots()[prevSlot]
                copy(cursor = CursorPos(parentPath + PathStep(lastStep.nodeIndex, prevSlot), prevRow.nodes.size))
            }
        }
        return this
    }

    companion object {
        fun fromPlainText(text: String): MathDocument {
            val nodes = text.map { MathNode.Sym(it.toString()) }
            return MathDocument(MathRow(nodes), CursorPos(emptyList(), nodes.size))
        }
    }
}
