package yetzio.yetcalc.engine

/** A part of an expression that was read by [Parser]. */
sealed interface Node {
    /** The [text] is how the number was typed, to find results that were rounded for display. */
    data class Number(val value: Rational, val text: String = "") : Node
    data class Name(val name: String) : Node
    data class Constant(val name: String) : Node
    data class Negate(val of: Node) : Node
    data class Binary(val op: Op, val left: Node, val right: Node) : Node
    data class Percent(val of: Node) : Node
    data class Factorial(val of: Node) : Node
    data class Not(val of: Node) : Node
    data class Call(val function: String, val args: List<Node>) : Node

    companion object {
        val ZERO = Number(Rational.ZERO)
        val ONE = Number(Rational.ONE)
        fun number(value: Long) = Number(Rational.of(value))
    }
}

enum class Op(val symbol: String) {
    ADD("+"), SUBTRACT("-"), MULTIPLY("*"), DIVIDE("/"), MODULO("#"), POWER("^"), TOWER("^^"),
    EQUAL("="), NOT_EQUAL("≠"), LESS("<"), GREATER(">"), AT_MOST("≤"), AT_LEAST("≥"), AND("&"), OR("|");

    val isComparison get() = this in EQUAL..AT_LEAST
}

/** The functions with a variable of their own, and where it is in the arguments. */
internal val BOUND_VARIABLE = mapOf(
    "sum" to 0, "prod" to 0, "avg" to 0, "vari" to 0, "stdi" to 0, "mini" to 0, "maxi" to 0,
    "int" to 1, "der" to 1, "der-" to 1, "der+" to 1, "dern" to 2, "diff" to 1, "difb" to 1, "solve" to 1, "lim" to 1
)

/** Calls [visit] for this part and everything in it. */
fun Node.forEach(visit: (Node) -> Unit) {
    visit(this)
    when (this) {
        is Node.Negate -> of.forEach(visit)
        is Node.Percent -> of.forEach(visit)
        is Node.Factorial -> of.forEach(visit)
        is Node.Not -> of.forEach(visit)
        is Node.Binary -> { left.forEach(visit); right.forEach(visit) }
        is Node.Call -> args.forEach { it.forEach(visit) }
        is Node.Number, is Node.Name, is Node.Constant -> Unit
    }
}

/** A copy where [change] was applied to every part, starting with the innermost ones. */
fun Node.transform(change: (Node) -> Node): Node = change(when (this) {
    is Node.Negate -> Node.Negate(of.transform(change))
    is Node.Percent -> Node.Percent(of.transform(change))
    is Node.Factorial -> Node.Factorial(of.transform(change))
    is Node.Not -> Node.Not(of.transform(change))
    is Node.Binary -> Node.Binary(op, left.transform(change), right.transform(change))
    is Node.Call -> Node.Call(function, args.map { it.transform(change) })
    is Node.Number, is Node.Name, is Node.Constant -> this
})

val Node.size: Int get() { var n = 0; forEach { n++ }; return n }

/** The variables that need a value, in alphabetical order. The i in sum(i, 1, 10, i) is not one of them. */
fun Node.variables(): Set<String> {
    val found = sortedSetOf<String>()
    fun search(node: Node, bound: Set<String>) {
        when (node) {
            is Node.Name -> if (node.name !in bound) found += node.name
            is Node.Negate -> search(node.of, bound)
            is Node.Percent -> search(node.of, bound)
            is Node.Factorial -> search(node.of, bound)
            is Node.Not -> search(node.of, bound)
            is Node.Binary -> { search(node.left, bound); search(node.right, bound) }
            is Node.Call -> {
                val place = BOUND_VARIABLE[node.function]
                val own = place?.let { node.args.getOrNull(it) as? Node.Name }?.name
                val isDerivative = (node.function == "der" || node.function == "int") && node.args.size == 2 || node.function == "dern" && node.args.size == 3
                node.args.forEachIndexed { i, arg ->
                    if (i == place) { if (isDerivative && own != null && own !in bound) found += own }
                    else search(arg, if (own != null && !isDerivative && i == expressionOf(node.function)) bound + own else bound)
                }
            }
            is Node.Number, is Node.Constant -> Unit
        }
    }
    search(this, emptySet())
    return found
}

/** The place of the expression that uses the variable of the function. */
internal fun expressionOf(function: String) = if (BOUND_VARIABLE[function] == 0) 3 else 0

/** Puts [value] in the place of the variable [name]. */
fun Node.replace(name: String, value: Node): Node = when (this) {
    is Node.Name -> if (this.name == name) value else this
    is Node.Number, is Node.Constant -> this
    is Node.Negate -> Node.Negate(of.replace(name, value))
    is Node.Percent -> Node.Percent(of.replace(name, value))
    is Node.Factorial -> Node.Factorial(of.replace(name, value))
    is Node.Not -> Node.Not(of.replace(name, value))
    is Node.Binary -> Node.Binary(op, left.replace(name, value), right.replace(name, value))
    is Node.Call -> {
        val place = BOUND_VARIABLE[function]
        val own = (place?.let { args.getOrNull(it) } as? Node.Name)?.name
        Node.Call(function, args.mapIndexed { i, arg ->
            if (own == name && (i == place || i == expressionOf(function))) arg else arg.replace(name, value)
        })
    }
}
