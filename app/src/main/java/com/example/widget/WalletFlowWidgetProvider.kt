package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.local.AccountType
import com.example.data.local.WalletFlowDatabase
import com.example.data.preferences.SettingsRepository
import com.example.domain.CurrencyFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class WalletFlowWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                updateWidgets(context, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val EXTRA_WIDGET_ACTION = "walletflow_widget_action"
        const val ACTION_ADD_EXPENSE = "add_expense"
        const val ACTION_VOICE_ENTRY = "voice_entry"

        fun requestUpdate(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(
                ComponentName(appContext, WalletFlowWidgetProvider::class.java)
            )
            if (ids.isEmpty()) return
            CoroutineScope(Dispatchers.IO).launch {
                updateWidgets(appContext, manager, ids)
            }
        }

        private suspend fun updateWidgets(
            context: Context,
            manager: AppWidgetManager,
            widgetIds: IntArray
        ) {
            val accounts = runCatching {
                WalletFlowDatabase.getInstance(context).accountDao().getAllOnce()
            }.getOrDefault(emptyList())
            val settings = runCatching {
                SettingsRepository(context).settingsFlow.first()
            }.getOrNull()

            val isMasked = settings?.isBalanceMasked ?: false
            val liquidPaise = accounts
                .filter { it.type == AccountType.BANK || it.type == AccountType.CASH }
                .sumOf { it.balancePaise }
            val formattedBalance = CurrencyFormatter.formatInr(liquidPaise, masked = isMasked)
            val subtitle = if (isMasked) "Masked" else "${accounts.size} accounts"

            widgetIds.forEach { appWidgetId ->
                val views = RemoteViews(context.packageName, R.layout.widget_walletflow).apply {
                    setTextViewText(R.id.widget_balance, formattedBalance)
                    setTextViewText(R.id.widget_subtitle, subtitle)

                    setOnClickPendingIntent(
                        R.id.widget_root,
                        buildLaunchIntent(context, requestCode = 100, action = null)
                    )
                    setOnClickPendingIntent(
                        R.id.widget_btn_add_expense,
                        buildLaunchIntent(context, requestCode = 101, action = ACTION_ADD_EXPENSE)
                    )
                    setOnClickPendingIntent(
                        R.id.widget_btn_voice,
                        buildLaunchIntent(context, requestCode = 102, action = ACTION_VOICE_ENTRY)
                    )
                }
                manager.updateAppWidget(appWidgetId, views)
            }
        }

        private fun buildLaunchIntent(context: Context, requestCode: Int, action: String?): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                if (action != null) {
                    putExtra(EXTRA_WIDGET_ACTION, action)
                }
            }
            return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
