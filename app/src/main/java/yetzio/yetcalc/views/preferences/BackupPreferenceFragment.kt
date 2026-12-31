package yetzio.yetcalc.views.preferences

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.SwitchPreferenceCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import yetzio.yetcalc.R
import yetzio.yetcalc.component.Backup
import yetzio.yetcalc.component.History
import yetzio.yetcalc.component.SharedPrefs
import yetzio.yetcalc.component.createBackup
import yetzio.yetcalc.component.getDefSharedPrefs
import yetzio.yetcalc.component.readBackup
import yetzio.yetcalc.component.restoreBackup
import yetzio.yetcalc.dialogs.colorButtons
import yetzio.yetcalc.views.SettingsActivity
import yetzio.yetcalc.widget.applyTheme
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.LocalDate

// Far more than any real backup, so that a wrong file does not fill the memory
private const val MAX_BYTES = 20_000_000

class BackupPreferenceFragment : PreferenceFragmentCompat() {
    private val saveFile = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { save(it) }
    }

    private val openFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { load(it) }
    }

    private val history: History get() = (requireActivity() as SettingsActivity).Calc.m_history
    private val programmerHistory: History get() = (requireActivity() as SettingsActivity).PGHistory

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        preferenceManager.sharedPreferencesName = SharedPrefs.PREF_NAME
        setPreferencesFromResource(R.xml.backuppref, rootKey)

        findPreference<Preference>("backupsave")?.setOnPreferenceClickListener {
            saveFile.launch("yetCalc-${LocalDate.now()}.json")
            true
        }

        findPreference<Preference>("backupload")?.setOnPreferenceClickListener {
            // Some file managers do not know the type of json files
            openFile.launch(arrayOf("*/*"))
            true
        }
    }

    private fun save(uri: Uri) {
        val context = requireContext().applicationContext
        val withHistory = findPreference<SwitchPreferenceCompat>("backuphistory")?.isChecked == true
        val included = history.takeIf { withHistory }
        val includedProgrammer = programmerHistory.takeIf { withHistory }

        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val content = context.createBackup(included, includedProgrammer).toByteArray()
                    context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(content) }
                }.isSuccess
            }
            Toast.makeText(context, if (saved) R.string.backup_saved else R.string.backup_save_failed, Toast.LENGTH_LONG).show()
        }
    }

    private fun load(uri: Uri) {
        val context = requireContext().applicationContext

        lifecycleScope.launch {
            val backup = withContext(Dispatchers.IO) {
                runCatching {
                    val content = context.contentResolver.openInputStream(uri)!!.use { it.readAtMost(MAX_BYTES) }
                    content?.let { context.readBackup(it.toString(Charsets.UTF_8)) }
                }.getOrNull()
            }
            if (backup == null) Toast.makeText(context, R.string.backup_load_failed, Toast.LENGTH_LONG).show()
            else confirm(backup)
        }
    }

    private fun confirm(backup: Backup) {
        val entries = backup.history.orEmpty().size + backup.programmerHistory.orEmpty().size
        val message = StringBuilder(getString(R.string.backup_confirm))
        if (entries > 0) message.append("\n\n").append(resources.getQuantityString(R.plurals.backup_confirm_history, entries, entries))

        val dialog = MaterialAlertDialogBuilder(requireContext(), R.style.UnitConvDialogTheme)
            .setTitle(R.string.backup_load)
            .setMessage(message)
            .setPositiveButton(R.string.backup_restore) { _, _ -> restore(backup, true) }
            .setNegativeButton(android.R.string.cancel, null)
        if (entries > 0) dialog.setNeutralButton(R.string.backup_settings_only) { _, _ -> restore(backup, false) }
        dialog.show().colorButtons()
    }

    private fun restore(backup: Backup, withHistory: Boolean) {
        val activity = requireActivity()
        val target = history.takeIf { withHistory }
        val programmerTarget = programmerHistory.takeIf { withHistory }

        lifecycleScope.launch {
            withContext(Dispatchers.IO) { activity.applicationContext.restoreBackup(backup, target, programmerTarget) }
            Toast.makeText(activity, R.string.backup_restored, Toast.LENGTH_SHORT).show()

            val systemTheme = getString(R.string.system_theme)
            applyTheme(activity, activity.getDefSharedPrefs().getString(SharedPrefs.THEMEKEY, systemTheme) ?: systemTheme)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        (activity as? SettingsActivity)?.setTitle(getString(R.string.backup_title))
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = super.onCreateView(inflater, container, savedInstanceState)
        for (i in 0 until preferenceScreen.preferenceCount) {
            (activity as? SettingsActivity)?.applyIconTint(preferenceScreen.getPreference(i), requireContext())
        }
        return view
    }
}

internal fun InputStream.readAtMost(limit: Int): ByteArray? {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val count = read(buffer)
        if (count < 0) return output.toByteArray()
        output.write(buffer, 0, count)
        if (output.size() > limit) return null
    }
}
