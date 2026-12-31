package yetzio.yetcalc.enums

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