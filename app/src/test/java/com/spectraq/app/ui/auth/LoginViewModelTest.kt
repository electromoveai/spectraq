package com.spectraq.app.ui.auth

import com.spectraq.app.auth.AuthManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var authManager: AuthManager
    private lateinit var viewModel: LoginViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        authManager = AuthManager()
        viewModel = LoginViewModel(authManager)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state defaults to Demo mechanic with empty pin`() {
        val state = viewModel.uiState.value
        assertEquals("", state.enteredPin)
        assertEquals("mech_demo", state.selectedProfileId)
        assertEquals("Demo mechanic", state.selectedProfileName)
        assertFalse(state.isLocked)
        assertFalse(state.isAuthenticated)
    }

    @Test
    fun `digit input appends up to 5 digits without submitting`() {
        viewModel.onDigitClick("1")
        viewModel.onDigitClick("2")
        viewModel.onDigitClick("3")

        assertEquals("123", viewModel.uiState.value.enteredPin)
        assertFalse(viewModel.uiState.value.isPinComplete)
        assertFalse(viewModel.uiState.value.isAuthenticated)
    }

    @Test
    fun `backspace removes last entered digit`() {
        viewModel.onDigitClick("1")
        viewModel.onDigitClick("2")
        viewModel.onBackspaceClick()

        assertEquals("1", viewModel.uiState.value.enteredPin)
    }

    @Test
    fun `clear button resets entered pin buffer`() {
        viewModel.onDigitClick("1")
        viewModel.onDigitClick("2")
        viewModel.onDigitClick("3")
        viewModel.onClearClick()

        assertEquals("", viewModel.uiState.value.enteredPin)
    }

    @Test
    fun `selecting different technician profile resets pin buffer`() {
        viewModel.onDigitClick("1")
        viewModel.onDigitClick("2")
        viewModel.onSelectProfile("mech_vijay")

        assertEquals("mech_vijay", viewModel.uiState.value.selectedProfileId)
        assertEquals("Vijay", viewModel.uiState.value.selectedProfileName)
        assertEquals("", viewModel.uiState.value.enteredPin)
    }

    @Test
    fun `entering valid 6-digit pin automatically authenticates`() = runTest {
        // "000000" is the demo PIN
        "000000".forEach { digit ->
            viewModel.onDigitClick(digit.toString())
        }

        assertTrue(viewModel.uiState.value.isAuthenticated)
        assertEquals("", viewModel.uiState.value.enteredPin)
    }

    @Test
    fun `entering invalid 6-digit pin shows error and clears buffer`() = runTest {
        // "999999" is invalid for Demo mechanic
        "999999".forEach { digit ->
            viewModel.onDigitClick(digit.toString())
        }

        assertFalse(viewModel.uiState.value.isAuthenticated)
        assertEquals("", viewModel.uiState.value.enteredPin)
        assertNotNull(viewModel.uiState.value.errorMessage)
        assertEquals(4, viewModel.uiState.value.attemptsRemaining)
    }

    @Test
    fun `quick bench pilot login authenticates immediately`() = runTest {
        viewModel.onQuickBenchLogin()

        assertTrue(viewModel.uiState.value.isAuthenticated)
    }
}
