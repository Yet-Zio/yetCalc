package yetzio.yetcalc.adapters

import android.content.Context
import android.widget.ArrayAdapter
import android.widget.Filter

/**
 * For boxes that open a list to choose from. Android filters the list by the text in the box whenever something sets that text, and then only the
 * current choice is left. Here the list is always complete, so positions are right as well.
 */
open class ChoiceAdapter<T : Any>(context: Context, layout: Int, private val choices: List<T>) : ArrayAdapter<T>(context, layout, choices) {
    private val everything = object : Filter() {
        override fun performFiltering(text: CharSequence?) = FilterResults().apply { values = choices; count = choices.size }
        override fun publishResults(text: CharSequence?, results: FilterResults?) = notifyDataSetChanged()
    }

    override fun getFilter(): Filter = everything
}
