// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import pl.homebox.client.domain.model.Tag
import pl.homebox.client.ui.components.TagPicker
import pl.homebox.client.util.str

@OptIn(ExperimentalTestApi::class)
class TagPickerTest {
    @get:Rule val compose = createComposeRule()

    private fun show(tags: List<Tag>) {
        compose.setContent {
            Column {
                TagPicker(tags, emptySet()) {}
                Text("After picker")
            }
        }
        compose.onNodeWithText("After picker").assertIsDisplayed()
    }

    @Test fun flatListStaysBoundedAndSearchable() {
        show((1..1000).map { Tag("$it", "Tag $it", null, null) })
        compose.onNodeWithText("Tag 1").assertIsDisplayed()
        compose.onNodeWithText("Tag 1000").assertDoesNotExist()
        val bounds = compose.onNode(hasScrollToIndexAction()).getUnclippedBoundsInRoot()
        check(bounds.bottom - bounds.top <= 264.dp)
        compose.onNode(hasSetTextAction()).performTextInput("1000")
        compose.onNodeWithText("Tag 1000").assertIsDisplayed()
    }

    @Test fun expandingFourthRowRevealsItsChildren() {
        show((1..4).map { Tag("$it", "Root $it", null, null) } +
            (1..12).map { Tag("child-$it", "Child $it", null, "4") })
        compose.onNodeWithContentDescription(str(R.string.locations_expand)).performClick()
        compose.onNodeWithText("Root 4").assertIsDisplayed()
        compose.onNodeWithText("Child 1").assertIsDisplayed()
        compose.onNodeWithText("Child 2").assertIsDisplayed()
    }

    @Test fun largeTreeStartsClosedAndSearchShowsPath() {
        show((1..100).flatMap { i ->
            listOf(Tag("$i", "Root $i", null, null)) +
                (1..10).map { Tag("$i-$it", "Child $i-$it", null, "$i") }
        })
        compose.onNodeWithText("Root 1").assertIsDisplayed()
        compose.onNodeWithText("Child 1-1").assertDoesNotExist()
        compose.onAllNodesWithContentDescription(str(R.string.locations_expand)).onFirst().performClick()
        compose.onNodeWithText("Child 1-1").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextInput("100-10")
        compose.onNodeWithText("Root 100").assertIsDisplayed()
        compose.onNodeWithText("Child 100-10").assertIsDisplayed()
        compose.onNodeWithContentDescription(str(R.string.common_clear)).performClick()
        compose.onNodeWithText("Child 1-1").assertIsDisplayed()
    }
}
