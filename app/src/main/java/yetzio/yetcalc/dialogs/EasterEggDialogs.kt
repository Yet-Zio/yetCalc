package yetzio.yetcalc.dialogs

import android.content.Context
import android.view.LayoutInflater
import android.widget.Toast
import androidx.constraintlayout.widget.ConstraintLayout
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import yetzio.yetcalc.R

fun showEasterEggDialog(ctx: Context) {
    val dialogView = LayoutInflater.from(ctx).inflate(R.layout.easter_egg, null)

    val dialog = MaterialAlertDialogBuilder(ctx)
        .setView(dialogView)
        .setCancelable(true)
        .create()

    dialog.window?.setLayout(ConstraintLayout.LayoutParams.MATCH_PARENT, ConstraintLayout.LayoutParams.WRAP_CONTENT)
    Toast.makeText(ctx, R.string.eastereggtoast, Toast.LENGTH_LONG).show()
    dialog.show()
}
