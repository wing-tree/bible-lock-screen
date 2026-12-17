package com.duke.orca.android.kotlin.biblelockscreen.settings.viewmodels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.duke.orca.android.kotlin.biblelockscreen.application.`is`
import com.duke.orca.android.kotlin.biblelockscreen.application.not
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.datamodels.Translation
import com.duke.orca.android.kotlin.biblelockscreen.datastore.DataStore
import com.duke.orca.android.kotlin.biblelockscreen.store.Billing
import com.duke.orca.android.kotlin.biblelockscreen.store.StoreFragment
import java.util.*

class TranslationSelectionDialogViewModel(application: Application) : AndroidViewModel(application) {
    private val _items = MutableLiveData<List<Translation.Model>>()
    val items: LiveData<List<Translation.Model>>
        get() = _items

    private val _selectedItems = MutableLiveData<List<Translation.Model>>()
    val selectedItems: LiveData<List<Translation.Model>>
        get() = _selectedItems

    val selectedItemCount: Int
        get() = selectedItems.value?.count() ?: 0

    val currentFileName = DataStore.Translation.getFileName(application)
    val currentSubFileName = DataStore.Translation.getSubFileName(application)
    val currentThirdFileName = DataStore.Translation.getThirdFileName(application)

    // 나란히 볼 수 있는 번역본 수.
    val limit = if (Billing.isPremium.value) StoreFragment.PREMIUM_TRANSLATIONS else StoreFragment.FREE_TRANSLATIONS

    init {
        // 언어별로 묶여 보인다(TranslationAdapter). 언어 묶음은 처음 나온 차례대로.
        val items = listOf(
            Translation.FileName.AMERICAN_KING_JAMES_VERSION,
            Translation.FileName.AMERICAN_STANDARD_VERSION,
            Translation.FileName.KING_JAMES_VERSION,
            Translation.FileName.UPDATED_KING_JAMES_VERSION,
            Translation.FileName.KOREAN_REVISED_VERSION,
            Translation.FileName.LOUIS_SEGOND,
            Translation.FileName.LUTHER_BIBLE,
            Translation.FileName.REINA_VALERA,
            Translation.FileName.ALMEIDA,
            Translation.FileName.RIVEDUTA,
            Translation.FileName.STATENVERTALING,
            Translation.FileName.RUSSIAN_SYNODAL,
            Translation.FileName.JAPANESE_KOUGO,
            Translation.FileName.CHINESE_UNION_VERSION,
            Translation.FileName.VIETNAMESE_CADMAN,
            Translation.FileName.ARABIC_VAN_DYCK
        ).map {
            Translation.createFromFileName(it, it in listOf(currentFileName, currentSubFileName, currentThirdFileName))
        }

        val selectedItems = mutableListOf<Translation.Model>()

        items.find { it.fileName.`is`(currentFileName) }?.let {
            selectedItems.add(it)
        }

        items.find { it.fileName.`is`(currentSubFileName) }?.let {
            selectedItems.add(it)
        }

        items.find { it.fileName.`is`(currentThirdFileName) }?.let {
            selectedItems.add(it)
        }

        _items.value = items
        _selectedItems.value = selectedItems
    }

    fun select(item: Translation.Model) {
        val items = items.value?.toMutableList() ?: return
        val selectedItems = selectedItems.value?.toMutableList() ?: mutableListOf()

        if (selectedItemCount >= limit) {
            with(selectedItems.removeAt(0)) {
                val index = items.indexOf(this)

                if (index.not(-1)) {
                    items[index] = Translation.createFromFileName(fileName, false)
                }
            }
        }

        val index = items.indexOf(item)

        if (index.not(-1)) {
            val translation = Translation.createFromFileName(item.fileName, true)

            items[index] = translation
            selectedItems.add(translation)
        }

        _items.value = items
        _selectedItems.value = selectedItems
    }

    fun unselect(item: Translation.Model) {
        val items = items.value?.toMutableList() ?: return
        val selectedItems = selectedItems.value?.toMutableList() ?: mutableListOf()

        if (selectedItems.remove(item)) {
            val index = items.indexOf(item)

            if (index.not(-1)) {
                items[index] = Translation.createFromFileName(item.fileName, false)
            }
        }

        _items.value = items
        _selectedItems.value = selectedItems
    }

    fun swap(from: Int, to: Int) {
        val selectedItems = _selectedItems.value?.toMutableList() ?: return

        Collections.swap(selectedItems, from, to)

        _selectedItems.value = selectedItems
    }
}