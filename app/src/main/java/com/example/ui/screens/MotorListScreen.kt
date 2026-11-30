package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ElectricMeter
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.LocalLaundryService
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Water
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.model.SinglePhaseCategories
import com.example.ui.components.CleanSinglePhaseMotorCard
import com.example.ui.components.CleanThreePhaseMotorCard
import com.example.ui.components.ConfirmationDialog
import com.example.ui.components.ErrorDialog
import com.example.ui.components.FullScreenImageViewer
import com.example.ui.components.LoadingDialog
import com.example.ui.components.RejectionReasonDialog
import com.example.ui.components.SuccessAnimationDialog
import com.example.viewmodel.MotorViewModel
import com.example.viewmodel.UiState
import com.google.firebase.auth.FirebaseAuth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MotorListScreen(
    navController: NavController,
    motorViewModel: MotorViewModel,
    type: String,
    role: String,
    currentUserId: String? = null
) {
    val isAdmin = role.trim().equals("admin", ignoreCase = true)
    val uiState by motorViewModel.uiState.collectAsState()
    val isLoadingData by motorViewModel.isLoadingData.collectAsState()
    val singlePhaseMotors by motorViewModel.singlePhaseMotors.collectAsState()
    val threePhaseMotors by motorViewModel.threePhaseMotors.collectAsState()

    var motorToDelete by remember { mutableStateOf<String?>(null) }
    var deleteType by remember { mutableStateOf<String?>(null) }
    var motorToDeleteSummary by remember { mutableStateOf<String?>(null) }
    var motorToReject by remember { mutableStateOf<String?>(null) }
    var rejectType by remember { mutableStateOf<String?>(null) }

    var selectedCategory by remember { mutableStateOf<String?>(null) }

    var fullScreenPhotos by remember { mutableStateOf<List<String>?>(null) }
    var fullScreenInitialIndex by remember { mutableIntStateOf(0) }

    val authUid = remember {
        runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull().orEmpty()
    }
    val targetUserId = currentUserId?.ifBlank { authUid } ?: authUid

    LaunchedEffect(type, isAdmin, targetUserId) {
        motorViewModel.loadData(isAdmin = isAdmin, userId = targetUserId)
    }

    if (uiState is UiState.Loading) {
        LoadingDialog("Processing...")
    } else if (uiState is UiState.Success) {
        val action = (uiState as UiState.Success).message
        val title = when (action) {
            "delete" -> "Deleted Successfully"
            "approve" -> "Approved Successfully"
            "reject" -> "Submission Rejected"
            else -> "Success"
        }
        SuccessAnimationDialog(
            title = title,
            showConfetti = action == "approve",
            doneButtonText = "Done",
            onDismiss = { motorViewModel.resetUiState() }
        )
    } else if (uiState is UiState.Error) {
        ErrorDialog(
            message = (uiState as UiState.Error).message,
            onDismiss = { motorViewModel.resetUiState() }
        )
    }

    if (motorToDelete != null) {
        ConfirmationDialog(
            title = "Delete Motor Data?",
            message = "Are you sure you want to permanently delete this motor record? This action cannot be undone.",
            confirmText = "Delete",
            isDestructive = true,
            recordSummary = motorToDeleteSummary,
            enabled = uiState !is UiState.Loading,
            onConfirm = {
                if (uiState !is UiState.Loading) {
                    when (deleteType) {
                        "single" -> motorViewModel.deleteSinglePhase(motorToDelete!!)
                        "three" -> motorViewModel.deleteThreePhase(motorToDelete!!)
                    }
                    motorToDelete = null
                    deleteType = null
                    motorToDeleteSummary = null
                }
            },
            onDismiss = {
                motorToDelete = null
                deleteType = null
                motorToDeleteSummary = null
            }
        )
    }

    if (motorToReject != null) {
        RejectionReasonDialog(
            onConfirm = { reason ->
                when (rejectType) {
                    "single" -> motorViewModel.updateSinglePhaseStatus(motorToReject!!, "rejected", reason)
                    "three" -> motorViewModel.updateThreePhaseStatus(motorToReject!!, "rejected", reason)
                }
                motorToReject = null
                rejectType = null
            },
            onDismiss = {
                motorToReject = null
                rejectType = null
            }
        )
    }

    fullScreenPhotos?.let { photos ->
        FullScreenImageViewer(
            photos = photos,
            initialIndex = fullScreenInitialIndex,
            onDismiss = { fullScreenPhotos = null }
        )
    }

    val singleCategories = SinglePhaseCategories.ALL_OPTIONS
    val threeCategories = listOf("Monoblock", "Submersible", "Pandubi", "General / Other Motors")

    val isSingleOrThree = type == "single" || type == "three"
    val showCategoryPicker = isSingleOrThree && selectedCategory == null

    if (showCategoryPicker) {
        val categoriesList = if (type == "single") singleCategories else threeCategories
        val isSingle = type == "single"

        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = if (isSingle) "Single Phase Motors" else "3 Phase Motors",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Select a category to view motor data",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { navController.navigateUp() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            motorViewModel.loadData(isAdmin = isAdmin, userId = targetUserId)
                        }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh Data")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            containerColor = MaterialTheme.colorScheme.background
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .testTag("motor_categories_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        Text(
                            text = "Motor Categories",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Select any category below to browse clean motor winding records.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    items(categoriesList) { cat ->
                        val (count, compCount) = if (isSingle) {
                            val matching = singlePhaseMotors.filter { motor ->
                                val statusOk = isAdmin || motor.isExplicitlyApproved()
                                val catOk = SinglePhaseCategories.matchesCategory(motor.category, cat)
                                statusOk && catOk
                            }
                            val comps = matching.map { it.companyName.trim().lowercase() }.filter { it.isNotEmpty() }.distinct().size
                            Pair(matching.size, comps)
                        } else {
                            val matching = threePhaseMotors.filter { motor ->
                                val statusOk = isAdmin || motor.isExplicitlyApproved()
                                val catOk = if (cat == "General / Other Motors") {
                                    motor.category.isBlank() ||
                                        motor.category.equals("General / Other Motors", ignoreCase = true) ||
                                        motor.category !in threeCategories.take(3)
                                } else {
                                    motor.category.equals(cat, ignoreCase = true)
                                }
                                statusOk && catOk
                            }
                            val comps = matching.map { it.name.trim().lowercase() }.filter { it.isNotEmpty() }.distinct().size
                            Pair(matching.size, comps)
                        }

                        CategorySelectionCard(
                            title = cat,
                            motorCount = count,
                            companyCount = compCount,
                            gradientColors = if (isSingle) {
                                listOf(Color(0xFF3B82F6), Color(0xFF1D4ED8))
                            } else {
                                listOf(Color(0xFF8B5CF6), Color(0xFF6D28D9))
                            },
                            icon = when {
                                cat.contains("Submersible", ignoreCase = true) -> Icons.Rounded.Waves
                                cat.contains("Pandubi", ignoreCase = true) -> Icons.Rounded.Water
                                cat.contains("Cooler", ignoreCase = true) || cat.contains("Exhaust", ignoreCase = true) -> Icons.Rounded.Air
                                cat.contains("Washing", ignoreCase = true) -> Icons.Rounded.LocalLaundryService
                                cat.contains("Monoblock", ignoreCase = true) -> Icons.Rounded.Build
                                cat.equals(SinglePhaseCategories.OTHER, ignoreCase = true) || cat.contains("General", ignoreCase = true) -> Icons.Rounded.Folder
                                else -> Icons.Rounded.ElectricMeter
                            },
                            onClick = { selectedCategory = cat }
                        )
                    }

                    item { Spacer(modifier = Modifier.height(80.dp)) }
                }
            }
        }
        return
    }

    val screenTitle = when {
        selectedCategory != null -> selectedCategory!!
        type == "pending" -> "Pending Approval"
        type == "approved" -> "Approved Motor Data"
        type == "rejected" -> "Rejected Motor Data"
        type == "all" -> "All Motor Data"
        type == "my_submissions" -> "My Submissions"
        type == "single" -> "Single Phase Motors"
        type == "three" -> "3 Phase Motors"
        else -> "Motor Data"
    }

    val screenSubtitle = when {
        selectedCategory != null -> if (type == "single") "Single Phase Winding Records" else "Three Phase Winding Records"
        type == "pending" -> "Review motor data submitted by public users"
        type == "approved" -> "Browse verified motor winding data"
        type == "rejected" -> "Review rejected motor submissions"
        type == "all" -> "Browse all approved, pending, and rejected records"
        type == "my_submissions" -> "Track your submitted motor data"
        else -> "Browse specifications"
    }

    val filteredSingle = remember(singlePhaseMotors, selectedCategory, type, isAdmin, targetUserId) {
        if (type == "three") return@remember emptyList()
        singlePhaseMotors.filter { motor ->
            val publicBrowseAllowed = isAdmin || type == "my_submissions" || motor.isExplicitlyApproved()
            val matchesType = when (type) {
                "single" -> selectedCategory == null || SinglePhaseCategories.matchesCategory(motor.category, selectedCategory!!)
                "approved" -> motor.isExplicitlyApproved()
                "pending" -> motor.isPending()
                "rejected" -> motor.isRejected()
                "all" -> true
                "my_submissions" -> targetUserId.isNotEmpty() && motor.createdBy == targetUserId
                else -> true
            }
            publicBrowseAllowed && matchesType
        }
    }

    val filteredThree = remember(threePhaseMotors, selectedCategory, type, isAdmin, targetUserId) {
        if (type == "single") return@remember emptyList()
        threePhaseMotors.filter { motor ->
            val publicBrowseAllowed = isAdmin || type == "my_submissions" || motor.isExplicitlyApproved()
            val matchesType = when (type) {
                "three" -> when (selectedCategory) {
                    null -> true
                    "General / Other Motors" -> motor.category.isBlank() ||
                        motor.category.equals("General / Other Motors", ignoreCase = true) ||
                        motor.category !in threeCategories.take(3)
                    else -> motor.category.equals(selectedCategory, ignoreCase = true)
                }
                "approved" -> motor.isExplicitlyApproved()
                "pending" -> motor.isPending()
                "rejected" -> motor.isRejected()
                "all" -> true
                "my_submissions" -> targetUserId.isNotEmpty() && motor.createdBy == targetUserId
                else -> true
            }
            publicBrowseAllowed && matchesType
        }
    }

    val showStatusBadge = isAdmin || type == "my_submissions"
    val totalCount = filteredSingle.size + filteredThree.size

    BackHandler(enabled = selectedCategory != null) {
        selectedCategory = null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = screenTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            text = screenSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (selectedCategory != null) {
                            selectedCategory = null
                        } else {
                            navController.navigateUp()
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        motorViewModel.loadData(isAdmin = isAdmin, userId = targetUserId)
                    }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh Data")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            if (isSingleOrThree && selectedCategory != null) {
                ExtendedFloatingActionButton(
                    onClick = {
                        val encodedCat = Uri.encode(selectedCategory!!)
                        navController.navigate("add_edit_motor/$type/new?category=$encodedCat")
                    },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Add Motor Data", fontWeight = FontWeight.Bold) },
                    modifier = Modifier.testTag("add_motor_in_category_fab")
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            if (isLoadingData) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (totalCount == 0) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyStateView(type = type, selectedCategory = selectedCategory)
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .testTag("motor_records_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("motor_list_count_header"),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (totalCount == 1) "1 Motor Record" else "$totalCount Motor Records",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Tap any card for full details",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (filteredSingle.isNotEmpty() && filteredThree.isNotEmpty()) {
                        item {
                            MotorGroupHeader(
                                title = "Single Phase Motors",
                                count = filteredSingle.size
                            )
                        }
                    }

                    items(filteredSingle, key = { "single_${it.id}" }) { motor ->
                        CleanSinglePhaseMotorCard(
                            motor = motor,
                            isAdmin = isAdmin,
                            showStatusBadge = showStatusBadge,
                            onView = { navController.navigate("motor_detail/single/${motor.id}") },
                            onEdit = { navController.navigate("add_edit_motor/single/${motor.id}") },
                            onDelete = {
                                motorToDelete = motor.id
                                deleteType = "single"
                                motorToDeleteSummary = listOfNotNull(
                                    motor.companyName.ifBlank { "Single Phase Motor" },
                                    "Single Phase",
                                    motor.category.takeIf { it.isNotBlank() },
                                    motor.hp.takeIf { it.isNotBlank() }
                                ).joinToString(" • ")
                            },
                            onApprove = { motorViewModel.updateSinglePhaseStatus(motor.id, "approved") },
                            onReject = { motorToReject = motor.id; rejectType = "single" },
                            onPhotoClick = { urls, idx ->
                                fullScreenPhotos = urls
                                fullScreenInitialIndex = idx
                            }
                        )
                    }

                    if (filteredSingle.isNotEmpty() && filteredThree.isNotEmpty()) {
                        item {
                            Spacer(modifier = Modifier.height(4.dp))
                            MotorGroupHeader(
                                title = "Three Phase Motors",
                                count = filteredThree.size
                            )
                        }
                    }

                    items(filteredThree, key = { "three_${it.id}" }) { motor ->
                        CleanThreePhaseMotorCard(
                            motor = motor,
                            isAdmin = isAdmin,
                            showStatusBadge = showStatusBadge,
                            onView = { navController.navigate("motor_detail/three/${motor.id}") },
                            onEdit = { navController.navigate("add_edit_motor/three/${motor.id}") },
                            onDelete = {
                                motorToDelete = motor.id
                                deleteType = "three"
                                motorToDeleteSummary = listOfNotNull(
                                    motor.name.ifBlank { "Three Phase Motor" },
                                    "Three Phase",
                                    motor.category.takeIf { it.isNotBlank() },
                                    motor.hp.takeIf { it.isNotBlank() }
                                ).joinToString(" • ")
                            },
                            onApprove = { motorViewModel.updateThreePhaseStatus(motor.id, "approved") },
                            onReject = { motorToReject = motor.id; rejectType = "three" },
                            onPhotoClick = { urls, idx ->
                                fullScreenPhotos = urls
                                fullScreenInitialIndex = idx
                            }
                        )
                    }

                    item { Spacer(modifier = Modifier.height(80.dp)) }
                }
            }
        }
    }
}

@Composable
private fun MotorGroupHeader(title: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = "$count",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun CategorySelectionCard(
    title: String,
    motorCount: Int,
    companyCount: Int,
    gradientColors: List<Color>,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .background(Brush.linearGradient(gradientColors), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                    ) {
                        Text(
                            text = "$motorCount Motors",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (companyCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = "$companyCount Companies",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Icon(
                Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun EmptyStateView(type: String, selectedCategory: String? = null) {
    val title = when (type) {
        "pending" -> "All caught up!"
        "rejected" -> "No rejected submissions"
        "my_submissions" -> "No submissions yet"
        else -> if (selectedCategory != null) "No motors in $selectedCategory" else "No motors found"
    }
    val subtitle = when (type) {
        "pending" -> "There are no pending submissions to review."
        "rejected" -> "There are no rejected records."
        "my_submissions" -> "Submit motor winding data to track approval status here."
        else -> "No motor winding records are available in this section yet."
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
        Box(
            modifier = Modifier
                .size(100.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = when (type) {
                    "pending" -> Icons.Rounded.CheckCircle
                    "rejected" -> Icons.Rounded.ThumbUp
                    else -> Icons.Rounded.Inbox
                },
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
