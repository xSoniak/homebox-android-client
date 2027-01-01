// SPDX-FileCopyrightText: 2027 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client

import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import pl.homebox.client.ui.settings.LanguagePicker
import pl.homebox.client.util.AppLanguage
import pl.homebox.client.util.str

@OptIn(ExperimentalTestApi::class)
class LanguagePickerTest {
    @get:Rule val compose = createComposeRule()

    @Test fun selectLanguage() {
        var selection: AppLanguage? = null
        compose.setContent { LanguagePicker { selection = it } }
        compose.onNodeWithText(str(R.string.settings_language)).performClick()
        val polish = AppLanguage.available.single { it.tag == "pl" }
        if (AppLanguage.available.size > 8) {
            compose.onNode(hasSetTextAction()).performTextInput("pol")
        }
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(polish.name))
        compose.onNodeWithText(polish.name).performClick()
        compose.runOnIdle { check(selection == polish) }
    }

    @Test fun localeResources() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        fun save(tags: String): String {
            val config = Configuration(context.resources.configuration)
            config.setLocales(LocaleList.forLanguageTags(tags))
            return context.createConfigurationContext(config).getString(R.string.common_save)
        }
        check(save("pl,en") == "Zapisz")
        check(save("en,pl") == "Save")
        check(save("zz") == "Save")
    }
}
