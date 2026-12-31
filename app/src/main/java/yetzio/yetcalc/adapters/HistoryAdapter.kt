package yetzio.yetcalc.adapters

import android.app.Activity
import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.textview.MaterialTextView
import yetzio.yetcalc.R
import yetzio.yetcalc.enums.NumberSystem
import yetzio.yetcalc.models.HistoryItem
import yetzio.yetcalc.utils.setVibOnClick

class HistoryAdapter(
    private val context: Activity,
    private val onSelectionChanged: (Int) -> Unit
) : RecyclerView.Adapter<HistoryAdapter.HistoryViewHolder>() {

    private var histList: List<HistoryItem> = emptyList()
    private val selected = sortedSetOf<Int>()

    val selectedPositions: Set<Int> get() = selected.toSet()

    fun setItems(items: List<HistoryItem>) {
        histList = items
        clearSelection()
    }

    fun clearSelection() {
        selected.clear()
        notifyDataSetChanged()
        onSelectionChanged(0)
    }

    private fun toggleSelection(position: Int) {
        if (position == RecyclerView.NO_POSITION) return
        if (!selected.remove(position)) selected.add(position)
        notifyItemChanged(position)
        onSelectionChanged(selected.size)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HistoryViewHolder {
        val inflater: LayoutInflater = LayoutInflater.from(context)
        val view: View = inflater.inflate(R.layout.history_list_item, parent, false)
        return HistoryViewHolder(view)
    }

    override fun onBindViewHolder(holder: HistoryViewHolder, position: Int) {
        holder.bind(histList[position], position in selected)
    }

    override fun getItemCount(): Int = histList.size

    inner class HistoryViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val card: View = itemView.findViewById(R.id.histLayout)
        private val timestampView: MaterialTextView = itemView.findViewById(R.id.timestamptext)
        private val expView: MaterialTextView = itemView.findViewById(R.id.histexp)
        private val resView: MaterialTextView = itemView.findViewById(R.id.histres)

        init {
            itemView.setOnClickListener { if (selected.isNotEmpty()) select() }
            expView.setOnClickListener { selectOrUse("expression", expView) }
            resView.setOnClickListener { selectOrUse("result", resView) }

            for (view in listOf(itemView, expView, resView)) {
                view.setOnLongClickListener {
                    select()
                    true
                }
            }
        }

        private var numberSystem: NumberSystem? = null

        fun bind(historyItem: HistoryItem, isSelected: Boolean) {
            numberSystem = historyItem.numberSystem
            timestampView.text = listOfNotNull(historyItem.timestamp, numberSystem?.name).joinToString("  ·  ")
            expView.text = historyItem.expression
            resView.text = historyItem.result
            itemView.isSelected = isSelected
            card.setBackgroundResource(if (isSelected) R.drawable.history_selected_bg else R.drawable.date_card_bg)
        }

        private fun select() {
            setVibOnClick(context.applicationContext)
            toggleSelection(bindingAdapterPosition)
        }

        private fun selectOrUse(key: String, view: MaterialTextView) {
            if (selected.isNotEmpty()) {
                select()
                return
            }
            setVibOnClick(context.applicationContext)
            context.setResult(Activity.RESULT_OK, Intent().putExtra(key, view.text.toString()).putExtra("numberSystem", numberSystem?.name))
            context.finish()
        }
    }
}
