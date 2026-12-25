package yetzio.yetcalc.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.textview.MaterialTextView
import yetzio.yetcalc.R
import yetzio.yetcalc.component.CustomUnit

/** The [key] is a currency code or the id of a unit. */
class PickerItem(
    val key: String, val title: String, val subtitle: String? = null, val badge: String? = null, val custom: CustomUnit? = null
)

class UnitPickerAdapter(
    private val onPicked: (PickerItem) -> Unit,
    private val onPin: ((PickerItem) -> Unit)? = null,
    private val onEdit: (CustomUnit) -> Unit = {}
) : RecyclerView.Adapter<UnitPickerAdapter.ViewHolder>() {
    private var items = listOf<PickerItem>()

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val badge: MaterialTextView = view.findViewById(R.id.unitBadge)
        val title: MaterialTextView = view.findViewById(R.id.unitTextView)
        val subtitle: MaterialTextView = view.findViewById(R.id.unitSubtitle)
        val editButton: MaterialButton = view.findViewById(R.id.editItemButton)
        val pinButton: MaterialButton = view.findViewById(R.id.pinItemButton)
    }

    fun show(newItems: List<PickerItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun getItemCount() = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ViewHolder(LayoutInflater.from(parent.context).inflate(R.layout.uc_unit_list_item, parent, false))

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.badge.isVisible = item.badge != null
        // Some fonts have no flags
        holder.badge.text = item.badge?.takeIf { holder.badge.paint.hasGlyph(it) } ?: item.title.take(1)
        holder.title.text = item.title
        holder.subtitle.isVisible = item.subtitle != null
        holder.subtitle.text = item.subtitle
        holder.editButton.isVisible = item.custom != null

        holder.itemView.setOnClickListener { onPicked(item) }
        holder.editButton.setOnClickListener { item.custom?.let(onEdit) }
        holder.pinButton.isVisible = onPin != null
        holder.pinButton.setOnClickListener { onPin?.invoke(item) }
    }
}

class UnitPinAdapter(
    private val onPicked: (PickerItem) -> Unit, private val onUnpin: (PickerItem) -> Unit
) : RecyclerView.Adapter<UnitPinAdapter.ViewHolder>() {
    private var items = listOf<PickerItem>()

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val chip: Chip = view.findViewById(R.id.unitchip)
    }

    fun show(newItems: List<PickerItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun getItemCount() = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ViewHolder(LayoutInflater.from(parent.context).inflate(R.layout.item_chip, parent, false))

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.chip.text = item.title
        holder.chip.isCloseIconVisible = true
        holder.chip.setOnClickListener { onPicked(item) }
        holder.chip.setOnCloseIconClickListener { onUnpin(item) }
    }
}
