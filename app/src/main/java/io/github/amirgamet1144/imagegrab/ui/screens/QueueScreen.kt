package io.github.amirgamet1144.imagegrab.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Queue
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.amirgamet1144.imagegrab.R
import io.github.amirgamet1144.imagegrab.data.extraction.UrlUtils
import io.github.amirgamet1144.imagegrab.domain.model.BatchFolderRule
import io.github.amirgamet1144.imagegrab.domain.model.BatchQueueItem
import io.github.amirgamet1144.imagegrab.domain.model.BatchQueueItemStatus
import io.github.amirgamet1144.imagegrab.domain.model.BatchQueueRecipe
import io.github.amirgamet1144.imagegrab.domain.model.BatchQueueState
import io.github.amirgamet1144.imagegrab.domain.model.BatchRecipeTarget
import io.github.amirgamet1144.imagegrab.domain.model.FileNamingTemplate
import io.github.amirgamet1144.imagegrab.ui.components.StyledCard
import io.github.amirgamet1144.imagegrab.ui.theme.LocalStyleTokens

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QueueScreen(
    queueState: BatchQueueState,
    onBack: () -> Unit,
    onAddUrls: (String) -> Int,
    onUpdateRecipe: (BatchQueueRecipe) -> Unit,
    onStartQueue: () -> Unit,
    onTogglePause: () -> Unit,
    onCancelQueue: () -> Unit,
    onRetryAllFailed: () -> Unit,
    onMoveItem: (String, Int) -> Unit,
    onRemoveItem: (String) -> Unit,
    onClearCompleted: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val tokens = LocalStyleTokens.current
    var urlsText by remember { mutableStateOf("") }
    val recipe = queueState.recipe

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("queue_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.content_desc_back)
                        )
                    }
                },
                title = {
                    Text(
                        text = stringResource(R.string.queue_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                actions = {
                    if (queueState.completedCount > 0) {
                        TextButton(onClick = onClearCompleted) {
                            Text(stringResource(R.string.queue_clear_done))
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .imePadding(),
                contentPadding = PaddingValues(
                    start = tokens.screenPadding,
                    end = tokens.screenPadding,
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 112.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Multi-URL paste card
                item {
                    StyledCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.queue_paste_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            OutlinedTextField(
                                value = urlsText,
                                onValueChange = { urlsText = it },
                                placeholder = { Text(stringResource(R.string.queue_paste_hint)) },
                                minLines = 3,
                                maxLines = 6,
                                shape = RoundedCornerShape(tokens.inputCorner),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("queue_urls_input")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        val added = onAddUrls(urlsText)
                                        if (added > 0) {
                                            urlsText = ""
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.queue_added_toast, added),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    enabled = urlsText.isNotBlank(),
                                    modifier = Modifier.testTag("queue_add_urls_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.queue_add_btn))
                                }
                            }
                        }
                    }
                }

                // Simple Recipe options card
                item {
                    StyledCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.queue_recipe_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                BatchRecipeTarget.entries.forEach { target ->
                                    val labelRes = when (target) {
                                        BatchRecipeTarget.ALL_ORIGINALS -> R.string.queue_target_originals
                                        BatchRecipeTarget.FOLLOW_SUBPAGES -> R.string.queue_target_subpages
                                        BatchRecipeTarget.IMAGES_ON_PAGE -> R.string.queue_target_page_only
                                    }
                                    FilterChip(
                                        selected = recipe.target == target,
                                        onClick = { onUpdateRecipe(recipe.copy(target = target)) },
                                        label = { Text(stringResource(labelRes)) }
                                    )
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                FilterChip(
                                    selected = recipe.folderRule == BatchFolderRule.SEPARATE_PER_URL,
                                    onClick = { onUpdateRecipe(recipe.copy(folderRule = BatchFolderRule.SEPARATE_PER_URL)) },
                                    label = { Text(stringResource(R.string.queue_folder_separate)) }
                                )
                                FilterChip(
                                    selected = recipe.folderRule == BatchFolderRule.COMBINED_FOLDER,
                                    onClick = { onUpdateRecipe(recipe.copy(folderRule = BatchFolderRule.COMBINED_FOLDER)) },
                                    label = { Text(stringResource(R.string.queue_folder_combined)) }
                                )
                            }

                            if (recipe.folderRule == BatchFolderRule.COMBINED_FOLDER) {
                                OutlinedTextField(
                                    value = recipe.combinedFolderName,
                                    onValueChange = { onUpdateRecipe(recipe.copy(combinedFolderName = it)) },
                                    label = { Text(stringResource(R.string.queue_combined_folder_label)) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(tokens.inputCorner),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                FileNamingTemplate.entries.forEach { tpl ->
                                    val labelRes = when (tpl) {
                                        FileNamingTemplate.ORIGINAL -> R.string.naming_original
                                        FileNamingTemplate.SEQUENTIAL -> R.string.naming_sequential
                                        FileNamingTemplate.PROJECT_SEQUENTIAL -> R.string.naming_project_seq
                                        FileNamingTemplate.INDEX_ORIGINAL -> R.string.naming_index_original
                                        FileNamingTemplate.CUSTOM -> R.string.naming_custom
                                    }
                                    FilterChip(
                                        selected = recipe.namingTemplate == tpl,
                                        onClick = { onUpdateRecipe(recipe.copy(namingTemplate = tpl)) },
                                        label = { Text(stringResource(labelRes)) }
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.queue_persistent_retry_title),
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = stringResource(R.string.queue_persistent_retry_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Switch(
                                    checked = recipe.persistentRetry,
                                    onCheckedChange = { onUpdateRecipe(recipe.copy(persistentRetry = it)) }
                                )
                            }
                        }
                    }
                }

                // Queue controls bar
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                if (queueState.isRunning) onTogglePause() else onStartQueue()
                            },
                            enabled = queueState.isRunning || queueState.pendingCount > 0,
                            shape = RoundedCornerShape(tokens.buttonCorner),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("queue_start_pause_button")
                        ) {
                            Icon(
                                imageVector = if (queueState.isRunning && !queueState.isPaused) {
                                    Icons.Rounded.Pause
                                } else {
                                    Icons.Rounded.PlayArrow
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when {
                                    queueState.isRunning && !queueState.isPaused -> stringResource(R.string.queue_pause)
                                    queueState.isPaused -> stringResource(R.string.queue_resume)
                                    else -> stringResource(R.string.queue_start)
                                },
                                maxLines = 1
                            )
                        }

                        if (queueState.isRunning) {
                            OutlinedButton(
                                onClick = onCancelQueue,
                                shape = RoundedCornerShape(tokens.buttonCorner)
                            ) {
                                Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.btn_cancel), maxLines = 1)
                            }
                        } else if (queueState.failedCount > 0) {
                            OutlinedButton(
                                onClick = onRetryAllFailed,
                                shape = RoundedCornerShape(tokens.buttonCorner)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.queue_retry_failed), maxLines = 1)
                            }
                        }
                    }
                }

                // Queue items list or empty state
                if (queueState.items.isEmpty()) {
                    item {
                        StyledCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp, horizontal = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Queue,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.size(38.dp)
                                )
                                Text(
                                    text = stringResource(R.string.queue_empty_title),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = stringResource(R.string.queue_empty_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(queueState.items, key = { _, it -> it.id }) { index, item ->
                        QueueItemCard(
                            item = item,
                            canMoveUp = index > 0 && item.status == BatchQueueItemStatus.PENDING &&
                                queueState.items.getOrNull(index - 1)?.status == BatchQueueItemStatus.PENDING,
                            canMoveDown = index < queueState.items.lastIndex && item.status == BatchQueueItemStatus.PENDING &&
                                queueState.items.getOrNull(index + 1)?.status == BatchQueueItemStatus.PENDING,
                            onMoveUp = { onMoveItem(item.id, -1) },
                            onMoveDown = { onMoveItem(item.id, 1) },
                            onRemove = { onRemoveItem(item.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueItemCard(
    item: BatchQueueItem,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit
) {
    val domain = remember(item.url) { UrlUtils.extractDomain(item.url) }
    val statusColor = when (item.status) {
        BatchQueueItemStatus.COMPLETED -> MaterialTheme.colorScheme.primary
        BatchQueueItemStatus.FAILED -> MaterialTheme.colorScheme.error
        BatchQueueItemStatus.DOWNLOADING, BatchQueueItemStatus.SCANNING -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val statusLabel = when (item.status) {
        BatchQueueItemStatus.PENDING -> stringResource(R.string.queue_status_pending)
        BatchQueueItemStatus.SCANNING -> stringResource(R.string.queue_status_scanning)
        BatchQueueItemStatus.DOWNLOADING -> stringResource(
            R.string.queue_status_downloading,
            item.downloadedImages,
            item.totalImages,
            item.round
        )
        BatchQueueItemStatus.PAUSED -> stringResource(R.string.queue_status_paused)
        BatchQueueItemStatus.COMPLETED -> stringResource(R.string.queue_status_done, item.downloadedImages)
        BatchQueueItemStatus.FAILED -> stringResource(R.string.queue_status_failed, item.lastError ?: "")
        BatchQueueItemStatus.CANCELLED -> stringResource(R.string.queue_status_cancelled)
    }

    StyledCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = domain,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = item.url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (item.status == BatchQueueItemStatus.COMPLETED) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = statusColor, modifier = Modifier.size(20.dp))
                } else if (item.status == BatchQueueItemStatus.FAILED) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = statusColor, modifier = Modifier.size(20.dp))
                } else if (item.status == BatchQueueItemStatus.PENDING) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = stringResource(R.string.queue_move_up), modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = stringResource(R.string.queue_move_down), modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onRemove) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.content_desc_delete), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = statusColor.copy(alpha = 0.1f)
            ) {
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            if (item.status == BatchQueueItemStatus.SCANNING) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(3.dp))
            } else if (item.status == BatchQueueItemStatus.DOWNLOADING && item.totalImages > 0) {
                LinearProgressIndicator(
                    progress = { (item.downloadedImages.toFloat() / item.totalImages.coerceAtLeast(1)).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(3.dp)
                )
            }
        }
    }
}
