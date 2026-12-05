package com.infinitydesigners.mode.ui.screens

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.infinitydesigners.mode.security.SecureStore
import com.infinitydesigners.mode.ui.components.*
import com.infinitydesigners.mode.ui.theme.P
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun biometricAvailable(activity: FragmentActivity): Boolean =
    BiometricManager.from(activity).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

fun showBiometric(activity: FragmentActivity, title: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
    val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = onError(errString.toString())
    })
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle(title)
        .setSubtitle("Confirm it's you")
        .setNegativeButtonText("Use PIN")
        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        .build()
    prompt.authenticate(info)
}

@Composable
fun LockScreen(activity: FragmentActivity, secure: SecureStore, useBiometric: Boolean, onUnlock: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    var attempts by remember { mutableIntStateOf(0) }
    val bio = remember { useBiometric && biometricAvailable(activity) }
    val hasPin = remember { secure.hasPin() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) { if (bio) showBiometric(activity, "Unlock MODE", onUnlock) { error = it } }

    fun check() {
        if (pin.length < 4 || checking) return
        checking = true
        scope.launch {
            val ok = withContext(Dispatchers.Default) { secure.checkPin(pin) }
            checking = false
            if (ok) onUnlock() else { attempts++; error = "Incorrect PIN"; pin = "" }
        }
    }

    Column(
        Modifier.fillMaxSize().background(P.c.bg).safeDrawingPadding().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Logo(56)
        Spacer(Modifier.height(20.dp))
        Text("MODE is locked", style = MaterialTheme.typography.headlineSmall, color = P.c.text)
        Spacer(Modifier.height(28.dp))
        if (hasPin) {
            OutlinedTextField(
                value = pin, onValueChange = { pin = it.filter(Char::isDigit).take(8); error = null }, label = { Text("PIN") },
                singleLine = true, visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = P.c.accent, unfocusedBorderColor = P.c.border, focusedTextColor = P.c.text, unfocusedTextColor = P.c.text),
            )
            Spacer(Modifier.height(12.dp))
            PrimaryButton(if (checking) "Checking…" else "Unlock", Modifier.fillMaxWidth(), enabled = pin.length >= 4 && !checking) { check() }
        }
        if (bio) {
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = { showBiometric(activity, "Unlock MODE", onUnlock) { error = it } }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Icon(Icons.Filled.Fingerprint, null, tint = P.c.accent); Spacer(Modifier.size(8.dp)); Text("Use fingerprint", color = P.c.text)
            }
        }
        if (!bio && !hasPin) {
            // Lock on without any method (e.g. fingerprints removed): avoid locking the user out of their own data.
            Text("No unlock method is set up on this device.", color = P.c.text2, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            PrimaryButton("Continue", onClick = onUnlock)
        }
        error?.let { Spacer(Modifier.height(12.dp)); Text(it, color = P.c.error, style = MaterialTheme.typography.bodySmall) }
    }
}
