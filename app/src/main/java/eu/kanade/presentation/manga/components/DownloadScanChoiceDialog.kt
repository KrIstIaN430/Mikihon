package eu.kanade.presentation.manga.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.DragHandle
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import tachiyomi.i18n.MR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.components.material.TextButton
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource

/**
 * SY-specific file
 */
@Composable
fun DownloadScanChoiceDialog(
    mangaTitle: String?,
    scanlators: List<String?>,
    onDismissRequest: () -> Unit,
    onConfirm: (priority: List<String?>) -> Unit,
) {
    val items = remember(scanlators) {
        scanlators.mapIndexed { index, scanlator ->
            ScanPriorityItem(id = index, scanlator = scanlator)
        }.toMutableStateList()
    }
    val lazyListState = rememberLazyListState()
    val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
        items.add(to.index, items.removeAt(from.index))
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(text = stringResource(SYMR.strings.download_scan_title)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (!mangaTitle.isNullOrBlank()) {
                    Text(
                        text = mangaTitle,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = MaterialTheme.padding.small),
                    )
                }
                Text(
                    text = stringResource(SYMR.strings.download_scan_priority),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = MaterialTheme.padding.small),
                )
                LazyColumn(
                    state = lazyListState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                ) {
                    items(items, key = { it.id }) { item ->
                        ReorderableItem(reorderableState, key = item.id) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize(),
                            ) {
                                Icon(
                                    imageVector = MaterialSymbols.Rounded.DragHandle,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .padding(end = MaterialTheme.padding.medium)
                                        .draggableHandle(),
                                )
                                Text(
                                    text = item.scanlator ?: stringResource(MR.strings.unknown),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(items.map { it.scanlator }) }) {
                Text(text = stringResource(MR.strings.action_ok))
            }
        },
    )
}

private data class ScanPriorityItem(
    val id: Int,
    val scanlator: String?,
)

@Composable
fun DownloadExistingScanDialog(
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(text = stringResource(SYMR.strings.download_scan_already_exists_title)) },
        text = { Text(text = stringResource(SYMR.strings.download_scan_already_exists)) },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(text = stringResource(SYMR.strings.download_scan_continue))
            }
        },
    )
}
