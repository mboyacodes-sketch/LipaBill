package com.lipabill.app.ui.scan

import android.content.Context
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

    fun sync(context: Context, available: Boolean) {
        runCatching {
            if (!available) {
                ShortcutManagerCompat.removeDynamicShortcuts(context, listOf(ID))
                return
            }
            val intent = Intent(context, MainActivity::class.java)
                .setAction(Intent.ACTION_VIEW)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_OPEN_SCAN_PAY, true)
            val shortcut = ShortcutInfoCompat.Builder(context, ID)
                .setShortLabel(context.getString(R.string.shortcut_scan_pay_short))
                .setLongLabel(context.getString(R.string.shortcut_scan_pay_long))
                .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_scan))
                .setIntent(intent)
                .build()
            ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
        }.onFailure { AppLog.w(TAG, "shortcut_sync_failed", it) }
    }
}
