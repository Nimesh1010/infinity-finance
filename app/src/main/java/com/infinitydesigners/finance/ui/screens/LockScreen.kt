package com.infinitydesigners.finance.ui.screens

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.infinitydesigners.finance.security.SecureStore

fun biometricAvailable(activity: FragmentActivity): Boolean =
    BiometricManager.from(activity).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

fun showBiometric(activity: FragmentActivity, onSuccess: () -> Unit, onError: (String) -> Unit) {
    val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = onError(errString.toString())
    })
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle("Unlock Infinity Finance")
        .setSubtitle("Confirm your fingerprint")
        .setNegativeButtonText("Use PIN")
        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        .build()
    prompt.authenticate(info)
}

@Composable
fun LockScreen(activity: FragmentActivity, secure: SecureStore, onUnlock: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val bio = remember { biometricAvailable(activity) }
    val hasPin = remember { secure.hasPin() }

    LaunchedEffect(Unit) { if (bio) showBiometric(activity, onUnlock) { error = it } }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(16.dp))
        Text("Infinity Finance is locked", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(24.dp))
        if (hasPin) {
            OutlinedTextField(
                value = pin, onValueChange = { pin = it.filter(Char::isDigit).take(8) }, label = { Text("PIN") },
                singleLine = true, visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            Button(onClick = { if (secure.checkPin(pin)) onUnlock() else { error = "Incorrect PIN"; pin = "" } }, modifier = Modifier.fillMaxWidth()) {
                Text("Unlock")
            }
        }
        if (bio) {
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = { showBiometric(activity, onUnlock) { error = it } }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Fingerprint, null); Spacer(Modifier.size(8.dp)); Text("Use fingerprint")
            }
        }
        if (!bio && !hasPin) {
            // Lock enabled without any method (e.g. fingerprint removed): fail open safely to avoid a lock-out.
            Button(onClick = onUnlock) { Text("Continue (no unlock method set)") }
        }
        error?.let { Spacer(Modifier.height(12.dp)); Text(it, color = MaterialTheme.colorScheme.error) }
    }
}
