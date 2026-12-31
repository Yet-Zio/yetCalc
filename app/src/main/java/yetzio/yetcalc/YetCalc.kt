package yetzio.yetcalc

import android.app.Application
import yetzio.yetcalc.component.migrateLocalizedPrefs
import yetzio.yetcalc.component.migrateTextSize
import yetzio.yetcalc.config.ActivityTracker

class YetCalc : Application() {
    lateinit var activityTracker: ActivityTracker

    override fun onCreate() {
        super.onCreate()
        migrateLocalizedPrefs()
        migrateTextSize()
        activityTracker = ActivityTracker(applicationContext)
        registerActivityLifecycleCallbacks(activityTracker)
    }
}
