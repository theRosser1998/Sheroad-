package com.example.ui.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.util.isValidSmsOtpCode
import com.example.util.normalizeE164PhoneNumber
import com.example.util.sendPhoneVerificationCode
import com.example.util.verifyPhoneSmsCode
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.delay

private val countryCodes = listOf(
    "+52" to "MX +52",
    "+1" to "US +1",
    "+57" to "CO +57",
    "+34" to "ES +34",
    "+54" to "AR +54"
)

@Composable
fun PhoneAuthCard(
    onAuthSuccess: () -> Unit,
    onClose: () -> Unit,
    onError: (String?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var countryCode by remember { mutableStateOf("+52") }
    var localNumber by remember { mutableStateOf("") }
    var verificationId by remember { mutableStateOf<String?>(null) }
    var resendToken by remember { mutableStateOf<PhoneAuthProvider.ForceResendingToken?>(null) }
    var sentPhone by remember { mutableStateOf("") }
    var smsCode by remember { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }
    var resendCooldownSec by remember { mutableIntStateOf(0) }

    LaunchedEffect(resendCooldownSec) {
        if (resendCooldownSec > 0) {
            delay(1000L)
            resendCooldownSec -= 1
        }
    }

    val requestSmsCode: (Boolean) -> Unit = { isResend ->
        val normalized = if (isResend && sentPhone.isNotBlank()) {
            sentPhone
        } else {
            normalizeE164PhoneNumber(countryCode, localNumber)
        }
        if (normalized == null) {
            onError("Ingresa una lada y un número de teléfono válido (7 a 14 dígitos).")
        } else {
            isBusy = true
            onError(null)
            sendPhoneVerificationCode(
                context = context,
                phoneE164 = normalized,
                scope = scope,
                resendToken = if (isResend) resendToken else null,
                onCodeSent = { vId, token ->
                    isBusy = false
                    verificationId = vId
                    resendToken = token
                    sentPhone = normalized
                    resendCooldownSec = 60
                },
                onAutoVerified = {
                    isBusy = false
                    onAuthSuccess()
                },
                onError = { msg ->
                    isBusy = false
                    onError(msg)
                }
            )
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("phone_auth_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (verificationId == null) Icons.Filled.Phone else Icons.Filled.Sms,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (verificationId == null) "Ingresar con teléfono" else "Verifica tu código SMS",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                IconButton(
                    onClick = onClose,
                    enabled = !isBusy,
                    modifier = Modifier.testTag("phone_auth_close_button")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Cerrar inicio por teléfono")
                }
            }

            if (verificationId == null) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(countryCodes, key = { it.first }) { (code, label) ->
                        FilterChip(
                            selected = countryCode == code,
                            onClick = { countryCode = code },
                            label = { Text(label) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = countryCode,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }.take(3)
                            countryCode = if (digits.isEmpty()) "+" else "+$digits"
                        },
                        label = { Text("Lada") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.width(88.dp)
                    )
                    OutlinedTextField(
                        value = localNumber,
                        onValueChange = { raw ->
                            localNumber = raw.filter { it.isDigit() || it == ' ' || it == '-' }.take(16)
                        },
                        label = { Text("Número celular") },
                        placeholder = { Text("55 1234 5678") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("phone_number_input")
                    )
                }

                Button(
                    onClick = { requestSmsCode(false) },
                    enabled = !isBusy && localNumber.any { it.isDigit() },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("send_otp_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Enviando SMS...")
                    } else {
                        Text("Enviar código SMS", fontWeight = FontWeight.Bold)
                    }
                }

                Text(
                    text = "Recibirás un código de 6 dígitos por SMS. Requiere tener habilitado el proveedor Teléfono en Firebase Console.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = "Enviamos un código de 6 dígitos a $sentPhone",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = smsCode,
                    onValueChange = { raw ->
                        smsCode = raw.filter { it.isDigit() }.take(6)
                    },
                    label = { Text("Código SMS (6 dígitos)") },
                    placeholder = { Text("123456") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("otp_code_input")
                )

                Button(
                    onClick = {
                        val vId = verificationId ?: return@Button
                        isBusy = true
                        onError(null)
                        verifyPhoneSmsCode(
                            verificationId = vId,
                            smsCode = smsCode,
                            scope = scope,
                            onAuthSuccess = {
                                isBusy = false
                                onAuthSuccess()
                            },
                            onAuthError = { msg ->
                                isBusy = false
                                onError(msg)
                            }
                        )
                    },
                    enabled = !isBusy && isValidSmsOtpCode(smsCode),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("verify_otp_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Verificando...")
                    } else {
                        Text("Verificar e ingresar", fontWeight = FontWeight.Bold)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            verificationId = null
                            smsCode = ""
                            onError(null)
                        },
                        enabled = !isBusy
                    ) {
                        Text("Cambiar número")
                    }
                    TextButton(
                        onClick = { requestSmsCode(true) },
                        enabled = !isBusy && resendCooldownSec == 0
                    ) {
                        Text(
                            if (resendCooldownSec > 0) "Reenviar (${resendCooldownSec}s)"
                            else "Reenviar código"
                        )
                    }
                }
            }
        }
    }
}
