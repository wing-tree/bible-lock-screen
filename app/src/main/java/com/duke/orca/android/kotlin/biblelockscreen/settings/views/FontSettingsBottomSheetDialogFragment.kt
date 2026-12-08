package com.duke.orca.android.kotlin.biblelockscreen.settings.views

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.viewModels
import com.duke.orca.android.kotlin.biblelockscreen.R
import com.duke.orca.android.kotlin.biblelockscreen.databinding.FragmentFontSettingsBottomSheetDialogBinding
import com.duke.orca.android.kotlin.biblelockscreen.datastore.DataStore
import com.duke.orca.android.kotlin.biblelockscreen.settings.viewmodels.FontSettingsBottomSheetDialogViewModel
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.slider.Slider
import java.util.Locale
import kotlin.math.roundToInt

class FontSettingsBottomSheetDialogFragment : BottomSheetDialogFragment() {
    private var _viewBinding: FragmentFontSettingsBottomSheetDialogBinding? = null
    val viewBinding: FragmentFontSettingsBottomSheetDialogBinding
        get() = _viewBinding!!

    private val viewModel by viewModels<FontSettingsBottomSheetDialogViewModel>()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _viewBinding = FragmentFontSettingsBottomSheetDialogBinding.inflate(inflater, container, false)

        initData()
        bind()

        return viewBinding.root
    }

    override fun onDestroyView() {
        _viewBinding = null
        super.onDestroyView()
    }

    private fun initData() {
        val font = DataStore.Font.Bible.getSize(requireContext())
            .coerceIn(DataStore.Font.MIN_SIZE, DataStore.Font.MAX_SIZE)
        val textAlignment = DataStore.Font.Bible.getTextAlignment(requireContext())

        with(viewBinding) {
            val text = String.format("%.0f", font)
            val resId = when(textAlignment) {
                DataStore.Font.TextAlignment.LEFT -> R.drawable.ic_round_format_align_left_24
                DataStore.Font.TextAlignment.CENTER -> R.drawable.ic_round_format_align_center_24
                DataStore.Font.TextAlignment.RIGHT -> R.drawable.ic_round_format_align_right_24
                else -> R.drawable.ic_round_format_align_left_24
            }

            textViewFontSizeSummary.text = text
            slider.value = font

            // 저장된 값을 슬라이더 칸에 맞춘다(범위 밖이거나 칸 사이 값이면 가장 가까운 칸).
            val lineSpacing = snapLineSpacing(DataStore.Font.Bible.getLineSpacing(requireContext()))

            textViewLineSpacingSummary.text = formatLineSpacing(lineSpacing)
            sliderLineSpacing.value = lineSpacing
            imageViewTextAlignment.setImageResource(resId)

            val id = when(textAlignment) {
                DataStore.Font.TextAlignment.LEFT -> R.id.material_button_align_left
                DataStore.Font.TextAlignment.CENTER -> R.id.material_button_align_center
                DataStore.Font.TextAlignment.RIGHT -> R.id.material_button_align_right
                else -> R.id.material_button_align_left
            }

            materialButtonToggleGroup.check(id)
        }
    }

    private fun bind() {
        viewBinding.slider.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                val text = String.format("%.0f", value)

                viewBinding.textViewFontSizeSummary.text = text
            }
        }

        viewBinding.slider.addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
            override fun onStartTrackingTouch(slider: Slider) {
            }

            override fun onStopTrackingTouch(slider: Slider) {
                viewModel.putSize(slider.value)
            }
        })

        // 행간은 칸을 옮길 때마다 바로 저장해, 뒤의 본문이 움직이는 걸 보며 고르게 한다.
        viewBinding.sliderLineSpacing.setLabelFormatter { formatLineSpacing(it) }
        viewBinding.sliderLineSpacing.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                viewBinding.textViewLineSpacingSummary.text = formatLineSpacing(value)
                viewModel.putLineSpacing(value)
            }
        }

        // 버튼을 바꾸면 해제된 버튼도 알려 온다. 해제가 나중에 오면 이전 정렬로 덮어써지므로 고른 버튼만 저장한다.
        viewBinding.materialButtonToggleGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked.not()) return@addOnButtonCheckedListener

            val imageView = viewBinding.imageViewTextAlignment
            val textAlignment = when(checkedId) {
                R.id.material_button_align_left -> {
                    imageView.setImageResource(R.drawable.ic_round_format_align_left_24)
                    DataStore.Font.TextAlignment.LEFT
                }
                R.id.material_button_align_center -> {
                    imageView.setImageResource(R.drawable.ic_round_format_align_center_24)
                    DataStore.Font.TextAlignment.CENTER
                }
                R.id.material_button_align_right -> {
                    imageView.setImageResource(R.drawable.ic_round_format_align_right_24)
                    DataStore.Font.TextAlignment.RIGHT
                }
                else -> {
                    DataStore.Font.TextAlignment.LEFT
                }
            }

            viewModel.putTextAlignment(textAlignment)
        }
    }

    private fun snapLineSpacing(value: Float): Float {
        val steps = ((value - DataStore.Font.MIN_LINE_SPACING) / DataStore.Font.LINE_SPACING_STEP).roundToInt()
        val max = ((DataStore.Font.MAX_LINE_SPACING - DataStore.Font.MIN_LINE_SPACING) / DataStore.Font.LINE_SPACING_STEP).roundToInt()

        // 0.05 를 여러 번 더한 float 오차를 소수 둘째 자리에서 끊는다(슬라이더는 칸에 딱 맞는 값만 받는다).
        return ((DataStore.Font.MIN_LINE_SPACING + steps.coerceIn(0, max) * DataStore.Font.LINE_SPACING_STEP) * 100).roundToInt() / 100f
    }

    private fun formatLineSpacing(value: Float) = String.format(Locale.US, "%.2f", value)
}
