package yetzio.yetcalc.views.preferences

import android.content.Context
import android.graphics.drawable.Drawable
import android.widget.TextView
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import yetzio.yetcalc.R
import yetzio.yetcalc.widget.ThinkingView

/** The small calculator looks for something in the internet, with [around] circling it. */
class LoadingRow(context: Context, private val around: List<Drawable>, private val line: String) : Preference(context) {
    init {
        isPersistent = false
        isSelectable = false
        layoutResource = R.layout.loading_row
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        (holder.findViewById(R.id.loadingPicture) as ThinkingView).apply {
            around = this@LoadingRow.around
            frameTime = 16
        }
        (holder.findViewById(R.id.loadingLine) as TextView).text = line
    }
}
