package yetzio.yetcalc

import android.app.Application
import yetzio.yetcalc.component.SharedPrefs
import yetzio.yetcalc.component.getDefSharedPrefs
import yetzio.yetcalc.component.migrateLocalizedPrefs
import yetzio.yetcalc.widget.setNightMode
import yetzio.yetcalc.component.migrateTextSize
import yetzio.yetcalc.config.ActivityTracker

class YetCalc : Application() {
    lateinit var activityTracker: ActivityTracker

    override fun onCreate() {
        super.onCreate()
        migrateLocalizedPrefs()
        setNightMode(this, getDefSharedPrefs().getString(SharedPrefs.THEMEKEY, null) ?: getString(R.string.system_theme))
        migrateTextSize()
        activityTracker = ActivityTracker(applicationContext)
        registerActivityLifecycleCallbacks(activityTracker)
    }
}
