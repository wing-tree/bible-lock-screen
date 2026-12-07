package com.duke.orca.android.kotlin.biblelockscreen.bible.views

import android.content.Context
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.duke.orca.android.kotlin.biblelockscreen.R
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.Application
import com.duke.orca.android.kotlin.biblelockscreen.application.hide
import com.duke.orca.android.kotlin.biblelockscreen.application.show
import com.duke.orca.android.kotlin.biblelockscreen.base.LinearLayoutManagerWrapper
import com.duke.orca.android.kotlin.biblelockscreen.base.views.BaseDialogFragment
import com.duke.orca.android.kotlin.biblelockscreen.bible.useTranslationFont
import com.duke.orca.android.kotlin.biblelockscreen.bible.viewmodels.BookSelectionDialogViewModel
import com.duke.orca.android.kotlin.biblelockscreen.databinding.BookSelectionItemBinding
import com.duke.orca.android.kotlin.biblelockscreen.databinding.FragmentBookSelectionDialogBinding
import com.duke.orca.android.kotlin.biblelockscreen.datastore.DataStore
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class BookSelectionDialogFragment : BaseDialogFragment<FragmentBookSelectionDialogBinding>() {
    override val setWindowAnimation: Boolean
        get() = false

    private val viewModel by viewModels<BookSelectionDialogViewModel>()

    override fun inflate(
        inflater: LayoutInflater,
        container: ViewGroup?
    ): FragmentBookSelectionDialogBinding {
        return FragmentBookSelectionDialogBinding.inflate(inflater, container, false)
    }

    interface OnBookSelectedListener {
        fun onBookSelected(dialogFragment: BookSelectionDialogFragment, item: AdapterItem.Book)
    }

    private val list: MutableList<AdapterItem> by lazy {
        val names = viewModel.book.names

        names.mapIndexed { index, text ->
            AdapterItem.Book(text, index)
        }.toMutableList()
    }

    private val indexOfGenesis = 0
    private val indexOfMatthew = 40

    private val oldTestament by lazy { getString(R.string.old_testament) }
    private val newTestament by lazy { getString(R.string.new_testament) }

    private val bookChoiceAdapter by lazy {
        BookSelectionAdapter()
    }

    private var onBookSelectedListener: OnBookSelectedListener? = null

    override fun onAttach(context: Context) {
        super.onAttach(context)

        parentFragment?.let {
            if (it is OnBookSelectedListener) {
                onBookSelectedListener = it
            }
        }

        with(context) {
            if (this is OnBookSelectedListener) {
                onBookSelectedListener = this
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        super.onCreateView(inflater, container, savedInstanceState)
        bind()

        return viewBinding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        lifecycleCallback?.onDialogFragmentViewCreated(TAG)
    }

    override fun onDestroyView() {
        lifecycleCallback?.onDialogFragmentViewDestroyed(TAG)
        super.onDestroyView()
    }

    private fun bind() {
        list.add(indexOfGenesis, AdapterItem.Testament(oldTestament))
        list.add(indexOfMatthew, AdapterItem.Testament(newTestament))

        bookChoiceAdapter.submitList(list)

        // 치는 대로 맞는 책만 남긴다(구약·신약 머리는 뺀다). 비우면 처음 목록으로 돌아간다.
        viewBinding.editTextSearch.doAfterTextChanged { text ->
            val query = text?.toString().orEmpty()

            if (BookSearch.normalize(query).isEmpty()) {
                bookChoiceAdapter.submitList(list)
            } else {
                val names = viewModel.book.names.toList()
                val matches = BookSearch.search(names, query).map { AdapterItem.Book(names[it.index], it.index, it.highlight) }

                bookChoiceAdapter.submitList(matches) {
                    viewBinding.recyclerView.scrollToPosition(0)
                }
            }
        }

        // 완료를 누르면 맨 위 책을 고른다.
        viewBinding.editTextSearch.setOnEditorActionListener { _, actionId, _ ->
            if (actionId != EditorInfo.IME_ACTION_DONE) return@setOnEditorActionListener false

            val first = bookChoiceAdapter.currentList.firstOrNull { it is AdapterItem.Book } as? AdapterItem.Book
                ?: return@setOnEditorActionListener false

            onBookSelectedListener?.onBookSelected(this, first)
            true
        }

        viewBinding.recyclerView.apply {
            adapter = bookChoiceAdapter
            layoutManager = LinearLayoutManagerWrapper(context)
            setHasFixedSize(true)
        }

        arguments?.getInt(Key.POSITION)?.let {
            var position = it

            if (it > indexOfMatthew) {
                ++position
            }

            viewBinding.recyclerView.scrollToPosition(position)
        }
    }

    inner class BookSelectionAdapter : ListAdapter<AdapterItem, BookSelectionAdapter.ViewHolder>(DiffCallback()) {
        private val colorSecondary by lazy { requireContext().getColor(R.color.accent_text) }
        private val colorText by lazy { requireContext().getColor(R.color.text) }
        private val selectedItem = viewModel.book.name(arguments?.getInt(Key.POSITION) ?: 0)

        inner class ViewHolder(private val viewBinding: BookSelectionItemBinding): RecyclerView.ViewHolder(viewBinding.root) {
            fun bind(item: AdapterItem) {
                if (item is AdapterItem.Book) {
                    viewBinding.textViewTestament.hide()
                    viewBinding.textViewBook.show()
                    viewBinding.textViewBook.useTranslationFont(DataStore.Translation.getFileName(viewBinding.root.context))
                    // 검색어에 맞은 글자는 강조색으로 칠한다. 검색 중이 아니면 지금 책을 강조색으로 둔다.
                    val highlight = item.highlight

                    if (highlight != null) {
                        viewBinding.textViewBook.setTextColor(colorText)
                        viewBinding.textViewBook.text = SpannableString(item.text).apply {
                            setSpan(ForegroundColorSpan(colorSecondary), highlight.first, highlight.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                    } else {
                        viewBinding.textViewBook.text = item.text
                        viewBinding.textViewBook.setTextColor(if (selectedItem == item.text) colorSecondary else colorText)
                    }

                    viewBinding.root.setOnClickListener {
                        onBookSelectedListener?.onBookSelected(this@BookSelectionDialogFragment, item)
                    }
                } else {
                    viewBinding.textViewBook.hide()
                    viewBinding.textViewTestament.show()
                    viewBinding.textViewTestament.text = item.text

                    viewBinding.root.setOnClickListener(null)
                }
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            return ViewHolder(BookSelectionItemBinding.inflate(layoutInflater, parent, false))
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            holder.bind(getItem(position))
        }
    }

    sealed class AdapterItem {
        abstract val text: String

        data class Book(
            override val text: String,
            val index: Int,
            // 검색어에 맞은 글자 범위(검색 중이 아니거나 이름 밖에서 맞았으면 null).
            val highlight: IntRange? = null
        ) : AdapterItem() {
            val book: Int
                get() = index.inc()
        }

        data class Testament(
            override val text: String
        ) : AdapterItem()
    }

    class DiffCallback: DiffUtil.ItemCallback<AdapterItem>() {
        override fun areItemsTheSame(oldItem: AdapterItem, newItem: AdapterItem): Boolean {
            return oldItem.text == newItem.text
        }

        override fun areContentsTheSame(oldItem: AdapterItem, newItem: AdapterItem): Boolean {
            return oldItem == newItem
        }
    }

    companion object {
        const val TAG = "BookSelectionDialogFragment"

        private const val PACKAGE_NAME = "${Application.PACKAGE_NAME}.bible.views"

        private object Key {
            const val POSITION = "$PACKAGE_NAME.POSITION"
        }

        fun newInstance(position: Int): BookSelectionDialogFragment {
            return BookSelectionDialogFragment().apply {
                arguments = Bundle().apply {
                    putInt(Key.POSITION, position)
                }
            }
        }
    }
}