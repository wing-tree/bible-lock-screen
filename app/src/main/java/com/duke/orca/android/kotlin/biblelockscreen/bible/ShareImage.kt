package com.duke.orca.android.kotlin.biblelockscreen.bible

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.annotation.StringRes
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toDrawable
import com.duke.orca.android.kotlin.biblelockscreen.R
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.datamodels.Content
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.datamodels.Translation
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.entries.Bible
import com.duke.orca.android.kotlin.biblelockscreen.datastore.DataStore
import com.duke.orca.android.kotlin.biblelockscreen.store.Billing
import com.duke.orca.android.kotlin.biblelockscreen.store.StoreFragment
import com.duke.orca.android.kotlin.biblelockscreen.store.Thumbnail
import com.duke.orca.android.kotlin.biblelockscreen.store.showThumbnailPicker
import java.io.File

// 구절을 앱 아이콘과 같은 남색 카드 이미지로 만들어 공유한다(프리미엄은 다른 디자인도).
private const val WIDTH = 1080
private const val HEIGHT = 1350
private const val PADDING = 120f
private const val MAX_TEXT_SIZE = 64f
private const val MIN_TEXT_SIZE = 30f

// 고르는 창의 미리보기는 줄여서 그린다(여섯 장을 한꺼번에 그리므로).
private const val THUMBNAIL_SCALE = 0.3f

// 공유 카드 디자인. 이름은 저장되므로 바꾸지 않는다.
enum class ShareStyle(
    @StringRes val nameResId: Int,
    val isFree: Boolean,
    val top: Int,
    val bottom: Int,
    val text: Int,
    val accent: Int,
    val isFramed: Boolean = false
) {
    NAVY(R.string.share_style_navy, true, 0xFF10284A.toInt(), 0xFF225692.toInt(), 0xFFFFFFFF.toInt(), 0xFFE3C77A.toInt()),
    PAPER(R.string.share_style_paper, false, 0xFFFBF5E6.toInt(), 0xFFEFE2C6.toInt(), 0xFF3B2F22.toInt(), 0xFF8A5A2B.toInt(), true),
    NIGHT(R.string.share_style_night, false, 0xFF0B0B0E.toInt(), 0xFF1B1C24.toInt(), 0xFFF4F0E6.toInt(), 0xFFD9B65C.toInt(), true),
    DAWN(R.string.share_style_dawn, false, 0xFF3A2C5A.toInt(), 0xFFA85C58.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFDFA8.toInt()),
    OLIVE(R.string.share_style_olive, false, 0xFF1E3A2B.toInt(), 0xFF47643F.toInt(), 0xFFFFFFFF.toInt(), 0xFFEADFA0.toInt(), true),
    LINEN(R.string.share_style_linen, false, 0xFFFFFFFF.toInt(), 0xFFEEF1F5.toInt(), 0xFF22304A.toInt(), 0xFF2E5E98.toInt());

    val isLocked: Boolean
        get() = isFree.not() && Billing.isPremium.value.not()
}

// 디자인을 고르고 공유한다. 잠긴 디자인을 고르면 프리미엄 화면을 연다.
fun shareAsImage(context: Context, bible: Bible, content: Content) {
    val selected = ShareStyle.entries.find { it.name == DataStore.Premium.getShareStyle(context) }
        ?.takeIf { it.isLocked.not() } ?: ShareStyle.NAVY

    showThumbnailPicker(context, context.getString(R.string.share_as_image), "$WIDTH:$HEIGHT", ShareStyle.entries.map { style ->
        Thumbnail(
            name = context.getString(style.nameResId),
            drawable = drawVerse(context, bible, content, style, THUMBNAIL_SCALE).toDrawable(context.resources),
            isLocked = style.isLocked,
            isSelected = style == selected
        ) {
            if (style.isLocked) {
                StoreFragment.open(context, StoreFragment.Source.SHARE)
            } else {
                DataStore.Premium.putShareStyle(context, style.name)
                share(context, bible, content, style)
            }
        }
    })
}

private fun share(context: Context, bible: Bible, content: Content, style: ShareStyle) {
    val file = File(context.cacheDir, "shared").run {
        mkdirs()
        File(this, "verse.png")
    }

    file.outputStream().use {
        drawVerse(context, bible, content, style).compress(Bitmap.CompressFormat.PNG, 100, it)
    }

    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    Intent.createChooser(intent, context.getString(R.string.share_as_image)).apply {
        addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        context.startActivity(this)
    }
}

private fun drawVerse(context: Context, bible: Bible, content: Content, style: ShareStyle, scale: Float = 1f): Bitmap {
    val bitmap = Bitmap.createBitmap((WIDTH * scale).toInt(), (HEIGHT * scale).toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap).apply { scale(scale, scale) }
    // 앱 글꼴로 다 그리지 못하는 번역본은 시스템 세리프로 그린다.
    val bodyTypeface = Translation.bodyTypeface(DataStore.Translation.getFileName(context))
    val typeface = bodyTypeface ?: ResourcesCompat.getFont(context, R.font.nanum_myeongjo_regular)
    val boldTypeface = bodyTypeface?.let { Typeface.create(it, Typeface.BOLD) }
        ?: ResourcesCompat.getFont(context, R.font.nanum_myeongjo_bold)

    Paint().apply {
        shader = LinearGradient(0f, 0f, 0f, HEIGHT.toFloat(), style.top, style.bottom, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), this)
    }

    if (style.isFramed) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = style.accent
            this.style = Paint.Style.STROKE
            strokeWidth = 3f
            canvas.drawRect(48f, 48f, WIDTH - 48f, HEIGHT - 48f, this)
            strokeWidth = 1.5f
            canvas.drawRect(60f, 60f, WIDTH - 60f, HEIGHT - 60f, this)
        }
    }

    val textWidth = (WIDTH - PADDING * 2).toInt()
    val footerTop = HEIGHT - PADDING
    val maxTextHeight = footerTop - PADDING * 2 - 260

    // 구절이 길면 글자를 줄여 카드 안에 맞춘다.
    val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = style.text
        this.typeface = typeface
        Translation.textLocale(DataStore.Translation.getFileName(context))?.let { textLocale = it }
    }
    var textSize = MAX_TEXT_SIZE
    var layout: StaticLayout

    while (true) {
        textPaint.textSize = textSize
        layout = staticLayout(content.word.hyphenated(bodyTypeface == null), textPaint, textWidth, 1.5f)

        if (layout.height <= maxTextHeight || textSize <= MIN_TEXT_SIZE) break

        textSize -= 2f
    }

    val referencePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = style.accent
        this.typeface = boldTypeface
        this.textSize = 40f
    }
    val reference = staticLayout(
        "${bible.name(content.book)}  ${content.chapter} : ${content.verse}",
        referencePaint,
        textWidth,
        1f
    )

    val ornament = 72f
    val gap = 48f
    val blockHeight = ornament + gap + layout.height + gap + reference.height
    var top = PADDING + (footerTop - PADDING - blockHeight) / 2

    Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = style.accent
        strokeWidth = 3f
        canvas.drawLine(WIDTH / 2f, top, WIDTH / 2f, top + ornament, this)
        canvas.drawLine(WIDTH / 2f - 22f, top + 22f, WIDTH / 2f + 22f, top + 22f, this)
    }

    top += ornament + gap
    canvas.save()
    canvas.translate(PADDING, top)
    layout.draw(canvas)
    canvas.restore()

    top += layout.height + gap
    canvas.save()
    canvas.translate(PADDING, top)
    reference.draw(canvas)
    canvas.restore()

    TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ColorUtils.setAlphaComponent(style.text, 0x99)
        this.typeface = typeface
        this.textSize = 30f
        textAlign = Paint.Align.CENTER
        canvas.drawText(context.getString(R.string.app_name), WIDTH / 2f, footerTop, this)
    }

    return bitmap
}

private fun staticLayout(text: CharSequence, paint: TextPaint, width: Int, spacing: Float): StaticLayout {
    return StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
        .setAlignment(Layout.Alignment.ALIGN_CENTER)
        .setLineSpacing(0f, spacing)
        .build()
}
