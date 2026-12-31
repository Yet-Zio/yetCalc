package yetzio.yetcalc.widget

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.View
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceGroupAdapter
import androidx.recyclerview.widget.RecyclerView
import yetzio.yetcalc.R
import yetzio.yetcalc.utils.getThemeColor
import yetzio.yetcalc.views.preferences.CatalogRow
import yetzio.yetcalc.views.preferences.DownloadRow
import yetzio.yetcalc.views.preferences.HelpRow

/** Shows the settings of each group as one rounded card, with small gaps between them. */
class SettingsCards(private val list: RecyclerView) : RecyclerView.ItemDecoration() {
    private val density = list.resources.displayMetrics.density
    private val cardColor = list.context.getThemeColor(R.attr.boxBackgroundColor)
    private val ripple = ColorStateList.valueOf(list.context.getThemeColor(R.attr.altRippleColor))

    @SuppressLint("RestrictedApi")
    private fun preference(position: Int): Preference? {
        val adapter = list.adapter as? PreferenceGroupAdapter ?: return null
        return if (position in 0 until adapter.itemCount) adapter.getItem(position) else null
    }

    private fun isInCard(position: Int) = preference(position).let { it != null && it !is PreferenceCategory }

    // The background depends on the neighbors, so it is set here, which also runs after every change of the list
    override fun getItemOffsets(outRect: Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
        val side = (16 * density).toInt()
        outRect.set(side, 0, side, 0)
        val position = parent.getChildAdapterPosition(view)
        if (!isInCard(position)) return

        val large = 24 * density
        val small = 5 * density
        val top = if (isInCard(position - 1)) small else large
        val bottom = if (isInCard(position + 1)) small else large
        val shape = GradientDrawable().apply {
            setColor(cardColor)
            cornerRadii = floatArrayOf(top, top, top, top, bottom, bottom, bottom, bottom)
        }
        // The app's own rows have several controls and are not a button as a whole
        val isButton = preference(position)?.let { it.isSelectable && (it is HelpRow || it is CatalogRow || it is DownloadRow || !it.javaClass.name.startsWith("yetzio")) } == true
        view.background = if (isButton) RippleDrawable(ripple, shape, null) else shape
        outRect.bottom = (2 * density).toInt()
    }

    companion object {
        fun apply(fragment: PreferenceFragmentCompat) {
            fragment.setDivider(null)
            fragment.preferenceScreen?.let(::alignTitles)
            val cards = SettingsCards(fragment.listView)
            fragment.listView.addItemDecoration(cards)
            fragment.listView.adapter?.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
                private fun update() = fragment.listView.post { fragment.listView.invalidateItemDecorations() }
                override fun onChanged() { update() }
                override fun onItemRangeInserted(start: Int, count: Int) { update() }
                override fun onItemRangeRemoved(start: Int, count: Int) { update() }
            })
        }

        // Titles of groups start at the edge of the card, not where the text of a setting with an icon starts. Long titles are not cut off
        private fun alignTitles(group: PreferenceGroup) {
            for (index in 0 until group.preferenceCount) {
                val preference = group.getPreference(index)
                if (preference is PreferenceCategory) preference.isIconSpaceReserved = false
                preference.isSingleLineTitle = false
                if (preference is PreferenceGroup) alignTitles(preference)
            }
        }
    }
}
