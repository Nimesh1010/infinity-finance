package com.infinitydesigners.finance.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.infinitydesigners.finance.FinanceApp
import com.infinitydesigners.finance.data.AlertLogEntity
import com.infinitydesigners.finance.data.AppSettings
import com.infinitydesigners.finance.data.Dashboard
import com.infinitydesigners.finance.data.FinanceRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Single shared ViewModel (MVVM): exposes repository state as StateFlows and runs actions. */
class MainViewModel(app: Application) : AndroidViewModel(app) {
    val repo: FinanceRepository = (app as FinanceApp).repo
    private val dao = repo.dao
    private fun <T> Flow<T>.state(initial: T): StateFlow<T> = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    val settings: StateFlow<AppSettings?> = repo.settingsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val dashboard: StateFlow<Dashboard?> = repo.dashboard.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val txns = dao.txnsFlow().state(emptyList())
    val categories = dao.categoriesFlow().state(emptyList())
    val accounts = dao.accountsFlow().state(emptyList())
    val commitments = dao.commitmentsFlow().state(emptyList())
    val occurrences = dao.occurrencesFlow().state(emptyList())
    val investments = dao.investmentsFlow().state(emptyList())
    val flows = dao.flowsFlow().state(emptyList())
    val interestRates = dao.interestRatesFlow().state(emptyList())
    val rates = dao.ratesFlow().state(emptyList())
    val presets = dao.presetsFlow().state(emptyList())
    val goals = dao.goalsFlow().state(emptyList())
    val alerts: StateFlow<List<AlertLogEntity>> = dao.alertsFlow().state(emptyList())
    val waitlist = dao.waitlistFlow().state(emptyList())
    val snapshots = dao.snapshotsFlow().state(emptyList())
    val monthBudgets = dao.monthBudgetsFlow().state(emptyList())

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    fun toast(msg: String) { _messages.tryEmit(msg) }

    fun act(success: String? = null, block: suspend FinanceRepository.() -> Unit) {
        viewModelScope.launch {
            try {
                repo.block()
                if (success != null) _messages.emit(success)
            } catch (e: Exception) {
                _messages.emit(e.message ?: "Something went wrong")
            }
        }
    }

    fun setSetting(key: String, value: String) = act { putSetting(key, value) }
}
