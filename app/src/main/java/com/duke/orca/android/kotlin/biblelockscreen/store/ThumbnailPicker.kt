package com.duke.orca.android.kotlin.biblelockscreen.store

import android.content.Context
import android.graphics.drawable.Drawable
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.GridLayout
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import com.duke.orca.android.kotlin.biblelockscreen.R
import com.duke.orca.android.kotlin.biblelockscreen.databinding.ThumbnailItemBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder

// 그림을 세 칸씩 늘어놓고 하나를 고르는 창(잠금화면 배경, 공유 카드).
class Thumbnail(val name: String, val drawable: Drawable, val isLocked: Boolean, val isSelected: Boolean, val onClick: () -> Unit)

fun showThumbnailPicker(context: Context, title: String, ratio: String, items: List<Thumbnail>) {
    val padding = context.resources.getDimensionPixelSize(R.dimen.padding_16dp)
    val grid = GridLayout(context).apply {
        columnCount = 3
        setPadding(padding, padding / 2, padding, 0)
    }
    var dialog: AlertDialog? = null

    items.forEach { item ->
        val binding = ThumbnailItemBinding.inflate(LayoutInflater.from(context), grid, false)

        (binding.cardView.layoutParams as androidx.constraintlayout.widget.ConstraintLayout.LayoutParams).dimensionRatio = ratio
        binding.imageView.setImageDrawable(item.drawable)
        binding.textView.text = item.name
        binding.imageViewLock.isVisible = item.isLocked
        binding.cardView.strokeWidth =
            if (item.isSelected) context.resources.getDimensionPixelSize(R.dimen.margin_2dp) else 0
        binding.root.contentDescription =
            if (item.isLocked) "${item.name}, ${context.getString(R.string.premium)}" else item.name
        binding.root.setOnClickListener {
            dialog?.dismiss()
            item.onClick()
        }

        grid.addView(binding.root, GridLayout.LayoutParams(
            GridLayout.spec(GridLayout.UNDEFINED),
            GridLayout.spec(GridLayout.UNDEFINED, 1f)
        ).apply {
            width = 0
            height = ViewGroup.LayoutParams.WRAP_CONTENT
        })
    }

    dialog = MaterialAlertDialogBuilder(context)
        .setTitle(title)
        .setView(NestedScrollView(context).apply { addView(grid) })
        .setNegativeButton(R.string.cancel, null)
        .show()
        .apply {
            // 테마의 기본 단추 색이 흰색이라 밝은 바탕에서 보이지 않는다.
            getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(context.getColor(R.color.high_emphasis))
        }
}
