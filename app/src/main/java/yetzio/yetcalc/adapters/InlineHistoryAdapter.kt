package yetzio.yetcalc.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import yetzio.yetcalc.R
import yetzio.yetcalc.component.groupThousands
import yetzio.yetcalc.models.HistoryItem

class InlineHistoryAdapter(private val onUseExpression: (String) -> Unit) :
    RecyclerView.Adapter<InlineHistoryAdapter.HistoryViewHolder>() {
    private var items: List<HistoryItem> = emptyList()
    fun show(newItems: List<HistoryItem>) { items = newItems; notifyDataSetChanged() }
    override fun getItemCount() = items.size
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        HistoryViewHolder(LayoutInflater.from(parent.context).inflate(R.layout.inline_history_item, parent, false))
    override fun onBindViewHolder(holder: HistoryViewHolder, position: Int) {
        val item = items[position]
        holder.expression.text = item.expression
        holder.result.text = groupThousands(item.result)
        holder.itemView.setOnClickListener { onUseExpression(item.expression) }
    }
    class HistoryViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val expression: TextView = view.findViewById(R.id.inlineHistoryExpression)
        val result: TextView = view.findViewById(R.id.inlineHistoryResult)
    }
}
