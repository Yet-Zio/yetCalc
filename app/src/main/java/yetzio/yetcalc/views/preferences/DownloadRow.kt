package yetzio.yetcalc.views.preferences

import android.content.Context
import android.view.View
import android.widget.TextView
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.google.android.material.progressindicator.CircularProgressIndicator
import yetzio.yetcalc.R

/** A download with a circle that fills. [show] changes the row in place, because drawing the list again every second would flash. */
class DownloadRow(context: Context) : Preference(context) {
    private var name = ""
    private var state = ""
    private var note = ""
    /** From 0 to 1000, or null while it is not known. */
    private var progress: Int? = null
    private var root: View? = null

    init {
        isPersistent = false
        layoutResource = R.layout.download_row
    }

    fun show(name: String, state: String, note: String, progress: Int?) {
        this.name = name
        this.state = state
        this.note = note
        this.progress = progress
        root?.let { draw(it, true) }
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        root = holder.itemView
        draw(holder.itemView, false)
    }

    private fun draw(view: View, isAnimated: Boolean) {
        for ((id, text) in listOf(R.id.downloadName to name, R.id.downloadState to state, R.id.downloadNote to note)) view.findViewById<TextView>(id).apply {
            if (this.text.toString() != text) this.text = text
            isVisible = text.isNotEmpty()
        }
        val now = progress
        view.findViewById<CircularProgressIndicator>(R.id.downloadProgress).apply {
            isInvisible = now == null
            if (now != null) setProgressCompat(now, isAnimated)
        }
        // An indicator cannot change its kind while it is seen, so there are two
        view.findViewById<View>(R.id.downloadWaiting).isInvisible = now != null
        view.findViewById<View>(R.id.downloadCancel).isInvisible = note.isEmpty()
    }
}
