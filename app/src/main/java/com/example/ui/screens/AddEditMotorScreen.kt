package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.example.model.DuplicateMatchResult
import com.example.model.MotorConnectionOptions
import com.example.model.SinglePhaseCategories
import com.example.model.SinglePhaseMotor
import com.example.model.ThreePhaseMotor
import com.example.ui.components.DuplicateCheckErrorDialog
import com.example.ui.components.DuplicateWarningDialog
import com.example.ui.components.ErrorDialog
import com.example.ui.components.LoadingDialog
import com.example.ui.components.MotorReviewConfirmationDialog
import com.example.ui.components.MotorReviewDraft
import com.example.ui.components.SuccessAnimationDialog
import com.example.viewmodel.AuthViewModel
import com.example.viewmodel.DuplicateCheckState
import com.example.viewmodel.MotorViewModel
import com.example.viewmodel.UiState
import kotlinx.coroutines.launch

private val StringListSaver = listSaver<List<String>, String>(
    save = { it.toList() },
    restore = { it.toList() }
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditMotorScreen(
    navController: NavController,
    motorViewModel: MotorViewModel,
    type: String,
    id: String?,
    authViewModel: AuthViewModel,
    initialCategory: String? = null
) {
    val currentUser by authViewModel.currentUser.collectAsState()
    if (currentUser == null) {
        LaunchedEffect(Unit) {
            navController.navigate("public_login") {
                popUpTo(0) { inclusive = true }
            }
        }
        return
    }

    val singlePhaseMotors by motorViewModel.singlePhaseMotors.collectAsState()
    val threePhaseMotors by motorViewModel.threePhaseMotors.collectAsState()
    val searchResults by motorViewModel.searchResults.collectAsState()
    val uiState by motorViewModel.uiState.collectAsState()
    val duplicateCheckState by motorViewModel.duplicateCheckState.collectAsState()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var hasInitializedFormSession by rememberSaveable(type, id) { mutableStateOf(false) }
    LaunchedEffect(type, id) {
        if (!hasInitializedFormSession) {
            motorViewModel.resetDuplicateCheckState()
            motorViewModel.resetUiState()
            hasInitializedFormSession = true
        }
    }

    var existingPhotoUrls by rememberSaveable(stateSaver = StringListSaver) { mutableStateOf(emptyList()) }
    var photoUrl by rememberSaveable { mutableStateOf("") }
    var companyName by rememberSaveable { mutableStateOf("") }
    var hp by rememberSaveable { mutableStateOf("") }
    var capacitor by rememberSaveable { mutableStateOf("") }
    var rpm by rememberSaveable { mutableStateOf("") }
    var amps by rememberSaveable { mutableStateOf("") }
    var coilSize by rememberSaveable { mutableStateOf("") }
    var selectedConnectionOption by rememberSaveable { mutableStateOf("") }
    var customConnection by rememberSaveable { mutableStateOf("") }
    var runningPitch by rememberSaveable { mutableStateOf("") }
    var runningTurn by rememberSaveable { mutableStateOf("") }
    var runningSwg by rememberSaveable { mutableStateOf("") }
    var runningWeight by rememberSaveable { mutableStateOf("") }
    var startingPitch by rememberSaveable { mutableStateOf("") }
    var startingTurn by rememberSaveable { mutableStateOf("") }
    var startingSwg by rememberSaveable { mutableStateOf("") }
    var startingWeight by rememberSaveable { mutableStateOf("") }

    var slot by rememberSaveable { mutableStateOf("") }
    var pitch by rememberSaveable { mutableStateOf("") }
    var turn by rememberSaveable { mutableStateOf("") }
    var swg by rememberSaveable { mutableStateOf("") }
    var weight by rememberSaveable { mutableStateOf("") }

    var selectedImageUriStrings by rememberSaveable(stateSaver = StringListSaver) { mutableStateOf(emptyList()) }
    val selectedImageUris = remember(selectedImageUriStrings) { selectedImageUriStrings.map(Uri::parse) }
    var existingCreatedBy by rememberSaveable { mutableStateOf("") }
    var existingCreatedByName by rememberSaveable { mutableStateOf("") }
    var existingStatus by rememberSaveable { mutableStateOf("approved") }
    val defaultCategory = remember(type, initialCategory) {
        if (type == "single") {
            if (!initialCategory.isNullOrBlank()) SinglePhaseCategories.resolveEditableCategory(initialCategory)
            else SinglePhaseCategories.SELF_PRIMING
        } else {
            if (!initialCategory.isNullOrBlank()) initialCategory else "Monoblock"
        }
    }
    var category by rememberSaveable(id, defaultCategory) { mutableStateOf(defaultCategory) }
    var isUploading by remember { mutableStateOf(false) }
    var uploadProgress by remember { mutableStateOf(0) }
    var totalUploads by remember { mutableStateOf(0) }
    var photoUploadError by remember { mutableStateOf<String?>(null) }
    var showReviewDialog by rememberSaveable(type, id) { mutableStateOf(false) }
    var isLoadedForId by rememberSaveable(id) { mutableStateOf(false) }

    val totalPhotos = existingPhotoUrls.size + selectedImageUris.size

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(6)
    ) { uris ->
        if (uris.isNotEmpty()) {
            val remainingSlots = 6 - (existingPhotoUrls.size + selectedImageUris.size)
            if (remainingSlots > 0) {
                selectedImageUriStrings = selectedImageUriStrings + uris.take(remainingSlots).map { it.toString() }
            } else {
                Toast.makeText(context, "Maximum 6 photos allowed. Remove existing photos first.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(id, type, currentUser?.role) {
        if (id != null && id != "new") {
            motorViewModel.ensureMotorLoaded(
                type = type,
                id = id,
                isAdmin = currentUser?.role?.equals("admin", ignoreCase = true) == true
            )
        }
    }

    LaunchedEffect(id, singlePhaseMotors, threePhaseMotors, searchResults) {
        if (id != null && id != "new" && !isLoadedForId) {
            if (type == "single") {
                val motor = motorViewModel.findSinglePhaseMotor(id)
                if (motor != null) {
                    existingPhotoUrls = motor.photoUrls.ifEmpty { if (motor.photoUrl.isNotEmpty()) listOf(motor.photoUrl) else emptyList() }
                    existingCreatedBy = motor.createdBy
                    existingCreatedByName = motor.createdByName
                    existingStatus = motor.status
                    category = SinglePhaseCategories.resolveEditableCategory(motor.category)
                    photoUrl = motor.photoUrl
                    companyName = motor.companyName
                    hp = motor.hp
                    capacitor = motor.capacitor
                    rpm = motor.rpm
                    amps = motor.amps
                    coilSize = motor.coilSize
                    val (connOption, customConn) = MotorConnectionOptions.resolveSavedSelection(motor.connection)
                    selectedConnectionOption = connOption
                    customConnection = customConn
                    runningPitch = motor.runningPitch
                    runningTurn = motor.runningTurn
                    runningSwg = motor.runningSwg
                    runningWeight = motor.runningWeight
                    startingPitch = motor.startingPitch
                    startingTurn = motor.startingTurn
                    startingSwg = motor.startingSwg
                    startingWeight = motor.startingWeight
                    isLoadedForId = true
                }
            } else {
                val motor = motorViewModel.findThreePhaseMotor(id)
                if (motor != null) {
                    existingPhotoUrls = motor.photoUrls.ifEmpty { if (motor.photoUrl.isNotEmpty()) listOf(motor.photoUrl) else emptyList() }
                    existingCreatedBy = motor.createdBy
                    existingCreatedByName = motor.createdByName
                    existingStatus = motor.status
                    if (motor.category.isNotEmpty()) {
                        category = motor.category
                    }
                    photoUrl = motor.photoUrl
                    companyName = motor.name
                    slot = motor.slot
                    hp = motor.hp
                    rpm = motor.rpm
                    amps = motor.amps
                    coilSize = motor.coilSize
                    val (connOption, customConn) = MotorConnectionOptions.resolveSavedSelection(motor.connection)
                    selectedConnectionOption = connOption
                    customConnection = customConn
                    pitch = motor.pitch
                    turn = motor.turn
                    swg = motor.swg
                    weight = motor.weight
                    isLoadedForId = true
                }
            }
        }
    }

    val userSnapshot = currentUser
    val isPublicUser = userSnapshot?.isAdmin() != true
    val actualId = if (id == "new") "" else id ?: ""
    val authUid = runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid }.getOrNull() ?: ""
    val effectiveUid = userSnapshot?.id?.ifBlank { authUid } ?: authUid
    val effectiveUserName = userSnapshot?.name?.ifBlank { "Public User" } ?: "Public User"
    val finalStatus = if (isPublicUser) {
        "pending"
    } else if (actualId.isNotEmpty()) {
        existingStatus.ifBlank { "approved" }
    } else {
        "approved"
    }
    val finalCreatedBy = if (isPublicUser) {
        effectiveUid
    } else {
        if (actualId.isNotEmpty()) existingCreatedBy.ifEmpty { effectiveUid } else effectiveUid
    }
    val finalCreatedByName = if (isPublicUser) {
        effectiveUserName
    } else {
        if (actualId.isNotEmpty()) existingCreatedByName else effectiveUserName
    }
    val finalConnection = MotorConnectionOptions.resolveForSave(selectedConnectionOption, customConnection)

    fun buildSinglePhasePayload(
        photoUrls: List<String>,
        bypassMatches: List<DuplicateMatchResult> = emptyList()
    ): SinglePhaseMotor {
        val isBypassed = bypassMatches.isNotEmpty()
        return SinglePhaseMotor(
            id = actualId,
            category = category,
            photoUrl = photoUrls.firstOrNull() ?: photoUrl,
            photoUrls = photoUrls,
            companyName = companyName.trim(),
            hp = hp.trim(),
            capacitor = capacitor.trim(),
            rpm = rpm.trim(),
            amps = amps.trim(),
            coilSize = coilSize.trim(),
            connection = finalConnection,
            runningPitch = runningPitch.trim(),
            runningTurn = runningTurn.trim(),
            runningSwg = runningSwg.trim(),
            runningWeight = runningWeight.trim(),
            startingPitch = startingPitch.trim(),
            startingTurn = startingTurn.trim(),
            startingSwg = startingSwg.trim(),
            startingWeight = startingWeight.trim(),
            status = finalStatus,
            createdBy = finalCreatedBy,
            createdByName = finalCreatedByName,
            duplicateWarningBypassed = isBypassed,
            duplicateMatchedIds = bypassMatches.map { it.id }.distinct(),
            duplicateBypassLevel = bypassMatches.firstOrNull()?.matchLevel?.name ?: "",
            duplicateBypassedAt = if (isBypassed) System.currentTimeMillis() else 0L
        )
    }

    fun buildThreePhasePayload(
        photoUrls: List<String>,
        bypassMatches: List<DuplicateMatchResult> = emptyList()
    ): ThreePhaseMotor {
        val isBypassed = bypassMatches.isNotEmpty()
        return ThreePhaseMotor(
            id = actualId,
            category = category,
            photoUrl = photoUrls.firstOrNull() ?: photoUrl,
            photoUrls = photoUrls,
            name = companyName.trim(),
            slot = slot.trim(),
            hp = hp.trim(),
            rpm = rpm.trim(),
            amps = amps.trim(),
            coilSize = coilSize.trim(),
            connection = finalConnection,
            pitch = pitch.trim(),
            turn = turn.trim(),
            swg = swg.trim(),
            weight = weight.trim(),
            status = finalStatus,
            createdBy = finalCreatedBy,
            createdByName = finalCreatedByName,
            duplicateWarningBypassed = isBypassed,
            duplicateMatchedIds = bypassMatches.map { it.id }.distinct(),
            duplicateBypassLevel = bypassMatches.firstOrNull()?.matchLevel?.name ?: "",
            duplicateBypassedAt = if (isBypassed) System.currentTimeMillis() else 0L
        )
    }

    fun uploadPhotosAndSave(bypassMatches: List<DuplicateMatchResult> = emptyList()) {
        if (isUploading || uiState is UiState.Loading || uiState is UiState.Success) return
        coroutineScope.launch {
            photoUploadError = null
            var finalPhotoUrls = existingPhotoUrls
            if (selectedImageUris.isNotEmpty()) {
                isUploading = true
                val newUrls = mutableListOf<String>()
                totalUploads = selectedImageUris.size
                uploadProgress = 0
                for (uri in selectedImageUris) {
                    val uploadResult = motorViewModel.uploadPhoto(context, uri)
                    if (uploadResult.isSuccess) {
                        newUrls.add(uploadResult.getOrNull() ?: "")
                        uploadProgress++
                    } else {
                        isUploading = false
                        showReviewDialog = false
                        val errorMsg = uploadResult.exceptionOrNull()?.message ?: "Unknown error"
                        photoUploadError = "Photo upload failed: $errorMsg"
                        return@launch
                    }
                }
                finalPhotoUrls = existingPhotoUrls + newUrls
                isUploading = false
            }

            if (type == "single") {
                motorViewModel.saveSinglePhase(buildSinglePhasePayload(finalPhotoUrls, bypassMatches))
            } else {
                motorViewModel.saveThreePhase(buildThreePhasePayload(finalPhotoUrls, bypassMatches))
            }
        }
    }

    fun validateAndCheckDuplicatesOrSave() {
        if (isUploading || uiState is UiState.Loading || uiState is UiState.Success || duplicateCheckState is DuplicateCheckState.Checking) {
            return
        }
        if (companyName.isBlank()) {
            Toast.makeText(
                context,
                if (type == "single") "Please enter Company Name" else "Please enter Motor/Company Name",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        if (hp.isBlank()) {
            Toast.makeText(context, "Please enter HP rating", Toast.LENGTH_SHORT).show()
            return
        }
        if (selectedConnectionOption == MotorConnectionOptions.OPTION_OTHER && customConnection.isBlank()) {
            Toast.makeText(context, "Please enter custom connection", Toast.LENGTH_SHORT).show()
            return
        }
        if (isPublicUser && actualId.isNotEmpty()) {
            Toast.makeText(context, "Permission denied: Public users cannot edit motor data.", Toast.LENGTH_SHORT).show()
            return
        }

        if (actualId.isEmpty()) {
            // New motor entry: ALWAYS run Smart Duplicate Detection before uploading/saving
            val isAdmin = !isPublicUser
            if (type == "single") {
                motorViewModel.checkSinglePhaseDuplicates(
                    candidate = buildSinglePhasePayload(existingPhotoUrls),
                    isAdmin = isAdmin,
                    currentUserId = effectiveUid,
                    onNoDuplicates = { uploadPhotosAndSave(emptyList()) }
                )
            } else {
                motorViewModel.checkThreePhaseDuplicates(
                    candidate = buildThreePhasePayload(existingPhotoUrls),
                    isAdmin = isAdmin,
                    currentUserId = effectiveUid,
                    onNoDuplicates = { uploadPhotosAndSave(emptyList()) }
                )
            }
        } else {
            uploadPhotosAndSave(emptyList())
        }
    }

    var hideDuplicateDialogWhileInspecting by rememberSaveable(type, id) { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hideDuplicateDialogWhileInspecting = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(duplicateCheckState, uiState) {
        if (duplicateCheckState is DuplicateCheckState.DuplicatesFound ||
            duplicateCheckState is DuplicateCheckState.Error ||
            uiState is UiState.Success ||
            uiState is UiState.Error
        ) {
            showReviewDialog = false
        }
    }

    BackHandler {
        if (showReviewDialog) {
            if (!isUploading && uiState !is UiState.Loading && duplicateCheckState !is DuplicateCheckState.Checking) {
                showReviewDialog = false
            }
        } else {
            motorViewModel.resetDuplicateCheckState()
            navController.navigateUp()
        }
    }

    val isConfirmProcessing = isUploading ||
        uiState is UiState.Loading ||
        duplicateCheckState is DuplicateCheckState.Checking

    // 1. Review & Confirmation Dialog (opened when user presses Submit / Update)
    if (showReviewDialog &&
        duplicateCheckState !is DuplicateCheckState.DuplicatesFound &&
        duplicateCheckState !is DuplicateCheckState.Error &&
        uiState !is UiState.Success &&
        uiState !is UiState.Error
    ) {
        MotorReviewConfirmationDialog(
            draft = MotorReviewDraft(
                type = type,
                isEditMode = actualId.isNotEmpty(),
                isPublicUser = isPublicUser,
                category = category,
                companyName = companyName,
                hp = hp,
                capacitor = capacitor,
                slot = slot,
                rpm = rpm,
                amps = amps,
                coilSize = coilSize,
                selectedConnectionOption = selectedConnectionOption,
                customConnection = customConnection,
                finalConnection = finalConnection,
                runningPitch = runningPitch,
                runningTurn = runningTurn,
                runningSwg = runningSwg,
                runningWeight = runningWeight,
                startingPitch = startingPitch,
                startingTurn = startingTurn,
                startingSwg = startingSwg,
                startingWeight = startingWeight,
                pitch = pitch,
                turn = turn,
                swg = swg,
                weight = weight,
                existingPhotoUrls = existingPhotoUrls,
                selectedImageUris = selectedImageUris
            ),
            isConfirmProcessing = isConfirmProcessing,
            onEditDetails = {
                if (!isConfirmProcessing) {
                    showReviewDialog = false
                }
            },
            onConfirmAndSave = {
                validateAndCheckDuplicatesOrSave()
            }
        )
    }

    // 2. Duplicate Detection & Upload / Save State Dialogs
    if (!showReviewDialog && duplicateCheckState is DuplicateCheckState.Checking) {
        LoadingDialog("Checking for Duplicate Motors...")
    } else if (duplicateCheckState is DuplicateCheckState.DuplicatesFound && !hideDuplicateDialogWhileInspecting) {
        val dupState = duplicateCheckState as DuplicateCheckState.DuplicatesFound
        DuplicateWarningDialog(
            matches = dupState.matches,
            isAdmin = !isPublicUser,
            isProcessing = isUploading || uiState is UiState.Loading,
            onViewExisting = { match ->
                hideDuplicateDialogWhileInspecting = true
                navController.navigate("motor_detail/${match.motorType}/${match.id}")
            },
            onCancel = {
                hideDuplicateDialogWhileInspecting = false
                motorViewModel.resetDuplicateCheckState()
            },
            onIgnoreAndAddAnyway = {
                val matches = dupState.matches
                hideDuplicateDialogWhileInspecting = false
                motorViewModel.resetDuplicateCheckState()
                uploadPhotosAndSave(matches)
            }
        )
    } else if (duplicateCheckState is DuplicateCheckState.Error) {
        val errState = duplicateCheckState as DuplicateCheckState.Error
        DuplicateCheckErrorDialog(
            message = errState.message,
            onRetry = {
                motorViewModel.resetDuplicateCheckState()
                validateAndCheckDuplicatesOrSave()
            },
            onDismiss = {
                motorViewModel.resetDuplicateCheckState()
            }
        )
    }

    photoUploadError?.let { errMsg ->
        ErrorDialog(
            title = "Photo Upload Failed",
            message = errMsg,
            onRetry = {
                photoUploadError = null
                validateAndCheckDuplicatesOrSave()
            },
            onDismiss = { photoUploadError = null }
        )
    }

    if (!showReviewDialog && uiState is UiState.Loading) {
        LoadingDialog("Saving...")
    } else if (!showReviewDialog && isUploading) {
        LoadingDialog(if (totalUploads > 1) "Uploading Photos ($uploadProgress/$totalUploads)..." else "Uploading Photo...")
    } else if (uiState is UiState.Success) {
        val user = authViewModel.currentUser.value
        val isPublic = user?.isAdmin() != true
        val title = when {
            isPublic -> "Motor Data Submitted Successfully!"
            actualId.isNotEmpty() -> "Motor Data Updated Successfully!"
            else -> "Motor Data Saved Successfully!"
        }
        val msg = when {
            isPublic -> "Your data is waiting for Admin Approval."
            actualId.isNotEmpty() -> "Your updated motor record has been saved to Firebase."
            else -> "The new motor winding record is now saved in the database."
        }
        SuccessAnimationDialog(
            title = title,
            message = msg,
            showConfetti = true,
            doneButtonText = "Done",
            onDismiss = {
                motorViewModel.resetDuplicateCheckState()
                motorViewModel.resetUiState()
                navController.navigateUp()
            }
        )
    } else if (uiState is UiState.Error) {
        ErrorDialog(
            title = "Save Failed",
            message = (uiState as UiState.Error).message,
            onDismiss = { motorViewModel.resetUiState() }
        )
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    Column {
                        Text(if (id == "new") "Add Motor Data" else "Edit Motor Data", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(if (type == "single") "Single Phase Motor" else "Three Phase Motor", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        motorViewModel.resetDuplicateCheckState()
                        navController.navigateUp()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        val scrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            
            // PHOTO SECTION
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (totalPhotos > 0) {
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            existingPhotoUrls.forEach { url ->
                                Box(modifier = Modifier.size(160.dp).clip(RoundedCornerShape(16.dp))) {
                                    AsyncImage(
                                        model = url,
                                        contentDescription = "Motor Photo",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                    IconButton(
                                        onClick = { existingPhotoUrls = existingPhotoUrls.filter { it != url } },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .size(28.dp)
                                            .background(Color.Black.copy(alpha = 0.7f), CircleShape)
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Remove photo", tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                            selectedImageUris.forEach { uri ->
                                Box(modifier = Modifier.size(160.dp).clip(RoundedCornerShape(16.dp))) {
                                    AsyncImage(
                                        model = uri,
                                        contentDescription = "Motor Photo",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                    IconButton(
                                        onClick = {
                                            selectedImageUriStrings = selectedImageUriStrings.filter { it != uri.toString() }
                                        },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .size(28.dp)
                                            .background(Color.Black.copy(alpha = 0.7f), CircleShape)
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Remove photo", tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(120.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Button(
                        onClick = {
                            val remaining = 6 - totalPhotos
                            if (remaining > 0) {
                                photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            } else {
                                Toast.makeText(context, "Maximum 6 photos allowed. Remove a photo to add another.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = totalPhotos < 6,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer)
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (totalPhotos == 0) "Add Photos (Max 6)" else "Add Photos ($totalPhotos/6)", fontWeight = FontWeight.Bold)
                    }

                    val safeDiagnostic = remember { motorViewModel.getSafeDiagnostic() }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(
                                    when (safeDiagnostic.status) {
                                        com.example.repository.MotorRepository.SafeKeyStatus.KEY_PRESENT -> Color(0xFF2E7D32)
                                        com.example.repository.MotorRepository.SafeKeyStatus.KEY_LITERAL_PLACEHOLDER -> Color(0xFFED6C02)
                                        com.example.repository.MotorRepository.SafeKeyStatus.KEY_EMPTY -> Color(0xFFD32F2F)
                                    },
                                    CircleShape
                                )
                        )
                        Text(
                            text = "ImgBB Status: ${safeDiagnostic.status} (length: ${safeDiagnostic.length})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (type == "single") {
                FormSection("Motor Category & Info", Icons.Rounded.Category) {
                    Text("Select Motor Category *", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    val singleCategories = SinglePhaseCategories.ALL_OPTIONS
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        singleCategories.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat, fontWeight = if (category == cat) FontWeight.Bold else FontWeight.Normal) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("single_category_chip_${cat.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')}")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    PremiumTextField(
                        value = companyName,
                        onValueChange = { companyName = it },
                        label = "Company Name",
                        modifier = Modifier.testTag("single_company_name_input")
                    )
                    PremiumTextField(
                        value = hp,
                        onValueChange = { hp = it },
                        label = "HP",
                        modifier = Modifier.testTag("single_hp_input")
                    )
                    PremiumTextField(
                        value = capacitor,
                        onValueChange = { capacitor = it },
                        label = "Capacitor",
                        modifier = Modifier.testTag("single_capacitor_input")
                    )
                    PremiumTextField(
                        value = rpm,
                        onValueChange = { rpm = it },
                        label = "RPM",
                        placeholder = "e.g. 1440, 2800",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.testTag("single_rpm_input")
                    )
                    PremiumTextField(
                        value = amps,
                        onValueChange = { amps = it },
                        label = "Amps",
                        placeholder = "e.g. 4.5",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.testTag("single_amps_input")
                    )
                    PremiumTextField(
                        value = coilSize,
                        onValueChange = { coilSize = it },
                        label = "Coil Size",
                        placeholder = "e.g. 22 SWG / custom size",
                        modifier = Modifier.testTag("single_coil_size_input")
                    )
                    ConnectionDropdownField(
                        selectedOption = selectedConnectionOption,
                        customConnection = customConnection,
                        onOptionSelected = { option ->
                            selectedConnectionOption = option
                            if (option != MotorConnectionOptions.OPTION_OTHER) {
                                customConnection = ""
                            }
                        },
                        onCustomConnectionChange = { customConnection = it }
                    )
                }
                
                FormSection("Running Winding", Icons.Rounded.Speed) {
                    PremiumTextField(
                        value = runningPitch,
                        onValueChange = { runningPitch = it },
                        label = "Pitch",
                        modifier = Modifier.testTag("single_running_pitch_input")
                    )
                    PremiumTextField(
                        value = runningTurn,
                        onValueChange = { runningTurn = it },
                        label = "Turn",
                        modifier = Modifier.testTag("single_running_turn_input")
                    )
                    PremiumTextField(
                        value = runningSwg,
                        onValueChange = { runningSwg = it },
                        label = "SWG",
                        modifier = Modifier.testTag("single_running_swg_input")
                    )
                    PremiumTextField(
                        value = runningWeight,
                        onValueChange = { runningWeight = it },
                        label = "Weight",
                        modifier = Modifier.testTag("single_running_weight_input")
                    )
                }
                
                FormSection("Starting Winding", Icons.Rounded.Bolt) {
                    PremiumTextField(
                        value = startingPitch,
                        onValueChange = { startingPitch = it },
                        label = "Pitch",
                        modifier = Modifier.testTag("single_starting_pitch_input")
                    )
                    PremiumTextField(
                        value = startingTurn,
                        onValueChange = { startingTurn = it },
                        label = "Turn",
                        modifier = Modifier.testTag("single_starting_turn_input")
                    )
                    PremiumTextField(
                        value = startingSwg,
                        onValueChange = { startingSwg = it },
                        label = "SWG",
                        modifier = Modifier.testTag("single_starting_swg_input")
                    )
                    PremiumTextField(
                        value = startingWeight,
                        onValueChange = { startingWeight = it },
                        label = "Weight",
                        modifier = Modifier.testTag("single_starting_weight_input")
                    )
                }
            } else {
                FormSection("Motor Category & Info", Icons.Rounded.Category) {
                    Text("Select Motor Category *", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    val threeCategories = listOf("Monoblock", "Submersible", "Pandubi", "General / Other Motors")
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        threeCategories.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat, fontWeight = if (category == cat) FontWeight.Bold else FontWeight.Normal) },
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    PremiumTextField(
                        value = companyName,
                        onValueChange = { companyName = it },
                        label = "Motor/Company Name",
                        modifier = Modifier.testTag("three_company_name_input")
                    )
                    PremiumTextField(
                        value = slot,
                        onValueChange = { slot = it },
                        label = "Slot",
                        modifier = Modifier.testTag("three_slot_input")
                    )
                    PremiumTextField(
                        value = hp,
                        onValueChange = { hp = it },
                        label = "HP",
                        modifier = Modifier.testTag("three_hp_input")
                    )
                    PremiumTextField(
                        value = rpm,
                        onValueChange = { rpm = it },
                        label = "RPM",
                        placeholder = "e.g. 1440, 2800",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.testTag("three_rpm_input")
                    )
                    PremiumTextField(
                        value = amps,
                        onValueChange = { amps = it },
                        label = "Amps",
                        placeholder = "e.g. 7.5",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.testTag("three_amps_input")
                    )
                    PremiumTextField(
                        value = coilSize,
                        onValueChange = { coilSize = it },
                        label = "Coil Size",
                        placeholder = "e.g. 20 SWG / custom size",
                        modifier = Modifier.testTag("three_coil_size_input")
                    )
                    ConnectionDropdownField(
                        selectedOption = selectedConnectionOption,
                        customConnection = customConnection,
                        onOptionSelected = { option ->
                            selectedConnectionOption = option
                            if (option != MotorConnectionOptions.OPTION_OTHER) {
                                customConnection = ""
                            }
                        },
                        onCustomConnectionChange = { customConnection = it }
                    )
                }
                
                FormSection("Winding Data", Icons.Rounded.Label) {
                    PremiumTextField(
                        value = pitch,
                        onValueChange = { pitch = it },
                        label = "Pitch",
                        modifier = Modifier.testTag("three_pitch_input")
                    )
                    PremiumTextField(
                        value = turn,
                        onValueChange = { turn = it },
                        label = "Turn",
                        modifier = Modifier.testTag("three_turn_input")
                    )
                    PremiumTextField(
                        value = swg,
                        onValueChange = { swg = it },
                        label = "SWG",
                        modifier = Modifier.testTag("three_swg_input")
                    )
                    PremiumTextField(
                        value = weight,
                        onValueChange = { weight = it },
                        label = "Weight",
                        modifier = Modifier.testTag("three_weight_input")
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = {
                    if (!isConfirmProcessing && !showReviewDialog) {
                        showReviewDialog = true
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("submit_motor_data_button"),
                shape = RoundedCornerShape(16.dp),
                enabled = !isConfirmProcessing && !showReviewDialog
            ) {
                Icon(
                    imageVector = Icons.Rounded.FactCheck,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (actualId.isEmpty()) "Submit Motor Data" else "Review & Update",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium
                )
            }
            
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
fun FormSection(title: String, icon: ImageVector, content: @Composable ColumnScope.() -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 12.dp, start = 4.dp)) {
            Box(
                modifier = Modifier.size(32.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(16.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
        
        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                content()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectionDropdownField(
    selectedOption: String,
    customConnection: String,
    onOptionSelected: (String) -> Unit,
    onCustomConnectionChange: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded }
        ) {
            OutlinedTextField(
                value = selectedOption,
                onValueChange = {},
                readOnly = true,
                label = { Text("Connection") },
                placeholder = { Text("Select connection type") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    .testTag("connection_dropdown"),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                ),
                singleLine = true
            )

            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                MotorConnectionOptions.DROPDOWN_OPTIONS.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option) },
                        onClick = {
                            onOptionSelected(option)
                            expanded = false
                        },
                        modifier = Modifier.testTag("connection_option_${option.lowercase().replace("-", "_")}")
                    )
                }
            }
        }

        if (selectedOption == MotorConnectionOptions.OPTION_OTHER) {
            PremiumTextField(
                value = customConnection,
                onValueChange = onCustomConnectionChange,
                label = "Custom Connection",
                placeholder = "Enter custom connection type",
                modifier = Modifier.testTag("custom_connection_input")
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PremiumTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        keyboardOptions = keyboardOptions,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.surfaceVariant,
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface
        ),
        singleLine = true
    )
}
