package yetzio.yetcalc.models

import android.app.Application
import android.os.SystemClock
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import yetzio.yetcalc.component.SharedPrefs
import yetzio.yetcalc.component.getDefSharedPrefs
import yetzio.yetcalc.extension.ExtensionStore
import yetzio.yetcalc.graph.Graph
import yetzio.yetcalc.graph.GraphLine
import yetzio.yetcalc.graph.SavedGraph
import yetzio.yetcalc.graph.Scene
import yetzio.yetcalc.graph.SceneMaker
import yetzio.yetcalc.graph.SceneRequest
import yetzio.yetcalc.graph.parseGraphs
import yetzio.yetcalc.graph.writeGraphs

// A drawing that takes longer than this is given up when there is something newer to draw
private const val PATIENCE_MS = 400L

class GraphViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getDefSharedPrefs()

    var graph: Graph = Graph.fromText(prefs.getString(SharedPrefs.GRAPH, null)) ?: Graph()
    /** The line whose curve is highlighted. */
    var selected: Int? = null
    /** The letters whose sliders move on their own, with 1 for up and -1 for down. */
    val playing = HashMap<String, Int>()
    var listHeight: Float? = null
    var showsFunctions = false
    var group = 0

    private val scenes = MutableLiveData<Scene>()
    val scene: LiveData<Scene> = scenes

    // Only one drawing is made at a time, and only the newest request waits
    private val maker = SceneMaker(ExtensionStore.get(app).library)
    /** Functions that expressions can use. */
    var library by maker::library
    @Volatile private var waiting: SceneRequest? = null
    private var isWorking = false

    fun draw(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        waiting = SceneRequest(graph, width, height, selected)
        if (isWorking) return
        isWorking = true
        viewModelScope.launch {
            while (true) {
                val request = waiting ?: break
                waiting = null
                val start = SystemClock.elapsedRealtime()
                val made = withContext(Dispatchers.Default) {
                    try {
                        maker.make(request) { waiting != null && SystemClock.elapsedRealtime() - start > PATIENCE_MS }
                    } catch (_: StackOverflowError) {
                        null
                    }
                }
                if (made != null) scenes.value = made
            }
            isWorking = false
        }
    }

    fun newLine(text: String = "", style: GraphLine? = null) =
        GraphLine((graph.lines.maxOfOrNull { it.id } ?: 0) + 1, text, style?.color ?: graph.nextColor(), style = style?.style ?: yetzio.yetcalc.graph.LineStyle.SOLID)

    fun save() = prefs.edit { putString(SharedPrefs.GRAPH, graph.toJson().toString()) }

    var savedGraphs: List<SavedGraph>
        get() = parseGraphs(prefs.getString(SharedPrefs.SAVED_GRAPHS, null))
        set(value) = prefs.edit { putString(SharedPrefs.SAVED_GRAPHS, writeGraphs(value)) }
}
