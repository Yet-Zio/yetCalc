package yetzio.yetcalc.models

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import yetzio.yetcalc.R
import yetzio.yetcalc.extension.Tool
import yetzio.yetcalc.model.LanguageModel
import yetzio.yetcalc.model.ModelStore
import yetzio.yetcalc.tools.Asked
import yetzio.yetcalc.tools.Thinker

/** What stays when the screen is turned, and the language model while this screen is open. */
class ToolsViewModel(application: Application) : AndroidViewModel(application) {
    var tool: Tool? = null
    var values: Map<String, String> = emptyMap()
    /** Whether the open tool is one of the user's own. */
    var isSaved = false
    var scroll = 0
    /** The question that the open tool answers, if it can be given to the model as well. */
    var question: String? = null
    /** Whether the open tool was made by the model. */
    var isFromModel = false

    // ---- The language model ----

    /** What the model has written so far, or null while it does nothing. */
    val writing = MutableLiveData<String?>()
    /** An answer or the text of a problem. The screen takes it away. */
    val outcome = MutableLiveData<Outcome?>()
    class Outcome(val question: String, val asked: Asked?, val problem: Int)

    private val store = ModelStore(application)
    private var model: LanguageModel? = null
    private var thinker: Thinker? = null
    private var file: String? = null
    private var job: Job? = null
    val hasModel get() = store.installed != null

    fun think(question: String) {
        if (job?.isActive == true) return
        writing.value = ""
        job = viewModelScope.launch(Dispatchers.IO) {
            var asked: Asked? = null
            var problem = R.string.ask_model_unknown
            try {
                runInterruptible {
                    asked = openThinker().ask(question) { writing.postValue(it) }
                }
            } catch (e: CancellationException) {
                writing.postValue(null)
                throw e
            } catch (_: OutOfMemoryError) {
                close()
                problem = R.string.model_no_memory
            } catch (_: Exception) {
                close()
                problem = R.string.model_not_usable
            }
            writing.postValue(null)
            outcome.postValue(Outcome(question, asked, problem))
        }
    }

    fun stopThinking() { job?.cancel() }

    private fun openThinker(): Thinker {
        val now = store.installed?.path
        thinker?.takeIf { now == file }?.let { return it }
        close()
        val opened = store.open().also { model = it }
        file = now
        return Thinker(opened).also {
            store.load(opened, it.start)
            thinker = it
        }
    }

    private fun close() {
        thinker = null
        model?.close()
        model = null
    }

    override fun onCleared() {
        // The model must not be closed while it is still calculating
        val last = job
        last?.cancel()
        if (last == null || last.isCompleted) close() else last.invokeOnCompletion { close() }
    }
}
