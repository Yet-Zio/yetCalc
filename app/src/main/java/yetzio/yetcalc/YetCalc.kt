package yetzio.yetcalc

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import yetzio.yetcalc.component.migrateLocalizedPrefs

class YetCalc : Application() {
    override fun onCreate() {
        super.onCreate()
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        migrateLocalizedPrefs()
    }
}
