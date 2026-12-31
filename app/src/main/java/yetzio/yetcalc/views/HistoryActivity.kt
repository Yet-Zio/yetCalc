package yetzio.yetcalc.views

import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import androidx.activity.OnBackPressedCallback
import androidx.core.view.isVisible
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textview.MaterialTextView
import yetzio.yetcalc.R
import yetzio.yetcalc.adapters.HistoryAdapter
import yetzio.yetcalc.config.CalcBaseActivity
import yetzio.yetcalc.utils.getThemeColor
import yetzio.yetcalc.utils.setVibOnClick

class HistoryActivity : CalcBaseActivity() {
    private lateinit var toolbar: MaterialToolbar
    private lateinit var histListView: RecyclerView
    private lateinit var adapter: HistoryAdapter
    private lateinit var clearBt: MaterialButton
    private lateinit var nohistorycontainer: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_history)

        toolbar = findViewById(R.id.app_bar)
        setSupportActionBar(toolbar)
        nohistorycontainer = findViewById(R.id.nohistorycontainer)

        supportActionBar?.setDisplayShowTitleEnabled(false)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)

        toolbar.setNavigationOnClickListener {
            finish()
        }
        toolbar.navigationIcon?.setTint(getThemeColor(R.attr.calcTextDefaultColor))

        histListView = findViewById(R.id.historyContainer)
        histListView.layoutManager = LinearLayoutManager(this)
        adapter = HistoryAdapter(this){ count -> onSelectionChanged(count) }
        histListView.adapter = adapter
        setupSwipeToDelete()

        Calc.m_history.histViewModel?.histArrList?.observe(this) { newlist ->
            adapter.setItems(newlist)
            histListView.isVisible = newlist.isNotEmpty()
            nohistorycontainer.isVisible = newlist.isEmpty()
        }

        Calc.m_history.histViewModel?.listCount?.observe(this) { newcount ->
            Calc.m_history.histViewModel?.histArrList?.value = Calc.m_history.getHistoryItems()
        }

        clearBt = findViewById(R.id.histdelbutton)
        clearBt.setOnClickListener {
            if (adapter.itemCount == 0) return@setOnClickListener
            setVibOnClick(applicationContext)
            confirmDelete()
        }

        onBackPressedDispatcher.addCallback(this, selectionBackCallback)
    }

    // Back ends the selection first
    private val selectionBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            adapter.clearSelection()
        }
    }

    private fun onSelectionChanged(count: Int){
        selectionBackCallback.isEnabled = count > 0
        findViewById<MaterialTextView>(R.id.histbartitle).text =
            if(count > 0) resources.getQuantityString(R.plurals.history_selected, count, count)
            else getString(R.string.historybartext)
    }

    private fun confirmDelete() {
        val selected = adapter.selectedPositions
        val message = if (selected.isEmpty()) {
            getString(R.string.history_delete_all_confirm)
        } else {
            resources.getQuantityString(
                R.plurals.history_delete_selected_confirm,
                selected.size,
                selected.size
            )
        }

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.history_delete_confirm_title)
            .setMessage(message)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.history_delete_confirm_action) { _, _ ->
                if (selected.isEmpty()) Calc.m_history.emptyDB()
                else deleteItems(selected)
            }
            .show()
    }

    private fun deleteItems(positions: Set<Int>){
        val removed = Calc.m_history.removeItems(positions)
        val message = resources.getQuantityString(R.plurals.history_deleted, removed.size, removed.size)

        Snackbar.make(histListView.parent as View, message, Snackbar.LENGTH_LONG)
            .setAction(R.string.undo){ Calc.m_history.restoreItems(removed) }
            .show()
    }

    private fun setupSwipeToDelete(){
        val callback = object : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT) {
            override fun isItemViewSwipeEnabled() = adapter.selectedPositions.isEmpty()

            override fun onMove(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder) = false

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                deleteItems(setOf(viewHolder.bindingAdapterPosition))
            }
        }
        ItemTouchHelper(callback).attachToRecyclerView(histListView)
    }
}
