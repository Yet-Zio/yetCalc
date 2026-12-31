package yetzio.yetcalc.component

import com.google.gson.JsonObject
import com.google.gson.JsonParser

/** A library in the app, with the licences it is under. */
class LibraryInfo(val name: String, val version: String, val authors: String, val website: String?, val licenses: List<LicenseInfo>)

class LicenseInfo(val name: String, val url: String?, val text: String?)

/** Reads the list that the AboutLibraries plugin creates during the build. */
fun parseLibraries(json: String): List<LibraryInfo> {
    fun JsonObject.text(key: String) = get(key)?.takeIf { it.isJsonPrimitive }?.asString?.trim()?.ifEmpty { null }

    val root = JsonParser.parseString(json).asJsonObject
    val licenses = root.getAsJsonObject("licenses").entrySet().associate { (id, value) ->
        val license = value.asJsonObject
        id to LicenseInfo(license.text("name") ?: id, license.text("url"), license.text("content"))
    }
    return root.getAsJsonArray("libraries").map { it.asJsonObject }.map { library ->
        val developers = library.getAsJsonArray("developers")?.mapNotNull { it.asJsonObject.text("name") }.orEmpty()
        LibraryInfo(
            library.text("name") ?: library.text("uniqueId").orEmpty(),
            library.text("artifactVersion").orEmpty(),
            developers.joinToString(", ").ifEmpty { library.getAsJsonObject("organization")?.text("name").orEmpty() },
            library.text("website") ?: library.getAsJsonObject("scm")?.text("url"),
            library.getAsJsonArray("licenses")?.mapNotNull { licenses[it.asString] }.orEmpty()
        )
    }.sortedBy { it.name.lowercase() }
}
