package com.duke.orca.android.kotlin.biblelockscreen.permission

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.duke.orca.android.kotlin.biblelockscreen.R
import com.duke.orca.android.kotlin.biblelockscreen.datastore.DataStore
import com.duke.orca.android.kotlin.biblelockscreen.extension.checkPermission
import com.duke.orca.android.kotlin.biblelockscreen.lockscreen.service.LockScreenService
import com.duke.orca.android.kotlin.biblelockscreen.permission.view.PermissionRationaleDialogFragment

// 앱 아이콘으로 성경 읽기 화면을 열었을 때 잠금화면에 필요한 권한(알림·다른 앱 위에 표시)을 묻는다.
// 먼저 안내 창을 띄우고, 허용을 누르면 알림 권한 → 다른 앱 위에 표시 설정 순서로 받는다. 나중에를 누르면 이번 실행에선 다시 묻지 않는다.
// 액티비티가 만들어질 때(STARTED 전) 생성해야 한다(registerForActivityResult).
class LockScreenPermissions(private val activity: AppCompatActivity) {
    private val notificationLauncher = activity.registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        // 알림을 거절해도 잠금화면은 뜨므로, 이어서 다른 앱 위에 표시를 받는다.
        requestOverlay()
    }

    // 설정 화면에서 돌아오면 onResume 에서 서비스를 켠다.
    private var awaitingSettings = false

    private val isNotificationGranted: Boolean
        get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                activity.checkPermission(Manifest.permission.POST_NOTIFICATIONS)

    // 권한이 모두 있으면 서비스를 켜고, 모자라면 안내 창을 띄운다. 잠금화면을 끈 사용자에겐 묻지 않는다.
    fun check() {
        if (DataStore.LockScreen.getShowOnLockScreen(activity).not()) return

        if (PermissionRationaleDialogFragment.permissionsGranted(activity) && isNotificationGranted) {
            LockScreenService.start(activity.applicationContext)
            return
        }

        if (isAsked) return

        isAsked = true

        PermissionRationaleDialogFragment().also {
            it.show(activity.supportFragmentManager, it.tag)
        }
    }

    fun onResume() {
        if (awaitingSettings && PermissionRationaleDialogFragment.permissionsGranted(activity)) {
            awaitingSettings = false
            LockScreenService.start(activity.applicationContext)
        }
    }

    // 안내 창에서 허용을 눌렀을 때.
    fun onAllowClick() {
        if (isNotificationGranted) {
            requestOverlay()
        } else {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun requestOverlay() {
        if (Settings.canDrawOverlays(activity)) {
            LockScreenService.start(activity.applicationContext)
            return
        }

        awaitingSettings = true

        val uri = Uri.fromParts("package", activity.packageName, null)

        activity.startActivity(
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, uri).addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY)
        )
        @Suppress("DEPRECATION")
        activity.overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right)
    }

    companion object {
        // 앱을 켤 때마다 한 번만 묻는다.
        private var isAsked = false
    }
}
