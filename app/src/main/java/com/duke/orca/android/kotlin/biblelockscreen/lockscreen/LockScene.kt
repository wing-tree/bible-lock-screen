package com.duke.orca.android.kotlin.biblelockscreen.lockscreen

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.Drawable
import androidx.annotation.StringRes
import com.duke.orca.android.kotlin.biblelockscreen.R
import com.duke.orca.android.kotlin.biblelockscreen.datastore.DataStore
import com.duke.orca.android.kotlin.biblelockscreen.store.Billing
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

// 앱이 직접 그리는 잠금화면 배경 그림. 사진 파일이 없어 앱 크기가 늘지 않고 어느 화면 비율에서도 잘리지 않는다.
// 위에 흰 시계와 구절이 놓이므로 모두 어두운 편으로 둔다. 이름은 저장되므로 바꾸지 않는다.
enum class LockScene(
    @StringRes val nameResId: Int,
    val isFree: Boolean,
    private val sky: IntArray,
    private val glow: Glow? = null,
    private val stars: Int = 0,
    private val hills: List<Hill> = emptyList()
) {
    NIGHT(R.string.scene_night, true, intArrayOf(0xFF070B1E.toInt(), 0xFF14224A.toInt(), 0xFF2C4272.toInt()),
        Glow(0.76f, 0.2f, 0.3f, 0x66DCE6FF), 130,
        listOf(Hill(0.8f, 0.05f, 1.3f, 0.4f, 0xFF0E1834.toInt()), Hill(0.88f, 0.04f, 1.9f, 2.1f, 0xFF080E22.toInt()))),
    DAWN(R.string.scene_dawn, true, intArrayOf(0xFF1C2450.toInt(), 0xFF6B4470.toInt(), 0xFFB9705E.toInt()),
        Glow(0.5f, 0.68f, 0.5f, 0x88FFD59A.toInt()), 0,
        listOf(Hill(0.74f, 0.05f, 1.5f, 1.0f, 0xFF4B3158.toInt()), Hill(0.83f, 0.05f, 1.1f, 3.0f, 0xFF2C1E3C.toInt()))),
    GALILEE(R.string.scene_galilee, false, intArrayOf(0xFF0B2236.toInt(), 0xFF1D5468.toInt(), 0xFF3B8288.toInt()),
        Glow(0.3f, 0.5f, 0.4f, 0x55FFF1C9), 0,
        listOf(Hill(0.6f, 0.03f, 1.2f, 0.2f, 0xFF1A4456.toInt()), Hill(0.7f, 0.008f, 5f, 0f, 0xFF15505F.toInt()),
            Hill(0.79f, 0.01f, 4f, 1.5f, 0xFF103F4F.toInt()), Hill(0.89f, 0.012f, 3f, 3f, 0xFF0A2C3A.toInt()))),
    WILDERNESS(R.string.scene_wilderness, false, intArrayOf(0xFF2A1A2E.toInt(), 0xFF7A4234.toInt(), 0xFFAD7143.toInt()),
        Glow(0.72f, 0.5f, 0.4f, 0x77FFDFA0), 0,
        listOf(Hill(0.67f, 0.06f, 0.9f, 2.4f, 0xFF7B4A34.toInt()), Hill(0.77f, 0.05f, 1.2f, 0.6f, 0xFF5A3229.toInt()),
            Hill(0.87f, 0.04f, 0.8f, 3.6f, 0xFF38201F.toInt()))),
    OLIVE(R.string.scene_olive, false, intArrayOf(0xFF14251F.toInt(), 0xFF2F4F3B.toInt(), 0xFF647A4B.toInt()),
        Glow(0.24f, 0.3f, 0.45f, 0x55F5EBB0), 0,
        listOf(Hill(0.66f, 0.05f, 1.6f, 1.8f, 0xFF36533A.toInt()), Hill(0.76f, 0.05f, 1.2f, 4f, 0xFF233D2C.toInt()),
            Hill(0.87f, 0.04f, 1.7f, 0.5f, 0xFF14271D.toInt()))),
    AURORA(R.string.scene_aurora, false, intArrayOf(0xFF060F1F.toInt(), 0xFF0F4A50.toInt(), 0xFF163550.toInt()),
        Glow(0.58f, 0.38f, 0.6f, 0x6652E0B0), 110,
        listOf(Hill(0.8f, 0.07f, 2.1f, 0.9f, 0xFF0A2030.toInt()), Hill(0.89f, 0.04f, 1.4f, 2.8f, 0xFF05121D.toInt()))),
    CANDLE(R.string.scene_candle, false, intArrayOf(0xFF0E0906.toInt(), 0xFF2E1A0E.toInt(), 0xFF5B3014.toInt()),
        Glow(0.5f, 0.82f, 0.75f, 0x99FFB35C.toInt())),
    ROYAL(R.string.scene_royal, false, intArrayOf(0xFF170C2B.toInt(), 0xFF3B2060.toInt(), 0xFF63407F.toInt()),
        Glow(0.5f, 0.22f, 0.55f, 0x55F0CF8A), 50,
        listOf(Hill(0.86f, 0.03f, 1.1f, 1.2f, 0xFF1D1036.toInt())));

    // 자리와 크기는 모두 화면에 대한 비율.
    private class Glow(val x: Float, val y: Float, val radius: Float, val color: Int)
    private class Hill(val base: Float, val height: Float, val waves: Float, val phase: Float, val color: Int)

    val isLocked: Boolean
        get() = isFree.not() && Billing.isPremium.value.not()

    fun drawable(): Drawable = SceneDrawable()

    private inner class SceneDrawable : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val skyPaint = Paint(Paint.DITHER_FLAG)
        private val glowPaint = Paint(Paint.DITHER_FLAG)
        private var paths = emptyList<Pair<Path, Int>>()

        override fun onBoundsChange(bounds: android.graphics.Rect) {
            val width = bounds.width().toFloat()
            val height = bounds.height().toFloat()

            if (width <= 0f || height <= 0f) return

            skyPaint.shader = LinearGradient(0f, 0f, 0f, height, sky, null, Shader.TileMode.CLAMP)
            glow?.let {
                glowPaint.shader = RadialGradient(
                    it.x * width, it.y * height, it.radius * maxOf(width, height * 0.6f),
                    it.color, it.color and 0x00FFFFFF, Shader.TileMode.CLAMP
                )
            }
            paths = hills.map { hill ->
                Path().apply {
                    moveTo(0f, height)

                    for (step in 0..STEPS) {
                        val t = step / STEPS.toFloat()
                        val wave = sin(t * hill.waves * 2 * PI + hill.phase) * 0.7 + sin(t * hill.waves * 5.3 * PI + hill.phase * 2) * 0.3

                        lineTo(t * width, height * (hill.base - hill.height * wave.toFloat()))
                    }

                    lineTo(width, height)
                    close()
                } to hill.color
            }
        }

        override fun draw(canvas: Canvas) {
            val bounds = bounds

            if (bounds.isEmpty) return

            canvas.save()
            canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
            canvas.drawRect(0f, 0f, bounds.width().toFloat(), bounds.height().toFloat(), skyPaint)

            // 씨앗을 고정해 늘 같은 자리에 별이 뜬다.
            val random = Random(ordinal)
            val unit = bounds.width() / 400f

            repeat(stars) {
                paint.color = ((0x55 + random.nextInt(0xAA)) shl 24) or 0xFFFFFF
                canvas.drawCircle(
                    random.nextFloat() * bounds.width(),
                    random.nextFloat() * bounds.height() * 0.72f,
                    unit * (0.4f + random.nextFloat() * 0.9f),
                    paint
                )
            }

            if (glow != null) canvas.drawRect(0f, 0f, bounds.width().toFloat(), bounds.height().toFloat(), glowPaint)

            paths.forEach { (path, color) ->
                paint.color = color
                canvas.drawPath(path, paint)
            }

            canvas.restore()
        }

        override fun setAlpha(alpha: Int) = Unit

        override fun setColorFilter(colorFilter: ColorFilter?) = Unit

        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.OPAQUE
    }

    companion object {
        private const val STEPS = 80

        // 지금 고른 그림. 고르지 않았거나 프리미엄이 끝나 쓸 수 없으면 null.
        fun current(context: Context): LockScene? {
            val name = DataStore.Premium.getScene(context)

            return entries.find { it.name == name }?.takeIf { it.isLocked.not() }
        }
    }
}
