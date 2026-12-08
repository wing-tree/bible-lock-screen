package com.duke.orca.android.kotlin.biblelockscreen.bible.adapters

import androidx.fragment.app.Fragment
import androidx.viewpager2.adapter.FragmentStateAdapter
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.VERSE_COUNT
import com.duke.orca.android.kotlin.biblelockscreen.bible.views.VerseFragment

// 기본은 성경 전체(자리 = 구절 id). ids 를 주면 그 구절들만 넘긴다(즐겨찾기만 보기).
// 성경 전체는 끝이 이어진다: 앞뒤에 가짜 칸(맨 앞 = 마지막 구절, 맨 뒤 = 첫 구절)을 두고,
// 가짜 칸에 멈추면 같은 구절의 진짜 칸으로 몰래 옮긴다(wrap).
class VersePagerAdapter(fragment: Fragment) : FragmentStateAdapter(fragment) {
    var ids: IntArray? = null

    private val size: Int
        get() = ids?.size ?: VERSE_COUNT

    val isLooping: Boolean
        get() = ids == null && size > 1

    override fun getItemCount(): Int = if (isLooping) size + 2 else size

    override fun createFragment(position: Int): Fragment {
        return VerseFragment.newInstance(idAt(position))
    }

    // 가짜 칸은 같은 구절이라도 다른 화면이라 id 를 따로 준다(위 32비트에 칸 종류).
    override fun getItemId(position: Int): Long {
        val id = idAt(position).toLong()

        return when {
            isLooping && position == 0 -> HEAD or id
            isLooping && position == itemCount.dec() -> TAIL or id
            else -> id
        }
    }

    override fun containsItem(itemId: Long): Boolean {
        val kind = itemId and KIND

        if (kind != 0L) {
            return isLooping && itemId == getItemId(if (kind == HEAD) 0 else itemCount.dec())
        }

        val id = itemId.toInt()

        return ids?.contains(id) ?: (id in 0 until VERSE_COUNT)
    }

    fun idAt(position: Int): Int {
        val index = if (isLooping) Math.floorMod(position.dec(), size) else position

        return ids?.get(index) ?: index
    }

    // 이 목록에 없는 구절이면 -1.
    fun positionOf(id: Int): Int {
        val index = ids?.indexOf(id) ?: id

        return if (index >= 0 && isLooping) index.inc() else index
    }

    // 가짜 칸이면 옮겨 갈 진짜 칸, 아니면 null.
    fun wrap(position: Int): Int? = when {
        isLooping.not() -> null
        position == 0 -> size
        position == itemCount.dec() -> 1
        else -> null
    }

    companion object {
        private const val HEAD = 1L shl 32
        private const val TAIL = 2L shl 32
        private const val KIND = 3L shl 32
    }
}
