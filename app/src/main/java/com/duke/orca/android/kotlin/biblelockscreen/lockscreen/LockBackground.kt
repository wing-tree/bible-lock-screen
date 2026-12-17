package com.duke.orca.android.kotlin.biblelockscreen.lockscreen

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.view.WindowManager
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.BLANK
import com.duke.orca.android.kotlin.biblelockscreen.datastore.DataStore
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

// 잠금화면 배경 사진. 사용자가 사진 선택기로 고른 사진을 원본 비율 그대로 줄여 앱 안에 저장하고,
// 그릴 때 실제 영역(시스템 바 뒤까지 덮는 창 크기, 폴드는 접고 펼친 화면마다)에 맞춰 가운데를 잘라 그린다.
// 파일이 없으면 기기 배경화면을 그대로 보여 준다. 사진 선택기는 저장소 권한이 필요 없다.
object LockBackground {
    private const val FILE_NAME = "lock_background.jpg"

    private fun file(context: Context) = File(context.filesDir, FILE_NAME)

    fun exists(context: Context) = file(context).exists()

    // 기기 배경화면으로 되돌린다(사진·그림 모두 뗀다).
    fun clear(context: Context) {
        DataStore.Premium.putScene(context, BLANK)
        file(context).delete()
    }

    // IO 스레드에서 부른다. 읽지 못하면 false.
    fun save(context: Context, uri: Uri): Boolean {
        val (width, height) = coverSize(context)
        val source = decode(context, uri, width, height) ?: return false
        // 덮을 크기보다 크면 줄이기만 한다(키우지 않는다).
        val scale = max(width.toFloat() / source.width, height.toFloat() / source.height).coerceAtMost(1f)
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                source,
                (source.width * scale).roundToInt().coerceAtLeast(1),
                (source.height * scale).roundToInt().coerceAtLeast(1),
                true
            )
        } else {
            source
        }
        val tmp = File(context.filesDir, "$FILE_NAME.tmp")

        tmp.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 90, it) }

        return tmp.renameTo(file(context)).also {
            if (it) DataStore.Premium.putScene(context, BLANK)
        }
    }

    // IO 스레드에서 부른다.
    fun load(context: Context): Drawable? {
        LockScene.current(context)?.let { return it.drawable() }

        val file = file(context)

        if (file.exists().not()) return null

        val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }

        return BitmapFactory.decodeFile(file.path, options)?.let { CenterCropDrawable(it) }
    }

    private fun decode(context: Context, uri: Uri, width: Int, height: Int): Bitmap? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // 회전 정보(EXIF)를 반영하고, 화면보다 훨씬 큰 사진은 읽을 때부터 줄인다.
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                val ratio = max(width.toFloat() / info.size.width, height.toFloat() / info.size.height)

                if (ratio < 1f) {
                    decoder.setTargetSize(
                        (info.size.width * ratio).roundToInt().coerceAtLeast(1),
                        (info.size.height * ratio).roundToInt().coerceAtLeast(1)
                    )
                }

                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }

            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }

            var sample = 1

            while (bounds.outWidth / (sample * 2) >= width && bounds.outHeight / (sample * 2) >= height) {
                sample *= 2
            }

            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            }
        }
    } catch (e: Exception) {
        null
    }

    // 저장할 때 덮을 크기(세로). 긴 변은 화면 긴 변, 짧은 변은 그 0.86배(폴드 펼친 화면 비율)라
    // 접은 화면·펼친 화면 어느 쪽에서 잘라 그려도 사진을 키우지 않는다.
    private fun coverSize(context: Context): Pair<Int, Int> {
        val (width, height) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds.let { it.width() to it.height() }
        } else {
            context.resources.displayMetrics.let { it.widthPixels to it.heightPixels }
        }
        val long = maxOf(width, height)

        return max(minOf(width, height), (long * COVER_RATIO).roundToInt()) to long
    }

    private const val COVER_RATIO = 0.86f

    // 그려지는 영역에 맞춰 비트맵 가운데를 잘라 그린다(ImageView 의 centerCrop 과 같다).
    private class CenterCropDrawable(private val bitmap: Bitmap) : Drawable() {
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        private val src = Rect()

        override fun onBoundsChange(bounds: Rect) {
            if (bounds.isEmpty) return

            val scale = max(bounds.width().toFloat() / bitmap.width, bounds.height().toFloat() / bitmap.height)
            val width = (bounds.width() / scale).roundToInt().coerceIn(1, bitmap.width)
            val height = (bounds.height() / scale).roundToInt().coerceIn(1, bitmap.height)
            val left = (bitmap.width - width) / 2
            val top = (bitmap.height - height) / 2

            src.set(left, top, left + width, top + height)
        }

        override fun draw(canvas: Canvas) {
            if (bounds.isEmpty) return

            canvas.drawBitmap(bitmap, src, bounds, paint)
        }

        override fun setAlpha(alpha: Int) {
            paint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            paint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.OPAQUE
    }
}
