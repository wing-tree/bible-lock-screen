package com.duke.orca.android.kotlin.biblelockscreen.lockscreen

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.view.WindowManager
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

// 잠금화면 배경 사진. 사용자가 사진 선택기로 고른 사진을 화면 크기에 맞게 가운데를 잘라 앱 안에 저장한다.
// 파일이 없으면 기기 배경화면을 그대로 보여 준다. 사진 선택기는 저장소 권한이 필요 없다.
object LockBackground {
    private const val FILE_NAME = "lock_background.jpg"

    private fun file(context: Context) = File(context.filesDir, FILE_NAME)

    fun exists(context: Context) = file(context).exists()

    fun clear(context: Context) {
        file(context).delete()
    }

    // IO 스레드에서 부른다. 읽지 못하면 false.
    fun save(context: Context, uri: Uri): Boolean {
        val (width, height) = screenSize(context)
        val source = decode(context, uri, width, height) ?: return false
        val scale = max(width.toFloat() / source.width, height.toFloat() / source.height)
        val scaled = Bitmap.createScaledBitmap(
            source,
            (source.width * scale).roundToInt().coerceAtLeast(width),
            (source.height * scale).roundToInt().coerceAtLeast(height),
            true
        )
        val cropped = Bitmap.createBitmap(
            scaled,
            (scaled.width - width) / 2,
            (scaled.height - height) / 2,
            width,
            height
        )
        val tmp = File(context.filesDir, "$FILE_NAME.tmp")

        tmp.outputStream().use { cropped.compress(Bitmap.CompressFormat.JPEG, 90, it) }

        return tmp.renameTo(file(context))
    }

    // IO 스레드에서 부른다.
    fun load(context: Context): BitmapDrawable? {
        val file = file(context)

        if (file.exists().not()) return null

        return BitmapFactory.decodeFile(file.path)?.let { BitmapDrawable(context.resources, it) }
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

    // 세로 화면 전체 크기(시스템 바 포함). 잠금화면은 세로로 고정이다.
    private fun screenSize(context: Context): Pair<Int, Int> {
        val (width, height) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds.let { it.width() to it.height() }
        } else {
            context.resources.displayMetrics.let { it.widthPixels to it.heightPixels }
        }

        return minOf(width, height) to maxOf(width, height)
    }
}
