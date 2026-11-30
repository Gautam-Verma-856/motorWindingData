package com.example.ui.components

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.model.MotorConnectionOptions

data class MotorReviewDraft(
    val type: String,
    val isEditMode: Boolean,
    val isPublicUser: Boolean,
    val category: String,
    val companyName: String,
    val hp: String,
    val capacitor: String = "",
    val slot: String = "",
    val rpm: String = "",
    val amps: String = "",
    val coilSize: String = "",
    val selectedConnectionOption: String = "",
    val customConnection: String = "",
    val finalConnection: String = "",
    val runningPitch: String = "",
    val runningTurn: String = "",
    val runningSwg: String = "",
    val runningWeight: String = "",
    val startingPitch: String = "",
    val startingTurn: String = "",
    val startingSwg: String = "",
    val startingWeight: String = "",
    val pitch: String = "",
    val turn: String = "",
    val swg: String = "",
    val weight: String = "",
    val existingPhotoUrls: List<String> = emptyList(),
    val selectedImageUris: List<Uri> = emptyList()
)

data class ReviewFieldRow(
    val label: String,
    val value: String,
    val testTag: String,
    val isMissingRequired: Boolean = false,
    val invalidReason: String? = null,
    val isRecommendedMissing: Boolean = false
)

@Composable
fun MotorReviewConfirmationDialog(
    draft: MotorReviewDraft,
    isConfirmProcessing: Boolean,
    onEditDetails: () -> Unit,
    onConfirmAndSave: () -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    val blockingErrors = remember(draft) {
        buildList {
            if (draft.companyName.isBlank()) {
                add(if (draft.type == "single") "Company Name is required." else "Motor / Company Name is required.")
            }
            if (draft.category.isBlank()) {
                add("Motor Category is required.")
            }
            if (draft.hp.isBlank()) {
                add("HP is required.")
            }
            if (draft.selectedConnectionOption == MotorConnectionOptions.OPTION_OTHER && draft.customConnection.isBlank()) {
                add("Custom connection value is required when 'Other' is selected.")
            }
            if (draft.rpm.isNotBlank() && !draft.rpm.any { it.isDigit() }) {
                add("RPM must contain a valid number.")
            }
            if (draft.amps.isNotBlank() && !draft.amps.any { it.isDigit() }) {
                add("Amps must contain a valid number.")
            }
        }
    }

    val rpmInvalidReason = if (draft.rpm.isNotBlank() && !draft.rpm.any { it.isDigit() }) "Invalid RPM" else null
    val ampsInvalidReason = if (draft.amps.isNotBlank() && !draft.amps.any { it.isDigit() }) "Invalid Amps" else null
    val customConnMissing = draft.selectedConnectionOption == MotorConnectionOptions.OPTION_OTHER && draft.customConnection.isBlank()

    val basicFields = remember(draft, rpmInvalidReason, ampsInvalidReason, customConnMissing) {
        if (draft.type == "single") {
            listOf(
                ReviewFieldRow("Motor Type", "Single Phase Motor", "review_field_motor_type"),
                ReviewFieldRow("Category", draft.category, "review_field_category", isMissingRequired = draft.category.isBlank()),
                ReviewFieldRow("Company Name", draft.companyName, "review_field_company_name", isMissingRequired = draft.companyName.isBlank()),
                ReviewFieldRow("HP", draft.hp, "review_field_hp", isMissingRequired = draft.hp.isBlank()),
                ReviewFieldRow("Capacitor", draft.capacitor, "review_field_capacitor"),
                ReviewFieldRow("RPM", draft.rpm, "review_field_rpm", invalidReason = rpmInvalidReason),
                ReviewFieldRow("Amps", draft.amps, "review_field_amps", invalidReason = ampsInvalidReason),
                ReviewFieldRow("Coil Size", draft.coilSize, "review_field_coil_size"),
                ReviewFieldRow(
                    label = "Connection",
                    value = if (customConnMissing) "" else draft.finalConnection,
                    testTag = "review_field_connection",
                    isMissingRequired = customConnMissing,
                    invalidReason = if (customConnMissing) "Custom value required" else null
                )
            )
        } else {
            listOf(
                ReviewFieldRow("Motor Type", "Three Phase Motor", "review_field_motor_type"),
                ReviewFieldRow("Category", draft.category, "review_field_category", isMissingRequired = draft.category.isBlank()),
                ReviewFieldRow("Motor / Company Name", draft.companyName, "review_field_company_name", isMissingRequired = draft.companyName.isBlank()),
                ReviewFieldRow("HP", draft.hp, "review_field_hp", isMissingRequired = draft.hp.isBlank()),
                ReviewFieldRow("Slot", draft.slot, "review_field_slot"),
                ReviewFieldRow("RPM", draft.rpm, "review_field_rpm", invalidReason = rpmInvalidReason),
                ReviewFieldRow("Amps", draft.amps, "review_field_amps", invalidReason = ampsInvalidReason),
                ReviewFieldRow("Coil Size", draft.coilSize, "review_field_coil_size"),
                ReviewFieldRow(
                    label = "Connection",
                    value = if (customConnMissing) "" else draft.finalConnection,
                    testTag = "review_field_connection",
                    isMissingRequired = customConnMissing,
                    invalidReason = if (customConnMissing) "Custom value required" else null
                )
            )
        }
    }

    val runningFields = remember(draft) {
        listOf(
            ReviewFieldRow("Pitch", draft.runningPitch, "review_field_running_pitch", isRecommendedMissing = draft.runningPitch.isBlank()),
            ReviewFieldRow("Turn", draft.runningTurn, "review_field_running_turn", isRecommendedMissing = draft.runningTurn.isBlank()),
            ReviewFieldRow("SWG", draft.runningSwg, "review_field_running_swg", isRecommendedMissing = draft.runningSwg.isBlank()),
            ReviewFieldRow("Weight", draft.runningWeight, "review_field_running_weight")
        )
    }

    val startingFields = remember(draft) {
        listOf(
            ReviewFieldRow("Pitch", draft.startingPitch, "review_field_starting_pitch"),
            ReviewFieldRow("Turn", draft.startingTurn, "review_field_starting_turn"),
            ReviewFieldRow("SWG", draft.startingSwg, "review_field_starting_swg"),
            ReviewFieldRow("Weight", draft.startingWeight, "review_field_starting_weight")
        )
    }

    val threeWindingFields = remember(draft) {
        listOf(
            ReviewFieldRow("Pitch", draft.pitch, "review_field_three_pitch", isRecommendedMissing = draft.pitch.isBlank()),
            ReviewFieldRow("Turn", draft.turn, "review_field_three_turn", isRecommendedMissing = draft.turn.isBlank()),
            ReviewFieldRow("SWG", draft.swg, "review_field_three_swg", isRecommendedMissing = draft.swg.isBlank()),
            ReviewFieldRow("Weight", draft.weight, "review_field_three_weight")
        )
    }

    val totalPhotoCount = draft.existingPhotoUrls.size + draft.selectedImageUris.size

    Dialog(
        onDismissRequest = { if (!isConfirmProcessing) onEditDetails() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !isConfirmProcessing,
            dismissOnClickOutside = !isConfirmProcessing
        )
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(220)) + scaleIn(
                initialScale = 0.94f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
            )
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 10.dp,
                shadowElevation = 16.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .widthIn(max = 620.dp)
                    .heightIn(max = 760.dp)
                    .testTag("motor_review_confirmation_dialog")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Top Banner Header
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (draft.isEditMode) Icons.Rounded.EditNote else Icons.Rounded.FactCheck,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (draft.isEditMode) "Review Updated Motor Data" else "Review & Confirm Motor Data",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (draft.isEditMode) {
                                        "Verify updated details before saving changes"
                                    } else {
                                        "Check all entered specifications before saving"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Scrollable Review Body
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Role / Mode Notice Banner
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (draft.isPublicUser) {
                                Color(0xFFF59E0B).copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (draft.isPublicUser) Color(0xFFF59E0B).copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag(if (draft.isPublicUser) "review_public_approval_notice" else "review_role_notice")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (draft.isPublicUser) Icons.Rounded.Info else Icons.Rounded.VerifiedUser,
                                    contentDescription = null,
                                    tint = if (draft.isPublicUser) Color(0xFFD97706) else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = when {
                                        draft.isEditMode -> "Update Preview: Confirming will update this motor record in Firebase."
                                        draft.isPublicUser -> "Public Submission: This record will be sent for Admin Approval after confirmation."
                                        else -> "Admin Submission: Smart duplicate check runs before saving to Firebase."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        // Missing / Invalid Required Fields Highlight Banner
                        if (blockingErrors.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("review_missing_fields_banner")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ErrorOutline,
                                            contentDescription = "Missing or invalid required fields",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = "Missing or Invalid Required Fields",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                    blockingErrors.forEach { err ->
                                        Text(
                                            text = "• $err",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    Text(
                                        text = "Tap 'Edit Details' below to fix the highlighted fields.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        // Motor Photos Preview
                        ReviewSectionCard(
                            title = if (totalPhotoCount > 0) "Motor Photos ($totalPhotoCount)" else "Motor Photos",
                            icon = Icons.Rounded.PhotoLibrary,
                            modifier = Modifier.testTag("review_photos_section")
                        ) {
                            if (totalPhotoCount > 0) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    draft.existingPhotoUrls.forEachIndexed { idx, url ->
                                        ReviewPhotoThumbnail(
                                            model = url,
                                            badge = "Saved ${idx + 1}"
                                        )
                                    }
                                    draft.selectedImageUris.forEachIndexed { idx, uri ->
                                        ReviewPhotoThumbnail(
                                            model = uri,
                                            badge = "Selected ${idx + 1}"
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = "No motor photos selected",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Basic Specifications
                        ReviewSectionCard(
                            title = "Basic Specifications",
                            icon = Icons.Rounded.Info,
                            modifier = Modifier.testTag("review_basic_section")
                        ) {
                            basicFields.forEachIndexed { index, row ->
                                ReviewFieldRowItem(row)
                                if (index < basicFields.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                }
                            }
                        }

                        // Winding Details
                        if (draft.type == "single") {
                            ReviewSectionCard(
                                title = "Running Winding",
                                icon = Icons.Rounded.Speed,
                                modifier = Modifier.testTag("review_running_section")
                            ) {
                                runningFields.forEachIndexed { index, row ->
                                    ReviewFieldRowItem(row)
                                    if (index < runningFields.lastIndex) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                    }
                                }
                            }

                            ReviewSectionCard(
                                title = "Starting Winding",
                                icon = Icons.Rounded.Bolt,
                                modifier = Modifier.testTag("review_starting_section")
                            ) {
                                startingFields.forEachIndexed { index, row ->
                                    ReviewFieldRowItem(row)
                                    if (index < startingFields.lastIndex) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                    }
                                }
                            }
                        } else {
                            ReviewSectionCard(
                                title = "Winding Data",
                                icon = Icons.Rounded.Label,
                                modifier = Modifier.testTag("review_three_winding_section")
                            ) {
                                threeWindingFields.forEachIndexed { index, row ->
                                    ReviewFieldRowItem(row)
                                    if (index < threeWindingFields.lastIndex) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // Action Buttons Footer
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onEditDetails,
                            enabled = !isConfirmProcessing,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .testTag("review_edit_details_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Edit Details",
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        AnimatedLoadingActionButton(
                            text = "Confirm & Save",
                            loadingText = "Saving...",
                            isLoading = isConfirmProcessing,
                            enabled = blockingErrors.isEmpty() && !isConfirmProcessing,
                            onClick = onConfirmAndSave,
                            modifier = Modifier
                                .weight(1.15f)
                                .testTag("review_confirm_save_button")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewPhotoThumbnail(
    model: Any,
    badge: String
) {
    Box(
        modifier = Modifier
            .size(92.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        AsyncImage(
            model = model,
            contentDescription = "Review Motor Photo",
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize()
        )
        Surface(
            color = Color.Black.copy(alpha = 0.68f),
            shape = RoundedCornerShape(topEnd = 10.dp),
            modifier = Modifier.align(Alignment.BottomStart)
        ) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun ReviewSectionCard(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            content()
        }
    }
}

@Composable
private fun ReviewFieldRowItem(row: ReviewFieldRow) {
    val hasError = row.isMissingRequired || row.invalidReason != null
    val containerColor = when {
        hasError -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
        row.isRecommendedMissing -> Color(0xFFF59E0B).copy(alpha = 0.08f)
        else -> Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(containerColor)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag(row.testTag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = row.label,
            style = MaterialTheme.typography.bodySmall,
            color = if (hasError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (hasError) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.weight(0.42f)
        )
        Row(
            modifier = Modifier.weight(0.58f),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            when {
                hasError -> {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = row.invalidReason ?: "Required",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                row.value.isNotBlank() -> {
                    Text(
                        text = row.value.trim(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                row.isRecommendedMissing -> {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = Color(0xFFD97706),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Missing",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFD97706)
                    )
                }
                else -> {
                    Text(
                        text = "Not entered",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}
