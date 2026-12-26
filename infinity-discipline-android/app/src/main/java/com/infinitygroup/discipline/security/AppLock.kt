package com.infinitygroup.discipline.security

import android.os.SystemClock
import android.util.Base64
import com.infinitygroup.discipline.data.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

sealed interface PinResult {
    data object Correct : PinResult
    data object Wrong : PinResult
    data class Blocked(val seconds: Long) : PinResult
}

/** Holds the lock state for the whole process. A new process always starts locked. */
class AppLock(private val settings: SettingsStore, private val vault: KeyVault) {
    private val _locked = MutableStateFlow(true)
    val locked = _locked.asStateFlow()

    private var leftAt = 0L
    private var expectingReturn = false

    /** Call before opening a system file picker, so returning from it does not lock the app. */
    fun expectReturn() { expectingReturn = true }

    fun onBackground() { leftAt = SystemClock.elapsedRealtime() }

    suspend fun onForeground() {
        val s = settings.now()
        val away = SystemClock.elapsedRealtime() - leftAt
        val allowance = if (expectingReturn) PICKER_ALLOWANCE else s.autoLockMinutes * 60_000L
        expectingReturn = false
        if (s.pinRecord != null && leftAt > 0 && away >= allowance) _locked.value = true
    }

    fun unlock() { _locked.value = false }

    suspend fun setPin(pin: String) {
        val record = withContext(Dispatchers.Default) { vault.seal(PasswordCrypto.hashPin(pin)) }
        settings.setPin(Base64.encodeToString(record, Base64.NO_WRAP))
        _locked.value = false
    }

    suspend fun removePin() = settings.setPin(null)

    suspend fun check(pin: String): PinResult {
        val s = settings.now()
        val record = s.pinRecord ?: return PinResult.Correct
        val wait = s.pinBlockedUntil - System.currentTimeMillis()
        // The upper bound keeps a clock change from locking the user out for longer than intended.
        if (wait in 1..MAX_BLOCK) return PinResult.Blocked((wait + 999) / 1000)
        val ok = withContext(Dispatchers.Default) {
            PasswordCrypto.verifyPin(pin, vault.open(Base64.decode(record, Base64.NO_WRAP)))
        }
        if (ok) {
            settings.setPinFailures(0, 0)
            return PinResult.Correct
        }
        val failures = s.failedPins + 1
        val block = if (failures % ATTEMPTS == 0) (30_000L shl (failures / ATTEMPTS - 1).coerceAtMost(5)).coerceAtMost(MAX_BLOCK) else 0L
        settings.setPinFailures(failures, if (block > 0) System.currentTimeMillis() + block else 0)
        return if (block > 0) PinResult.Blocked(block / 1000) else PinResult.Wrong
    }

    private companion object {
        const val ATTEMPTS = 5
        const val MAX_BLOCK = 15 * 60_000L
        const val PICKER_ALLOWANCE = 5 * 60_000L
    }
}
