package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.navigation.compose.rememberNavController
import com.example.model.SinglePhaseCategories
import com.example.model.SinglePhaseMotor
import com.example.model.ThreePhaseMotor
import com.example.ui.screens.MotorDetailScreen
import com.example.ui.screens.MotorListScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.MotorViewModel
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CleanMotorViewingWorkflowTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleSingleMotors(): List<SinglePhaseMotor> = listOf(
        SinglePhaseMotor(
            id = "sp_full",
            category = SinglePhaseCategories.SELF_PRIMING,
            companyName = "Crompton Full",
            hp = "1.5 HP",
            capacitor = "36 mfd",
            rpm = "2880",
            amps = "6.2",
            coilSize = "21 SWG",
            connection = "Series",
            runningPitch = "1-8-10",
            runningTurn = "45",
            runningSwg = "21",
            runningWeight = "450g",
            startingPitch = "1-10",
            startingTurn = "60",
            startingSwg = "24",
            startingWeight = "240g",
            status = "approved",
            createdBy = "pub_other",
            createdByName = "Admin Contributor"
        ),
        SinglePhaseMotor(
            id = "sp_partial",
            category = SinglePhaseCategories.COOLER_EXHAUST,
            companyName = "Symphony Minimal",
            hp = "0.25 HP",
            capacitor = "",
            rpm = "",
            amps = "-",
            coilSize = "",
            connection = "N/A",
            runningPitch = "1-4-6",
            runningTurn = "120",
            runningSwg = "30",
            runningWeight = "",
            startingPitch = "",
            startingTurn = "",
            startingSwg = "",
            startingWeight = "",
            status = "approved",
            createdBy = "pub_other"
        ),
        SinglePhaseMotor(
            id = "sp_pending",
            category = SinglePhaseCategories.SELF_PRIMING,
            companyName = "Havells Pending",
            hp = "1 HP",
            status = "pending",
            createdBy = "pub_owner",
            createdByName = "Technician B"
        ),
        SinglePhaseMotor(
            id = "sp_rejected",
            category = SinglePhaseCategories.SELF_PRIMING,
            companyName = "Orient Rejected",
            hp = "2 HP",
            status = "rejected",
            rejectionReason = "Incorrect wire size",
            createdBy = "pub_owner",
            createdByName = "Technician B"
        )
    )

    private fun sampleThreeMotors(): List<ThreePhaseMotor> = listOf(
        ThreePhaseMotor(
            id = "tp_full",
            category = "Monoblock",
            name = "Kirloskar 3P",
            slot = "24",
            hp = "5 HP",
            rpm = "1440",
            amps = "7.8",
            coilSize = "19 SWG",
            connection = "Delta",
            pitch = "1-10-12",
            turn = "32",
            swg = "19",
            weight = "2.4 kg",
            status = "approved",
            createdBy = "admin_1",
            createdByName = "Lead Admin"
        ),
        ThreePhaseMotor(
            id = "tp_pending",
            category = "Monoblock",
            name = "ABB Pending",
            slot = "36",
            hp = "10 HP",
            status = "pending",
            createdBy = "pub_other"
        )
    )

    @Test
    fun motorListScreen_removesAllFilterClutter_andShowsOnlyApprovedToPublicUsers() {
        val viewModel = MotorViewModel()
        viewModel.seedMotorsForTest(sampleSingleMotors(), sampleThreeMotors())

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                val navController = rememberNavController()
                MotorListScreen(
                    navController = navController,
                    motorViewModel = viewModel,
                    type = "single",
                    role = "public",
                    currentUserId = "pub_viewer"
                )
            }
        }
        composeRule.waitForIdle()

        // Tap first category ("Self Priming (Tullu Pump)")
        composeRule.onNodeWithText(SinglePhaseCategories.SELF_PRIMING).performClick()
        composeRule.waitForIdle()

        // Verify NO filter bars, filter chips, dropdowns, or sorting controls exist
        composeRule.onNodeWithTag("motor_search_input").assertDoesNotExist()
        composeRule.onNodeWithText("Filter by Company:").assertDoesNotExist()
        composeRule.onNodeWithText("Filter by Connection:").assertDoesNotExist()
        composeRule.onNodeWithText("Filter by Status:").assertDoesNotExist()
        composeRule.onNodeWithTag("connection_filter_all").assertDoesNotExist()
        composeRule.onNodeWithText("All Status").assertDoesNotExist()

        // Verify clean count header & only approved motor is shown (pending & rejected hidden from public)
        composeRule.onNodeWithTag("motor_list_count_header").assertIsDisplayed()
        composeRule.onNodeWithText("1 Motor Record").assertIsDisplayed()
        composeRule.onNodeWithTag("motor_card_single_sp_full").assertIsDisplayed()
        composeRule.onNodeWithText("Crompton Full").assertIsDisplayed()
        composeRule.onNodeWithText("Havells Pending").assertDoesNotExist()
        composeRule.onNodeWithText("Orient Rejected").assertDoesNotExist()

        // Public user sees NO Admin actions or contributor info
        composeRule.onNodeWithText("Added by: Admin Contributor").assertDoesNotExist()
        composeRule.onNodeWithTag("edit_motor_single_sp_full").assertDoesNotExist()
        composeRule.onNodeWithTag("delete_motor_single_sp_full").assertDoesNotExist()
        composeRule.onNodeWithTag("approve_motor_single_sp_full").assertDoesNotExist()
    }

    @Test
    fun motorListScreen_adminSeesAllRecordsAndActions_withoutFilterClutter() {
        val viewModel = MotorViewModel()
        viewModel.seedMotorsForTest(sampleSingleMotors(), sampleThreeMotors())

        composeRule.setContent {
            MyApplicationTheme(darkTheme = true) {
                val navController = rememberNavController()
                MotorListScreen(
                    navController = navController,
                    motorViewModel = viewModel,
                    type = "all",
                    role = "admin",
                    currentUserId = "admin_1"
                )
            }
        }
        composeRule.waitForIdle()

        // Zero filter clutter even in Admin "All Motor Data"
        composeRule.onNodeWithTag("motor_search_input").assertDoesNotExist()
        composeRule.onNodeWithText("Filter by Status:").assertDoesNotExist()
        composeRule.onNodeWithText("Filter by Connection:").assertDoesNotExist()

        // Admin sees Single Phase + Three Phase grouped cleanly
        composeRule.onNodeWithText("6 Motor Records").assertIsDisplayed()
        composeRule.onNodeWithText("Single Phase Motors").assertIsDisplayed()

        // Scroll to pending card and verify Admin actions are visible
        composeRule.onNodeWithTag("motor_records_list")
            .performScrollToNode(hasTestTag("motor_card_single_sp_pending"))
        composeRule.onNodeWithTag("motor_card_single_sp_pending").assertIsDisplayed()
        composeRule.onNodeWithTag("motor_records_list")
            .performScrollToNode(hasTestTag("approve_motor_single_sp_pending"))
        composeRule.onNodeWithTag("approve_motor_single_sp_pending").assertIsDisplayed()
        composeRule.onNodeWithTag("reject_motor_single_sp_pending").assertIsDisplayed()
        composeRule.onNodeWithTag("edit_motor_single_sp_pending").assertIsDisplayed()
        composeRule.onNodeWithTag("delete_motor_single_sp_pending").assertIsDisplayed()
    }

    @Test
    fun motorListScreen_hidesUnavailableFieldsInsteadOfShowingDashes() {
        val viewModel = MotorViewModel()
        viewModel.seedMotorsForTest(sampleSingleMotors(), sampleThreeMotors())

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                val navController = rememberNavController()
                MotorListScreen(
                    navController = navController,
                    motorViewModel = viewModel,
                    type = "single",
                    role = "public",
                    currentUserId = "pub_viewer"
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("motor_categories_list")
            .performScrollToNode(hasText(SinglePhaseCategories.COOLER_EXHAUST))
        composeRule.onNodeWithText(SinglePhaseCategories.COOLER_EXHAUST).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Symphony Minimal").assertIsDisplayed()
        composeRule.onNodeWithText("0.25 HP").assertIsDisplayed()
        composeRule.onNodeWithText("30").assertIsDisplayed()

        // Blank / "-" / "N/A" fields must NOT render placeholder chips
        composeRule.onNodeWithText("Capacitor:").assertDoesNotExist()
        composeRule.onNodeWithText("RPM:").assertDoesNotExist()
        composeRule.onNodeWithText("Amps:").assertDoesNotExist()
        composeRule.onNodeWithText("Start SWG:").assertDoesNotExist()
        composeRule.onNodeWithText("-").assertDoesNotExist()
    }

    @Test
    fun motorDetailScreen_groupsAllAvailableSinglePhaseSectionsCleanly_forPublic() {
        val viewModel = MotorViewModel()
        viewModel.seedMotorsForTest(sampleSingleMotors(), sampleThreeMotors())

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                val navController = rememberNavController()
                MotorDetailScreen(
                    navController = navController,
                    motorViewModel = viewModel,
                    type = "single",
                    id = "sp_full",
                    role = "public",
                    currentUserId = "pub_viewer"
                )
            }
        }
        composeRule.waitForIdle()

        assertTrue(composeRule.onAllNodesWithText("Crompton Full").fetchSemanticsNodes().isNotEmpty())
        composeRule.onNodeWithTag("section_basic_info").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_row_company_name").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_row_capacitor").assertIsDisplayed()
        composeRule.onNodeWithText("36 mfd").assertIsDisplayed()

        composeRule.onNodeWithTag("section_electrical_specs").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("2880").assertIsDisplayed()
        composeRule.onNodeWithText("6.2").assertIsDisplayed()
        composeRule.onNodeWithText("21 SWG").assertIsDisplayed()
        composeRule.onNodeWithText("Series").assertIsDisplayed()

        composeRule.onNodeWithTag("section_running_winding").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("1-8-10").assertIsDisplayed()
        composeRule.onNodeWithText("45").assertIsDisplayed()
        composeRule.onNodeWithText("450g").assertIsDisplayed()

        composeRule.onNodeWithTag("section_starting_winding").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("1-10").assertIsDisplayed()
        composeRule.onNodeWithText("60").assertIsDisplayed()
        composeRule.onNodeWithText("240g").assertIsDisplayed()

        // No Admin actions or AddedByCard for public user
        composeRule.onNodeWithTag("detail_edit_button").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_delete_button").assertDoesNotExist()
        composeRule.onNodeWithTag("added_by_card").assertDoesNotExist()
        composeRule.onNodeWithTag("admin_review_actions_card").assertDoesNotExist()
    }

    @Test
    fun motorDetailScreen_hidesUnavailableFieldsAndEmptySections() {
        val viewModel = MotorViewModel()
        viewModel.seedMotorsForTest(sampleSingleMotors(), sampleThreeMotors())

        composeRule.setContent {
            MyApplicationTheme(darkTheme = true) {
                val navController = rememberNavController()
                MotorDetailScreen(
                    navController = navController,
                    motorViewModel = viewModel,
                    type = "single",
                    id = "sp_partial",
                    role = "public",
                    currentUserId = "pub_viewer"
                )
            }
        }
        composeRule.waitForIdle()

        // Basic info shows Company, Type, Category, HP — hides Capacitor
        composeRule.onNodeWithTag("section_basic_info").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_row_company_name").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_row_capacitor").assertDoesNotExist()
        composeRule.onNodeWithText("Capacitor Value").assertDoesNotExist()

        // Electrical specs section is completely empty (RPM="", Amps="-", Coil="", Conn="N/A") -> hidden!
        composeRule.onNodeWithTag("section_electrical_specs").assertDoesNotExist()
        composeRule.onNodeWithText("Electrical & Mechanical Specs").assertDoesNotExist()

        // Running winding shows Pitch, Turn, SWG — hides blank Weight
        composeRule.onNodeWithTag("section_running_winding").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("detail_row_running_pitch").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_row_running_turn").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_row_running_swg").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_row_running_weight").assertDoesNotExist()

        // Starting winding has ALL fields blank -> entire section hidden!
        composeRule.onNodeWithTag("section_starting_winding").assertDoesNotExist()
        composeRule.onNodeWithText("Starting Winding").assertDoesNotExist()
    }

    @Test
    fun motorDetailScreen_showsThreePhaseSlotAndWinding_andGuardsAdminActionsByRole() {
        val viewModel = MotorViewModel()
        viewModel.seedMotorsForTest(sampleSingleMotors(), sampleThreeMotors())

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                val navController = rememberNavController()
                MotorDetailScreen(
                    navController = navController,
                    motorViewModel = viewModel,
                    type = "three",
                    id = "tp_full",
                    role = "admin",
                    currentUserId = "admin_1"
                )
            }
        }
        composeRule.waitForIdle()

        assertTrue(composeRule.onAllNodesWithText("Kirloskar 3P").fetchSemanticsNodes().isNotEmpty())
        composeRule.onNodeWithTag("detail_row_company_name").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_row_slot").assertIsDisplayed()
        composeRule.onNodeWithText("24").assertIsDisplayed()
        composeRule.onNodeWithTag("section_three_phase_winding").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("1-10-12").assertIsDisplayed()
        composeRule.onNodeWithText("2.4 kg").assertIsDisplayed()

        // Admin sees Edit, Delete, and AddedByCard
        composeRule.onNodeWithContentDescription("Edit Motor").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Delete Motor").assertIsDisplayed()
        composeRule.onNodeWithTag("added_by_card").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun motorDetailScreen_blocksOtherUsersPendingRecordFromPublicViewer() {
        val viewModel = MotorViewModel()
        viewModel.seedMotorsForTest(sampleSingleMotors(), sampleThreeMotors())

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                val navController = rememberNavController()
                MotorDetailScreen(
                    navController = navController,
                    motorViewModel = viewModel,
                    type = "single",
                    id = "sp_pending",
                    role = "public",
                    currentUserId = "pub_other_viewer"
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("motor_detail_unavailable").assertIsDisplayed()
        composeRule.onNodeWithText("Havells Pending").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_edit_button").assertDoesNotExist()
    }
}
