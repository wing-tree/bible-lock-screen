package com.duke.orca.android.kotlin.biblelockscreen.base.views

import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.annotation.CallSuper
import androidx.core.content.IntentCompat
import com.duke.orca.android.kotlin.biblelockscreen.R
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.EXTRA_CHECK_PERMISSIONS
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.EXTRA_CONTENT
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.EXTRA_SIMPLE_NAME
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.Application
import com.duke.orca.android.kotlin.biblelockscreen.application.constants.EXTRA_RECREATE
import com.duke.orca.android.kotlin.biblelockscreen.application.notNull
import com.duke.orca.android.kotlin.biblelockscreen.base.viewmodels.FragmentContainerViewModel
import com.duke.orca.android.kotlin.biblelockscreen.bible.models.datamodels.Content
import com.duke.orca.android.kotlin.biblelockscreen.bible.views.SearchFragment
import com.duke.orca.android.kotlin.biblelockscreen.bible.views.ChapterPagerFragment
import com.duke.orca.android.kotlin.biblelockscreen.bible.views.FavoritesFragment
import com.duke.orca.android.kotlin.biblelockscreen.bible.views.HighlightsFragment
import com.duke.orca.android.kotlin.biblelockscreen.permission.LockScreenPermissions
import com.duke.orca.android.kotlin.biblelockscreen.permission.model.Permission
import com.duke.orca.android.kotlin.biblelockscreen.permission.view.PermissionRationaleDialogFragment
import com.duke.orca.android.kotlin.biblelockscreen.settings.views.FontSettingsFragment
import com.duke.orca.android.kotlin.biblelockscreen.settings.views.LockScreenSettingsFragment
import com.duke.orca.android.kotlin.biblelockscreen.settings.views.SettingsFragment
import com.duke.orca.android.kotlin.biblelockscreen.store.StoreFragment
import com.duke.orca.android.kotlin.biblelockscreen.plan.ReadingPlanFragment
import dagger.hilt.android.AndroidEntryPoint
import io.reactivex.rxjava3.disposables.CompositeDisposable

@AndroidEntryPoint
class FragmentContainerActivity : BaseLockScreenActivity(),
    PermissionRationaleDialogFragment.OnPermissionAllowClickListener {
    private val viewModel by viewModels<FragmentContainerViewModel>()

    // 앱 아이콘으로 열었을 때(EXTRA_CHECK_PERMISSIONS) 잠금화면 권한을 묻는다.
    private val lockScreenPermissions = LockScreenPermissions(this)
    private val compositeDisposable = CompositeDisposable()

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_fragment_container)

        if (savedInstanceState.notNull) {
            val recreate = savedInstanceState?.getBoolean(Key.RECREATE)
            val intent = Intent().putExtra(EXTRA_RECREATE, recreate)

            setResult(RESULT_OK, intent)

            return
        }

        compositeDisposable.add(
            viewModel.activityResult.subscribe {
                setResult(it.resultCode, it.data)
            }
        )

        intent?.getStringExtra(EXTRA_SIMPLE_NAME)?.let {
            if (it.isBlank()) {
                finish()
            } else {
                replaceFragment(it)
            }
        } ?: finish()

        if (intent?.getBooleanExtra(EXTRA_CHECK_PERMISSIONS, false) == true) {
            lockScreenPermissions.check()
        }
    }

    override fun onResume() {
        super.onResume()
        lockScreenPermissions.onResume()
    }

    // 이 화면은 하나만 둔다(singleTask). 앱 아이콘으로 연 성경 화면이 떠 있는데 다른 곳(옛 Android 의 잠금화면 등)에서
    // 다시 열면 새로 만들지 않고 여기로 오므로, 요청한 화면을 위에 띄운다. 뒤로 가면 보던 화면으로 돌아간다.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)

        val simpleName = intent.getStringExtra(EXTRA_SIMPLE_NAME)?.takeIf { it.isNotBlank() } ?: return
        val fragment = createFragment(simpleName, intent) ?: return

        setIntent(intent)

        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container_view, fragment, fragment.tag)
            .addToBackStack(null)
            .commit()
    }

    override fun onPermissionAllowClick(permission: Permission) {
        lockScreenPermissions.onAllowClick()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(Key.RECREATE, true)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        compositeDisposable.dispose()
        super.onDestroy()
    }

    @CallSuper
    override fun finish() {
        super.finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(R.anim.z_adjustment_bottom, R.anim.slide_out_right)
    }

    private fun replaceFragment(simpleName: String) {
        val fragment = createFragment(simpleName, intent) ?: run {
            finish()
            return
        }

        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container_view, fragment, fragment.tag)
            .commit()
    }

    private fun createFragment(simpleName: String, intent: Intent?) = when (simpleName) {
        SearchFragment::class.java.simpleName -> SearchFragment()
        ChapterPagerFragment::class.java.simpleName -> intent?.let {
            IntentCompat.getParcelableExtra(it, EXTRA_CONTENT, Content::class.java)
        }?.let { ChapterPagerFragment.newInstance(it) } ?: ChapterPagerFragment().apply {
            // 앱 아이콘으로 연 성경 화면은 뒤로 가기 대신 메뉴를 둔다.
            if (intent?.getBooleanExtra(EXTRA_CHECK_PERMISSIONS, false) == true) {
                arguments = Bundle().apply { putBoolean(ChapterPagerFragment.ARG_MENU, true) }
            }
        }
        FavoritesFragment::class.java.simpleName -> FavoritesFragment()
        FontSettingsFragment::class.java.simpleName -> FontSettingsFragment()
        HighlightsFragment::class.java.simpleName -> HighlightsFragment()
        ReadingPlanFragment::class.java.simpleName -> ReadingPlanFragment()
        LockScreenSettingsFragment::class.java.simpleName -> LockScreenSettingsFragment()
        SettingsFragment::class.java.simpleName -> SettingsFragment()
        StoreFragment::class.java.simpleName -> StoreFragment.newInstance(intent?.getStringExtra(StoreFragment.EXTRA_SOURCE))
        else -> null
    }

    companion object {
        private const val PACKAGE_NAME = "${Application.PACKAGE_NAME}.base.views"

        object Key {
            private const val OBJECT_NAME = "Key"
            const val RECREATE = "$PACKAGE_NAME.$OBJECT_NAME.RECREATE"
        }
    }
}