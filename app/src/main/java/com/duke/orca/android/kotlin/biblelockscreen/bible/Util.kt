package com.duke.orca.android.kotlin.biblelockscreen.bible

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Context.CLIPBOARD_SERVICE
import android.content.Intent
import android.graphics.Typeface
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.MainThread
import com.duke.orca.android.kotlin.biblelockscreen.R
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.NEWLINE
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.datamodels.Content
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.datamodels.Translation
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.entries.Bible
import java.util.Locale

@MainThread
fun copyToClipboard(context: Context, bible: Bible, content: Content) {
    val clipboard: ClipboardManager? = context.getSystemService(CLIPBOARD_SERVICE) as ClipboardManager?
    val stringBuilder = StringBuilder()

    stringBuilder.append(content.word)
    stringBuilder.append("$NEWLINE$NEWLINE")
    stringBuilder.append("${bible.name(content.book)}  ${content.chapter} : ${content.verse}")

    with(ClipData.newPlainText("label", stringBuilder.toString())) {
        clipboard?.setPrimaryClip(this)
        Toast.makeText(context, context.getString(R.string.copied_to_clipboard), Toast.LENGTH_SHORT).show()
    }
}

fun share(context: Context, bible: Bible, content: Content) {
    val intent = Intent(Intent.ACTION_SEND)
    val stringBuilder = StringBuilder()

    stringBuilder.append(content.word)
    stringBuilder.append("$NEWLINE$NEWLINE")
    stringBuilder.append("${bible.name(content.book)}  ${content.chapter} : ${content.verse}")

    intent.putExtra(Intent.EXTRA_TEXT, stringBuilder.toString())
    intent.type = "text/plain"

    Intent.createChooser(intent, context.getString(R.string.share)).apply {
        addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        context.startActivity(this)
    }
}

// 번역본 언어에 맞춰 그린다. 앱 글꼴로 다 그리지 못하는 언어는 시스템 세리프(굵기는 그대로),
// 일본어·중국어는 한자를 그 나라 글자꼴로 그리게 언어를 정한다.
fun TextView.useTranslationFont(fileName: String) {
    Translation.bodyTypeface(fileName)?.let { typeface = Typeface.create(it, typeface?.style ?: Typeface.NORMAL) }
    textLocale = Translation.textLocale(fileName) ?: Locale.getDefault()
}

// 나눔명조의 '-'(U+002D)는 줄표처럼 길어서, 화면에는 같은 폰트의 하이픈 글자(U+2010)로 바꿔 그린다.
// 시스템 글꼴로 그리는 번역본(Translation.bodyTypeface)은 U+2010 이 없어 넓은 대체 글자가 나오므로 그대로 둔다.
// 복사·공유 글은 원문 그대로 둔다.
fun String.hyphenated(bundledFont: Boolean = true) = if (bundledFont) replace('-', '\u2010') else this
