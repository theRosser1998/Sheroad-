package com.example.ui.verification

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.DocumentTypeOption
import com.example.data.VerificationAiResult
import com.example.data.VerificationAttempt
import com.example.ui.components.LocalAssetImage
import com.example.ui.components.UriPreviewImage
import com.example.util.ImageUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IdentityVerificationScreen(
    viewModel: IdentityVerificationViewModel,
    attempts: List<VerificationAttempt>,
    onBack: () -> Unit,
    onCompleted: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    BackHandler(onBack = onBack)

    var pendingDocCaptureUri by remember { mutableStateOf<Uri?>(null) }
    var pendingSelfieCaptureUri by remember { mutableStateOf<Uri?>(null) }

    val docCameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && pendingDocCaptureUri != null) {
            viewModel.setDocumentUri(pendingDocCaptureUri)
        }
    }

    val docPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.setDocumentUri(uri)
    }

    val selfieCameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && pendingSelfieCaptureUri != null) {
            viewModel.setSelfieUri(pendingSelfieCaptureUri)
        }
    }

    val selfiePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.setSelfieUri(uri)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Verificación de identidad", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("verify_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            StepIndicatorBar(currentStep = state.step)

            AnimatedContent(targetState = state.step, label = "verification_step") { step ->
                when (step) {
                    0 -> StepSelectDocument(
                        selectedType = state.selectedDocType,
                        privacyAccepted = state.privacyAccepted,
                        womenOnlyConfirmed = state.womenOnlyConfirmed,
                        onSelectType = viewModel::selectDocumentType,
                        onTogglePrivacy = viewModel::setPrivacyAccepted,
                        onToggleWomenOnly = viewModel::setWomenOnlyConfirmed,
                        onNext = { viewModel.goToStep(1) }
                    )

                    1 -> StepUploadDocument(
                        docType = state.selectedDocType,
                        documentUri = state.documentUri,
                        onCaptureCamera = {
                            val uri = ImageUtils.createCaptureUri(context, "doc_id")
                            pendingDocCaptureUri = uri
                            docCameraLauncher.launch(uri)
                        },
                        onPickGallery = {
                            docPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onBack = { viewModel.goToStep(0) },
                        onNext = { viewModel.goToStep(2) }
                    )

                    2 -> StepCaptureSelfie(
                        selfieUri = state.selfieUri,
                        documentUri = state.documentUri,
                        livenessChallenge = state.livenessChallenge,
                        onRotateChallenge = viewModel::rotateLivenessChallenge,
                        onCaptureSelfie = {
                            val uri = ImageUtils.createCaptureUri(context, "selfie")
                            pendingSelfieCaptureUri = uri
                            selfieCameraLauncher.launch(uri)
                        },
                        onPickGallery = {
                            selfiePickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onBack = { viewModel.goToStep(1) },
                        onVerify = { viewModel.runMultimodalVerification(context) }
                    )

                    else -> StepVerificationResult(
                        analysisState = state.analysisState,
                        saveNotice = state.saveNotice,
                        onRetryAnalysis = { viewModel.runMultimodalVerification(context) },
                        onRestart = { viewModel.restart() },
                        onDone = onCompleted
                    )
                }
            }

            if (attempts.isNotEmpty() && state.step == 0) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Historial de verificaciones",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                attempts.take(5).forEach { attempt ->
                    VerificationHistoryRow(attempt)
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun StepIndicatorBar(currentStep: Int) {
    val labels = listOf("Documento", "Foto ID", "Selfie", "Validación")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            labels.forEachIndexed { index, _ ->
                val color = when {
                    index < currentStep -> MaterialTheme.colorScheme.secondary
                    index == currentStep -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(color)
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            labels.forEachIndexed { index, label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (index == currentStep) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (index == currentStep) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
private fun StepSelectDocument(
    selectedType: DocumentTypeOption,
    privacyAccepted: Boolean,
    womenOnlyConfirmed: Boolean,
    onSelectType: (DocumentTypeOption) -> Unit,
    onTogglePrivacy: (Boolean) -> Unit,
    onToggleWomenOnly: (Boolean) -> Unit,
    onNext: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        LocalAssetImage(
            resId = R.drawable.img_verify_banner,
            contentDescription = "Ilustración de verificación oficial y selfie biométrica",
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(22.dp))
        )

        Text(
            text = "Comunidad 100% verificada para mujeres",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "Validamos tu documento oficial y lo comparamos con una selfie reciente mediante análisis inteligente para mantener cada viaje seguro.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text(
            text = "1. Selecciona tu documento oficial",
            style = MaterialTheme.typography.titleMedium
        )

        DocumentTypeOption.entries.forEach { option ->
            val selected = option == selectedType
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectType(option) }
                    .testTag("doc_type_${option.code.lowercase()}"),
                shape = RoundedCornerShape(16.dp),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = selected, onClick = null)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(option.label, style = MaterialTheme.typography.titleSmall)
                        Text(
                            option.helper,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        ) {
            Column(modifier = Modifier.padding(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleWomenOnly(!womenOnlyConfirmed) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = womenOnlyConfirmed,
                        onCheckedChange = onToggleWomenOnly,
                        modifier = Modifier.testTag("verify_women_only_checkbox")
                    )
                    Text(
                        text = "Confirmo que soy mujer y que SheRoad es una comunidad exclusiva para mujeres y conductoras.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onTogglePrivacy(!privacyAccepted) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = privacyAccepted,
                        onCheckedChange = onTogglePrivacy,
                        modifier = Modifier.testTag("verify_privacy_checkbox")
                    )
                    Text(
                        text = "Autorizo el análisis seguro de mi documento y selfie. Las imágenes no se almacenan en el servidor.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        Button(
            onClick = onNext,
            enabled = privacyAccepted && womenOnlyConfirmed,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("verify_step0_next_button"),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text("Continuar a foto del documento", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.width(6.dp))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
        }
    }
}

@Composable
private fun StepUploadDocument(
    docType: DocumentTypeOption,
    documentUri: Uri?,
    onCaptureCamera: () -> Unit,
    onPickGallery: () -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            text = "2. Fotografía tu ${docType.label}",
            style = MaterialTheme.typography.headlineSmall
        )
        Text(
            text = docType.helper,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.58f),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            border = BorderStroke(
                width = 2.dp,
                color = if (documentUri != null) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            )
        ) {
            if (documentUri != null) {
                UriPreviewImage(
                    uri = documentUri,
                    contentDescription = "Vista previa del documento oficial",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.Badge,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Coloca el frente de tu ${docType.code} aquí",
                        style = MaterialTheme.typography.titleSmall,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Asegúrate de que las 4 esquinas y tu fotografía se vean nítidas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalButton(
                onClick = onCaptureCamera,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("verify_doc_camera_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Cámara")
            }
            OutlinedButton(
                onClick = onPickGallery,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("verify_doc_gallery_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Galería")
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Consejos para una lectura perfecta", style = MaterialTheme.typography.labelLarge)
                Text("• Evita flash directo o reflejos sobre el plástico.", style = MaterialTheme.typography.bodySmall)
                Text("• No cubras tu nombre, fotografía ni sexo/género.", style = MaterialTheme.typography.bodySmall)
                Text("• Usa un fondo oscuro y superficie plana.", style = MaterialTheme.typography.bodySmall)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.height(54.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Atrás")
            }
            Button(
                onClick = onNext,
                enabled = documentUri != null,
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .testTag("verify_step1_next_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Continuar a selfie")
                Spacer(modifier = Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
            }
        }
    }
}

@Composable
private fun StepCaptureSelfie(
    selfieUri: Uri?,
    documentUri: Uri?,
    livenessChallenge: String,
    onRotateChallenge: () -> Unit,
    onCaptureSelfie: () -> Unit,
    onPickGallery: () -> Unit,
    onBack: () -> Unit,
    onVerify: () -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "3. Reconocimiento facial con selfie",
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "Compararemos tu selfie en tiempo real con la fotografía de tu documento oficial.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Face,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Reto de prueba de vida",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = livenessChallenge,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                IconButton(
                    onClick = onRotateChallenge,
                    modifier = Modifier.testTag("rotate_liveness_challenge_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Cambiar reto de prueba de vida",
                        tint = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }

        Surface(
            modifier = Modifier.size(230.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            border = BorderStroke(
                width = 4.dp,
                color = if (selfieUri != null) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.primary
            )
        ) {
            if (selfieUri != null) {
                UriPreviewImage(
                    uri = selfieUri,
                    contentDescription = "Vista previa de tu selfie biométrica",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.Face,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Centra tu rostro\ndentro del círculo",
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalButton(
                onClick = onCaptureSelfie,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("verify_selfie_camera_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Tomar selfie")
            }
            OutlinedButton(
                onClick = onPickGallery,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("verify_selfie_gallery_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Galería")
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Antes de enviar:", style = MaterialTheme.typography.labelLarge)
                Text("• Sin gafas oscuras, gorra ni cubrebocas.", style = MaterialTheme.typography.bodySmall)
                Text("• Mira de frente con buena iluminación natural.", style = MaterialTheme.typography.bodySmall)
                Text("• No uses capturas de pantalla ni filtros.", style = MaterialTheme.typography.bodySmall)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.height(54.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Atrás")
            }
            Button(
                onClick = onVerify,
                enabled = selfieUri != null && documentUri != null,
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .testTag("verify_submit_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) {
                Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Validar identidad")
            }
        }
    }
}

@Composable
private fun StepVerificationResult(
    analysisState: VerificationAnalysisState,
    saveNotice: String?,
    onRetryAnalysis: () -> Unit,
    onRestart: () -> Unit,
    onDone: () -> Unit
) {
    when (analysisState) {
        VerificationAnalysisState.Idle, VerificationAnalysisState.Analyzing -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(64.dp),
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 5.dp
                    )
                    Text(
                        text = "Analizando documento y selfie…",
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Comprobando autenticidad documental, nitidez, coincidencia facial biométrica y elegibilidad para la comunidad exclusiva de mujeres.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }

        is VerificationAnalysisState.Error -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = "No se pudo completar la validación",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = analysisState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        textAlign = TextAlign.Center
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onRestart) {
                            Text("Cambiar fotos")
                        }
                        Button(onClick = onRetryAnalysis) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Reintentar")
                        }
                    }
                }
            }
        }

        is VerificationAnalysisState.Success -> {
            VerificationSuccessCard(
                result = analysisState.result,
                saveNotice = saveNotice,
                onRestart = onRestart,
                onDone = onDone
            )
        }
    }
}

@Composable
private fun VerificationSuccessCard(
    result: VerificationAiResult,
    saveNotice: String?,
    onRestart: () -> Unit,
    onDone: () -> Unit
) {
    val (bg, fg, icon, title) = when (result.status) {
        "verified" -> TripleColor(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            Icons.Filled.VerifiedUser,
            "¡Identidad verificada!"
        )
        "manual_review" -> TripleColor(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            Icons.Filled.HourglassTop,
            "Revisión adicional requerida"
        )
        else -> TripleColor(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Filled.ErrorOutline,
            "Verificación no aprobada"
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = bg
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(52.dp))
                Text(title, style = MaterialTheme.typography.headlineSmall, color = fg)
                Text(
                    text = "Nivel de confianza: ${result.confidenceScore}% · ${result.documentTypeDetected}",
                    style = MaterialTheme.typography.labelLarge,
                    color = fg.copy(alpha = 0.85f)
                )
                if (result.extractedName.isNotBlank()) {
                    Text(
                        text = result.extractedName,
                        style = MaterialTheme.typography.titleMedium,
                        color = fg
                    )
                }
            }
        }

        // Three core pillars summary
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PillarStatusChip("Documento", result.documentValid, Modifier.weight(1f))
            PillarStatusChip("Rostro", result.faceMatchConfirmed, Modifier.weight(1f))
            PillarStatusChip("Mujer", result.femaleIdentityConfirmed, Modifier.weight(1f))
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Dictamen de seguridad", style = MaterialTheme.typography.titleMedium)
                Text(result.notes, style = MaterialTheme.typography.bodyMedium)
                if (result.livenessAssessment.isNotBlank()) {
                    Text(
                        text = "Prueba visual: ${result.livenessAssessment}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (result.checks.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    result.checks.forEach { check ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(check, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        if (!saveNotice.isNullOrBlank()) {
            Text(
                text = saveNotice,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (result.status != "verified") {
                OutlinedButton(
                    onClick = onRestart,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text("Volver a intentar")
                }
            }
            Button(
                onClick = onDone,
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("verify_done_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(if (result.status == "verified") "Listo, pedir viaje" else "Volver al inicio")
            }
        }
    }
}

private data class TripleColor(
    val bg: Color,
    val fg: Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val title: String
)

@Composable
private fun PillarStatusChip(label: String, passed: Boolean, modifier: Modifier = Modifier) {
    val bg = if (passed) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer
    val fg = if (passed) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = bg
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (passed) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(18.dp)
            )
            Text(label, style = MaterialTheme.typography.labelMedium, color = fg)
        }
    }
}

@Composable
private fun VerificationHistoryRow(attempt: VerificationAttempt) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Shield,
                contentDescription = null,
                tint = when (attempt.status) {
                    "verified" -> MaterialTheme.colorScheme.secondary
                    "rejected" -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.tertiary
                }
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${attempt.documentType} · ${attempt.confidenceScore}% confianza",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = attempt.notes.ifBlank { attempt.status },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
        }
    }
}
