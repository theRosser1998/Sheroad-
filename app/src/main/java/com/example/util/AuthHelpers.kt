package com.example.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

private const val TAG = "Auth"

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val credential = credentialManager.getCredential(activity, request).credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: () -> Unit = {}
) {
    val activity = context.findActivity() ?: run {
        onAuthError("No se pudo iniciar sesión sin un contexto de pantalla válido.")
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Falta la configuración de Google Sign-In (default_web_client_id).")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val credential = credentialManager.getCredential(activity, request).credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Tipo de credencial inesperado.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "No se pudo completar el inicio de sesión.")
        }
    }
}

fun signOut(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

/**
 * Normalizes a country code + local phone number into E.164 format (+525512345678).
 * Returns null if invalid.
 */
fun normalizeE164PhoneNumber(countryCode: String, localNumber: String): String? {
    val ccDigits = countryCode.filter { it.isDigit() }
    val localDigits = localNumber.filter { it.isDigit() }
    if (ccDigits.length !in 1..3) return null
    if (localDigits.length !in 7..14) return null
    val totalDigits = ccDigits.length + localDigits.length
    if (totalDigits !in 8..15) return null
    return "+$ccDigits$localDigits"
}

fun isValidSmsOtpCode(code: String): Boolean {
    val trimmed = code.trim()
    return trimmed.length == 6 && trimmed.all { it.isDigit() }
}

fun mapPhoneAuthErrorMessage(exception: Throwable): String {
    if (exception is FirebaseAuthInvalidCredentialsException) {
        return "El número o código SMS no es válido. Revísalo e inténtalo de nuevo."
    }
    if (exception is FirebaseTooManyRequestsException) {
        return "Demasiados intentos SMS. Espera unos minutos e inténtalo más tarde."
    }
    val code = (exception as? FirebaseAuthException)?.errorCode.orEmpty()
    return when (code) {
        "ERROR_OPERATION_NOT_ALLOWED" ->
            "El inicio de sesión por teléfono aún no está habilitado en Firebase Console (Authentication → Sign-in method → Phone)."
        "ERROR_INVALID_PHONE_NUMBER" ->
            "Número de teléfono no válido. Verifica la lada y los dígitos."
        "ERROR_INVALID_VERIFICATION_CODE" ->
            "Código SMS incorrecto. Verifica los 6 dígitos."
        "ERROR_SESSION_EXPIRED" ->
            "El código SMS expiró. Solicita uno nuevo."
        "ERROR_QUOTA_EXCEEDED" ->
            "Se alcanzó el límite diario de mensajes SMS del proyecto."
        "ERROR_MISSING_CLIENT_IDENTIFIER", "ERROR_APP_NOT_AUTHORIZED" ->
            "Verifica la huella SHA-1/SHA-256 y la configuración de Firebase para esta app."
        else -> exception.localizedMessage?.takeIf { it.isNotBlank() }
            ?: "No se pudo verificar el número de teléfono."
    }
}

fun sendPhoneVerificationCode(
    context: Context,
    phoneE164: String,
    scope: CoroutineScope,
    resendToken: PhoneAuthProvider.ForceResendingToken? = null,
    onCodeSent: (verificationId: String, token: PhoneAuthProvider.ForceResendingToken) -> Unit,
    onAutoVerified: () -> Unit,
    onError: (String) -> Unit
) {
    val activity = context.findActivity() ?: run {
        onError("No se pudo iniciar la verificación sin una pantalla activa.")
        return
    }

    val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
        override fun onVerificationCompleted(credential: PhoneAuthCredential) {
            scope.launch {
                try {
                    Firebase.auth.signInWithCredential(credential).await()
                    onAutoVerified()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Phone auto-verification sign-in failed", e)
                    onError(mapPhoneAuthErrorMessage(e))
                }
            }
        }

        override fun onVerificationFailed(e: FirebaseException) {
            Log.w(TAG, "Phone verification failed: ${e.message}", e)
            onError(mapPhoneAuthErrorMessage(e))
        }

        override fun onCodeSent(
            verificationId: String,
            token: PhoneAuthProvider.ForceResendingToken
        ) {
            onCodeSent(verificationId, token)
        }
    }

    val builder = PhoneAuthOptions.newBuilder(Firebase.auth)
        .setPhoneNumber(phoneE164)
        .setTimeout(60L, TimeUnit.SECONDS)
        .setActivity(activity)
        .setCallbacks(callbacks)
    if (resendToken != null) {
        builder.setForceResendingToken(resendToken)
    }

    try {
        PhoneAuthProvider.verifyPhoneNumber(builder.build())
    } catch (e: Exception) {
        Log.w(TAG, "Failed to start phone verification", e)
        onError(mapPhoneAuthErrorMessage(e))
    }
}

fun verifyPhoneSmsCode(
    verificationId: String,
    smsCode: String,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit
) {
    val cleanCode = smsCode.trim()
    if (!isValidSmsOtpCode(cleanCode)) {
        onAuthError("Ingresa los 6 dígitos del código SMS.")
        return
    }
    scope.launch {
        try {
            val credential = PhoneAuthProvider.getCredential(verificationId, cleanCode)
            Firebase.auth.signInWithCredential(credential).await()
            onAuthSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Phone OTP sign-in failed", e)
            onAuthError(mapPhoneAuthErrorMessage(e))
        }
    }
}
