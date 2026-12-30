package yetzio.yetcalc.views.preferences

import android.content.Context
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.method.LinkMovementMethod
import android.text.style.TypefaceSpan
import android.text.style.URLSpan
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceViewHolder
import yetzio.yetcalc.R
import yetzio.yetcalc.component.HelpEntry
import yetzio.yetcalc.component.helpPieces
import yetzio.yetcalc.component.parseHelp
import yetzio.yetcalc.utils.getThemeColor
import yetzio.yetcalc.views.SettingsActivity

/** Shows HELP.md, which the build copies into the app. A tap on a question shows its answer. */
class HelpFragment : PreferenceFragmentCompat() {
    private val rows = mutableListOf<HelpRow>()

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val context = preferenceManager.context
        val screen = preferenceManager.createPreferenceScreen(context)
        preferenceScreen = screen

        val help = context.assets.open("HELP.md").bufferedReader().use { it.readText() }
        for (section in parseHelp(help)) {
            val category = PreferenceCategory(context).apply { title = section.title }
            screen.addPreference(category)
            for (entry in section.entries) {
                val row = HelpRow(context, entry)
                rows.add(row)
                category.addPreference(row)
            }
        }

        val open = savedInstanceState?.getIntegerArrayList(OPEN_ROWS).orEmpty()
        rows.forEachIndexed { index, row -> if (index in open) row.isOpen = true }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        (activity as? SettingsActivity)?.setTitle(getString(R.string.helpmenu))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putIntegerArrayList(OPEN_ROWS, ArrayList(rows.indices.filter { rows[it].isOpen }))
    }

    private companion object {
        const val OPEN_ROWS = "openRows"
    }
}

/** A question that shows its answer when it is tapped, or a remark that is always visible. */
class HelpRow(context: Context, entry: HelpEntry) : Preference(context) {
    private val answer = styled(entry.answer)

    var isOpen = entry.question == null
        set(value) {
            field = value
            summary = if (value) answer else null
            notifyChanged()
        }

    init {
        isPersistent = false
        isIconSpaceReserved = false
        isSingleLineTitle = false
        isSelectable = entry.question != null
        title = entry.question
        summary = if (isOpen) answer else null
        if (isSelectable) widgetLayoutResource = R.layout.help_row_widget
    }

    override fun onClick() {
        isOpen = !isOpen
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        (holder.findViewById(android.R.id.summary) as? TextView)?.apply {
            maxLines = Int.MAX_VALUE
            // Without links, a tap on the answer closes it like a tap on the question
            val hasLinks = answer.getSpans(0, answer.length, URLSpan::class.java).isNotEmpty()
            movementMethod = if (hasLinks) LinkMovementMethod.getInstance() else null
            isClickable = hasLinks
            isLongClickable = false
            isFocusable = hasLinks
            setLinkTextColor(context.getThemeColor(R.attr.calcTextDefaultColor))
        }
        (holder.findViewById(R.id.helpArrow) as? ImageView)?.rotation = if (isOpen) 180f else 0f
        if (isSelectable) {
            ViewCompat.setStateDescription(holder.itemView, context.getString(if (isOpen) R.string.help_open else R.string.help_closed))
        }
    }

    private fun styled(text: String) = SpannableStringBuilder().apply {
        for (piece in helpPieces(text)) {
            val start = length
            append(piece.text)
            piece.link?.let { setSpan(URLSpan(it), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
            if (piece.isCode) setSpan(TypefaceSpan("monospace"), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }
}
