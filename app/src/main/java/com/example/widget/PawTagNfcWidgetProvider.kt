package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.nfc.NfcMode

enum class PinWidgetStatus {
    REQUESTED,
    UNSUPPORTED,
}

/**
 * Android Home Screen Widget that launches PawTag directly into NFC Tagging (Scan) mode.
 */
class PawTagNfcWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        appWidgetIds.forEach { appWidgetId ->
            val views = buildRemoteViews(context)
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }

    companion object {
        const val ACTION_OPEN_NFC_TAGGING = "com.example.action.OPEN_NFC_TAGGING"
        const val EXTRA_NFC_MODE = "extra_nfc_mode"
        private const val REQUEST_CODE_OPEN_NFC_SCAN = 4101

        fun buildRemoteViews(context: Context): RemoteViews {
            val pendingIntent = createOpenTaggingPendingIntent(context, NfcMode.SCAN)
            return RemoteViews(context.packageName, R.layout.widget_pawtag_nfc).apply {
                setOnClickPendingIntent(R.id.widget_root, pendingIntent)
                setOnClickPendingIntent(R.id.widget_tag_button, pendingIntent)
            }
        }

        fun createOpenTaggingPendingIntent(
            context: Context,
            mode: NfcMode = NfcMode.SCAN,
        ): PendingIntent {
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_OPEN_NFC_TAGGING
                putExtra(EXTRA_NFC_MODE, mode.name)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            return PendingIntent.getActivity(
                context,
                REQUEST_CODE_OPEN_NFC_SCAN,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        fun parseRequestedNfcMode(intent: Intent?): NfcMode? {
            if (intent?.action != ACTION_OPEN_NFC_TAGGING) return null
            val rawMode = intent.getStringExtra(EXTRA_NFC_MODE)
            return NfcMode.entries.firstOrNull { it.name.equals(rawMode, ignoreCase = true) }
                ?: NfcMode.SCAN
        }

        fun requestPinWidget(context: Context): PinWidgetStatus {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                return PinWidgetStatus.UNSUPPORTED
            }
            val appWidgetManager = AppWidgetManager.getInstance(context)
            if (!appWidgetManager.isRequestPinAppWidgetSupported) {
                return PinWidgetStatus.UNSUPPORTED
            }
            val provider = ComponentName(context, PawTagNfcWidgetProvider::class.java)
            val pinned = runCatching {
                appWidgetManager.requestPinAppWidget(provider, null, null)
            }.getOrDefault(false)
            return if (pinned) PinWidgetStatus.REQUESTED else PinWidgetStatus.UNSUPPORTED
        }
    }
}
