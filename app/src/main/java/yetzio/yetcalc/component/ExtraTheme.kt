package yetzio.yetcalc.component

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import androidx.annotation.ColorRes
import androidx.annotation.StringRes
import androidx.annotation.StyleRes
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.color.ColorResourcesOverride
import yetzio.yetcalc.R
import yetzio.yetcalc.utils.getThemeColor

/** Festive themes are part of the app. A new one needs a style with parent ColorTheme and an entry here. */
enum class FestiveTheme(val id: String, @StringRes val title: Int, @StyleRes val style: Int, val isDark: Boolean, @ColorRes val preview: List<Int>) {
    CHRISTMAS(
        "christmas", R.string.christmas_theme, R.style.ChristmasTheme, true,
        listOf(R.color.christmas_background, R.color.christmas_accent, R.color.christmas_equals)
    )
}

/** A theme that is not one of the original themes. The [colors] replace color resources, and are null for festive themes. */
class ExtraTheme(@StyleRes val style: Int, val isDark: Boolean, private val colors: Map<Int, Int>?) {
    val nightMode get() = if (isDark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO

    /** Must be called before the first view is created. */
    @SuppressLint("RestrictedApi")
    fun applyTo(context: Context) {
        // The library uses this for dynamic colors. It also sets some attributes, which the style sets back
        colors?.let { ColorResourcesOverride.getInstance()?.applyIfPossible(context, it) }
        context.setTheme(style)
    }
}

// Replacing colors needs the resource loaders of Android 11
val canUseCustomThemes = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

fun Context.customThemes() = parseThemes(getDefSharedPrefs().getString(SharedPrefs.CUSTOM_THEMES, null))

/** The festive or imported theme that is in use, or null if it is one of the original themes. */
fun Context.extraTheme(): ExtraTheme? {
    val preferences = getDefSharedPrefs()
    return when (preferences.getString(SharedPrefs.THEMEKEY, null)) {
        SharedPrefs.FESTIVE_THEME -> {
            val id = preferences.getString(SharedPrefs.FESTIVE_CHOICE, null)
            val theme = FestiveTheme.entries.find { it.id == id } ?: FestiveTheme.entries.first()
            ExtraTheme(theme.style, theme.isDark, null)
        }
        SharedPrefs.CUSTOM_THEME -> {
            val name = preferences.getString(SharedPrefs.CUSTOM_CHOICE, null)
            customThemes().find { it.name == name }?.takeIf { canUseCustomThemes }?.readable()
                ?.let { ExtraTheme(R.style.CustomTheme, it.isDark, colorResources(it)) }
        }
        else -> null
    }
}

private fun colorResources(theme: ColorTheme): Map<Int, Int> {
    fun color(role: ColorRole) = theme.colors.getValue(role)
    return mapOf(
        R.color.custom_background to color(ColorRole.BACKGROUND),
        R.color.custom_keypad to color(ColorRole.KEYPAD),
        R.color.custom_box to color(ColorRole.BOX),
        R.color.custom_pressed to color(ColorRole.PRESSED),
        R.color.custom_text to color(ColorRole.TEXT),
        R.color.custom_secondary to color(ColorRole.SECONDARY_TEXT),
        R.color.custom_accent to color(ColorRole.ACCENT),
        R.color.custom_clear to color(ColorRole.CLEAR),
        R.color.custom_equals to color(ColorRole.EQUALS),
        R.color.custom_equals_text to color(ColorRole.EQUALS_TEXT),
        R.color.custom_equals_pressed to blend(color(ColorRole.EQUALS), color(ColorRole.EQUALS_TEXT), 0.3),
        R.color.custom_disabled to theme.disabledText,
        R.color.custom_border to blend(color(ColorRole.ACCENT), color(ColorRole.BACKGROUND), 0.6)
    )
}

/** The colors that are shown now, as a start for a new theme. */
fun Context.currentColors(name: String) = ColorTheme(
    name,
    mapOf(
        ColorRole.BACKGROUND to R.attr.calcBackgroundDefault, ColorRole.KEYPAD to R.attr.darkViewColor,
        ColorRole.BOX to R.attr.boxBackgroundColor, ColorRole.PRESSED to R.attr.calcButtonClickedColor,
        ColorRole.TEXT to R.attr.textExpressionColor, ColorRole.SECONDARY_TEXT to R.attr.textResultColor,
        ColorRole.ACCENT to R.attr.calcTextDefaultColor, ColorRole.CLEAR to R.attr.acButtonLightColor,
        ColorRole.EQUALS to R.attr.equalsButtonColor, ColorRole.EQUALS_TEXT to R.attr.equalsButtonTextColor
    ).mapValues { getThemeColor(it.value) }
)
