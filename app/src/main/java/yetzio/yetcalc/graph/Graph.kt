package yetzio.yetcalc.graph

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import yetzio.yetcalc.graph.Viewport.Companion.MAX_SIZE
import yetzio.yetcalc.graph.Viewport.Companion.MIN_SIZE
import kotlin.math.abs

enum class LineStyle { SOLID, DASHED, DOTTED }

/** One line of the list. The [color] is a place in the palette, so that it fits every theme. */
data class GraphLine(val id: Int, val text: String, val color: Int, val isShown: Boolean = true, val style: LineStyle = LineStyle.SOLID)

data class GraphSlider(val value: Double = 1.0, val min: Double = -10.0, val max: Double = 10.0, val step: Double = 0.1) {
    val isValid get() = listOf(value, min, max, step).all { it.isFinite() } && min < max && step > 0 && value in min..max && (max - min) / step <= 100_000
}

data class GraphOptions(
    val degrees: Boolean = false,
    val grid: Boolean = true,
    val axes: Boolean = true,
    val labels: Boolean = true,
    /** Labels of the x axis as parts of π. */
    val piLabels: Boolean = false,
    /** Zeros, turning points and intersections of the chosen curve. */
    val points: Boolean = true
)

/** The middle of the visible part, and how much one dp is worth. This way, turning the phone keeps the scale. */
data class Camera(val x: Double = 0.0, val y: Double = 0.0, val unitX: Double = START_UNIT, val unitY: Double = START_UNIT) {
    fun view(widthDp: Double, heightDp: Double) =
        Viewport(x - unitX * widthDp / 2, x + unitX * widthDp / 2, y - unitY * heightDp / 2, y + unitY * heightDp / 2)

    /** Keeps the units in a range where the numbers are exact enough to draw. */
    fun limited(): Camera {
        val smallest = maxOf(MIN_SIZE, abs(x) * 1e-13, abs(y) * 1e-13)
        return Camera(x.coerceIn(-MAX_SIZE, MAX_SIZE), y.coerceIn(-MAX_SIZE, MAX_SIZE), unitX.coerceIn(smallest, MAX_SIZE / 1000), unitY.coerceIn(smallest, MAX_SIZE / 1000))
    }

    companion object {
        /** 20 units on a small phone. */
        const val START_UNIT = 1 / 18.0
    }
}

/** Everything that belongs to a graph. */
data class Graph(
    val lines: List<GraphLine> = listOf(GraphLine(1, "", 0)),
    val sliders: Map<String, GraphSlider> = emptyMap(),
    val options: GraphOptions = GraphOptions(),
    val camera: Camera = Camera()
) {
    val isEmpty get() = lines.all { it.text.isBlank() }

    /** The first color that is not used yet. */
    fun nextColor(): Int = (0 until COLORS).minBy { color -> lines.count { it.color == color } * COLORS + color }

    fun toJson() = JsonObject().apply {
        add("lines", JsonArray().also { list ->
            for (line in lines) list.add(JsonObject().apply {
                addProperty("text", line.text)
                addProperty("color", line.color)
                if (!line.isShown) addProperty("hidden", true)
                if (line.style != LineStyle.SOLID) addProperty("style", line.style.name.lowercase())
            })
        })
        add("sliders", JsonObject().also { all ->
            for ((name, slider) in sliders) all.add(name, JsonArray().apply { listOf(slider.value, slider.min, slider.max, slider.step).forEach { add(it) } })
        })
        add("options", JsonObject().apply {
            addProperty("degrees", options.degrees)
            addProperty("grid", options.grid)
            addProperty("axes", options.axes)
            addProperty("labels", options.labels)
            addProperty("piLabels", options.piLabels)
            addProperty("points", options.points)
        })
        add("camera", JsonArray().apply { listOf(camera.x, camera.y, camera.unitX, camera.unitY).forEach { add(it) } })
    }

    companion object {
        const val COLORS = 8
        const val MAX_LINES = 50
        const val MAX_TEXT = 2000

        /** Reads what [toJson] wrote. Everything is checked, because it can come from an edited backup. */
        fun fromJson(json: JsonObject): Graph? = try {
            val lines = json["lines"].asJsonArray.take(MAX_LINES).mapIndexed { i, element ->
                val line = element.asJsonObject
                GraphLine(
                    i + 1, line["text"].asString.take(MAX_TEXT), line["color"].asInt.coerceIn(0, COLORS - 1), line["hidden"]?.asBoolean != true,
                    LineStyle.entries.find { it.name.equals(line["style"]?.asString, true) } ?: LineStyle.SOLID
                )
            }
            val sliders = json["sliders"]?.asJsonObject?.entrySet().orEmpty().associate { (name, value) ->
                val numbers = value.asJsonArray.map { it.asDouble }
                name to GraphSlider(numbers[0], numbers[1], numbers[2], numbers[3])
            }.filter { (name, slider) -> name.length == 1 && slider.isValid }
            val options = json["options"]?.asJsonObject
            fun option(name: String, default: Boolean) = options?.get(name)?.asBoolean ?: default
            val camera = json["camera"]?.asJsonArray?.map { it.asDouble }?.takeIf { list -> list.size == 4 && list.all { it.isFinite() } && list[2] > 0 && list[3] > 0 }
            Graph(
                lines.ifEmpty { listOf(GraphLine(1, "", 0)) }, sliders,
                GraphOptions(option("degrees", false), option("grid", true), option("axes", true), option("labels", true), option("piLabels", false), option("points", true)),
                camera?.let { Camera(it[0], it[1], it[2], it[3]).limited() } ?: Camera()
            )
        } catch (_: Exception) {
            // Gson reports broken text and unexpected types with different exceptions
            null
        }

        fun fromText(text: String?): Graph? = try {
            text?.let { fromJson(JsonParser.parseString(it).asJsonObject) }
        } catch (_: Exception) {
            null
        }
    }
}

data class SavedGraph(val name: String, val graph: Graph)

fun writeGraphs(graphs: List<SavedGraph>): String = JsonArray().apply {
    for (saved in graphs) add(saved.graph.toJson().apply { addProperty("name", saved.name) })
}.toString()

fun parseGraphs(text: String?): List<SavedGraph> = try {
    if (text == null) emptyList() else JsonParser.parseString(text).asJsonArray.mapNotNull { element ->
        val json = element.asJsonObject
        Graph.fromJson(json)?.let { SavedGraph(json["name"].asString.trim().take(60), it) }?.takeIf { it.name.isNotEmpty() }
    }
} catch (_: Exception) {
    emptyList()
}
