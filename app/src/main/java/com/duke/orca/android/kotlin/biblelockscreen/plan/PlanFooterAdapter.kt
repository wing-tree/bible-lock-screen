package com.duke.orca.android.kotlin.biblelockscreen.plan

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.duke.orca.android.kotlin.biblelockscreen.R
import com.duke.orca.android.kotlin.biblelockscreen.databinding.ItemPlanFooterBinding

// 장 끝 "읽음 완료" 버튼 하나. 읽기 계획에 든 장일 때만 구절 목록 뒤에 붙는다(ConcatAdapter).
// 읽은 장이면 테두리 버튼 "✓ 읽음"으로 바뀌고, 누르면 읽음을 거둔다.
class PlanFooterAdapter(private val onClick: (isRead: Boolean) -> Unit) : RecyclerView.Adapter<PlanFooterAdapter.ViewHolder>() {
    class ViewHolder(val binding: ItemPlanFooterBinding) : RecyclerView.ViewHolder(binding.root)

    private var isShown = false
    private var isRead = false

    fun update(isShown: Boolean, isRead: Boolean) {
        val wasShown = this.isShown

        this.isShown = isShown
        this.isRead = isRead

        when {
            wasShown && isShown -> notifyItemChanged(0)
            isShown -> notifyItemInserted(0)
            wasShown -> notifyItemRemoved(0)
        }
    }

    override fun getItemCount() = if (isShown) 1 else 0

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ViewHolder(ItemPlanFooterBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        with(holder.binding.buttonMarkRead) {
            val accent = ContextCompat.getColor(context, R.color.accent_text)

            if (isRead) {
                setText(R.string.plan_marked_read)
                setIconResource(R.drawable.ic_round_check_circle_24)
                backgroundTintList = ColorStateList.valueOf(android.graphics.Color.TRANSPARENT)
                strokeColor = ColorStateList.valueOf(accent)
                strokeWidth = resources.getDimensionPixelSize(R.dimen.height_1dp)
                setTextColor(accent)
                iconTint = ColorStateList.valueOf(accent)
            } else {
                setText(R.string.plan_mark_read)
                icon = null
                backgroundTintList = ColorStateList.valueOf(accent)
                strokeWidth = 0
                setTextColor(ContextCompat.getColor(context, R.color.white))
            }

            setOnClickListener { onClick(isRead) }
        }
    }
}
