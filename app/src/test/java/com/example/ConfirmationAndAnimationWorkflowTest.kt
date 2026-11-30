package com.example

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.model.SinglePhaseCategories
import com.example.model.SinglePhaseMotor
import com.example.model.ThreePhaseMotor
import com.example.model.User
import com.example.ui.screens.AddEditMotorScreen
import com.example.ui.screens.AdminLoginScreen
import com.example.ui.screens.MotorDetailScreen
import com.example.ui.screens.PublicLoginScreen
import com.example.ui.screens.PublicRegisterScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.AuthViewModel
import com.example.viewmodel.MotorViewModel
import com.example.viewmodel.UiState
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ConfirmationAndAnimationWorkflowTest {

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
        email = "public@example.com",
        role = "public",
        accountStatus = "active",
        emailVerified = true
    )

    private fun existingSingleMotor(
        id: String = "sp_existing_1",
        companyName: String = "Kirloskar",
        hp: String = "1 HP"
    ) = SinglePhaseMotor(
        id = id,
        category = SinglePhaseCategories.SELF_PRIMING,
        photoUrl = "https://example.com/motor1.jpg",
        photoUrls = listOf("https://example.com/motor1.jpg"),
        companyName = companyName,
        hp = hp,
        capacitor = "36 MFD",
        rpm = "2800",
        amps = "4.5",
        coilSize = "22 SWG",
        connection = "Series",
        runningPitch = "1-8-10",
        runningTurn = "45",
        runningSwg = "22",
        runningWeight = "450g",
        startingPitch = "1-10",
        startingTurn = "60",
        startingSwg = "25",
        startingWeight = "220g",
        status = "approved",
        createdBy = "admin_1"
    )

    // 1. Successful Admin Login -> Loading -> Welcome Back! Checkmark -> Navigation
    @Test
    fun scenario01_successfulAdminLogin_showsLoadingAndWelcomeBackCheckmarkThenNavigates() {
        val gate = CompletableDeferred<Result<User>>()
        val authVm = AuthViewModel().apply {
            setAuthHandlersForTest(loginHandler = { _, _, _ -> gate.await() })
        }

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                val navController = rememberNavController()
                NavHost(navController = navController, startDestination = "admin_login") {
                    composable("admin_login") { AdminLoginScreen(navController, authVm) }
                    composable("home") { Text("HOME_SCREEN_REACHED") }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(900)

        composeRule.onNodeWithTag("admin_email_input").performTextInput("admin@example.com")
        composeRule.onNodeWithTag("admin_password_input").performTextInput("secret123")
        composeRule.onNodeWithTag("admin_login_button").performClick()
        composeRule.mainClock.advanceTimeBy(100)

        composeRule.onNodeWithText("Signing in...").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_login_button").assertIsNotEnabled()

        gate.complete(Result.success(adminUser()))
        composeRule.mainClock.advanceTimeBy(300)

        composeRule.onNodeWithTag("login_success_card").assertIsDisplayed()
        composeRule.onNodeWithTag("animated_circular_checkmark").assertIsDisplayed()
        composeRule.onNodeWithText("Welcome Back!").assertIsDisplayed()

        composeRule.mainClock.advanceTimeBy(1200)
        composeRule.onNodeWithText("HOME_SCREEN_REACHED").assertIsDisplayed()
    }

    // 2. Successful Public Login -> Loading -> Welcome Back! Checkmark -> Navigation
    @Test
    fun scenario02_successfulPublicLogin_showsLoadingAndWelcomeBackCheckmarkThenNavigates() {
        val gate = CompletableDeferred<Result<User>>()
        val authVm = AuthViewModel().apply {
            setAuthHandlersForTest(loginHandler = { _, _, _ -> gate.await() })
        }

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MyApplicationTheme(darkTheme = true) {
                val navController = rememberNavController()
                NavHost(navController = navController, startDestination = "public_login") {
                    composable("public_login") { PublicLoginScreen(navController, authVm) }
                    composable("home") { Text("PUBLIC_HOME_REACHED") }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(900)

        composeRule.onNodeWithTag("public_email_input").performTextInput("public@example.com")
        composeRule.onNodeWithTag("public_password_input").performTextInput("secret123")
        composeRule.onNodeWithTag("public_login_button").performClick()
        composeRule.mainClock.advanceTimeBy(100)

        composeRule.onNodeWithText("Signing in...").assertIsDisplayed()

        gate.complete(Result.success(publicUser()))
        composeRule.mainClock.advanceTimeBy(300)

        composeRule.onNodeWithTag("login_success_card").assertIsDisplayed()
        composeRule.onNodeWithText("Welcome Back!").assertIsDisplayed()

        composeRule.mainClock.advanceTimeBy(1200)
        composeRule.onNodeWithText("PUBLIC_HOME_REACHED").assertIsDisplayed()
    }

    // 3. Failed Login -> Error Shown, Shake Triggered, NO Success Animation
    @Test
    fun scenario03_failedLogin_showsErrorAndNeverShowsSuccessAnimation() {
        val authVm = AuthViewModel().apply {
            setAuthHandlersForTest(loginHandler = { _, _, _ ->
                Result.failure(Exception("Invalid email or password"))
            })
        }

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                val navController = rememberNavController()
                PublicLoginScreen(navController, authVm)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("public_email_input").performTextInput("wrong@example.com")
        composeRule.onNodeWithTag("public_password_input").performTextInput("badpass")
        composeRule.onNodeWithTag("public_login_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("error_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Invalid email or password").assertIsDisplayed()
        composeRule.onNodeWithTag("login_success_card").assertDoesNotExist()
        assertEquals(0, composeRule.onAllNodesWithText("Welcome Back!").fetchSemanticsNodes().size)
        assertNull(authVm.currentUser.value)
    }

    // 4. Public Registration -> Loading -> Success Checkmark + Waiting Admin Approval (Never pre-approved)
    @Test
    fun scenario04_publicRegistration_showsApprovalWaitingSuccessAndKeepsAccountPending() {
        val gate = CompletableDeferred<Result<User>>()
        val authVm = AuthViewModel().apply {
            setAuthHandlersForTest(registerHandler = { name, email, mobile, _ ->
                gate.await()
            })
        }

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                val navController = rememberNavController()
                PublicRegisterScreen(navController, authVm)
            }
        }
        composeRule.mainClock.advanceTimeBy(300)

        composeRule.onNodeWithTag("register_name_input").performScrollTo().performTextInput("Ravi Kumar")
        composeRule.onNodeWithTag("register_email_input").performScrollTo().performTextInput("ravi@example.com")
        composeRule.onNodeWithTag("register_mobile_input").performScrollTo().performTextInput("9876543210")
        composeRule.onNodeWithTag("register_password_input").performScrollTo().performTextInput("password123")
        composeRule.onNodeWithTag("register_confirm_password_input").performScrollTo().performTextInput("password123")
        composeRule.onNodeWithTag("register_submit_button").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(100)

        composeRule.onNodeWithText("Submitting...").assertIsDisplayed()

        gate.complete(
            Result.success(
                User(
                    id = "pub_new_1",
                    name = "Ravi Kumar",
                    email = "ravi@example.com",
                    mobile = "+919876543210",
                    role = "public",
                    accountStatus = "pending",
                    emailVerified = false
                )
            )
        )
        composeRule.mainClock.advanceTimeBy(400)

        composeRule.onNodeWithTag("success_animation_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("animated_circular_checkmark").assertIsDisplayed()
        composeRule.onNodeWithText("Registration Submitted Successfully!").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Waiting for Admin Approval", substring = true).fetchSemanticsNodes().isNotEmpty())
        assertNull(authVm.currentUser.value)

        composeRule.onNodeWithTag("success_done_button").performClick()
        composeRule.mainClock.advanceTimeBy(200)
        composeRule.onNodeWithText("Verify Your Email").assertIsDisplayed()
    }

    // 5. Motor Data Review -> Submit opens Review (not immediate save) & highlights missing fields
    @Test
    fun scenario05_submitOpensReviewDialog_highlightsMissingFields_andDoesNotSaveImmediately() {
        val saveCount = AtomicInteger(0)
        val authVm = AuthViewModel().apply { seedAdminAndUsersForTest(adminUser(), emptyList()) }
        val motorVm = MotorViewModel().apply {
            seedMotorsForTest(emptyList(), emptyList())
            setDuplicateCheckTestHooks(saveHandler = {
                saveCount.incrementAndGet()
                Result.success(it)
            })
        }

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                AddEditMotorScreen(rememberNavController(), motorVm, "single", "new", authVm)
            }
        }
        composeRule.waitForIdle()

        // Submit with missing required fields (Company Name & HP empty)
        composeRule.onNodeWithTag("submit_motor_data_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("motor_review_confirmation_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("review_missing_fields_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("review_confirm_save_button").assertIsNotEnabled()
        assertEquals(0, saveCount.get())
    }

    // 6. Edit Details -> Returns to Form Preserving All Entered Values
    @Test
    fun scenario06_editDetailsFromReview_returnsToFormPreservingEnteredData() {
        val authVm = AuthViewModel().apply { seedAdminAndUsersForTest(adminUser(), emptyList()) }
        val motorVm = MotorViewModel().apply { seedMotorsForTest(emptyList(), emptyList()) }

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                AddEditMotorScreen(rememberNavController(), motorVm, "single", "new", authVm)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("single_company_name_input").performScrollTo().performTextInput("Texmo Pumps")
        composeRule.onNodeWithTag("single_hp_input").performScrollTo().performTextInput("1.5 HP")
        composeRule.onNodeWithTag("single_running_pitch_input").performScrollTo().performTextInput("1-8-10")

        composeRule.onNodeWithTag("submit_motor_data_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("motor_review_confirmation_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("review_field_company_name").performScrollTo()
        composeRule.onNodeWithText("Texmo Pumps").assertIsDisplayed()
        composeRule.onNodeWithTag("review_confirm_save_button").assertIsEnabled()

        composeRule.onNodeWithTag("review_edit_details_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("motor_review_confirmation_dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("single_company_name_input").assertTextContains("Texmo Pumps")
        composeRule.onNodeWithTag("single_hp_input").assertTextContains("1.5 HP")
        composeRule.onNodeWithTag("single_running_pitch_input").assertTextContains("1-8-10")
    }

    // 7 & 10. Confirm & Save -> Saving... Loading Spinner -> Admin Success Animation + Confetti + Done
    @Test
    fun scenario07And10_confirmAndSave_showsSavingSpinnerThenAdminSuccessAnimationWithConfettiAndDone() {
        val saveGate = CompletableDeferred<Result<Any>>()
        val authVm = AuthViewModel().apply { seedAdminAndUsersForTest(adminUser(), emptyList()) }
        val motorVm = MotorViewModel().apply {
            seedMotorsForTest(emptyList(), emptyList())
            setDuplicateCheckTestHooks(saveHandler = { saveGate.await() })
        }

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                val navController = rememberNavController()
                NavHost(navController = navController, startDestination = "prev") {
                    composable("prev") { Text("PREVIOUS_SCREEN") }
                    composable("add") { AddEditMotorScreen(navController, motorVm, "single", "new", authVm) }
                }.also { navController.navigate("add") }
            }
        }
        composeRule.mainClock.advanceTimeBy(300)

        composeRule.onNodeWithTag("single_company_name_input").performScrollTo().performTextInput("Crompton Unique")
        composeRule.onNodeWithTag("single_hp_input").performScrollTo().performTextInput("2 HP")
        composeRule.onNodeWithTag("single_running_pitch_input").performScrollTo().performTextInput("1-10-12")
        composeRule.onNodeWithTag("single_running_turn_input").performScrollTo().performTextInput("38")
        composeRule.onNodeWithTag("single_running_swg_input").performScrollTo().performTextInput("21")

        composeRule.onNodeWithTag("submit_motor_data_button").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(200)

        composeRule.onNodeWithTag("motor_review_confirmation_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("review_confirm_save_button").performClick()
        composeRule.mainClock.advanceTimeBy(100)

        // Loading "Saving..." state while Firebase save executes
        composeRule.onNodeWithText("Saving...").assertIsDisplayed()
        composeRule.onNodeWithTag("review_confirm_save_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("success_animation_dialog").assertDoesNotExist()

        // Complete Firebase save
        saveGate.complete(
            Result.success(
                SinglePhaseMotor(
                    id = "sp_saved_new_1",
                    companyName = "Crompton Unique",
                    hp = "2 HP",
                    status = "approved"
                )
            )
        )
        composeRule.mainClock.advanceTimeBy(400)

        composeRule.onNodeWithTag("success_animation_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("animated_circular_checkmark").assertIsDisplayed()
        composeRule.onNodeWithTag("confetti_burst_overlay").assertIsDisplayed()
        composeRule.onNodeWithText("Motor Data Saved Successfully!").assertIsDisplayed()
        composeRule.onNodeWithTag("success_done_button").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(200)

        composeRule.onNodeWithText("PREVIOUS_SCREEN").assertIsDisplayed()
    }

    // 8 & 9. Duplicate Warning from Confirm & Save -> Ignore & Add Anyway -> Public Stays Pending + Public Message
    @Test
    fun scenario08And09And11_duplicateFromConfirmAndSave_ignoreAddsNewPendingRecordAndShowsPublicSuccess() {
        val savedMotors = mutableListOf<ThreePhaseMotor>()
        val authVm = AuthViewModel().apply { seedAdminAndUsersForTest(publicUser("pub_tech_42"), emptyList()) }
        val existingThree = ThreePhaseMotor(
            id = "tp_existing_1",
            name = "Kirloskar Industrial",
            category = "Monoblock",
            hp = "5 HP",
            pitch = "1-10-12",
            turn = "32",
            swg = "19",
            status = "approved"
        )
        val motorVm = MotorViewModel().apply {
            seedMotorsForTest(emptyList(), listOf(existingThree))
            setDuplicateCheckTestHooks(saveHandler = { payload ->
                val stored = (payload as ThreePhaseMotor).copy(id = "tp_public_new_99")
                savedMotors.add(stored)
                Result.success(stored)
            })
        }

        composeRule.setContent {
            MyApplicationTheme(darkTheme = true) {
                AddEditMotorScreen(rememberNavController(), motorVm, "three", "new", authVm)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("three_company_name_input").performScrollTo().performTextInput("Kirloskar Industrial")
        composeRule.onNodeWithTag("three_hp_input").performScrollTo().performTextInput("5 HP")
        composeRule.onNodeWithTag("three_pitch_input").performScrollTo().performTextInput("1-10-12")
        composeRule.onNodeWithTag("three_turn_input").performScrollTo().performTextInput("32")
        composeRule.onNodeWithTag("three_swg_input").performScrollTo().performTextInput("19")

        composeRule.onNodeWithTag("submit_motor_data_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("motor_review_confirmation_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("review_public_approval_notice").assertIsDisplayed()
        composeRule.onNodeWithTag("review_confirm_save_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("duplicate_warning_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("duplicate_ignore_save_button").performClick()
        composeRule.waitForIdle()

        assertEquals(1, savedMotors.size)
        assertEquals("pending", savedMotors.first().status)
        assertEquals("tp_public_new_99", savedMotors.first().id)

        // Scenario 11 exact Public Success Animation messages
        composeRule.onNodeWithTag("success_animation_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("animated_circular_checkmark").assertIsDisplayed()
        composeRule.onNodeWithText("Motor Data Submitted Successfully!").assertIsDisplayed()
        composeRule.onNodeWithText("Your data is waiting for Admin Approval.").assertIsDisplayed()
        composeRule.onNodeWithTag("success_done_button").assertIsDisplayed()
    }

    // 12. Firebase Save Failure -> No False Success, Error Shown, Form Data Preserved
    @Test
    fun scenario12_firebaseSaveFailure_neverShowsSuccessAndPreservesFormData() {
        val authVm = AuthViewModel().apply { seedAdminAndUsersForTest(adminUser(), emptyList()) }
        val motorVm = MotorViewModel().apply {
            seedMotorsForTest(emptyList(), emptyList())
            setDuplicateCheckTestHooks(saveHandler = {
                Result.failure(Exception("Firestore write failed: offline"))
            })
        }

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                AddEditMotorScreen(rememberNavController(), motorVm, "single", "new", authVm)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("single_company_name_input").performScrollTo().performTextInput("Bajaj Retry")
        composeRule.onNodeWithTag("single_hp_input").performScrollTo().performTextInput("1 HP")

        composeRule.onNodeWithTag("submit_motor_data_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("review_confirm_save_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("error_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Firestore write failed: offline").assertIsDisplayed()
        composeRule.onNodeWithTag("success_animation_dialog").assertDoesNotExist()

        composeRule.onNodeWithTag("error_dialog_close_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("single_company_name_input").assertTextContains("Bajaj Retry")
        composeRule.onNodeWithTag("single_hp_input").assertTextContains("1 HP")
    }

    // 13a. Edit Preview -> Review Updated Motor Data before Firebase Update -> Success Only After Confirmation
    @Test
    fun scenario13a_editMode_showsUpdatedPreviewAndSavesOnlyAfterConfirmation() {
        val savedEdits = mutableListOf<SinglePhaseMotor>()
        val existing = existingSingleMotor(id = "sp_edit_1", companyName = "Old Kirloskar", hp = "1 HP")
        val authVm = AuthViewModel().apply { seedAdminAndUsersForTest(adminUser(), emptyList()) }
        val motorVm = MotorViewModel().apply {
            seedMotorsForTest(listOf(existing), emptyList())
            setDuplicateCheckTestHooks(saveHandler = { payload ->
                val updated = payload as SinglePhaseMotor
                savedEdits.add(updated)
                Result.success(updated)
            })
        }

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                AddEditMotorScreen(rememberNavController(), motorVm, "single", "sp_edit_1", authVm)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("single_company_name_input").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("single_company_name_input").performTextInput("Updated Kirloskar Pro")
        composeRule.onNodeWithTag("submit_motor_data_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("motor_review_confirmation_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Review Updated Motor Data").assertIsDisplayed()
        composeRule.onNodeWithTag("review_field_company_name").performScrollTo()
        composeRule.onNodeWithText("Updated Kirloskar Pro").assertIsDisplayed()
        assertEquals(0, savedEdits.size)

        composeRule.onNodeWithTag("review_confirm_save_button").performClick()
        composeRule.waitForIdle()

        assertEquals(1, savedEdits.size)
        assertEquals("Updated Kirloskar Pro", savedEdits.first().companyName)
        composeRule.onNodeWithText("Motor Data Updated Successfully!").assertIsDisplayed()
        composeRule.onNodeWithTag("success_done_button").assertIsDisplayed()
    }

    // 13b. Delete Confirmation Identifies Exact Record & Only Succeeds After Firebase Confirms
    @Test
    fun scenario13b_deleteConfirmation_identifiesRecord_andOnlyDeletesAfterFirebaseSuccess() {
        val deleteFailureGate = CompletableDeferred<Result<Unit>>()
        val existing = existingSingleMotor(id = "sp_del_1", companyName = "Havells Target", hp = "2 HP")
        val authVm = AuthViewModel().apply { seedAdminAndUsersForTest(adminUser(), emptyList()) }
        val motorVm = MotorViewModel().apply {
            seedMotorsForTest(listOf(existing), emptyList())
            setDuplicateCheckTestHooks(deleteHandler = { _, _ -> deleteFailureGate.await() })
        }

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                MotorDetailScreen(
                    navController = rememberNavController(),
                    motorViewModel = motorVm,
                    type = "single",
                    id = "sp_del_1",
                    role = "admin",
                    currentUserId = "admin_1"
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("detail_delete_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("confirmation_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("confirmation_record_summary").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("Havells Target", substring = true)
                .fetchSemanticsNodes().size >= 2
        )

        composeRule.onNodeWithTag("confirmation_confirm_button").performClick()
        deleteFailureGate.complete(Result.failure(Exception("Delete permission denied")))
        composeRule.waitForIdle()

        // Record must NOT be removed from state on failure and NO success dialog shown
        assertEquals(1, motorVm.singlePhaseMotors.value.size)
        composeRule.onNodeWithTag("success_animation_dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("error_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("error_dialog_close_button").performClick()
        composeRule.waitForIdle()

        // Retry with Firebase delete succeeding -> removes record & shows Deleted Successfully + Done button
        motorVm.setDuplicateCheckTestHooks(deleteHandler = { _, _ -> Result.success(Unit) })
        composeRule.onNodeWithTag("detail_delete_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirmation_confirm_button").performClick()
        composeRule.waitForIdle()

        assertEquals(0, motorVm.singlePhaseMotors.value.size)
        composeRule.onNodeWithTag("success_animation_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Deleted Successfully").assertIsDisplayed()
        composeRule.onNodeWithTag("success_done_button").assertIsDisplayed()
    }

    // 14. Repeated Button Taps Block Double Submissions (Login, Register, Confirm & Save, Delete)
    @Test
    fun scenario14_repeatedButtonTaps_blockDuplicateNetworkRequests() {
        val loginCalls = AtomicInteger(0)
        val registerCalls = AtomicInteger(0)
        val deleteCalls = AtomicInteger(0)

        val loginGate = CompletableDeferred<Result<User>>()
        val registerGate = CompletableDeferred<Result<User>>()
        val deleteGate = CompletableDeferred<Result<Unit>>()

        val authVm = AuthViewModel().apply {
            setAuthHandlersForTest(
                loginHandler = { _, _, _ ->
                    loginCalls.incrementAndGet()
                    loginGate.await()
                },
                registerHandler = { _, _, _, _ ->
                    registerCalls.incrementAndGet()
                    registerGate.await()
                }
            )
        }
        val motorVm = MotorViewModel().apply {
            seedMotorsForTest(listOf(existingSingleMotor(id = "sp_del_dup")), emptyList())
            setDuplicateCheckTestHooks(deleteHandler = { _, _ ->
                deleteCalls.incrementAndGet()
                deleteGate.await()
            })
        }

        authVm.loginAdmin("admin@example.com", "password123")
        authVm.loginAdmin("admin@example.com", "password123")
        authVm.loginAdmin("admin@example.com", "password123")
        assertEquals(1, loginCalls.get())
        loginGate.complete(Result.success(adminUser()))

        authVm.logout()
        authVm.register("Test User", "test@example.com", "9876543210", "password123")
        authVm.register("Test User", "test@example.com", "9876543210", "password123")
        assertEquals(1, registerCalls.get())
        registerGate.complete(Result.success(publicUser()))

        motorVm.deleteSinglePhase("sp_del_dup")
        motorVm.deleteSinglePhase("sp_del_dup")
        motorVm.deleteSinglePhase("sp_del_dup")
        assertEquals(1, deleteCalls.get())
        deleteGate.complete(Result.success(Unit))
        composeRule.waitForIdle()
        assertTrue(motorVm.uiState.value is UiState.Success)
    }
}
