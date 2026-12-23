// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.outlined.Search
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import pl.homebox.client.R
import pl.homebox.client.domain.model.Tag
import pl.homebox.client.util.str

internal data class TagNode(val tag: Tag, val depth: Int, val branch: Boolean)

internal class TagTree(tags: List<Tag>) {
    private val rows = mutableListOf<TagNode>()
    private val parents = mutableMapOf<String, String?>()

    init {
        val ids = tags.mapTo(hashSetOf()) { it.id }
        val children = tags.groupBy { it.parentId?.takeIf(ids::contains) }
        val stack = ArrayDeque<Pair<Tag, Int>>()
        // Start with roots, then recover disconnected cycles as separate branches.
        for (root in children[null].orEmpty() + tags) {
            if (root.id in parents) continue
            stack.add(root to 0)
            while (stack.isNotEmpty()) {
                val (tag, depth) = stack.removeLast()
                if (tag.id in parents) continue
                parents[tag.id] = if (depth == 0) null else tag.parentId
                val next = children[tag.id].orEmpty().filter { it.id !in parents }
                rows.add(TagNode(tag, depth, next.isNotEmpty()))
                next.asReversed().forEach { stack.add(it to depth + 1) }
            }
        }
    }

    fun ancestors(ids: Collection<String>) = buildSet<String> {
        for (id in ids) {
            var parent = parents[id]
            while (parent != null && add(parent)) parent = parents[parent]
        }
    }

    fun visible(query: String, collapsed: Set<String>): List<TagNode> {
        if (query.isNotBlank()) {
            val matches = rows.filter { it.tag.name.contains(query.trim(), ignoreCase = true) }
                .mapTo(hashSetOf()) { it.tag.id }
            val shown = matches + ancestors(matches)
            return rows.filter { it.tag.id in shown }
        }
        var hiddenBelow = Int.MAX_VALUE
        return rows.filter {
            if (it.depth > hiddenBelow) false else {
                hiddenBelow = if (it.tag.id in collapsed) it.depth else Int.MAX_VALUE
                true
            }
        }
    }
}

@Composable
internal fun PickerSearchField(query: String, hint: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        placeholder = { Text(hint) },
        leadingIcon = { Icon(Icons.Outlined.Search, null) },
        trailingIcon = {
            if (query.isNotEmpty()) IconButton({ onChange("") }) {
                Icon(Icons.Outlined.Close, str(R.string.common_clear))
            }
        },
        singleLine = true,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
    )
}

@Composable
private fun Modifier.tagScrollIndicator(state: LazyListState): Modifier {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    return drawWithContent {
        drawContent()
        if (!state.canScrollForward && !state.canScrollBackward) return@drawWithContent
        val metrics = state.scrollIndicatorState ?: return@drawWithContent
        val range = metrics.contentSize - metrics.viewportSize
        if (range <= 0) return@drawWithContent
        val inset = 4.dp.toPx()
        val track = size.height - 2 * inset
        if (track <= 0f) return@drawWithContent
        val length = (track * metrics.viewportSize / metrics.contentSize)
            .coerceIn(minOf(24.dp.toPx(), track), track)
        val fraction = (metrics.scrollOffset.toFloat() / range).coerceIn(0f, 1f)
        val top = inset + fraction * (track - length)
        val x = size.width - inset
        drawLine(color.copy(alpha = 0.16f), Offset(x, inset), Offset(x, inset + track), 3.dp.toPx(), StrokeCap.Round)
        drawLine(color, Offset(x, top), Offset(x, top + length), 3.dp.toPx(), StrokeCap.Round)
    }.padding(end = 8.dp)
}

@Composable
internal fun TagBrowser(
    tags: List<Tag>,
    modifier: Modifier,
    initiallyCollapsed: Boolean = false,
    content: @Composable RowScope.(Tag) -> Unit,
) {
    val tree = remember(tags) { TagTree(tags) }
    var query by rememberSaveable { mutableStateOf("") }
    var closed by rememberSaveable {
        mutableStateOf(if (initiallyCollapsed) tree.ancestors(tags.map { it.id }) else emptySet())
    }
    val rows = remember(tree, query, closed) { tree.visible(query, closed) }
    val hierarchy = tags.any { it.parentId != null }
    Column(modifier) {
        if (hierarchy || tags.size > 8) {
            if (initiallyCollapsed) {
                PickerSearchField(query, str(R.string.tag_search)) { query = it }
            } else {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(),
                    label = { Text(str(R.string.tag_search)) }, singleLine = true,
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton({ query = "" }) {
                            Icon(Icons.Outlined.Close, str(R.string.common_clear))
                        }
                    })
            }
        }
        key(query) {
            val state = rememberLazyListState()
            val scope = rememberCoroutineScope()
            LazyColumn(state = state, modifier = if (initiallyCollapsed) Modifier.tagScrollIndicator(state) else Modifier) {
                if (rows.isEmpty() && query.isNotBlank()) item {
                    Text(str(R.string.items_no_results, query), Modifier.padding(12.dp))
                }
                itemsIndexed(rows, key = { _, node -> node.tag.id }) { index, node ->
                    val id = node.tag.id
                    Row(Modifier.fillMaxWidth().padding(start = (node.depth.coerceAtMost(5) * 14).dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        if (node.branch && query.isBlank()) {
                            val folded = id in closed
                            IconButton(onClick = {
                                closed = if (folded) closed - id else closed + id
                                if (folded && initiallyCollapsed) {
                                    scope.launch {
                                        withFrameNanos { }
                                        state.animateScrollToItem(index)
                                    }
                                }
                            }) {
                                Icon(if (folded) Icons.AutoMirrored.Outlined.KeyboardArrowRight else Icons.Outlined.ExpandMore,
                                    str(if (folded) R.string.locations_expand else R.string.locations_collapse))
                            }
                        } else if (hierarchy) Spacer(Modifier.width(48.dp))
                        content(node.tag)
                    }
                }
            }
        }
    }
}

@Composable
internal fun TagPicker(tags: List<Tag>, selected: Collection<String>, toggle: (String) -> Unit) {
    val browse = tags.size > 8 || tags.any { it.parentId != null }
    val chosen = remember(selected) { selected.toSet() }
    if (!browse) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tags.forEach { tag ->
                val checked = tag.id in chosen
                FilterChip(checked, { toggle(tag.id) }, label = { Text(tag.name) }, leadingIcon = {
                    if (checked) Icon(Icons.Outlined.Check, null, Modifier.size(18.dp))
                    else TagDot(tag)
                })
            }
        }
        return
    }

    Column(Modifier.fillMaxWidth()) {
        // Keep selected descendants accessible even when their branch is closed.
        if (chosen.isNotEmpty()) {
            val picked = remember(tags, chosen) { tags.filter { it.id in chosen } }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(picked, key = { it.id }) { tag ->
                    FilterChip(true, { toggle(tag.id) }, label = { Text(tag.name) },
                        trailingIcon = { Icon(Icons.Outlined.Close, null, Modifier.size(18.dp)) })
                }
            }
        }
        TagBrowser(tags, Modifier.fillMaxWidth().heightIn(max = 264.dp), initiallyCollapsed = true) { tag ->
            val checked = tag.id in chosen
            Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox) { toggle(tag.id) }
                .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                TagDot(tag)
                Text(tag.name, Modifier.weight(1f).padding(horizontal = 10.dp))
                Checkbox(checked, null)
            }
        }
    }
}

@Composable
internal fun TagDot(tag: Tag) {
    Box(Modifier.size(10.dp).background(parseTagColor(tag.color) ?: MaterialTheme.colorScheme.outline, CircleShape))
}
