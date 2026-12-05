package com.duke.orca.android.kotlin.biblelockscreen.splash.view

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.content.Intent
import android.os.Bundle
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.duke.orca.android.kotlin.biblelockscreen.R
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.Duration
import com.duke.orca.android.kotlin.biblelockscreen.application.fadeIn
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.EXTRA_CHECK_PERMISSIONS
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.EXTRA_SIMPLE_NAME
import com.duke.orca.android.kotlin.biblelockscreen.base.views.FragmentContainerActivity
import com.duke.orca.android.kotlin.biblelockscreen.bible.views.ChapterPagerFragment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@SuppressLint("CustomSplashScreen")
class SplashActivity: AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        val customAnimation = ActivityOptions.makeCustomAnimation(
            this,
            android.R.anim.fade_in,
            android.R.anim.fade_out
        )

        lifecycleScope.launch(Dispatchers.Main) {
            delay(Duration.Delay.START_ACTIVITY)
            startActivity(customAnimation.toBundle())
        }
    }

    private fun startActivity(options: Bundle) {
        findViewById<ImageView>(R.id.image_view)?.let {
            it.fadeIn(Duration.Animation.FADE_IN) {
                startActivity(bibleIntent(), options)
                finish()
            }
        } ?: let {
            startActivity(bibleIntent(), options)
            finish()
        }
    }

    // 앱 아이콘으로 열면 잠금화면이 아니라 성경 읽기 화면을 연다. 잠금화면 권한은 그 위에서 창으로 묻는다.
    private fun bibleIntent() = Intent(this, FragmentContainerActivity::class.java)
        .putExtra(EXTRA_SIMPLE_NAME, ChapterPagerFragment::class.java.simpleName)
        .putExtra(EXTRA_CHECK_PERMISSIONS, true)
}