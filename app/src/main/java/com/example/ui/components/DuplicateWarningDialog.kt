package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.DuplicateFieldComparison
import com.example.model.DuplicateMatchLevel
import com.example.model.DuplicateMatchResult
import com.example.model.FieldMatchStatus
import com.example.ui.theme.LocalIsDarkTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DuplicateWarningDialog(
    matches: List<DuplicateMatchResult>,
    isAdmin: Boolean,
    isProcessing: Boolean = false,
    onViewExisting: (DuplicateMatchResult) -> Unit,
    onCancel: () -> Unit,
    onIgnoreAndAddAnyway: () -> Unit
) {
    if (matches.isEmpty()) return
    val topMatch = matches.first()
    val isDark = LocalIsDarkTheme.current || isSystemInDarkTheme()

    val (bannerContainer, bannerContent) = when (topMatch.matchLevel) {
        DuplicateMatchLevel.STRONG_DUPLICATE -> {
            MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        }
        DuplicateMatchLevel.POSSIBLE_DUPLICATE -> {
            if (isDark) Color(0xFF4A3200) to Color(0xFFFFD580) else Color(0xFFFFF4E5) to Color(0xFF8C4A00)
        }
        DuplicateMatchLevel.SIMILAR_RECORD -> {
            MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        }
    }

    Dialog(
        onDismissRequest = { if (!isProcessing) onCancel() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !isProcessing,
            dismissOnClickOutside = !isProcessing
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .widthIn(max = 560.dp)
                .heightIn(max = 720.dp)
                .testTag("duplicate_warning_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(bannerContainer)
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(bannerContent.copy(alpha = 0.14f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = "Duplicate warning",
                            tint = bannerContent,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Duplicate Motor Data Found!",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = bannerContent
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${topMatch.matchLevel.title} • ${matches.size} ${if (matches.size == 1) "matching record" else "matching records"}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = bannerContent.copy(alpha = 0.9f)
                        )
                    }
                    IconButton(
                        onClick = onCancel,
                        enabled = !isProcessing,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("duplicate_close_icon")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close duplicate warning",
                            tint = bannerContent
                        )
                    }
                }

                // Match List
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                        .testTag("duplicate_match_list"),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    matches.forEachIndexed { index, match ->
                        DuplicateMatchCard(
                            match = match,
                            isPrimary = index == 0,
                            isAdmin = isAdmin,
                            onViewExisting = { onViewExisting(match) }
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Footer Actions
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isAdmin) {
                            "Review existing records or save intentionally as a new record."
                        } else {
                            "Review existing records before submitting. Submitting anyway keeps your entry pending Admin review."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onCancel,
                            enabled = !isProcessing,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("duplicate_cancel_button")
                        ) {
                            Text("Cancel", fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = onIgnoreAndAddAnyway,
                            enabled = !isProcessing,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (topMatch.matchLevel == DuplicateMatchLevel.STRONG_DUPLICATE) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            ),
                            modifier = Modifier
                                .weight(1.4f)
                                .heightIn(min = 48.dp)
                                .testTag("duplicate_ignore_save_button")
                        ) {
                            Text(
                                text = "Ignore & Add Anyway",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DuplicateMatchCard(
    match: DuplicateMatchResult,
    isPrimary: Boolean,
    isAdmin: Boolean,
    onViewExisting: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current || isSystemInDarkTheme()

    val (levelBg, levelFg, borderColor) = when (match.matchLevel) {
        DuplicateMatchLevel.STRONG_DUPLICATE -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
        )
        DuplicateMatchLevel.POSSIBLE_DUPLICATE -> Triple(
            if (isDark) Color(0xFF4A3200) else Color(0xFFFFF3E0),
            if (isDark) Color(0xFFFFD580) else Color(0xFFE65100),
            if (isDark) Color(0xFFFFB74D).copy(alpha = 0.5f) else Color(0xFFFB8C00).copy(alpha = 0.45f)
        )
        DuplicateMatchLevel.SIMILAR_RECORD -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
        )
    }

    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("duplicate_match_card_${match.id}"),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, borderColor),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Match Level + Record Status Badges
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = levelBg
                ) {
                    Text(
                        text = match.matchLevel.badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = levelFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                val statusText = when {
                    match.status.equals("approved", ignoreCase = true) -> "Approved"
                    match.status.equals("rejected", ignoreCase = true) -> "Rejected"
                    match.status.equals("pending", ignoreCase = true) -> "Pending"
                    else -> if (isAdmin) "Unspecified" else "Approved"
                }
                val (statusBg, statusFg) = when (statusText) {
                    "Approved" -> if (isDark) Color(0xFF1B5E20) to Color(0xFFA5D6A7) else Color(0xFFE8F5E9) to Color(0xFF2E7D32)
                    "Rejected" -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
                    else -> if (isDark) Color(0xFF4A3200) to Color(0xFFFFD580) else Color(0xFFFFF8E1) to Color(0xFFF57C00)
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusBg
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = statusFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Company & Motor Name + Type/Category
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = match.companyName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (match.motorName.isNotBlank() && !match.motorName.equals(match.companyName, ignoreCase = true)) {
                    Text(
                        text = "Motor: ${match.motorName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "${match.motorTypeLabel} • ${match.category}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }

            // Technical Specifications Grid
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                        RoundedCornerShape(12.dp)
                    )
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DuplicateSpecRow("HP", match.hp.ifBlank { "Not specified" })
                if (match.pitchTurnSummary != "Not specified") {
                    DuplicateSpecRow("Pitch / Turn", match.pitchTurnSummary)
                }
                DuplicateSpecRow("SWG / Wire Size", match.swgSummary)
                DuplicateSpecRow("Date Added", formatDuplicateDate(match.createdAt))
            }

            // Highlighted Matching & Differing Fields
            val highlightedComparisons = match.fieldComparisons.filter {
                it.status == FieldMatchStatus.MATCH || it.status == FieldMatchStatus.DIFFERENT
            }
            if (highlightedComparisons.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    highlightedComparisons.forEach { comparison ->
                        ComparisonChip(comparison = comparison, isDark = isDark)
                    }
                }
            }

            // View Existing Data Action
            OutlinedButton(
                onClick = onViewExisting,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag(
                        if (isPrimary) "duplicate_view_existing_primary" else "duplicate_view_existing_${match.id}"
                    )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Visibility,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("View Existing Data", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun DuplicateSpecRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun ComparisonChip(comparison: DuplicateFieldComparison, isDark: Boolean) {
    val isMatch = comparison.status == FieldMatchStatus.MATCH
    val bg = when {
        isMatch && isDark -> Color(0xFF1B5E20).copy(alpha = 0.55f)
        isMatch -> Color(0xFFE8F5E9)
        isDark -> Color(0xFF4A3200)
        else -> Color(0xFFFFF3E0)
    }
    val fg = when {
        isMatch && isDark -> Color(0xFFA5D6A7)
        isMatch -> Color(0xFF2E7D32)
        isDark -> Color(0xFFFFD580)
        else -> Color(0xFFE65100)
    }
    val labelText = if (isMatch) {
        "${comparison.label}: Match"
    } else {
        "${comparison.label}: Different"
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (isMatch) Icons.Rounded.CheckCircle else Icons.Rounded.CompareArrows,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = labelText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = fg
            )
        }
    }
}

private fun formatDuplicateDate(timestamp: Long): String {
    if (timestamp <= 0L) return "Unknown"
    return try {
        SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(timestamp))
    } catch (_: Exception) {
        "Unknown"
    }
}

@Composable
fun DuplicateCheckErrorDialog(
    message: String,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = "Duplicate Check Failed",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = "$message\n\nTo prevent accidental duplicates, saving is paused until verification succeeds.",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("duplicate_retry_button")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Retry")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("duplicate_error_cancel_button")
            ) {
                Text("Cancel")
            }
        }
    )
}
