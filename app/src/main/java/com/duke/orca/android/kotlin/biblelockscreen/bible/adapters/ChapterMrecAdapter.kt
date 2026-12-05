package com.duke.orca.android.kotlin.biblelockscreen.bible.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.duke.orca.android.kotlin.biblelockscreen.ad.ChapterMrec
import com.duke.orca.android.kotlin.biblelockscreen.databinding.ItemChapterMrecBinding

// 장 끝 광고 자리 하나. isShown 일 때만 목록 끝에 붙는다(ConcatAdapter 로 구절 목록 뒤에 둔다).
class ChapterMrecAdapter : RecyclerView.Adapter<ChapterMrecAdapter.ViewHolder>() {
    class ViewHolder(val binding: ItemChapterMrecBinding) : RecyclerView.ViewHolder(binding.root)

    var isShown = false
        set(value) {
            if (field == value) return

            field = value

            if (value) notifyItemInserted(0) else notifyItemRemoved(0)
        }

    override fun getItemCount() = if (isShown) 1 else 0

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        ViewHolder(ItemChapterMrecBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ViewHolder, position: Int) = Unit

    override fun onViewAttachedToWindow(holder: ViewHolder) {
        ChapterMrec.attach(holder.binding.frameLayoutMrec)
    }

    override fun onViewDetachedFromWindow(holder: ViewHolder) {
        ChapterMrec.detach(holder.binding.frameLayoutMrec)
    }
}
