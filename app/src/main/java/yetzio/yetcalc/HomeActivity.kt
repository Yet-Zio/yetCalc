package yetzio.yetcalc

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import yetzio.yetcalc.component.SharedPrefs
import yetzio.yetcalc.component.getDefSharedPrefs
import yetzio.yetcalc.config.ShortcutManager
import yetzio.yetcalc.extension.ExtensionStore
import yetzio.yetcalc.views.CalculatorActivity
import yetzio.yetcalc.views.DateCalcActivity
import yetzio.yetcalc.views.GraphActivity
import yetzio.yetcalc.views.ProgramCalcActivity
import yetzio.yetcalc.views.ToolsActivity
import yetzio.yetcalc.views.UnitConvActivity

class HomeActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val sharedPrefs = getDefSharedPrefs()
        val shortcutAdded = sharedPrefs.getBoolean(SharedPrefs.SHORTCUTSADDED, false)

        if(!shortcutAdded){
            val shortcutManager = ShortcutManager(this)
            shortcutManager.addAllShortcuts()
        }

        val mode = sharedPrefs.getString(SharedPrefs.PREFMODEKEY, getString(R.string.calculator))
        // The mode of an extension that is gone or turned off starts the calculator
        val extensionMode = ExtensionStore.get(this).modes.find { it.id == mode }
        val launcherActivity = when (mode) {
            getString(R.string.calculator) -> CalculatorActivity::class.java
            getString(R.string.converter) -> UnitConvActivity::class.java
            getString(R.string.programmer) -> ProgramCalcActivity::class.java
            getString(R.string.date_mode) -> DateCalcActivity::class.java
            getString(R.string.graph_mode) -> GraphActivity::class.java
            getString(R.string.tools_mode) -> ToolsActivity::class.java
            else -> if (extensionMode != null) ToolsActivity::class.java else CalculatorActivity::class.java
        }

        startActivity(Intent(this, launcherActivity).putExtra(ToolsActivity.EXTENSION_MODE, extensionMode?.id))
        finish()
    }
}