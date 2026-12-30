package yetzio.yetcalc.config

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.graphics.drawable.Icon
import yetzio.yetcalc.R
import yetzio.yetcalc.views.CalculatorActivity
import yetzio.yetcalc.views.DateCalcActivity
import yetzio.yetcalc.views.UnitConvActivity

class ShortcutManager(private val context: Context) {
    private val manager = context.getSystemService(Context.SHORTCUT_SERVICE) as android.content.pm.ShortcutManager
    private val calculatorId = "calculator_shortcut"
    private val converterId = "converter_shortcut"
    private val dateId = "date_shortcut"

    fun createShortcut(view: CalcView) {
        if (!manager.isRequestPinShortcutSupported) return
        val info = shortcut(view)
        val callback = manager.createShortcutResultIntent(info)
        val pending = PendingIntent.getBroadcast(context, 0, callback, PendingIntent.FLAG_IMMUTABLE)
        manager.requestPinShortcut(info, pending.intentSender)
    }

    fun addAllShortcuts() {
        val oldIds = (manager.dynamicShortcuts + manager.pinnedShortcuts).map { it.id }.toSet()
        if ("programmer_shortcut" in oldIds) {
            manager.disableShortcuts(listOf("programmer_shortcut"), "This shortcut is no longer available")
        }
        manager.removeAllDynamicShortcuts()
        manager.addDynamicShortcuts(listOf(
            shortcut(CalcView.CALCULATOR), shortcut(CalcView.CONVERTER), shortcut(CalcView.DATE)
        ))
    }

    private fun shortcut(view: CalcView): ShortcutInfo {
        val (id, label, icon, activity) = when (view) {
            CalcView.CALCULATOR -> Quad(calculatorId, R.string.calculator, R.drawable.ic_baseline_calculate_24, CalculatorActivity::class.java)
            CalcView.CONVERTER -> Quad(converterId, R.string.converter, R.drawable.ic_baseline_cyclone_24, UnitConvActivity::class.java)
            CalcView.DATE -> Quad(dateId, R.string.date_mode, R.drawable.ic_date_24, DateCalcActivity::class.java)
        }
        val text = context.getString(label)
        return ShortcutInfo.Builder(context, id)
            .setShortLabel(text)
            .setLongLabel(text)
            .setIcon(Icon.createWithResource(context, icon))
            .setIntent(Intent(context, activity).setAction(Intent.ACTION_VIEW))
            .build()
    }

    private data class Quad(
        val first: String,
        val second: Int,
        val third: Int,
        val fourth: Class<*>
    )
}
