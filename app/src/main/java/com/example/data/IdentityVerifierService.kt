package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "IdentityVerifier"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

class IdentityVerifierService {

    private val verificationSchema = Schema.obj(
        properties = mapOf(
            "documentValid" to Schema.boolean(description = "True if the first image clearly shows a legible official ID document."),
            "documentTypeDetected" to Schema.string(description = "Detected official document type such as INE, Pasaporte, Licencia, Cedula, or No identificado."),
            "extractedName" to Schema.string(description = "Full name visible on the document, or empty string if unreadable."),
            "faceMatchConfirmed" to Schema.boolean(description = "True if the face in the selfie reasonably matches the portrait photo on the ID document."),
            "femaleIdentityConfirmed" to Schema.boolean(description = "True if the ID document and selfie consistently confirm female identity for SheRoad's women-only community."),
            "livenessAssessment" to Schema.string(description = "Brief Spanish note evaluating photo authenticity, lighting, glare, and absence of screen/print spoofing."),
            "confidenceScore" to Schema.integer(description = "Overall confidence percentage from 0 to 100."),
            "status" to Schema.enumeration(
                values = listOf("verified", "rejected", "manual_review"),
                description = "Final verification decision."
            ),
            "checks" to Schema.array(
                items = Schema.string(),
                description = "Up to 6 concise Spanish checklist statements describing what was verified or failed."
            ),
            "notes" to Schema.string(description = "Clear, respectful Spanish explanation of the result and next steps if rejected or manual_review.")
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = verificationSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val sharedSystemInstruction = content {
        text(
            "Eres el motor de verificación de identidad y seguridad de SheRoad, una app de viajes exclusiva para mujeres y conductoras. " +
                "Evalúa con rigor pero de manera respetuosa dos imágenes: (1) un documento oficial de identidad y (2) una selfie reciente. " +
                "Comprueba: validez y legibilidad del documento, que no sea una foto de pantalla o imagen borrosa, coincidencia facial entre la selfie y la foto del documento, " +
                "y confirmación de identidad femenina mediante el marcador de género/sexo del documento y consistencia visual. " +
                "Responde SIEMPRE en español y únicamente con el JSON estructurado requerido. " +
                "No inventes datos si no son legibles. Si alguna imagen no es un documento válido o no coincide, marca status como 'rejected' o 'manual_review' y explica cómo corregirlo."
        )
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = sharedSystemInstruction
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = sharedSystemInstruction
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun verifyDocumentAndSelfie(
        declaredDocType: DocumentTypeOption,
        documentBitmap: Bitmap,
        selfieBitmap: Bitmap,
        livenessChallenge: String = "Mirar de frente con expresión natural y buena iluminación"
    ): VerificationAiResult {
        val prompt = content {
            text(
                "Analiza estas dos imágenes para verificar la identidad de una usuaria de SheRoad.\n" +
                    "Tipo de documento declarado: ${declaredDocType.label} (${declaredDocType.code}).\n" +
                    "Reto de prueba de vida solicitado para la selfie: $livenessChallenge.\n" +
                    "Imagen 1: Documento oficial de identidad.\n" +
                    "Imagen 2: Selfie biométrica reciente.\n" +
                    "Reglas de decisión:\n" +
                    "- 'verified': documento legible y válido + coincidencia facial clara + confirmación de identidad femenina + prueba visual coherente con el reto de vida.\n" +
                    "- 'manual_review': documento posiblemente válido pero hay poca luz, reflejo leve, ángulo inclinado o duda en el marcador o en el reto de vida.\n" +
                    "- 'rejected': la imagen 1 no es un documento oficial, la imagen 2 no muestra un rostro humano claro, parece foto de pantalla, no hay coincidencia facial, o se detecta inconsistencia con el requisito exclusivo para mujeres.\n" +
                    "Incluye de 3 a 6 puntos breves en 'checks' y una explicación clara en 'notes'."
            )
            image(documentBitmap)
            image(selfieBitmap)
        }

        val jsonString = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("El servicio de verificación devolvió una respuesta vacía.")
        }

        val json = JSONObject(jsonString)
        val checksArray = json.optJSONArray("checks")
        val checksList = buildList {
            if (checksArray != null) {
                for (i in 0 until checksArray.length().coerceAtMost(8)) {
                    val value = checksArray.optString(i).trim()
                    if (value.isNotEmpty()) add(value)
                }
            }
        }

        val rawStatus = json.optString("status", "manual_review")
        val safeStatus = if (rawStatus in listOf("verified", "rejected", "manual_review")) {
            rawStatus
        } else {
            "manual_review"
        }

        return VerificationAiResult(
            documentValid = json.optBoolean("documentValid", false),
            documentTypeDetected = json.optString("documentTypeDetected", declaredDocType.code),
            extractedName = json.optString("extractedName", "").take(100),
            faceMatchConfirmed = json.optBoolean("faceMatchConfirmed", false),
            femaleIdentityConfirmed = json.optBoolean("femaleIdentityConfirmed", false),
            livenessAssessment = json.optString("livenessAssessment", ""),
            confidenceScore = json.optInt("confidenceScore", 0).coerceIn(0, 100),
            status = safeStatus,
            checks = checksList,
            notes = json.optString("notes", "Revisión completada.").take(600)
        )
    }
}
