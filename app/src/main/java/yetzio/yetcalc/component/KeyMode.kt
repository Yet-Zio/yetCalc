package yetzio.yetcalc.component

import androidx.annotation.StringRes
import yetzio.yetcalc.R

/** A key with the [label] on it and the [input] it types. */
class FunctionKey(val label: String, val input: String = "$label(")

/**
 * What the changing keys do. The [keys] are in this order: root, constant, factorial, sin, cos, tan, e, ln and log, which are
 * the names of these keys in the first mode. The [title] says what the mode is for.
 */
class KeyMode(val name: String, val title: String?, @StringRes val titleId: Int, val keys: List<FunctionKey>) {
    init {
        require(keys.size == KEYS)
    }

    companion object {
        const val KEYS = 9
    }
}

private fun key(label: String, input: String = "$label(") = FunctionKey(label, input)
private fun mode(name: String, title: Int, vararg keys: FunctionKey) = KeyMode(name, null, title, keys.toList())

/** The modes that are always there. */
val KEY_MODES = listOf(
    mode("1ST", R.string.keys_basic, key("√"), key("φ", "φ"), key("!", "!"), key("sin"), key("cos"), key("tan"), key("e", "e"), key("ln"), key("log")),
    mode("2ND", R.string.keys_powers, key("x²", "²"), key("γ", "γ"), key("#(mod)", "#"), key("csc"), key("sec"), key("cot"), key("e", "e"),
        key("eˣ", "e^"), key("10ˣ", "10^")),
    mode("3RD", R.string.keys_inverse, key("|x|", "abs("), key("P", "[P2]"), key("∛"), key("sin⁻¹", "arcsin("), key("cos⁻¹", "arccos("),
        key("tan⁻¹", "arctan("), key("csc⁻¹", "arccsc("), key("sec⁻¹", "arcsec("), key("cot⁻¹", "arccot(")),
    mode("4TH", R.string.keys_hyperbolic, key("sgn"), key("c", "[c]"), key("∜"), key("sinh"), key("cosh"), key("tanh"), key("csch"), key("sech"), key("coth")),
    mode("5TH", R.string.keys_inverse_hyperbolic, key("sinc"), key("h", "[hP]"), key("^^", "^^"), key("sinh⁻¹", "arcsinh("), key("cosh⁻¹", "arccosh("),
        key("tanh⁻¹", "arctanh("), key("csch⁻¹", "arccsch("), key("sech⁻¹", "arcsech("), key("coth⁻¹", "arccoth(")),
    mode("6TH", R.string.keys_calculus, key("nPr"), key("k", "[kB]"), key("!", "!"), key("∫"), key("∂"), key("∂-"), key("∂n"), key("∆"), key("∂+")),
    mode("7TH", R.string.keys_solving, key("nCr"), key("K", "[K.]"), key("∞", "∞"), key("∇"), key("sol", "solve("), key("Stirl1"), key("Bern"), key("Worp"), key("Stirl2")),
    mode("8TH", R.string.keys_series, key("δ", "KDelta("), key("ρ", "ρ"), key("i", "i"), key("∑"), key("∏"), key("avg"), key("vari"), key("stdi"), key("mean")),
    mode("9TH", R.string.keys_gamma, key("Γ"), key("sgnΓ", "sgnGamma("), key("B", "Beta("), key("lnΓ", "logGamma("), key("erf"), key("erfc"), key("ψ"),
        key("erf⁻¹", "erfInv("), key("erfc⁻¹", "erfcInv(")),
    mode("10TH", R.string.keys_algebra, key("=", "="), key("y", "y"), key("z", "z"), key("solve"), key("factor"), key("expand"), key("lim"),
        key("simp", "simplify("), key("x", "x")),
    mode("11TH", R.string.keys_whole_numbers, key("mod"), key("φ(n)", "phi("), key("!", "!"), key("gcd"), key("lcm"), key("prime", "isprime("),
        key("next", "nextprime("), key("ndiv"), key("Fib")),
    mode("12TH", R.string.keys_rounding, key("if"), key("&", "&"), key("∨", "∨"), key("round"), key("floor"), key("ceil"), key("<", "<"), key("≤", "≤"), key("≠", "≠")),
    mode("13TH", R.string.keys_statistics, key("med"), key("mode"), key("quant"), key("min"), key("max"), key("var"), key("std"), key("varp"), key("stdp")),
    mode("14TH", R.string.keys_probability, key("rand", "rand()"), key("tcdf"), key("χ²", "chi2cdf("), key("pNor"), key("cNor"), key("qNor"), key("binom", "binompdf("),
        key("Σbinom", "binomcdf("), key("poiss", "poissonpdf(")),
    mode("15TH", R.string.keys_special, key("ζ", "zeta("), key("G", "[Kat]"), key("W₋₁", "LambW1("), key("Ei"), key("li"), key("harm"), key("P(a,x)", "GammaP("),
        key("Q(a,x)", "GammaQ("), key("Bell")),
    mode("16TH", R.string.keys_physics, key("Nₐ", "[NA]"), key("G", "[G.]"), key("g", "[g]"), key("qₑ", "[qe]"), key("mₑ", "[me]"), key("mₚ", "[mp]"),
        key("R", "[R]"), key("ε₀", "[eps0]"), key("μ₀", "[mu0]")),
    mode("17TH", R.string.keys_more, key("ⁿ√", "root("), key("1/x", "^-1"), key("%", "%"), key("logₙ", "log("), key("log₂", "log2("), key("hypot"),
        key("pmt"), key("fv"), key("pv"))
)
