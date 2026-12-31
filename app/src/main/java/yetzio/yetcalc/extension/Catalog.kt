package yetzio.yetcalc.extension

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import yetzio.yetcalc.component.ColorTheme
import yetzio.yetcalc.component.ThemeFileException
import yetzio.yetcalc.component.parseThemeFile
import yetzio.yetcalc.component.plain
import java.io.IOException
import java.net.HttpURLConnection
import java.net.ProtocolException
import java.net.SocketException
import java.net.URI
import java.net.URISyntaxException
import java.net.URL
import java.security.MessageDigest

private const val MAX_INDEX_BYTES = 2_000_000
private const val MAX_ENTRIES = 5000
private const val TIMEOUT_MS = 15_000

/** A theme or extension that others made. The [theme] is only there for themes, so that its colors can be shown before it is installed. */
class CatalogEntry(
    val id: String, val file: String, val sha256: String, val name: String, val author: String, val contact: String, val description: String,
    val license: String, val version: String, val added: String, val downloads: Int, val adds: String, val icon: String, val theme: ColorTheme?
)

/** The index.json of a catalog. Files are first looked for at [download], where they are counted. */
class Catalog(val download: String?, val entries: List<CatalogEntry>)

/** Reads an index. Entries that are not complete are left out. */
fun parseCatalog(text: String): Catalog? = try {
    val root = JsonParser.parseString(text).asJsonObject
    if (root["format"].asInt != 1) null
    else Catalog(
        root["download"]?.asString?.takeIf { webAddress(it) != null },
        root["entries"].asJsonArray.take(MAX_ENTRIES).mapNotNull { element -> readEntry(element.asJsonObject) }.distinctBy { it.id }
    )
} catch (_: Exception) {
    // Gson reports broken files and unexpected types with different exceptions
    null
}

private fun readEntry(json: JsonObject): CatalogEntry? = try {
    val colors = json["colors"]?.asJsonObject
    val name = json.text("name", 60)
    CatalogEntry(
        json.text("id", 40), json.text("file", 200), json.text("sha256", 64).lowercase(), name, json.text("author", 60), json.text("contact", 200), json.text("description", 1000),
        json.text("license", 40), json.text("version", 20), json.text("added", 10), json["downloads"]?.asInt?.coerceAtLeast(0) ?: 0, json.text("adds", 200), json.text("icon", 20),
        colors?.let { parseThemeFile(it.deepCopy().apply { addProperty("name", name) }.toString()) }
    ).takeIf {
        Regex("[a-z0-9][a-z0-9-]{1,39}").matches(it.id) && it.name.isNotEmpty() && Regex("[0-9a-f]{64}").matches(it.sha256) &&
            Regex("[A-Za-z0-9._/-]+").matches(it.file) && ".." !in it.file && !it.file.startsWith("/")
    }
} catch (_: ExtensionException) {
    null
} catch (_: ThemeFileException) {
    null
}

enum class CatalogOrder { POPULAR, NEW, NAME }

fun List<CatalogEntry>.search(words: String, order: CatalogOrder): List<CatalogEntry> {
    val parts = plain(words).split(" ").filter { it.isNotEmpty() }
    val found = filter { entry -> plain("${entry.name} ${entry.author} ${entry.description} ${entry.adds}").let { text -> parts.all { it in text } } }
    return when (order) {
        CatalogOrder.POPULAR -> found.sortedWith(compareByDescending<CatalogEntry> { it.downloads }.thenBy { it.name.lowercase() })
        CatalogOrder.NEW -> found.sortedWith(compareByDescending<CatalogEntry> { it.added }.thenBy { it.name.lowercase() })
        CatalogOrder.NAME -> found.sortedBy { it.name.lowercase() }
    }
}

/** The address with a / at the end, or null if it is not a safe web address. */
fun webAddress(text: String): String? = try {
    val uri = URI(text.trim())
    if (uri.scheme.equals("https", true) && !uri.host.isNullOrEmpty() && uri.userInfo == null && uri.query == null && uri.fragment == null) uri.toString().trimEnd('/') + "/" else null
} catch (_: URISyntaxException) {
    null
}

fun sha256(content: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(content).joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }

/** Loads catalogs and their files. Only called when the user opens a catalog or installs something. */
object CatalogLoader {
    fun index(base: String): Catalog? = parseCatalog(download(base + "index.json", MAX_INDEX_BYTES).toString(Charsets.UTF_8))

    /** The file of an entry. It must be the one that the index was made for. */
    fun file(base: String, catalog: Catalog, entry: CatalogEntry): String {
        val places = listOfNotNull(catalog.download?.let { "${webAddress(it)}${entry.id}.json" }, base + entry.file)
        var problem = IOException("changed")
        for (place in places) try {
            val content = download(place, MAX_EXTENSION_BYTES)
            if (sha256(content) == entry.sha256) return content.toString(Charsets.UTF_8)
        } catch (e: IOException) {
            problem = e
        }
        throw problem
    }

    // A mobile connection can break off in the middle, and mostly works the next time
    private fun download(address: String, most: Int): ByteArray = try {
        loadOnce(address, most)
    } catch (_: ProtocolException) {
        loadOnce(address, most)
    } catch (_: SocketException) {
        loadOnce(address, most)
    }

    // Nothing about the user or the app is sent
    private fun loadOnce(address: String, most: Int): ByteArray {
        val connection = URL(address).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", "yetCalc")
            if (connection.responseCode != 200 || connection.url.protocol != "https") throw IOException("${connection.responseCode}")
            connection.inputStream.use { input ->
                val content = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16_384)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    content.write(buffer, 0, count)
                    if (content.size() > most) throw IOException("too large")
                }
                content.toByteArray()
            }
        } finally {
            connection.disconnect()
        }
    }
}
