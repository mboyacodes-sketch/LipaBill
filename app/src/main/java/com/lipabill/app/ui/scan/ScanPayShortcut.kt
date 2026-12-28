package com.lipabill.app.ui.scan

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.lipabill.app.MainActivity
import com.lipabill.app.R
import com.lipabill.app.metrics.AppLog

/**
 * Long-press the launcher icon → "Scan to Pay". Dynamic, so it only exists where
 * Scan to Pay does (Kenya with M-Pesa on), the same gate as the Home scan button.
 */
object ScanPayShortcut {
    private const val ID = "scan_to_pay"
    private const val TAG = "LipaBill.ScanShortcut"

    /** The "Scan to Pay" entry in Android's share sheet, for QR images. */
    const val SHARE_TARGET = "com.lipabill.app.ScanShareTarget"

    fun sync(context: Context, available: Boolean) {
        syncShareTarget(context, available)
        runCatching {
            if (!available) {
                ShortcutManagerCompat.removeDynamicShortcuts(context, listOf(ID))
                return
            }
            val intent = Intent(context, MainActivity::class.java)
                .setAction(Intent.ACTION_VIEW)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_OPEN_SCAN_PAY, true)
                .putExtra(
                    com.lipabill.app.notify.NavOpenAuth.EXTRA_TOKEN,
                    com.lipabill.app.notify.NavOpenAuth.token(context)
                )
            val shortcut = ShortcutInfoCompat.Builder(context, ID)
                .setShortLabel(context.getString(R.string.shortcut_scan_pay_short))
                .setLongLabel(context.getString(R.string.shortcut_scan_pay_long))
                .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_scan))
                .setIntent(intent)
                .build()
            ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
        }.onFailure { AppLog.w(TAG, "shortcut_sync_failed", it) }
    }

    private fun syncShareTarget(context: Context, available: Boolean) {
        runCatching {
            val component = ComponentName(context.packageName, SHARE_TARGET)
            val want = if (available) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            val pm = context.packageManager
            if (pm.getComponentEnabledSetting(component) != want) {
                pm.setComponentEnabledSetting(component, want, PackageManager.DONT_KILL_APP)
            }
        }.onFailure { AppLog.w(TAG, "share_target_sync_failed", it) }
    }

    /** True when [intent] came through the "Scan to Pay" share entry. */
    fun isScanShare(intent: Intent?): Boolean =
        intent?.action == Intent.ACTION_SEND && intent.component?.className == SHARE_TARGET
}
