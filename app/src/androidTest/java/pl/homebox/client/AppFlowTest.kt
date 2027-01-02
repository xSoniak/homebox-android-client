// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.printToLog
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Testy ekranów: klikają po aplikacji tak jak użytkownik, z prawdziwym serwerem HomeBox
 * (zob. [TestServer]). Uruchomienie: `./gradlew connectedDebugAndroidTest` przy włączonym
 * emulatorze i serwerze. Każdy test startuje z czystą aplikacją (orchestrator czyści dane).
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class AppFlowTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Before
    fun serverReachable() {
        setNetwork(enabled = true)
        TestServer.awaitReachable()
    }

    @After
    fun restoreNetwork() {
        setNetwork(enabled = true)
        TestServer.awaitReachable()
    }

    @Test
    fun signInWithPassword_showsItemList() {
        val account = TestServer.account()
        signIn(account.email, account.password)
        // Lista przedmiotów z przyciskiem „Dodaj”.
        waitFor(button(R.string.common_add))
    }

    @Test
    fun wrongPassword_showsErrorAndStaysOnLogin() {
        val account = TestServer.account()
        signIn(account.email, account.password + "-zle")
        waitFor(hasText(str(R.string.login_bad_credentials)))
        compose.onNode(button(R.string.login_sign_in)).assertExists()
    }

    @Test
    fun signInWithApiKey_showsItemList() {
        val account = TestServer.account()
        val key = TestServer.newApiKey(account)
        waitFor(button(R.string.login_sign_in))
        // Wybierz metodę przed otwarciem klawiatury, która zmienia położenie przełącznika.
        compose.onNode(button(R.string.login_method_api_key)).performScrollTo().assertIsDisplayed().performClick()
        // Pole klucza pojawia się dopiero po przełączeniu – na wolnym emulatorze (CI) z opóźnieniem.
        waitFor(hasSetTextAction() and hasText(str(R.string.login_api_key)))
        field(R.string.server_primary).performTextReplacement(TestServer.url)
        // Wklejony klucz bywa z przedrostkiem „Bearer ” – aplikacja sama go zdejmuje.
        field(R.string.login_api_key).performTextInput("Bearer $key")
        submitLogin()
        waitFor(button(R.string.common_add))
    }

    @Test
    fun addItemAndExitAfterIncreasingQuantity_savesBothOnServer() {
        val account = TestServer.account()
        signIn(account.email, account.password)
        val name = "UI test item ${System.currentTimeMillis()}"
        addItem(name)
        // Po zapisie aplikacja pokazuje szczegóły nowego przedmiotu.
        waitFor(hasText(name))
        val increase = hasContentDescription(str(R.string.detail_qty_increase))
        waitFor(increase)
        compose.onNode(increase).performScrollTo().performClick()
        compose.onNode(hasContentDescription(str(R.string.common_back))).performClick()
        waitFor(button(R.string.common_add))
        val token = TestServer.token(account)
        val deadline = System.currentTimeMillis() + 15_000
        while (TestServer.quantity(token, name) != 2.0) {
            check(System.currentTimeMillis() < deadline) { "Po wyjściu ze szczegółów ilość nie wynosi 2" }
            Thread.sleep(250)
        }
    }

    @Test
    fun addItemOffline_isSentWhenConnectionIsBack() {
        val account = TestServer.account()
        signIn(account.email, account.password)
        waitFor(button(R.string.common_add))

        setNetwork(enabled = false)
        val name = "UI offline item ${System.currentTimeMillis()}"
        addItem(name)
        waitFor(hasText(name))
        // Szczegóły nowego przedmiotu informują, że zmiana czeka w telefonie na wysłanie.
        waitFor(hasText(str(R.string.detail_pending_note)))

        // Po powrocie sieci kolejka wysyła się sama.
        setNetwork(enabled = true)
        TestServer.awaitReachable()
        val deadline = System.currentTimeMillis() + 90_000
        while (name !in TestServer.itemNames(account, name)) {
            check(System.currentTimeMillis() < deadline) { "Kolejka offline nie została wysłana w 90 s" }
            Thread.sleep(2_000)
        }
    }

    // --- Pomocnicze ---

    private fun submitLogin() {
        // Poczekaj na walidację pól. Podczas animacji klawiatury współrzędne przycisku się zmieniają.
        val submit = button(R.string.login_sign_in) and isEnabled()
        waitFor(submit)
        compose.onNode(submit).performScrollTo().assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun signIn(email: String, password: String) {
        waitFor(button(R.string.login_sign_in))
        field(R.string.server_primary).performTextReplacement(TestServer.url)
        field(R.string.common_email).performTextInput(email)
        field(R.string.common_password).performTextInput(password)
        submitLogin()
    }

    private fun addItem(name: String) {
        waitFor(button(R.string.common_add))
        compose.onNode(button(R.string.common_add)).performClick()
        waitFor(hasText(str(R.string.edit_title_new_item)))
        waitFor(hasSetTextAction() and hasText(str(R.string.edit_name_required)))
        field(R.string.edit_name_required).performTextInput(name)
        compose.onNode(button(R.string.common_save)).performClick()
    }

    private fun field(@StringRes label: Int) =
        compose.onAllNodes(hasSetTextAction() and hasText(str(label))).onFirst().performScrollTo()

    private fun button(@StringRes text: Int): SemanticsMatcher =
        hasClickAction() and (hasText(str(text)) or hasContentDescription(str(text)))

    private fun waitFor(matcher: SemanticsMatcher, timeoutMs: Long = 30_000) {
        try {
            compose.waitUntilAtLeastOneExists(matcher, timeoutMs)
        } catch (e: Throwable) {
            val roots = compose.onAllNodes(androidx.compose.ui.test.isRoot())
            val n = roots.fetchSemanticsNodes().size
            for (i in 0 until n) roots[i].printToLog("HBTREE")
            throw e
        }
    }

    private fun str(@StringRes id: Int): String = compose.activity.getString(id)

    /** Wyłącza/włącza Wi-Fi i dane komórkowe emulatora (polecenia powłoki z uprawnieniami testu). */
    private fun setNetwork(enabled: Boolean) {
        val mode = if (enabled) "enable" else "disable"
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        for (cmd in listOf("svc wifi $mode", "svc data $mode")) {
            automation.executeShellCommand(cmd).use { fd ->
                // Czekamy na zakończenie polecenia.
                java.io.FileInputStream(fd.fileDescriptor).use { it.readBytes() }
            }
        }
    }
}
