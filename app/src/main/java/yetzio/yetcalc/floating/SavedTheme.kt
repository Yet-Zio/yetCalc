package yetzio.yetcalc.floating

import android.content.Context
import android.content.res.Configuration
import android.view.ContextThemeWrapper
import com.google.android.material.color.DynamicColors
import yetzio.yetcalc.R
import yetzio.yetcalc.component.SharedPrefs
import yetzio.yetcalc.component.extraTheme
import yetzio.yetcalc.component.getDefSharedPrefs

/** A context with the theme chosen in the settings, for windows that do not belong to a CalcBaseActivity. */
fun Context.withSavedTheme(): Context {
    val preferences = getDefSharedPrefs()
    val systemNight = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    val extra = extraTheme()
    val yes = Configuration.UI_MODE_NIGHT_YES

    val (style, night) = when (preferences.getString(SharedPrefs.THEMEKEY, getString(R.string.system_theme))) {
        getString(R.string.system_theme) ->
            if (systemNight == Configuration.UI_MODE_NIGHT_NO) R.style.Theme_YetCalc to systemNight else R.style.Theme_YetCalc_Night to yes
        getString(R.string.light_theme) -> R.style.Theme_YetCalc to Configuration.UI_MODE_NIGHT_NO
        getString(R.string.abyss_theme) -> R.style.AbyssTheme to yes
        getString(R.string.materialyou_theme) ->
            if (!DynamicColors.isDynamicColorAvailable()) R.style.Theme_YetCalc_Night to yes
            else when (preferences.getString(SharedPrefs.CURRENTMATSTYLEKEY, SharedPrefs.YOUSTYLE1)) {
                SharedPrefs.YOUSTYLE2 -> R.style.YouStyle2
                SharedPrefs.YOUSTYLE3 -> R.style.YouStyle3
                SharedPrefs.YOUSTYLE4 -> R.style.YouStyle4
                else -> R.style.MaterialYouTheme
            } to systemNight
        else -> (extra?.style ?: R.style.Theme_YetCalc_Night) to (if (extra?.isDark == false) Configuration.UI_MODE_NIGHT_NO else yes)
    }

    return ContextThemeWrapper(this, style).apply {
        // Only changes the night mode, a font scale of 0 keeps the one of the system
        applyOverrideConfiguration(Configuration().apply {
            fontScale = 0f
            uiMode = night
        })
        extra?.applyTo(this)
    }
}
