package yetzio.yetcalc.floating

import android.content.Context
import android.content.res.Configuration
import android.view.ContextThemeWrapper
import yetzio.yetcalc.R

fun Context.withSavedTheme(): Context = ContextThemeWrapper(this, R.style.Theme_YetCalc).apply {
    applyOverrideConfiguration(Configuration().apply {
        fontScale = 0f
        uiMode = Configuration.UI_MODE_NIGHT_YES
    })
}
