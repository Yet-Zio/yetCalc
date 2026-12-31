package yetzio.yetcalc.views.preferences

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.format.Formatter
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import androidx.preference.PreferenceFragmentCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import yetzio.yetcalc.R
import yetzio.yetcalc.dialogs.ListSheet
import yetzio.yetcalc.dialogs.colorButtons
import yetzio.yetcalc.model.MODEL_OFFERS
import yetzio.yetcalc.model.ModelException
import yetzio.yetcalc.model.ModelOffer
import yetzio.yetcalc.model.ModelStore
import yetzio.yetcalc.views.SettingsActivity
import java.io.IOException

/** Copies and checks a model, also while the screen is turned. */
class ModelViewModel(application: android.app.Application) : AndroidViewModel(application) {
    val store = ModelStore(application)
    val isBusy = MutableLiveData(false)
    /** A text to show once. */
    val problem = MutableLiveData<Int?>()
    private var job: Job? = null

    fun finish(progress: ModelStore.Progress) = work { store.finish(progress) }

    fun import(uri: Uri) = work {
        val resolver = getApplication<android.app.Application>().contentResolver
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        (resolver.openInputStream(uri) ?: throw IOException()).use { store.import(it, name.orEmpty()) }
    }

    private fun work(action: () -> Unit) {
        if (job?.isActive == true) return
        isBusy.value = true
        job = viewModelScope.launch {
            try {
                runInterruptible(Dispatchers.IO) { action() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: ModelException) {
                problem.value = R.string.model_not_usable
            } catch (_: Exception) {
                problem.value = R.string.model_failed
            } catch (_: OutOfMemoryError) {
                problem.value = R.string.model_no_memory
            }
            isBusy.value = false
        }
    }
}

/** The optional language model of the tools: what it is, which ones there are, and the one that is used. */
class ModelFragment : PreferenceFragmentCompat() {
    private val model: ModelViewModel by viewModels()
    private val store get() = model.store
    private val openFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(model::import) }
    private var shown = ""

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        preferenceScreen = preferenceManager.createPreferenceScreen(preferenceManager.context)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        (activity as? SettingsActivity)?.setTitle(getString(R.string.model))
        shown = ""
        model.isBusy.observe(viewLifecycleOwner) { show() }
        model.problem.observe(viewLifecycleOwner) { text ->
            if (text != null) {
                model.problem.value = null
                message(text)
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    show()
                    delay(1000)
                }
            }
        }
    }

    private fun size(bytes: Long) = Formatter.formatShortFileSize(requireContext(), bytes)

    private fun show() {
        val isBusy = model.isBusy.value == true
        val progress = if (isBusy) null else store.progress
        if (progress?.isFailed == true) {
            store.cancel()
            model.problem.value = R.string.model_failed
        } else if (progress?.isFinished == true) return model.finish(progress)
        val installed = store.installed
        val status = when {
            isBusy -> getString(R.string.model_checking)
            progress == null || progress.isFailed -> null
            progress.isWaiting -> getString(R.string.model_waiting, progress.offer.name)
            else -> getString(R.string.model_loading, progress.offer.name, size(progress.done), size(progress.offer.bytes))
        }
        // Drawing the same again would move the focus of screen readers
        val now = "$status ${installed?.name}"
        if (now == shown) return
        shown = now

        preferenceScreen.removeAll()
        row(group(null), getString(R.string.model_about))
        if (installed != null || status != null) {
            val mine = group(R.string.model_yours)
            if (status != null) row(mine, status, if (isBusy) null else getString(R.string.model_cancel_note), R.drawable.round_download_24, if (isBusy) null else ::askCancel)
            if (installed != null) row(mine, store.name.orEmpty(), getString(R.string.model_ready, size(installed.length())), R.drawable.round_check_circle_24, ::askDelete)
        }
        if (status == null) {
            val offers = group(R.string.model_choose)
            for (offer in MODEL_OFFERS) if (offer.name != store.name) {
                row(offers, offer.name, getString(R.string.model_details, size(offer.bytes), offer.memoryGb), R.drawable.round_download_24) { offer(offer) }
            }
            row(offers, getString(R.string.model_import), getString(R.string.model_import_summary), R.drawable.round_upload_file_24) { openFile.launch(arrayOf("*/*")) }
        }
        row(group(null), getString(R.string.model_note))
    }

    private fun offer(offer: ModelOffer) {
        if (!store.hasSpaceFor(offer.bytes)) return message(R.string.model_no_space)
        val sheet = ListSheet(requireContext(), offer.name)
        sheet.text(getString(R.string.model_warning, size(offer.bytes), offer.memoryGb))
        // Phones report a little less than what is on the box
        if (store.totalMemoryGb < offer.memoryGb * 0.85) sheet.text(getString(R.string.model_weak, "%.1f".format(store.totalMemoryGb)))
        sheet.text(getString(R.string.model_source, offer.maker, offer.license))
        sheet.action(R.string.model_download_wifi, R.drawable.round_download_24) { download(offer, false) }
        sheet.action(R.string.model_download_any, R.drawable.round_download_24) { download(offer, true) }
        sheet.show()
    }

    private fun download(offer: ModelOffer, withMobileData: Boolean) {
        try {
            store.download(offer, withMobileData)
        } catch (_: Exception) {
            // The download service can be switched off
            message(R.string.model_failed)
        }
        show()
    }

    private fun askCancel() = ask(R.string.model_cancel) { store.cancel() }
    private fun askDelete() = ask(R.string.model_delete) { store.delete() }

    private fun ask(@StringRes text: Int, action: () -> Unit) {
        MaterialAlertDialogBuilder(requireContext(), R.style.UnitConvDialogTheme)
            .setMessage(text)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ -> action(); show() }
            .show()
            .colorButtons()
    }

    private fun message(@StringRes text: Int) {
        MaterialAlertDialogBuilder(requireContext(), R.style.UnitConvDialogTheme)
            .setMessage(text)
            .setPositiveButton(android.R.string.ok, null)
            .show()
            .colorButtons()
    }
}
