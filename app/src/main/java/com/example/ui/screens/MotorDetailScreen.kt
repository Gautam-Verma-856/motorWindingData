package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.ui.components.AddedByCard
import com.example.ui.components.AdminReviewBanner
import com.example.ui.components.ConfirmationDialog
import com.example.ui.components.ErrorDialog
import com.example.ui.components.FullScreenImageViewer
import com.example.ui.components.LoadingDialog
import com.example.ui.components.MotorDetailItem
import com.example.ui.components.MotorDetailSectionCard
import com.example.ui.components.MotorPhotoGallery
import com.example.ui.components.RejectionReasonCard
import com.example.ui.components.RejectionReasonDialog
import com.example.ui.components.SuccessAnimationDialog
import com.example.ui.components.formatHpDisplay
import com.example.ui.components.isAvailableMotorField
import com.example.viewmodel.MotorViewModel
import com.example.viewmodel.UiState
import com.google.firebase.auth.FirebaseAuth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MotorDetailScreen(
    navController: NavController,
    motorViewModel: MotorViewModel,
    type: String,
    id: String,
    role: String,
    currentUserId: String = ""
) {
    val singlePhaseMotors by motorViewModel.singlePhaseMotors.collectAsState()
    val threePhaseMotors by motorViewModel.threePhaseMotors.collectAsState()
    val searchResults by motorViewModel.searchResults.collectAsState()
    val uiState by motorViewModel.uiState.collectAsState()
    val isAdmin = role.trim().equals("admin", ignoreCase = true)
    val effectiveUid = remember(currentUserId) {
        currentUserId.ifBlank {
            runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull().orEmpty()
        }
    }

    var fullScreenPhotos by remember { mutableStateOf<List<String>?>(null) }
    var fullScreenInitialIndex by remember { mutableIntStateOf(0) }
    var showRejectDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    LaunchedEffect(id, type, isAdmin) {
        motorViewModel.ensureMotorLoaded(type, id, isAdmin = isAdmin)
        if (isAdmin) {
            motorViewModel.markMotorAsSeen(type, id)
        }
    }

    val singleMotor = remember(id, type, singlePhaseMotors, searchResults) {
        if (type == "single") motorViewModel.findSinglePhaseMotor(id) else null
    }
    val threeMotor = remember(id, type, threePhaseMotors, searchResults) {
        if (type != "single") motorViewModel.findThreePhaseMotor(id) else null
    }

    val canViewSingle = singleMotor != null && (
        isAdmin ||
            singleMotor.isExplicitlyApproved() ||
            (effectiveUid.isNotBlank() && singleMotor.createdBy == effectiveUid)
        )
    val canViewThree = threeMotor != null && (
        isAdmin ||
            threeMotor.isExplicitlyApproved() ||
            (effectiveUid.isNotBlank() && threeMotor.createdBy == effectiveUid)
        )
    val motorVisible = (type == "single" && canViewSingle) || (type != "single" && canViewThree)

    val motorName: String
    val motorSubtitle: String
    if (type == "single") {
        val m = if (canViewSingle) singleMotor else null
        motorName = m?.companyName?.takeIf { it.isAvailableMotorField() } ?: "Single Phase Motor"
        motorSubtitle = if (m != null) {
            listOfNotNull(
                "Single Phase",
                m.category.takeIf { it.isAvailableMotorField() },
                formatHpDisplay(m.hp).takeIf { it.isNotBlank() }
            ).joinToString(" • ")
        } else {
            "Motor Details"
        }
    } else {
        val m = if (canViewThree) threeMotor else null
        motorName = m?.name?.takeIf { it.isAvailableMotorField() } ?: "Three Phase Motor"
        motorSubtitle = if (m != null) {
            listOfNotNull(
                "Three Phase",
                m.category.takeIf { it.isAvailableMotorField() },
                formatHpDisplay(m.hp).takeIf { it.isNotBlank() }
            ).joinToString(" • ")
        } else {
            "Motor Details"
        }
    }

    val deletedRecordSummary = remember(motorName, motorSubtitle) {
        if (motorSubtitle != "Motor Details" && motorSubtitle.isNotBlank()) {
            "$motorName • $motorSubtitle"
        } else {
            motorName
        }
    }

    if (uiState is UiState.Loading) {
        LoadingDialog("Deleting Motor Data...")
    } else if (uiState is UiState.Success) {
        val action = (uiState as UiState.Success).message
        when (action) {
            "delete" -> {
                SuccessAnimationDialog(
                    title = "Deleted Successfully",
                    message = "$motorName has been removed from the database.",
                    showConfetti = false,
                    doneButtonText = "Done",
                    onDismiss = {
                        motorViewModel.resetUiState()
                        navController.navigateUp()
                    }
                )
            }
            "approve" -> {
                SuccessAnimationDialog(
                    title = "Approved Successfully",
                    message = "$motorName is now approved for public viewing.",
                    showConfetti = true,
                    doneButtonText = "Done",
                    onDismiss = { motorViewModel.resetUiState() }
                )
            }
            "reject" -> {
                SuccessAnimationDialog(
                    title = "Submission Rejected",
                    showConfetti = false,
                    doneButtonText = "Done",
                    onDismiss = { motorViewModel.resetUiState() }
                )
            }
        }
    } else if (uiState is UiState.Error) {
        ErrorDialog(
            title = "Action Failed",
            message = (uiState as UiState.Error).message,
            onDismiss = { motorViewModel.resetUiState() }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = motorName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = motorSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = { navController.navigateUp() },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (isAdmin && motorVisible) {
                        IconButton(
                            onClick = { navController.navigate("add_edit_motor/$type/$id") },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("detail_edit_button")
                        ) {
                            Icon(
                                Icons.Rounded.Edit,
                                contentDescription = "Edit Motor",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = { showDeleteDialog = true },
                            enabled = uiState !is UiState.Loading,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("detail_delete_button")
                        ) {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = "Delete Motor",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        val scrollState = rememberScrollState()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .verticalScroll(scrollState)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                if (type == "single") {
                    val motor = singleMotor
                    if (motor != null && canViewSingle) {
                        val isOwner = effectiveUid.isNotBlank() && motor.createdBy == effectiveUid
                        val displayUrls = when {
                            motor.photoUrls.isNotEmpty() -> motor.photoUrls
                            motor.photoUrl.isNotBlank() -> listOf(motor.photoUrl)
                            else -> emptyList()
                        }

                        MotorPhotoGallery(
                            photoUrls = displayUrls,
                            onPhotoClick = { photos, idx ->
                                fullScreenPhotos = photos
                                fullScreenInitialIndex = idx
                            }
                        )

                        MotorDetailSectionCard(
                            title = "Basic Specifications",
                            icon = Icons.Rounded.Info,
                            sectionTag = "section_basic_info",
                            statusValue = if (isAdmin || isOwner) motor.status else null,
                            items = listOf(
                                MotorDetailItem("Company / Motor Name", motor.companyName, "company_name"),
                                MotorDetailItem("Motor Type", "Single Phase", "motor_type"),
                                MotorDetailItem("Category", motor.category, "category"),
                                MotorDetailItem("HP", motor.hp, "hp"),
                                MotorDetailItem("Capacitor Value", motor.capacitor, "capacitor")
                            )
                        )

                        MotorDetailSectionCard(
                            title = "Electrical & Mechanical Specs",
                            icon = Icons.Rounded.Settings,
                            sectionTag = "section_electrical_specs",
                            items = listOf(
                                MotorDetailItem("RPM", motor.rpm, "rpm"),
                                MotorDetailItem("Amps", motor.amps, "amps"),
                                MotorDetailItem("Coil Size", motor.coilSize, "coil_size"),
                                MotorDetailItem("Connection", motor.connection, "connection")
                            )
                        )

                        MotorDetailSectionCard(
                            title = "Running Winding",
                            icon = Icons.Rounded.Speed,
                            sectionTag = "section_running_winding",
                            items = listOf(
                                MotorDetailItem("Pitch", motor.runningPitch, "running_pitch"),
                                MotorDetailItem("Turn", motor.runningTurn, "running_turn"),
                                MotorDetailItem("SWG / Wire Size", motor.runningSwg, "running_swg"),
                                MotorDetailItem("Weight", motor.runningWeight, "running_weight")
                            )
                        )

                        MotorDetailSectionCard(
                            title = "Starting Winding",
                            icon = Icons.Rounded.Bolt,
                            sectionTag = "section_starting_winding",
                            items = listOf(
                                MotorDetailItem("Pitch", motor.startingPitch, "starting_pitch"),
                                MotorDetailItem("Turn", motor.startingTurn, "starting_turn"),
                                MotorDetailItem("SWG / Wire Size", motor.startingSwg, "starting_swg"),
                                MotorDetailItem("Weight", motor.startingWeight, "starting_weight")
                            )
                        )

                        if (isAdmin && motor.createdByName.isAvailableMotorField()) {
                            AddedByCard(name = motor.createdByName.trim())
                        }

                        if ((isAdmin || isOwner) && motor.isRejected()) {
                            RejectionReasonCard(
                                rejectionReason = motor.rejectionReason,
                                reviewedByName = motor.reviewedByName,
                                reviewedAt = motor.reviewedAt
                            )
                        }

                        if (isAdmin) {
                            AdminReviewBanner(
                                isPending = motor.isPending(),
                                isRejected = motor.isRejected(),
                                onApprove = { motorViewModel.updateSinglePhaseStatus(motor.id, "approved") },
                                onReject = { showRejectDialog = true }
                            )
                        }
                    } else {
                        Text(
                            text = if (motor == null) "Motor not found." else "This motor record is not available.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("motor_detail_unavailable")
                        )
                    }
                } else {
                    val motor = threeMotor
                    if (motor != null && canViewThree) {
                        val isOwner = effectiveUid.isNotBlank() && motor.createdBy == effectiveUid
                        val displayUrls = when {
                            motor.photoUrls.isNotEmpty() -> motor.photoUrls
                            motor.photoUrl.isNotBlank() -> listOf(motor.photoUrl)
                            else -> emptyList()
                        }

                        MotorPhotoGallery(
                            photoUrls = displayUrls,
                            onPhotoClick = { photos, idx ->
                                fullScreenPhotos = photos
                                fullScreenInitialIndex = idx
                            }
                        )

                        MotorDetailSectionCard(
                            title = "Basic Specifications",
                            icon = Icons.Rounded.Info,
                            sectionTag = "section_basic_info",
                            statusValue = if (isAdmin || isOwner) motor.status else null,
                            items = listOf(
                                MotorDetailItem("Company / Motor Name", motor.name, "company_name"),
                                MotorDetailItem("Motor Type", "Three Phase", "motor_type"),
                                MotorDetailItem("Category", motor.category, "category"),
                                MotorDetailItem("HP", motor.hp, "hp"),
                                MotorDetailItem("Slot", motor.slot, "slot")
                            )
                        )

                        MotorDetailSectionCard(
                            title = "Electrical & Mechanical Specs",
                            icon = Icons.Rounded.Settings,
                            sectionTag = "section_electrical_specs",
                            items = listOf(
                                MotorDetailItem("RPM", motor.rpm, "rpm"),
                                MotorDetailItem("Amps", motor.amps, "amps"),
                                MotorDetailItem("Coil Size", motor.coilSize, "coil_size"),
                                MotorDetailItem("Connection", motor.connection, "connection")
                            )
                        )

                        MotorDetailSectionCard(
                            title = "Winding Data",
                            icon = Icons.Rounded.Label,
                            sectionTag = "section_three_phase_winding",
                            items = listOf(
                                MotorDetailItem("Pitch", motor.pitch, "pitch"),
                                MotorDetailItem("Turn", motor.turn, "turn"),
                                MotorDetailItem("SWG / Wire Size", motor.swg, "swg"),
                                MotorDetailItem("Weight", motor.weight, "weight")
                            )
                        )

                        if (isAdmin && motor.createdByName.isAvailableMotorField()) {
                            AddedByCard(name = motor.createdByName.trim())
                        }

                        if ((isAdmin || isOwner) && motor.isRejected()) {
                            RejectionReasonCard(
                                rejectionReason = motor.rejectionReason,
                                reviewedByName = motor.reviewedByName,
                                reviewedAt = motor.reviewedAt
                            )
                        }

                        if (isAdmin) {
                            AdminReviewBanner(
                                isPending = motor.isPending(),
                                isRejected = motor.isRejected(),
                                onApprove = { motorViewModel.updateThreePhaseStatus(motor.id, "approved") },
                                onReject = { showRejectDialog = true }
                            )
                        }
                    } else {
                        Text(
                            text = if (motor == null) "Motor not found." else "This motor record is not available.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("motor_detail_unavailable")
                        )
                    }
                }
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }

    if (fullScreenPhotos != null) {
        FullScreenImageViewer(
            photos = fullScreenPhotos!!,
            initialIndex = fullScreenInitialIndex,
            onDismiss = { fullScreenPhotos = null }
        )
    }

    if (showRejectDialog) {
        RejectionReasonDialog(
            onConfirm = { reason ->
                if (type == "single") {
                    motorViewModel.updateSinglePhaseStatus(id, "rejected", reason)
                } else {
                    motorViewModel.updateThreePhaseStatus(id, "rejected", reason)
                }
                showRejectDialog = false
            },
            onDismiss = { showRejectDialog = false }
        )
    }

    if (showDeleteDialog) {
        ConfirmationDialog(
            title = "Delete Motor Data?",
            message = "Are you sure you want to permanently delete this motor record? This action cannot be undone.",
            confirmText = "Delete",
            isDestructive = true,
            recordSummary = deletedRecordSummary,
            enabled = uiState !is UiState.Loading,
            onConfirm = {
                if (uiState !is UiState.Loading) {
                    showDeleteDialog = false
                    if (type == "single") {
                        motorViewModel.deleteSinglePhase(id)
                    } else {
                        motorViewModel.deleteThreePhase(id)
                    }
                }
            },
            onDismiss = { showDeleteDialog = false }
        )
    }
}
