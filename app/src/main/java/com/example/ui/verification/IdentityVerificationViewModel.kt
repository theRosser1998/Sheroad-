package com.example.ui.verification

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DocumentTypeOption
import com.example.data.IdentityVerifierService
import com.example.data.SheRoadRepository
import com.example.data.VerificationAiResult
import com.example.util.ImageUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val TAG = "IdentityVerifyVM"

sealed interface VerificationAnalysisState {
    data object Idle : VerificationAnalysisState
    data object Analyzing : VerificationAnalysisState
    data class Success(val result: VerificationAiResult) : VerificationAnalysisState
    data class Error(val message: String) : VerificationAnalysisState
}

object LivenessChallenges {
    val prompts = listOf(
        "Sonríe suavemente mirando de frente a la cámara",
        "Mira al frente con expresión neutra y buena luz frontal",
        "Inclina levemente la cabeza hacia la derecha mirando al lente",
        "Asiente y mantén tu rostro centrado dentro del círculo"
    )
}

data class IdentityVerificationUiState(
    val step: Int = 0, // 0: Doc type & consent, 1: Upload/capture ID, 2: Selfie, 3: AI Review & Result
    val selectedDocType: DocumentTypeOption = DocumentTypeOption.INE,
    val privacyAccepted: Boolean = false,
    val womenOnlyConfirmed: Boolean = false,
    val documentUri: Uri? = null,
    val selfieUri: Uri? = null,
    val livenessChallenge: String = LivenessChallenges.prompts.first(),
    val analysisState: VerificationAnalysisState = VerificationAnalysisState.Idle,
    val saveNotice: String? = null
)

class IdentityVerificationViewModel(
    private val repository: SheRoadRepository,
    private val verifierService: IdentityVerifierService = IdentityVerifierService()
) : ViewModel() {

    private val _uiState = MutableStateFlow(IdentityVerificationUiState())
    val uiState: StateFlow<IdentityVerificationUiState> = _uiState.asStateFlow()

    fun selectDocumentType(type: DocumentTypeOption) {
        _uiState.value = _uiState.value.copy(selectedDocType = type)
    }

    fun setPrivacyAccepted(accepted: Boolean) {
        _uiState.value = _uiState.value.copy(privacyAccepted = accepted)
    }

    fun setWomenOnlyConfirmed(confirmed: Boolean) {
        _uiState.value = _uiState.value.copy(womenOnlyConfirmed = confirmed)
    }

    fun setDocumentUri(uri: Uri?) {
        _uiState.value = _uiState.value.copy(documentUri = uri, saveNotice = null)
    }

    fun setSelfieUri(uri: Uri?) {
        _uiState.value = _uiState.value.copy(selfieUri = uri, saveNotice = null)
    }

    fun rotateLivenessChallenge() {
        val currentIdx = LivenessChallenges.prompts.indexOf(_uiState.value.livenessChallenge)
        val nextIdx = (currentIdx + 1) % LivenessChallenges.prompts.size
        _uiState.value = _uiState.value.copy(livenessChallenge = LivenessChallenges.prompts[nextIdx])
    }

    fun goToStep(step: Int) {
        _uiState.value = _uiState.value.copy(step = step.coerceIn(0, 3))
    }

    fun restart() {
        _uiState.value = IdentityVerificationUiState(
            selectedDocType = _uiState.value.selectedDocType,
            livenessChallenge = LivenessChallenges.prompts.random()
        )
    }

    fun runMultimodalVerification(context: Context) {
        val current = _uiState.value
        val docUri = current.documentUri
        val selfieUri = current.selfieUri
        if (docUri == null || selfieUri == null) {
            _uiState.value = current.copy(
                analysisState = VerificationAnalysisState.Error(
                    "Debes cargar tanto la fotografía de tu documento oficial como tu selfie reciente."
                )
            )
            return
        }

        _uiState.value = current.copy(
            step = 3,
            analysisState = VerificationAnalysisState.Analyzing,
            saveNotice = null
        )

        viewModelScope.launch {
            try {
                val docBitmap = ImageUtils.decodeScaledBitmap(context, docUri, 1024)
                    ?: throw IllegalStateException("No se pudo leer la imagen del documento oficial.")
                val selfieBitmap = ImageUtils.decodeScaledBitmap(context, selfieUri, 1024)
                    ?: throw IllegalStateException("No se pudo leer la imagen de la selfie.")

                val aiResult = verifierService.verifyDocumentAndSelfie(
                    declaredDocType = current.selectedDocType,
                    documentBitmap = docBitmap,
                    selfieBitmap = selfieBitmap,
                    livenessChallenge = current.livenessChallenge
                )

                val saveResult = repository.saveVerificationOutcome(
                    documentType = current.selectedDocType.code,
                    aiResult = aiResult
                )
                val notice = saveResult.fold(
                    onSuccess = { "Resultado guardado de forma segura en tu perfil (no almacenamos tus imágenes)." },
                    onFailure = { e -> "Análisis completado, pero no se pudo guardar en tu perfil: ${e.localizedMessage}" }
                )

                _uiState.value = _uiState.value.copy(
                    analysisState = VerificationAnalysisState.Success(aiResult),
                    saveNotice = notice
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Verification timed out", e)
                _uiState.value = _uiState.value.copy(
                    analysisState = VerificationAnalysisState.Error(
                        "La validación tardó demasiado tiempo. Verifica tu conexión e inténtalo de nuevo."
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Multimodal identity verification failed", e)
                _uiState.value = _uiState.value.copy(
                    analysisState = VerificationAnalysisState.Error(
                        e.localizedMessage ?: "No se pudo completar la validación biométrica y documental."
                    )
                )
            }
        }
    }
}
