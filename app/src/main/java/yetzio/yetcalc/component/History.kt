package yetzio.yetcalc.component

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import yetzio.yetcalc.enums.NumberSystem
import yetzio.yetcalc.models.HistoryItem
import yetzio.yetcalc.models.HistoryViewModel
import java.io.File
import java.time.DateTimeException
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

class History(private val mdbName: String = "calchistory.json") {
    var ctx: Context? = null
    var histViewModel: HistoryViewModel? = null
    val type = object : TypeToken<ArrayList<HistoryItem>>() {}.type
    private val gson = Gson()

    private val dateFormats = listOf(
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM),
        DateTimeFormatter.ofPattern("dd, MMMM yyyy HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy, MMMM dd HH:mm:ss")
    )

    @Synchronized
    fun addToDb(ex: String, res: String, numberSystem: NumberSystem? = null) {
        println("DEBUG: Starting write operation for $ex = $res")
        try {
            val histOut = HistoryItem(Instant.now().toString(), ex, res, numberSystem)
            val dbFile = File(ctx?.filesDir, mdbName)

            // Read existing items
            val histList = if (dbFile.exists()) {
                val dbContent =
                    ctx?.openFileInput(mdbName)?.bufferedReader().use { it?.readText() ?: "" }
                try {
                    gson.fromJson<ArrayList<HistoryItem>>(dbContent, type) ?: arrayListOf()
                } catch (e: Exception) {
                    println("DEBUG: Error reading existing items: ${e.message}")
                    arrayListOf()
                }
            } else {
                println("DEBUG: Creating new database file")
                dbFile.createNewFile()
                arrayListOf()
            }

            histList.add(histOut)

            // Force synchronous write and flush
            ctx?.openFileOutput(mdbName, Context.MODE_PRIVATE).use { outputStream ->
                outputStream?.let {
                    val content = gson.toJson(histList)
                    it.write(content.toByteArray())
                    it.flush()
                    println("DEBUG: Write completed successfully")
                    histViewModel?.listCount?.postValue(histViewModel?.listCount?.value?.plus(1))
                    println("listcount histlist ${histViewModel?.listCount?.value}")
                }
            }
        } catch (e: Exception) {
            println("DEBUG: Error during write: ${e.message}")
            throw e
        } finally {
            println("DEBUG: Write operation completed")
        }
    }

    @Synchronized
    fun getHistoryItems(): ArrayList<HistoryItem> {
        println("DEBUG: Starting read operation")
        val retList = arrayListOf<HistoryItem>()
        val dbFile = File(ctx?.filesDir, mdbName)

        if (dbFile.exists()) {
            val dbContent =
                ctx?.openFileInput(mdbName)?.bufferedReader().use { it?.readText() ?: "" }
            println("DEBUG: Read content length: ${dbContent.length}")

            if (dbContent.isNotBlank()) {
                try {
                    val histItems = gson.fromJson<ArrayList<HistoryItem>>(dbContent, type)
                    println("DEBUG: Parsed ${histItems.size} items")

                    val displayFormat = when (ctx?.getDefSharedPrefs()
                        ?.getString(SharedPrefs.DATEHISTKEY, "Default format")) {
                        "dd, MMMM yyyy HH:mm:ss" -> DateTimeFormatter.ofPattern("dd, MMMM yyyy HH:mm:ss")
                        "yyyy, MMMM dd HH:mm:ss" -> DateTimeFormatter.ofPattern("yyyy, MMMM dd HH:mm:ss")
                        else -> DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
                    }.withZone(ZoneOffset.systemDefault())

                    for (histItem in histItems) {
                        parseTime(histItem.timestamp)?.let { histItem.timestamp = displayFormat.format(it) }
                    }
                    retList.addAll(histItems.reversed())
                } catch (e: Exception) {
                    println("DEBUG: Error parsing history: ${e.message}")
                    e.printStackTrace()
                }
            } else {
                println("DEBUG: Database file is empty")
            }
        } else {
            println("DEBUG: Database file does not exist")
        }

        println("DEBUG: Returning ${retList.size} items")
        return retList

    }

    /** Deletes the entries at [positions] of the list from [getHistoryItems] and returns them for [restoreItems]. */
    @Synchronized
    fun removeItems(positions: Set<Int>): Map<Int, HistoryItem> {
        val items = readItems()
        // The file has the oldest entry first, the list the newest
        val removed = positions.map { items.size - 1 - it }.filter { it in items.indices }.sorted().associateWith { items[it] }

        writeItems(items.filterIndexed { index, _ -> index !in removed })
        return removed
    }

    @Synchronized
    fun restoreItems(removed: Map<Int, HistoryItem>) {
        val items = readItems()
        for ((index, item) in removed) items.add(index.coerceAtMost(items.size), item)
        writeItems(items)
    }

    private fun readItems(): ArrayList<HistoryItem> {
        if (!File(ctx?.filesDir, mdbName).exists()) return arrayListOf()
        val content = ctx?.openFileInput(mdbName)?.bufferedReader()?.use { it.readText() }
        return gson.fromJson<ArrayList<HistoryItem>>(content, type) ?: arrayListOf()
    }

    private fun writeItems(items: List<HistoryItem>) {
        ctx?.openFileOutput(mdbName, Context.MODE_PRIVATE)?.use { it.write(gson.toJson(items).toByteArray()) }
        histViewModel?.listCount?.postValue(items.size)
    }

    @Synchronized
    fun emptyDB() {
        println("DEBUG: Emptying database")
        val dbfile = File(ctx?.filesDir, mdbName)
        if (dbfile.exists()) {
            dbfile.delete()
            dbfile.createNewFile()
            println("DEBUG: Database cleared and recreated")
            histViewModel?.listCount?.value = 0
        }
    }

    /** The entries with times that do not depend on the language or the settings, for a backup. */
    @Synchronized
    fun exportItems(): List<HistoryItem> = readItems().onEach { item ->
        parseTime(item.timestamp)?.let { item.timestamp = it.toString() }
    }

    /** Adds the entries that are not in the history yet. */
    @Synchronized
    fun importItems(items: List<HistoryItem>) {
        val current = exportItems()
        val all = current + (items - current.toSet())
        // Entries without a readable time are the oldest
        writeItems(all.sortedBy { parseTime(it.timestamp) ?: Instant.MIN })
    }

    // New entries are saved in a fixed format, older versions saved the text that was shown
    private fun parseTime(text: String): Instant? {
        for (formatter in listOf(DateTimeFormatter.ISO_INSTANT) + dateFormats) {
            try {
                return formatter.withZone(ZoneOffset.systemDefault()).parse(text, Instant::from)
            } catch (_: DateTimeException) {
                // Try the next format
            }
        }
        return null
    }
}
