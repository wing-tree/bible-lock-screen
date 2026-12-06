package com.duke.orca.android.kotlin.biblelockscreen.settings.viewmodels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.duke.orca.android.kotlin.biblelockscreen.datastore.DataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class FontSettingsBottomSheetDialogViewModel(application: Application)
    : AndroidViewModel(application) {
    fun putSize(size: Float) {
        viewModelScope.launch(Dispatchers.IO) {
            DataStore.Font.Bible.putSize(getApplication(), size)
        }
    }

    // 행간은 끄는 동안 칸마다 들어온다. 저장을 동시에 띄우면 늦게 끝난 앞 칸 값이 마지막 값을 덮으므로,
    // 한 줄로 차례대로 저장하고 밀린 값은 마지막 것만 남긴다.
    private val lineSpacing = MutableStateFlow<Float?>(null)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            lineSpacing.filterNotNull().conflate().collect {
                DataStore.Font.Bible.putLineSpacing(getApplication(), it)
            }
        }
    }

    fun putLineSpacing(lineSpacing: Float) {
        this.lineSpacing.value = lineSpacing
    }

    fun putTextAlignment(textAlignment: Int) = runBlocking {
        DataStore.Font.Bible.putTextAlignment(getApplication(), textAlignment)
    }
}