package yetzio.yetcalc.enums

enum class CalcMode(val str: String?, val label: String){
    FIRSTMODE("1ST", "Basic"),
    SECONDMODE("2ND", "Powers"),
    THIRDMODE("3RD", "Inverse"),
    FOURTHMODE("4TH", "Hyperbolic"),
    FIFTHMODE("5TH", "Inv. hyperbolic"),
    SIXTHMODE("6TH", "Calculus"),
    SEVENTHMODE("7TH", "Discrete"),
    EIGHTMODE("8TH", "Statistics"),
    NINTHMODE("9TH", "Special");

    companion object {
        fun getMode(modestr: String?): CalcMode =
            values().firstOrNull { it.str == modestr || it.label.equals(modestr, ignoreCase = true) }
                ?: FIRSTMODE
    }
}
enum class AngleMode(val str: String?){
    DEGREE("DEG"),
    RADIAN("RAD");

    companion object{
        fun getMode(modestr: String?): AngleMode{
            when(modestr){
                DEGREE.str -> {
                    return DEGREE
                }
                RADIAN.str -> {
                    return RADIAN
                }
                else -> {
                    return RADIAN
                }
            }
        }
    }
}