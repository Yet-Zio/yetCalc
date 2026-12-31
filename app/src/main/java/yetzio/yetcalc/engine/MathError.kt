package yetzio.yetcalc.engine

/** Why an expression has no result. */
class MathError(val reason: Reason) : Exception(null, null, false, false) {
    enum class Reason { INVALID, UNDEFINED, DIVIDE_BY_ZERO, TOO_LARGE, TOO_SLOW, NO_SOLUTION }
}

internal fun invalid(): Nothing = throw MathError(MathError.Reason.INVALID)
internal fun undefined(): Nothing = throw MathError(MathError.Reason.UNDEFINED)
internal fun divideByZero(): Nothing = throw MathError(MathError.Reason.DIVIDE_BY_ZERO)
internal fun tooLarge(): Nothing = throw MathError(MathError.Reason.TOO_LARGE)
