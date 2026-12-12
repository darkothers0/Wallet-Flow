package com.example.service

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import com.example.WalletFlowApp
import com.example.data.local.PendingCapturedNotificationEntity
import com.example.domain.BankNotificationParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class WalletFlowNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return

        val notification = sbn.notification ?: return
        if ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val text = bigText.ifBlank { extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty() }
        if (title.isBlank() && text.isBlank()) return

        val appLabel = resolveAppLabel(pkg)
        val postedAt = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()
        val container = (application as? WalletFlowApp)?.container ?: return

        serviceScope.launch {
            if (!container.settingsRepository.isNotificationCaptureEnabledNow()) return@launch
            val accounts = container.financeRepository.getAccountsOnce()
            val categories = container.financeRepository.getCategoriesOnce().map { it.name }
            val shortcuts = container.financeRepository.getVoiceShortcutsOnce()

            val parsed = BankNotificationParser.parse(
                packageName = pkg,
                appLabel = appLabel,
                title = title,
                text = text,
                accounts = accounts,
                availableCategories = categories.ifEmpty {
                    listOf("Food", "Transport", "Utilities", "Entertainment", "Shopping", "Transfer", "Salary", "Stipend", "Other")
                },
                shortcuts = shortcuts
            ) ?: return@launch

            container.financeRepository.enqueueCapturedNotification(
                PendingCapturedNotificationEntity(
                    packageName = pkg,
                    appLabel = parsed.appLabel,
                    rawTitle = title.take(120),
                    rawText = text.take(400),
                    type = parsed.type,
                    amountPaise = parsed.amountPaise,
                    purpose = parsed.purpose,
                    category = parsed.category,
                    paymentMode = parsed.paymentMode,
                    suggestedAccountId = parsed.suggestedAccountId,
                    capturedAtMillis = postedAt,
                    dedupeHash = parsed.dedupeHash
                )
            )
        }
    }

    private fun resolveAppLabel(pkg: String): String {
        return try {
            val pm = packageManager
            val info = pm.getApplicationInfo(pkg, 0)
            pm.getApplicationLabel(info).toString()
        } catch (_: Exception) {
            ""
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        fun isNotificationAccessGranted(context: Context): Boolean {
            return NotificationManagerCompat.getEnabledListenerPackages(context)
                .contains(context.packageName)
        }

        fun openNotificationListenerSettings(context: Context) {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
