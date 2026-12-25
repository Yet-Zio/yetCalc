package yetzio.yetcalc.floating

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import yetzio.yetcalc.R
import yetzio.yetcalc.component.SharedPrefs
import yetzio.yetcalc.component.getDefSharedPrefs
import yetzio.yetcalc.dialogs.colorButtons
import yetzio.yetcalc.widget.applyTheme

private const val REQUEST_PERMISSION = 1

/** Has no content. Opens the floating calculator, and first explains and asks for the permission if it is missing. */
class FloatingCalcActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // After a rotation the answer of the settings screen is still to come
        if (savedInstanceState != null) return

        if (Settings.canDrawOverlays(this)) open() else explain()
    }

    private fun open() {
        ContextCompat.startForegroundService(this, Intent(this, FloatingCalcService::class.java))
        finish()
    }

    private fun explain() {
        // Dialogs follow the night mode of the app, which is not set yet if no other screen was open
        getDefSharedPrefs().getString(SharedPrefs.THEMEKEY, null)?.let { applyTheme(applicationContext, it) }

        MaterialAlertDialogBuilder(withSavedTheme(), R.style.UnitConvDialogTheme)
            .setTitle(R.string.floating_title)
            .setMessage(R.string.floating_permission)
            .setPositiveButton(R.string.floating_open_settings) { _, _ -> askForPermission() }
            .setNegativeButton(android.R.string.cancel) { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .show()
            .colorButtons()
    }

    private fun askForPermission() {
        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQUEST_PERMISSION)
        } catch (_: ActivityNotFoundException) {
            // Some devices, like those with little memory, do not have this permission
            finish()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (Settings.canDrawOverlays(this)) open() else finish()
    }
}
