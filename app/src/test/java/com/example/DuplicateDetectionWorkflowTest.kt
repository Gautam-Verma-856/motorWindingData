package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.model.CompanyMatchType
import com.example.model.DuplicateMatchLevel
import com.example.model.FieldMatchStatus
import com.example.model.MotorDuplicateDetector
import com.example.model.SinglePhaseCategories
import com.example.model.SinglePhaseMotor
import com.example.model.ThreePhaseMotor
import com.example.model.User
import com.example.ui.screens.AddEditMotorScreen
import com.example.ui.screens.MotorDetailScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.AuthViewModel
import com.example.viewmodel.MotorViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DuplicateDetectionWorkflowTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun adminUser() = User(
        id = "admin_1",
        name = "Master Admin",
        email = "admin@example.com",
        role = "admin",
        accountStatus = "active",
        emailVerified = true
    )

    private fun publicUser(id: String = "pub_1") = User(
        id = id,
        name = "Public Technician",
        email = "pub@example.com",
        role = "public",
        accountStatus = "active",
        emailVerified = true
    )

    private fun baseSinglePhase(
        id: String = "sp_existing_1",
        companyName: String = "Kirloskar",
        category: String = SinglePhaseCategories.SELF_PRIMING,
        hp: String = "1 HP",
        runningPitch: String = "1-8-10",
        runningTurn: String = "45",
        runningSwg: String = "22",
        startingPitch: String = "1-10",
        startingTurn: String = "60",
        startingSwg: String = "25",
        status: String = "approved",
        createdBy: String = "admin_1",
        createdAt: Long = 1700000000000L
    ) = SinglePhaseMotor(
        id = id,
        category = category,
        companyName = companyName,
        hp = hp,
        runningPitch = runningPitch,
        runningTurn = runningTurn,
        runningSwg = runningSwg,
        startingPitch = startingPitch,
        startingTurn = startingTurn,
        startingSwg = startingSwg,
        status = status,
        createdBy = createdBy,
        createdAt = createdAt
    )

    private fun baseThreePhase(
        id: String = "tp_existing_1",
        name: String = "Crompton Three",
        category: String = "Monoblock",
        hp: String = "5 HP",
        pitch: String = "1-10-12",
        turn: String = "32",
        swg: String = "19",
        status: String = "approved",
        createdBy: String = "admin_1",
        createdAt: Long = 1700000000000L
    ) = ThreePhaseMotor(
        id = id,
        category = category,
        name = name,
        hp = hp,
        pitch = pitch,
        turn = turn,
        swg = swg,
        status = status,
        createdBy = createdBy,
        createdAt = createdAt
    )

    // 1. Exact duplicate Single Phase motor shows Strong Duplicate
    @Test
    fun scenario01_exactDuplicateSinglePhase_showsStrongDuplicate() {
        val existing = baseSinglePhase()
        val candidate = baseSinglePhase(id = "")

        val matches = MotorDuplicateDetector.detectSinglePhaseDuplicates(
            candidate = candidate,
            existingMotors = listOf(existing),
            isAdmin = true,
            currentUserId = "admin_1"
        )

        assertEquals(1, matches.size)
        assertEquals(DuplicateMatchLevel.STRONG_DUPLICATE, matches.first().matchLevel)
        assertEquals("Strong Duplicate Found!", matches.first().matchLevel.title)
        assertEquals("Kirloskar", matches.first().companyName)
    }

    // 2. Same Company Name + same HP + different Pitch or SWG shows Possible Duplicate
    @Test
    fun scenario02_sameCompanySameHpDifferentPitchOrSwg_showsPossibleDuplicateWithHighlightedFields() {
        val existing = baseSinglePhase()
        val candidate = baseSinglePhase(
            id = "",
            runningSwg = "23",
            runningTurn = "50"
        )

        val matches = MotorDuplicateDetector.detectSinglePhaseDuplicates(
            candidate = candidate,
            existingMotors = listOf(existing),
            isAdmin = true,
            currentUserId = "admin_1"
        )

        assertEquals(1, matches.size)
        val match = matches.first()
        assertEquals(DuplicateMatchLevel.POSSIBLE_DUPLICATE, match.matchLevel)
        assertTrue(match.matchingFieldLabels.contains("Company Name"))
        assertTrue(match.matchingFieldLabels.contains("HP"))
        assertTrue(match.differingFieldLabels.contains("Pitch / Turn"))
        assertTrue(match.differingFieldLabels.contains("SWG / Wire Size"))
    }

    // 3. Company name normalization: case, spaces, punctuation
    @Test
    fun scenario03_companyNameNormalization_ignoresCaseExtraSpacesAndPunctuation() {
        assertEquals(CompanyMatchType.EXACT, MotorDuplicateDetector.matchCompanyName("kirloskar", "Kirloskar"))
        assertEquals(CompanyMatchType.EXACT, MotorDuplicateDetector.matchCompanyName("  Kirloskar   ", "Kirloskar"))
        assertEquals(CompanyMatchType.EXACT, MotorDuplicateDetector.matchCompanyName("ABC-Motors.", "abc   motors"))

        val existing = baseSinglePhase(companyName = "ABC Motors", hp = "1.0 HP", runningPitch = "1 - 8 - 10", runningSwg = "22 SWG")
        val candidate = baseSinglePhase(id = "", companyName = "  abc-motors ", hp = "1", runningPitch = "1-8-10", runningSwg = "22")
        val matches = MotorDuplicateDetector.detectSinglePhaseDuplicates(candidate, listOf(existing), isAdmin = true, currentUserId = "admin_1")

        assertEquals(1, matches.size)
        assertEquals(DuplicateMatchLevel.STRONG_DUPLICATE, matches.first().matchLevel)
        // Must always preserve and display actual DB Company Name
        assertEquals("ABC Motors", matches.first().companyName)
    }

    // 4. Similar Company Name + matching HP/Pitch/SWG -> Similar Record (NEVER Strong Duplicate)
    @Test
    fun scenario04_similarCompanyNameWithMatchingSpecs_showsSimilarRecordNotStrong() {
        val existing = baseSinglePhase(companyName = "ABC Motors")
        val candidate = baseSinglePhase(id = "", companyName = "ABC Motor")

        val matches = MotorDuplicateDetector.detectSinglePhaseDuplicates(
            candidate = candidate,
            existingMotors = listOf(existing),
            isAdmin = true,
            currentUserId = "admin_1"
        )

        assertEquals(1, matches.size)
        assertEquals(CompanyMatchType.SIMILAR, matches.first().companyMatchType)
        assertEquals(DuplicateMatchLevel.SIMILAR_RECORD, matches.first().matchLevel)
        assertFalse(matches.first().matchLevel == DuplicateMatchLevel.STRONG_DUPLICATE)
    }

    // 5. Different Company Name + identical HP/Pitch/SWG -> MUST NOT flag duplicate
    @Test
    fun scenario05_differentCompanyNameEvenWithIdenticalTechnicalSpecs_notFlaggedAsDuplicate() {
        val existingKirloskar = baseSinglePhase(id = "k1", companyName = "Kirloskar")
        val existingTexmo = baseSinglePhase(id = "t1", companyName = "Texmo")
        val candidateCrompton = baseSinglePhase(id = "", companyName = "Crompton")
        val candidateTaro = baseSinglePhase(id = "", companyName = "Taro")

        val matchesCrompton = MotorDuplicateDetector.detectSinglePhaseDuplicates(
            candidate = candidateCrompton,
            existingMotors = listOf(existingKirloskar, existingTexmo),
            isAdmin = true,
            currentUserId = "admin_1"
        )
        val matchesTaro = MotorDuplicateDetector.detectSinglePhaseDuplicates(
            candidate = candidateTaro,
            existingMotors = listOf(existingTexmo),
            isAdmin = true,
            currentUserId = "admin_1"
        )

        assertTrue(matchesCrompton.isEmpty())
        assertTrue(matchesTaro.isEmpty())
    }

    // 6 & 7. Single Phase vs Three Phase separation + Three Phase detection
    @Test
    fun scenario06And07_singleAndThreePhaseStayIsolated_andThreePhaseChecksSpecs() {
        val threeExisting = listOf(
            baseThreePhase(id = "tp1", name = "Kirloskar", hp = "5 HP", pitch = "1-10-12", turn = "32", swg = "19"),
            baseThreePhase(id = "tp2", name = "Kirloskar", hp = "5 HP", pitch = "1-8-10", turn = "40", swg = "20")
        )
        val singleCandidate = baseSinglePhase(id = "", companyName = "Kirloskar", hp = "5 HP")
        val singleMatchesAgainstEmptySingle = MotorDuplicateDetector.detectSinglePhaseDuplicates(
            candidate = singleCandidate,
            existingMotors = emptyList(),
            isAdmin = true,
            currentUserId = "admin_1"
        )
        assertTrue(singleMatchesAgainstEmptySingle.isEmpty())

        val threeCandidate = baseThreePhase(id = "", name = "kirloskar", hp = "5.0 HP", pitch = "1 - 10 - 12", turn = "32", swg = "19 SWG")
        val threeMatches = MotorDuplicateDetector.detectThreePhaseDuplicates(
            candidate = threeCandidate,
            existingMotors = threeExisting,
            isAdmin = true,
            currentUserId = "admin_1"
        )
        assertEquals(2, threeMatches.size)
        assertEquals(DuplicateMatchLevel.STRONG_DUPLICATE, threeMatches[0].matchLevel)
        assertEquals("tp1", threeMatches[0].id)
        assertEquals(DuplicateMatchLevel.POSSIBLE_DUPLICATE, threeMatches[1].matchLevel)
        assertEquals("tp2", threeMatches[1].id)
    }

    // 8. Multiple matches sorted in exact order: Strong -> Possible -> Similar
    @Test
    fun scenario08_multipleMatches_sortedStrongThenPossibleThenSimilar() {
        val existingList = listOf(
            baseSinglePhase(id = "m_similar", companyName = "Kirloskar Pumps", hp = "1 HP"),
            baseSinglePhase(id = "m_possible", companyName = "Kirloskar", hp = "1 HP", runningSwg = "24"),
            baseSinglePhase(id = "m_strong", companyName = "Kirloskar", hp = "1 HP")
        )
        val candidate = baseSinglePhase(id = "", companyName = "Kirloskar", hp = "1 HP")

        val matches = MotorDuplicateDetector.detectSinglePhaseDuplicates(
            candidate = candidate,
            existingMotors = existingList,
            isAdmin = true,
            currentUserId = "admin_1"
        )

        assertEquals(listOf("m_strong", "m_possible", "m_similar"), matches.map { it.id })
        assertEquals(
            listOf(
                DuplicateMatchLevel.STRONG_DUPLICATE,
                DuplicateMatchLevel.POSSIBLE_DUPLICATE,
                DuplicateMatchLevel.SIMILAR_RECORD
            ),
            matches.map { it.matchLevel }
        )
    }

    // 9. View Existing Data navigates to detail screen and Back preserves entered form values
    @Test
    fun scenario09_viewExistingDataNavigatesToDetail_andReturningPreservesFormValues() {
        val authVm = AuthViewModel().apply { seedAdminAndUsersForTest(adminUser(), emptyList()) }
        val motorVm = MotorViewModel().apply {
            seedMotorsForTest(
                singlePhaseMotors = listOf(baseSinglePhase(id = "sp_existing_1", companyName = "Kirloskar", hp = "1 HP")),
                threePhaseMotors = emptyList()
            )
        }

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                val navController = rememberNavController()
                NavHost(navController = navController, startDestination = "add_edit_motor/single/new") {
                    composable("add_edit_motor/{type}/{id}") { entry ->
                        AddEditMotorScreen(
                            navController = navController,
                            motorViewModel = motorVm,
                            type = entry.arguments?.getString("type") ?: "single",
                            id = entry.arguments?.getString("id"),
                            authViewModel = authVm
                        )
                    }
                    composable("motor_detail/{type}/{id}") { entry ->
                        MotorDetailScreen(
                            navController = navController,
                            motorViewModel = motorVm,
                            type = entry.arguments?.getString("type") ?: "single",
                            id = entry.arguments?.getString("id") ?: "",
                            role = "admin",
                            currentUserId = "admin_1"
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("single_company_name_input").performScrollTo().performTextInput("Kirloskar")
        composeRule.onNodeWithTag("single_hp_input").performScrollTo().performTextInput("1 HP")
        composeRule.onNodeWithTag("single_running_pitch_input").performScrollTo().performTextInput("1-8-10")
        composeRule.onNodeWithTag("single_running_turn_input").performScrollTo().performTextInput("45")
        composeRule.onNodeWithTag("single_running_swg_input").performScrollTo().performTextInput("22")
        composeRule.onNodeWithTag("single_starting_pitch_input").performScrollTo().performTextInput("1-10")
        composeRule.onNodeWithTag("single_starting_turn_input").performScrollTo().performTextInput("60")
        composeRule.onNodeWithTag("single_starting_swg_input").performScrollTo().performTextInput("25")

        composeRule.onNodeWithTag("submit_motor_data_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("motor_review_confirmation_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("review_confirm_save_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("duplicate_warning_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("duplicate_view_existing_primary").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Existing detail screen is displayed
        composeRule.onNodeWithTag("section_basic_info").assertIsDisplayed()
        composeRule.onNodeWithText("Basic Specifications").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_edit_button").assertIsDisplayed()
        composeRule.onNodeWithText("Single Phase • Self Priming (Tullu Pump) • 1 HP").assertIsDisplayed()

        // Navigate back to add form via TopAppBar Back button
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.waitForIdle()

        // Duplicate dialog remains accessible OR canceling reveals all form values intact
        composeRule.onNodeWithTag("duplicate_warning_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("duplicate_cancel_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("single_company_name_input").assertTextContains("Kirloskar")
        composeRule.onNodeWithTag("single_hp_input").assertTextContains("1 HP")
        composeRule.onNodeWithTag("single_running_pitch_input").assertTextContains("1-8-10")
        composeRule.onNodeWithTag("single_running_swg_input").assertTextContains("22")
    }

    // 10. Cancel closes dialog, preserves entered form values, and saves NOTHING
    @Test
    fun scenario10_cancelDialogClosesDialog_preservesFormValues_andDoesNotSave() {
        val saveCount = AtomicInteger(0)
        val authVm = AuthViewModel().apply { seedAdminAndUsersForTest(adminUser(), emptyList()) }
        val motorVm = MotorViewModel().apply {
            seedMotorsForTest(
                singlePhaseMotors = listOf(baseSinglePhase(id = "sp_1", companyName = "Kirloskar")),
                threePhaseMotors = emptyList()
            )
            setDuplicateCheckTestHooks(saveHandler = {
                saveCount.incrementAndGet()
                Result.success(it)
            })
        }

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                val navController = rememberNavController()
                AddEditMotorScreen(navController, motorVm, "single", "new", authVm)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("single_company_name_input").performScrollTo().performTextInput("Kirloskar")
        composeRule.onNodeWithTag("single_hp_input").performScrollTo().performTextInput("1 HP")
        composeRule.onNodeWithTag("single_running_pitch_input").performScrollTo().performTextInput("1-8-10")
        composeRule.onNodeWithTag("single_running_turn_input").performScrollTo().performTextInput("45")
        composeRule.onNodeWithTag("single_running_swg_input").performScrollTo().performTextInput("22")
        composeRule.onNodeWithTag("single_starting_pitch_input").performScrollTo().performTextInput("1-10")
        composeRule.onNodeWithTag("single_starting_turn_input").performScrollTo().performTextInput("60")
        composeRule.onNodeWithTag("single_starting_swg_input").performScrollTo().performTextInput("25")

        composeRule.onNodeWithTag("submit_motor_data_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("motor_review_confirmation_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("review_confirm_save_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("duplicate_warning_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("duplicate_cancel_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("duplicate_warning_dialog").assertDoesNotExist()
        assertEquals(0, saveCount.get())
        // All entered form values remain intact
        composeRule.onNodeWithTag("single_company_name_input").assertTextContains("Kirloskar")
        composeRule.onNodeWithTag("single_hp_input").assertTextContains("1 HP")
        composeRule.onNodeWithTag("single_running_swg_input").assertTextContains("22")
    }

    // 11 & 12. Ignore & Add Anyway creates new record with new unique ID, preserves existing record, keeps Public -> pending
    @Test
    fun scenario11And12_ignoreAndAddAnyway_createsNewRecordWithUniqueIdAndBypassMetadata_andPublicStaysPending() {
        val savedMotors = mutableListOf<SinglePhaseMotor>()
        var generatedCounter = 1
        val authVm = AuthViewModel().apply { seedAdminAndUsersForTest(publicUser("pub_tech_99"), emptyList()) }
        val existingApproved = baseSinglePhase(id = "sp_existing_approved", companyName = "Kirloskar", status = "approved", createdBy = "admin_1")
        val hiddenOtherPending = baseSinglePhase(id = "sp_other_pending", companyName = "Kirloskar", status = "pending", createdBy = "other_user")

        val motorVm = MotorViewModel().apply {
            seedMotorsForTest(
                singlePhaseMotors = listOf(existingApproved, hiddenOtherPending),
                threePhaseMotors = emptyList()
            )
            setDuplicateCheckTestHooks(saveHandler = { payload ->
                val motor = payload as SinglePhaseMotor
                val newId = motor.id.ifEmpty { "generated_new_${generatedCounter++}" }
                val stored = motor.copy(id = newId)
                savedMotors.add(stored)
                Result.success(stored)
            })
        }

        composeRule.setContent {
            MyApplicationTheme(darkTheme = true) {
                val navController = rememberNavController()
                AddEditMotorScreen(navController, motorVm, "single", "new", authVm)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("single_company_name_input").performScrollTo().performTextInput("Kirloskar")
        composeRule.onNodeWithTag("single_hp_input").performScrollTo().performTextInput("1 HP")
        composeRule.onNodeWithTag("single_running_pitch_input").performScrollTo().performTextInput("1-8-10")
        composeRule.onNodeWithTag("single_running_turn_input").performScrollTo().performTextInput("45")
        composeRule.onNodeWithTag("single_running_swg_input").performScrollTo().performTextInput("22")
        composeRule.onNodeWithTag("single_starting_pitch_input").performScrollTo().performTextInput("1-10")
        composeRule.onNodeWithTag("single_starting_turn_input").performScrollTo().performTextInput("60")
        composeRule.onNodeWithTag("single_starting_swg_input").performScrollTo().performTextInput("25")

        composeRule.onNodeWithTag("submit_motor_data_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("motor_review_confirmation_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("review_confirm_save_button").performClick()
        composeRule.waitForIdle()

        // Public user sees ONLY approved match (never unauthorized pending record of another user)
        composeRule.onNodeWithTag("duplicate_match_card_sp_existing_approved").assertIsDisplayed()
        composeRule.onNodeWithTag("duplicate_match_card_sp_other_pending").assertDoesNotExist()

        composeRule.onNodeWithTag("duplicate_ignore_save_button").performClick()
        composeRule.waitForIdle()

        assertEquals(1, savedMotors.size)
        val saved = savedMotors.first()
        assertEquals("generated_new_1", saved.id)
        assertTrue(saved.id != existingApproved.id)
        assertEquals("pending", saved.status) // Public submissions MUST stay pending
        assertEquals("pub_tech_99", saved.createdBy)
        assertTrue(saved.duplicateWarningBypassed)
        assertEquals(listOf("sp_existing_approved"), saved.duplicateMatchedIds)
        assertEquals("STRONG_DUPLICATE", saved.duplicateBypassLevel)

        // Existing motor in list was NOT deleted or overwritten
        assertTrue(motorVm.singlePhaseMotors.value.any { it.id == "sp_existing_approved" && it.status == "approved" })
    }

    // 13. Repeated rapid taps on Submit do not cause double-saves
    @Test
    fun scenario13_rapidMultipleTaps_preventDuplicateSaves() {
        val saveCount = AtomicInteger(0)
        val authVm = AuthViewModel().apply { seedAdminAndUsersForTest(adminUser(), emptyList()) }
        val motorVm = MotorViewModel().apply {
            seedMotorsForTest(emptyList(), emptyList())
            setDuplicateCheckTestHooks(saveHandler = { payload ->
                saveCount.incrementAndGet()
                val m = payload as SinglePhaseMotor
                Result.success(m.copy(id = "unique_tap_${saveCount.get()}"))
            })
        }

        val uniqueMotor = baseSinglePhase(id = "", companyName = "UniqueTapCo")
        motorVm.saveSinglePhase(uniqueMotor)
        motorVm.saveSinglePhase(uniqueMotor)
        motorVm.saveSinglePhase(uniqueMotor)
        composeRule.waitForIdle()

        assertEquals(1, saveCount.get())
    }

    // 14. Network failure during duplicate check shows Retry dialog and does NOT silently save
    @Test
    fun scenario14_networkFailureDuringDuplicateCheck_showsRetryAndBlocksSilentSave() {
        val saveCount = AtomicInteger(0)
        val authVm = AuthViewModel().apply { seedAdminAndUsersForTest(adminUser(), emptyList()) }
        val motorVm = MotorViewModel().apply {
            seedMotorsForTest(listOf(baseSinglePhase(id = "sp_1", companyName = "Kirloskar")), emptyList())
            setDuplicateCheckTestHooks(
                errorMessage = "Network unavailable",
                saveHandler = { payload ->
                    saveCount.incrementAndGet()
                    Result.success(payload)
                }
            )
        }

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                val navController = rememberNavController()
                AddEditMotorScreen(navController, motorVm, "single", "new", authVm)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("single_company_name_input").performScrollTo().performTextInput("Kirloskar")
        composeRule.onNodeWithTag("single_hp_input").performScrollTo().performTextInput("1 HP")
        composeRule.onNodeWithTag("single_running_pitch_input").performScrollTo().performTextInput("1-8-10")
        composeRule.onNodeWithTag("single_running_turn_input").performScrollTo().performTextInput("45")
        composeRule.onNodeWithTag("single_running_swg_input").performScrollTo().performTextInput("22")

        composeRule.onNodeWithTag("submit_motor_data_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("motor_review_confirmation_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("review_confirm_save_button").performClick()
        composeRule.waitForIdle()

        // Shows failure dialog with Retry button and does NOT silently save
        composeRule.onNodeWithText("Duplicate Check Failed").assertIsDisplayed()
        composeRule.onNodeWithTag("duplicate_retry_button").assertIsDisplayed()
        assertEquals(0, saveCount.get())

        // Restore connectivity and tap Retry -> detects duplicate properly
        motorVm.setDuplicateCheckTestHooks(errorMessage = null, saveHandler = { Result.success(it) })
        composeRule.onNodeWithTag("duplicate_retry_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("duplicate_warning_dialog").assertIsDisplayed()
        assertEquals(0, saveCount.get())
    }

    // 15. Legacy records lacking new optional fields still work cleanly
    @Test
    fun scenario15_legacyRecordsWithoutNormalizedFieldsOrCategory_detectedAndHandledSafely() {
        val legacyMotor = SinglePhaseMotor(
            id = "legacy_old_1",
            category = "", // legacy empty category
            companyName = "Havells India",
            hp = "0.5",
            runningPitch = "1-6-8",
            runningTurn = "90",
            runningSwg = "24",
            status = "approved",
            normalizedCompanyName = "", // missing in old DB
            companySearchTokens = emptyList(), // missing in old DB
            duplicateWarningBypassed = false
        )
        val candidate = SinglePhaseMotor(
            id = "",
            category = SinglePhaseCategories.SELF_PRIMING,
            companyName = "havells india",
            hp = "1/2 HP",
            runningPitch = "1 - 6 - 8",
            runningTurn = "90",
            runningSwg = "24 SWG"
        )

        val matches = MotorDuplicateDetector.detectSinglePhaseDuplicates(
            candidate = candidate,
            existingMotors = listOf(legacyMotor),
            isAdmin = false,
            currentUserId = "pub_1"
        )

        assertEquals(1, matches.size)
        // Company, HP (1/2 == 0.5), Pitch/Turn, and SWG all match while legacy category is missing -> Possible Duplicate (not crashing)
        assertTrue(
            matches.first().matchLevel == DuplicateMatchLevel.POSSIBLE_DUPLICATE ||
                matches.first().matchLevel == DuplicateMatchLevel.STRONG_DUPLICATE
        )
        assertEquals("Havells India", matches.first().companyName)
    }

    // 16 & 17. Fraction/Unit normalization & Never exact-duplicate on Company Name alone
    @Test
    fun scenario16And17_hpPitchSwgNormalizationAndNeverStrongDuplicateOnCompanyOnly() {
        assertEquals(FieldMatchStatus.MATCH, MotorDuplicateDetector.compareHp("1/2 HP", "0.5"))
        assertEquals(FieldMatchStatus.MATCH, MotorDuplicateDetector.compareHp("1.0 hp", "1"))
        assertEquals(FieldMatchStatus.MATCH, MotorDuplicateDetector.comparePitchOrTurnField("1 - 8 - 10 - 12", "1-8-10-12"))
        assertEquals(FieldMatchStatus.MATCH, MotorDuplicateDetector.compareSwgField("22 SWG", "22.0"))

        val existing = baseSinglePhase(id = "only_co", companyName = "Bajaj")
        val companyOnlyCandidate = SinglePhaseMotor(id = "", companyName = "Bajaj")

        val matches = MotorDuplicateDetector.detectSinglePhaseDuplicates(
            candidate = companyOnlyCandidate,
            existingMotors = listOf(existing),
            isAdmin = true,
            currentUserId = "admin_1"
        )

        assertEquals(1, matches.size)
        assertEquals(DuplicateMatchLevel.POSSIBLE_DUPLICATE, matches.first().matchLevel)
        assertFalse(matches.first().matchLevel == DuplicateMatchLevel.STRONG_DUPLICATE)
    }

    // --- Mandatory 8 Regression Tests for Duplicate Detection Fix ---

    @Test
    fun mandatoryTest1_allFourFieldsMatch_showsStrongDuplicate() {
        val existingSingle = baseSinglePhase(
            id = "t1_sp",
            companyName = "Kirloskar",
            hp = "1 HP",
            runningSwg = "22",
            runningPitch = "1-8-10"
        )
        val newSingle = baseSinglePhase(
            id = "",
            companyName = "  kirloskar ",
            hp = "1.0",
            runningSwg = "22SWG",
            runningPitch = "1 - 8 - 10"
        )

        val singleMatches = MotorDuplicateDetector.detectSinglePhaseDuplicates(
            candidate = newSingle,
            existingMotors = listOf(existingSingle),
            isAdmin = true,
            currentUserId = "admin_1"
        )
        assertEquals(1, singleMatches.size)
        assertEquals(DuplicateMatchLevel.STRONG_DUPLICATE, singleMatches.first().matchLevel)

        val existingThree = baseThreePhase(
            id = "t1_tp",
            name = "Kirloskar Industrial",
            hp = "5",
            swg = "19",
            pitch = "1-10-12"
        )
        val newThree = baseThreePhase(
            id = "",
            name = "kirloskar industrial",
            hp = "5.0 HP",
            swg = "19 swg",
            pitch = "1 - 10 - 12"
        )
        val threeMatches = MotorDuplicateDetector.detectThreePhaseDuplicates(
            candidate = newThree,
            existingMotors = listOf(existingThree),
            isAdmin = false,
            currentUserId = "pub_1"
        )
        assertEquals(1, threeMatches.size)
        assertEquals(DuplicateMatchLevel.STRONG_DUPLICATE, threeMatches.first().matchLevel)
    }

    @Test
    fun mandatoryTest2_pitchMissingWhenCompanyHpSwgMatch_mustStillWarnAsPossibleDuplicate() {
        val existingSingle = baseSinglePhase(
            id = "t2_sp",
            companyName = "Kirloskar",
            hp = "1 HP",
            runningSwg = "22",
            runningPitch = "1-8-10",
            runningTurn = "45"
        )
        // Case A: Pitch and Turn both missing
        val newWithoutPitchOrTurn = SinglePhaseMotor(
            id = "",
            category = SinglePhaseCategories.SELF_PRIMING,
            companyName = "Kirloskar",
            hp = "1",
            runningSwg = "22 SWG",
            runningPitch = "",
            runningTurn = ""
        )
        val matchesNoPitch = MotorDuplicateDetector.detectSinglePhaseDuplicates(
            candidate = newWithoutPitchOrTurn,
            existingMotors = listOf(existingSingle),
            isAdmin = true,
            currentUserId = "admin_1"
        )
        assertEquals(1, matchesNoPitch.size)
        assertEquals(DuplicateMatchLevel.POSSIBLE_DUPLICATE, matchesNoPitch.first().matchLevel)

        // Case B: Pitch missing even when Turn matches -> still Possible Duplicate (never masked as Strong)
        val newWithoutPitchWithTurn = newWithoutPitchOrTurn.copy(runningTurn = "45")
        val matchesTurnOnly = MotorDuplicateDetector.detectSinglePhaseDuplicates(
            candidate = newWithoutPitchWithTurn,
            existingMotors = listOf(existingSingle),
            isAdmin = true,
            currentUserId = "admin_1"
        )
        assertEquals(1, matchesTurnOnly.size)
        assertEquals(DuplicateMatchLevel.POSSIBLE_DUPLICATE, matchesTurnOnly.first().matchLevel)

        // Three Phase UI flow: Company + HP + SWG entered, Pitch missing -> Duplicate Warning MUST show & block silent save
        val saveCount = AtomicInteger(0)
        val authVm = AuthViewModel().apply { seedAdminAndUsersForTest(adminUser(), emptyList()) }
        val existingThree = baseThreePhase(
            id = "t2_tp",
            name = "Kirloskar",
            category = "Monoblock",
            hp = "5 HP",
            swg = "19",
            pitch = "1-10-12",
            turn = "32"
        )
        val motorVm = MotorViewModel().apply {
            seedMotorsForTest(emptyList(), listOf(existingThree))
            setDuplicateCheckTestHooks(saveHandler = {
                saveCount.incrementAndGet()
                Result.success(it)
            })
        }

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                AddEditMotorScreen(rememberNavController(), motorVm, "three", "new", authVm)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("three_company_name_input").performScrollTo().performTextInput("Kirloskar")
        composeRule.onNodeWithTag("three_hp_input").performScrollTo().performTextInput("5")
        composeRule.onNodeWithTag("three_swg_input").performScrollTo().performTextInput("19 SWG")
        // Intentionally leave three_pitch_input blank!

        composeRule.onNodeWithTag("submit_motor_data_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("review_confirm_save_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("duplicate_warning_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Possible Duplicate", substring = true).assertIsDisplayed()
        assertEquals(0, saveCount.get())
    }

    @Test
    fun mandatoryTest3_differingPitchWhenCompanyHpSwgMatch_showsPossibleDuplicate() {
        val existing = baseSinglePhase(
            id = "t3_sp",
            companyName = "Kirloskar",
            hp = "1 HP",
            runningSwg = "22",
            runningPitch = "1-8-10"
        )
        val candidate = baseSinglePhase(
            id = "",
            companyName = "Kirloskar",
            hp = "1",
            runningSwg = "22",
            runningPitch = "1-10-12"
        )

        val matches = MotorDuplicateDetector.detectSinglePhaseDuplicates(
            candidate = candidate,
            existingMotors = listOf(existing),
            isAdmin = true,
            currentUserId = "admin_1"
        )

        assertEquals(1, matches.size)
        assertEquals(DuplicateMatchLevel.POSSIBLE_DUPLICATE, matches.first().matchLevel)
        assertTrue(matches.first().matchingFieldLabels.contains("Company Name"))
        assertTrue(matches.first().matchingFieldLabels.contains("HP"))
        assertTrue(matches.first().matchingFieldLabels.contains("SWG / Wire Size"))
        assertTrue(matches.first().differingFieldLabels.contains("Pitch / Turn"))
    }

    @Test
    fun mandatoryTest4_sameCompanyDifferentHp_evaluatesOtherFieldsAndDoesNotFalseBlock() {
        val existing = SinglePhaseMotor(
            id = "t4_sp",
            category = SinglePhaseCategories.SELF_PRIMING,
            companyName = "Kirloskar",
            hp = "1 HP",
            runningSwg = "22",
            status = "approved"
        )
        // New: Kirloskar, 2 HP, SWG 24 (no matching technical specs) -> should NOT warn or block
        val distinctModel = SinglePhaseMotor(
            id = "",
            category = SinglePhaseCategories.SELF_PRIMING,
            companyName = "Kirloskar",
            hp = "2 HP",
            runningSwg = "24"
        )
        val matchesDistinct = MotorDuplicateDetector.detectSinglePhaseDuplicates(
            candidate = distinctModel,
            existingMotors = listOf(existing),
            isAdmin = true,
            currentUserId = "admin_1"
        )
        assertTrue(matchesDistinct.isEmpty())

        // Even if SWG happens to match while HP differs -> never Strong Duplicate
        val sharedSwgDifferentHp = distinctModel.copy(runningSwg = "22")
        val matchesSharedSwg = MotorDuplicateDetector.detectSinglePhaseDuplicates(
            candidate = sharedSwgDifferentHp,
            existingMotors = listOf(existing),
            isAdmin = true,
            currentUserId = "admin_1"
        )
        assertEquals(1, matchesSharedSwg.size)
        assertEquals(DuplicateMatchLevel.POSSIBLE_DUPLICATE, matchesSharedSwg.first().matchLevel)
        assertTrue(matchesSharedSwg.first().differingFieldLabels.contains("HP"))
    }

    @Test
    fun mandatoryTest5_pendingExistingMotor_isDetectedForAdminAndOwnPublicUser() {
        val pendingMotor = baseSinglePhase(
            id = "t5_pending_1",
            companyName = "Texmo",
            hp = "1 HP",
            runningSwg = "22",
            runningPitch = "1-8-10",
            status = "pending",
            createdBy = "pub_owner"
        )
        val candidate = baseSinglePhase(
            id = "",
            companyName = "Texmo",
            hp = "1",
            runningSwg = "22",
            runningPitch = "1-8-10"
        )

        // Admin checks all pending + approved records
        val adminMatches = MotorDuplicateDetector.detectSinglePhaseDuplicates(
            candidate = candidate,
            existingMotors = listOf(pendingMotor),
            isAdmin = true,
            currentUserId = "admin_1"
        )
        assertEquals(1, adminMatches.size)
        assertEquals("pending", adminMatches.first().status)
        assertEquals(DuplicateMatchLevel.STRONG_DUPLICATE, adminMatches.first().matchLevel)

        // Same public user checks their own pending record
        val samePublicMatches = MotorDuplicateDetector.detectSinglePhaseDuplicates(
            candidate = candidate,
            existingMotors = listOf(pendingMotor),
            isAdmin = false,
            currentUserId = "pub_owner"
        )
        assertEquals(1, samePublicMatches.size)
        assertEquals("pending", samePublicMatches.first().status)

        // Different public user cannot read another user's pending record (Firestore permission isolation)
        val otherPublicMatches = MotorDuplicateDetector.detectSinglePhaseDuplicates(
            candidate = candidate,
            existingMotors = listOf(pendingMotor),
            isAdmin = false,
            currentUserId = "pub_other"
        )
        assertTrue(otherPublicMatches.isEmpty())
    }

    @Test
    fun mandatoryTest6_sameMotorInAnotherCategory_isNotTreatedAsSameCategoryDuplicate() {
        val existingInCatA = baseSinglePhase(
            id = "t6_cat_a",
            category = SinglePhaseCategories.SELF_PRIMING,
            companyName = "Kirloskar",
            hp = "1 HP",
            runningSwg = "22",
            runningPitch = "1-8-10"
        )
        val candidateInCatB = baseSinglePhase(
            id = "",
            category = SinglePhaseCategories.SUBMERSIBLE,
            companyName = "Kirloskar",
            hp = "1 HP",
            runningSwg = "22",
            runningPitch = "1-8-10"
        )

        val singleMatches = MotorDuplicateDetector.detectSinglePhaseDuplicates(
            candidate = candidateInCatB,
            existingMotors = listOf(existingInCatA),
            isAdmin = true,
            currentUserId = "admin_1"
        )
        assertTrue(singleMatches.isEmpty())

        val existingThreeCatA = baseThreePhase(
            id = "t6_tp_a",
            category = "Monoblock",
            name = "Kirloskar",
            hp = "5 HP",
            swg = "19",
            pitch = "1-10-12"
        )
        val candidateThreeCatB = baseThreePhase(
            id = "",
            category = "Submersible",
            name = "Kirloskar",
            hp = "5 HP",
            swg = "19",
            pitch = "1-10-12"
        )
        val threeMatches = MotorDuplicateDetector.detectThreePhaseDuplicates(
            candidate = candidateThreeCatB,
            existingMotors = listOf(existingThreeCatA),
            isAdmin = true,
            currentUserId = "admin_1"
        )
        assertTrue(threeMatches.isEmpty())
    }

    @Test
    fun mandatoryTest7And8_ignoreAndAddAnywaySavesNewRecord_andCancelSavesNothing() {
        val savedRecords = mutableListOf<SinglePhaseMotor>()
        val existing = baseSinglePhase(
            id = "t7_existing",
            companyName = "Kirloskar",
            hp = "1 HP",
            runningSwg = "22",
            runningPitch = ""
        )
        val authVm = AuthViewModel().apply { seedAdminAndUsersForTest(adminUser(), emptyList()) }
        val motorVm = MotorViewModel().apply {
            seedMotorsForTest(listOf(existing), emptyList())
            setDuplicateCheckTestHooks(saveHandler = { payload ->
                val saved = (payload as SinglePhaseMotor).copy(id = "new_unique_record_id_77")
                savedRecords.add(saved)
                Result.success(saved)
            })
        }

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                AddEditMotorScreen(rememberNavController(), motorVm, "single", "new", authVm)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("single_company_name_input").performScrollTo().performTextInput("Kirloskar")
        composeRule.onNodeWithTag("single_hp_input").performScrollTo().performTextInput("1")
        composeRule.onNodeWithTag("single_running_swg_input").performScrollTo().performTextInput("22")

        // Submit -> Review -> Confirm & Save -> Warning -> Cancel (Test 8)
        composeRule.onNodeWithTag("submit_motor_data_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("review_confirm_save_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("duplicate_warning_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("duplicate_cancel_button").performClick()
        composeRule.waitForIdle()

        assertEquals(0, savedRecords.size)

        // Submit again -> Review -> Confirm & Save -> Warning -> Ignore & Add Anyway (Test 7)
        composeRule.onNodeWithTag("submit_motor_data_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("review_confirm_save_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("duplicate_warning_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("duplicate_ignore_save_button").performClick()
        composeRule.waitForIdle()

        assertEquals(1, savedRecords.size)
        assertEquals("new_unique_record_id_77", savedRecords.first().id)
        assertTrue(savedRecords.first().id != existing.id)
        assertEquals("approved", savedRecords.first().status)
        assertTrue(motorVm.singlePhaseMotors.value.any { it.id == "t7_existing" })
        assertTrue(motorVm.singlePhaseMotors.value.any { it.id == "new_unique_record_id_77" })
    }

    @Test
    fun swgAndPitchNormalization_handlesFormattingWithoutEquatingDifferentSizes() {
        assertEquals(FieldMatchStatus.MATCH, MotorDuplicateDetector.compareSwgField("22SWG", "22"))
        assertEquals(FieldMatchStatus.MATCH, MotorDuplicateDetector.compareSwgField("22.50 swg", "22.5"))
        assertEquals(FieldMatchStatus.MATCH, MotorDuplicateDetector.compareSwgField("22 + 23", "22/23"))
        assertEquals(FieldMatchStatus.DIFFERENT, MotorDuplicateDetector.compareSwgField("24", "25"))
        assertEquals(FieldMatchStatus.DIFFERENT, MotorDuplicateDetector.compareSwgField("22", "22.5"))
        assertEquals(FieldMatchStatus.MATCH, MotorDuplicateDetector.comparePitchOrTurnField("40turns", "40"))
        assertEquals(FieldMatchStatus.DIFFERENT, MotorDuplicateDetector.comparePitchOrTurnField("1-6-8", "1-8-10"))
    }
}
