package com.duke.orca.android.kotlin.biblelockscreen.devicebootreceiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.duke.orca.android.kotlin.biblelockscreen.dailyverse.DailyVerseNotice
import com.duke.orca.android.kotlin.biblelockscreen.lockscreen.service.LockScreenService
import timber.log.Timber

class DeviceBootReceiver : BroadcastReceiver()  {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        // 기기를 다시 켜면 걸어 둔 알람이 사라진다.
        DailyVerseNotice.schedule(context)

        // 다른 앱 위에 표시 권한이 없으면 백그라운드에서 잠금화면을 띄울 수 없다.
        // Android 15 부터는 강제 종료 뒤 앱을 다시 켜면 이 방송이 몇 초 늦게 한 번 더 온다.
        // 그사이 앱을 나가 있으면 백그라운드라 서비스 시작이 막힌다(크래시 대신 넘기고, 앱을 열 때 MainActivity 가 켠다).
        if (Settings.canDrawOverlays(context)) {
            try {
                LockScreenService.start(context)
            } catch (e: IllegalStateException) {
                Timber.w(e)
            }
        }
    }
}
