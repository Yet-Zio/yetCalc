package yetzio.yetcalc.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import yetzio.yetcalc.R
import yetzio.yetcalc.component.displayNumber
import yetzio.yetcalc.component.SharedPrefs
import yetzio.yetcalc.component.getDefSharedPrefs
import yetzio.yetcalc.models.HistoryItem

class InlineHistoryAdapter(private val onUseExpression: (String) -> Unit) :
    RecyclerView.Adapter<InlineHistoryAdapter.HistoryViewHolder>() {
    private var items: List<HistoryItem> = emptyList()
    fun show(newItems: List<HistoryItem>) { items = newItems; notifyDataSetChanged() }
    fun refreshDisplay() = notifyDataSetChanged()
    override fun getItemCount() = items.size
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        HistoryViewHolder(LayoutInflater.from(parent.context).inflate(R.layout.inline_history_item, parent, false))
    override fun onBindViewHolder(holder: HistoryViewHolder, position: Int) {
        val item = items[position]
        holder.expression.text = item.expression
        val places = holder.itemView.context.getDefSharedPrefs()
            .getInt(SharedPrefs.DISPLAY_PRECISION_KEY, 6).coerceIn(3, 15)
        holder.result.text = displayNumber(item.result, places)
        holder.itemView.setOnClickListener { onUseExpression(item.expression) }
        holder.expression.setOnClickListener { onUseExpression(item.expression) }
        holder.result.setOnClickListener { onUseExpression(item.result) }
    }
    class HistoryViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val expression: TextView = view.findViewById(R.id.inlineHistoryExpression)
        val result: TextView = view.findViewById(R.id.inlineHistoryResult)
    }
}
