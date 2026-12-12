package com.example

import android.app.Application
import com.example.data.local.WalletFlowDatabase
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.FinanceRepository
import com.example.widget.WalletFlowWidgetProvider

class AppContainer(private val application: Application) {
    val database: WalletFlowDatabase by lazy { WalletFlowDatabase.getInstance(application) }
    val financeRepository: FinanceRepository by lazy { FinanceRepository(database) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(application) }
    val requestWidgetUpdate: () -> Unit = { WalletFlowWidgetProvider.requestUpdate(application) }
}

class WalletFlowApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
