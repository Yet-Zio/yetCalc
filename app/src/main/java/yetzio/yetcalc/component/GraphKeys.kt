package yetzio.yetcalc.component

import androidx.annotation.StringRes
import yetzio.yetcalc.R

/** Keys of the graph mode that belong together. */
class GraphKeyGroup(@StringRes val titleId: Int, val keys: List<FunctionKey>)

private fun named(vararg names: String) = names.map { FunctionKey(it) }
private fun typed(vararg texts: String) = texts.map { FunctionKey(it, it) }

/** The number page, in rows of 7. Keys with an icon have no label and are handled by name. */
val GRAPH_NUMBER_KEYS: List<FunctionKey> = listOf(
    FunctionKey("ƒ(x)", KEY_FUNCTIONS), *typed("x", "y", "(", ")", ",").toTypedArray(), FunctionKey("", KEY_DELETE),
    FunctionKey("x²", "²"), FunctionKey("√"), *typed("7", "8", "9").toTypedArray(), FunctionKey("÷", "/"), FunctionKey("C", KEY_CLEAR),
    FunctionKey("xʸ", "^"), *typed("π", "4", "5", "6").toTypedArray(), FunctionKey("×", "*"), FunctionKey("", KEY_LEFT),
    *typed("a", "e", "1", "2", "3", "-").toTypedArray(), FunctionKey("", KEY_RIGHT),
    FunctionKey("|x|", "abs("), *typed("=", "0", ".", "θ", "+").toTypedArray(), FunctionKey("", KEY_ENTER)
)

val GRAPH_KEY_GROUPS = listOf(
    GraphKeyGroup(
        R.string.graph_keys_trigonometry,
        named("sin", "cos", "tan", "csc", "sec", "cot") +
            listOf(FunctionKey("sin⁻¹", "arcsin("), FunctionKey("cos⁻¹", "arccos("), FunctionKey("tan⁻¹", "arctan(")) + named("sinh", "cosh", "tanh") +
            listOf(FunctionKey("sinh⁻¹", "arcsinh("), FunctionKey("cosh⁻¹", "arccosh("), FunctionKey("tanh⁻¹", "arctanh(")) + named("sinc") + typed("π", "θ")
    ),
    GraphKeyGroup(
        R.string.graph_keys_inequalities,
        typed("<", ">", "≤", "≥", "=", "≠") +
            listOf(FunctionKey("y<", "y<"), FunctionKey("y>", "y>"), FunctionKey("{", "{"), FunctionKey("}", "}"), FunctionKey("and", "&"), FunctionKey("or", "∨")) +
            named("if", "min", "max") + typed("x", "y", ",")
    ),
    GraphKeyGroup(
        R.string.graph_keys_functions,
        named("ln", "log") + listOf(FunctionKey("eˣ", "e^"), FunctionKey("10ˣ", "10^"), FunctionKey("1/x", "1/"), FunctionKey("x!", "!")) +
            named("√", "∛") + listOf(FunctionKey("ⁿ√", "root("), FunctionKey("|x|", "abs(")) + named("sgn", "mod") +
            named("floor", "ceil", "round", "Γ", "erf") + listOf(FunctionKey("W₀", "LambW0("))
    ),
    GraphKeyGroup(
        R.string.graph_keys_calculus,
        listOf(
            FunctionKey("∂", "∂("), FunctionKey("∫", "∫("), FunctionKey("∑", "∑("), FunctionKey("∏", "∏("), FunctionKey("f(x)=", "f(x)="), FunctionKey("g(x)=", "g(x)="),
            FunctionKey("f", "f("), FunctionKey("g", "g("), FunctionKey("r=", "r="), FunctionKey("(t,t)", "(cos(t),sin(t))"), FunctionKey("n", "n"), FunctionKey("∞", "∞")
        ) + typed("x", "y", "t", "θ", ",", "=")
    ),
    GraphKeyGroup(R.string.graph_keys_letters, typed("a", "b", "c", "d", "f", "g", "h", "k", "m", "n", "p", "q", "r", "s", "t", "u", "v", "w"))
)

/** The last row of the function pages. */
val GRAPH_EDIT_KEYS = listOf(
    FunctionKey("123", KEY_NUMBERS), FunctionKey("", KEY_LEFT), FunctionKey("", KEY_RIGHT), FunctionKey(")", ")"), FunctionKey("", KEY_DELETE), FunctionKey("", KEY_ENTER)
)

// Names that no expression can contain
const val KEY_FUNCTIONS = "#functions"
const val KEY_NUMBERS = "#numbers"
const val KEY_DELETE = "#delete"
const val KEY_CLEAR = "#clear"
const val KEY_LEFT = "#left"
const val KEY_RIGHT = "#right"
const val KEY_ENTER = "#enter"

private val NAME_BEFORE = Regex("[A-Za-z√∛∂∫∑∏Γ][A-Za-z0-9]*\\($")

/** How many characters the delete key removes before the cursor. A function goes away at once, f( and g( in one step, too. */
fun deleteLength(before: String): Int = NAME_BEFORE.find(before)?.value?.length ?: minOf(1, before.length)
