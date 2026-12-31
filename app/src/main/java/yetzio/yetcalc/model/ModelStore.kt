package yetzio.yetcalc.model

import android.app.ActivityManager
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.StatFs
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

/** A model that can be downloaded in the app. The address contains the exact version, and [sha256] makes sure that it is this file. */
class ModelOffer(val name: String, val maker: String, val license: String, val address: String, val bytes: Long, val sha256: String, val memoryGb: Int)

/**
 * The one language model on this phone, if the user added one. It is kept in the folder of the app that the download service of Android can write to,
 * and is not part of backups.
 */
class ModelStore(context: Context) {
    private val context = context.applicationContext
    private val folder get() = context.getExternalFilesDir("model") ?: throw IOException("no storage")
    private val downloads = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    private val state = File(this.context.noBackupFilesDir, "model.state")

    val installed: File? get() = try {
        folder.listFiles()?.find { it.name.endsWith(MODEL) }
    } catch (_: IOException) {
        null
    }
    val name: String? get() = installed?.name?.removeSuffix(MODEL)

    val totalMemoryGb: Double get() {
        val info = ActivityManager.MemoryInfo()
        (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(info)
        return info.totalMem / 1e9
    }

    fun hasSpaceFor(bytes: Long) = try {
        StatFs(folder.path).availableBytes > bytes + 200_000_000
    } catch (_: Exception) {
        false
    }

    // ---- Download ----

    /** The download goes on when the app is closed. Without [withMobileData], it waits for Wi-Fi. */
    fun download(offer: ModelOffer, withMobileData: Boolean) {
        cancel()
        // The service would choose another name if there was an old file
        folder.listFiles()?.filter { it.name.endsWith(PART) }?.forEach { it.delete() }
        val request = DownloadManager.Request(Uri.parse(offer.address))
            .setTitle(offer.name)
            .setAllowedOverMetered(withMobileData)
            .setAllowedOverRoaming(false)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setDestinationInExternalFilesDir(context, "model", offer.name + PART)
        downloads.enqueue(request)
    }

    /** What the download service knows about the running or finished download. */
    class Progress(val id: Long, val offer: ModelOffer, val done: Long, val isFinished: Boolean, val isFailed: Boolean, val isWaiting: Boolean)

    val progress: Progress? get() = downloads.query(DownloadManager.Query())?.use { rows ->
        if (!rows.moveToFirst()) return null
        fun column(name: String) = rows.getColumnIndexOrThrow(name)
        val address = rows.getString(column(DownloadManager.COLUMN_URI))
        val status = rows.getInt(column(DownloadManager.COLUMN_STATUS))
        val id = rows.getLong(column(DownloadManager.COLUMN_ID))
        val offer = MODEL_OFFERS.find { it.address == address }
        if (offer == null) {
            // Offered by an older version of the app
            downloads.remove(id)
            return null
        }
        Progress(
            id, offer, rows.getLong(column(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)), status == DownloadManager.STATUS_SUCCESSFUL,
            status == DownloadManager.STATUS_FAILED, status == DownloadManager.STATUS_PAUSED || status == DownloadManager.STATUS_PENDING
        )
    }

    /** Checks a finished download and starts to use it. Takes a while. */
    fun finish(progress: Progress) {
        val part = File(folder, progress.offer.name + PART)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            part.inputStream().use { input -> copy(input) { buffer, count -> digest.update(buffer, 0, count) } }
            if (digest.digest().joinToString("") { "%02x".format(it) } != progress.offer.sha256) throw ModelException("changed")
            use(part, progress.offer.name)
        } finally {
            // Also deletes the file if it is still there under its old name
            downloads.remove(progress.id)
        }
    }

    fun cancel() {
        downloads.query(DownloadManager.Query())?.use { rows ->
            while (rows.moveToNext()) downloads.remove(rows.getLong(rows.getColumnIndexOrThrow(DownloadManager.COLUMN_ID)))
        }
    }

    // ---- Files ----

    /** Copies a model that the user already has. */
    fun import(input: InputStream, name: String) {
        val part = File(folder, "own$PART")
        try {
            part.outputStream().use { output -> copy(input) { buffer, count -> output.write(buffer, 0, count) } }
            use(part, name.removeSuffix(MODEL).filter { it.isLetterOrDigit() || it in " .-_" }.take(60).trim('.', ' ').ifEmpty { "model" })
        } finally {
            part.delete()
        }
    }

    private fun copy(input: InputStream, use: (ByteArray, Int) -> Unit) {
        val buffer = ByteArray(1 shl 18)
        while (true) {
            if (Thread.interrupted()) throw InterruptedException()
            val count = input.read(buffer)
            if (count < 0) return
            use(buffer, count)
        }
    }

    private fun use(part: File, name: String) {
        // Fails if the app cannot run it
        LanguageModel(part).close()
        delete()
        if (!part.renameTo(File(folder, name + MODEL))) throw IOException("rename")
    }

    fun delete() {
        folder.listFiles()?.filter { it.name.endsWith(MODEL) }?.forEach { it.delete() }
        state.delete()
    }

    /** Opens the model and lets it read [start], or remembers that from last time. */
    fun open(): LanguageModel = LanguageModel(installed ?: throw IOException("no model"))
    fun load(model: LanguageModel, start: IntArray) {
        if (model.loadState(state, start)) return
        model.next(start)
        model.saveState(state)
    }

    private companion object {
        const val MODEL = ".gguf"
        const val PART = ".part"
    }
}
