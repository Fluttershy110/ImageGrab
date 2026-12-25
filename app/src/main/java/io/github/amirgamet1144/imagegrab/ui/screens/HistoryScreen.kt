package io.github.amirgamet1144.imagegrab.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.amirgamet1144.imagegrab.R
import io.github.amirgamet1144.imagegrab.data.extraction.SpriteCropHelper
import io.github.amirgamet1144.imagegrab.data.local.GalleryHistoryEntity
import io.github.amirgamet1144.imagegrab.ui.components.MiniBadge
import io.github.amirgamet1144.imagegrab.ui.components.SegmentedTabItem
import io.github.amirgamet1144.imagegrab.ui.components.StyledCard
import io.github.amirgamet1144.imagegrab.ui.components.TonalSegmentedTabs
import io.github.amirgamet1144.imagegrab.ui.theme.LocalStyleTokens
import java.text.DateFormat
import java.util.Date

@Composable
fun HistoryScreen(
    recentItems: List<GalleryHistoryEntity>,
    bookmarkedItems: List<GalleryHistoryEntity>,
    onRescan: (GalleryHistoryEntity) -> Unit,
    onToggleBookmark: (GalleryHistoryEntity) -> Unit,
    onDelete: (Long) -> Unit,
    onClearAll: () -> Unit,
    contentPadding: PaddingValues
) {
    val tokens = LocalStyleTokens.current
    var activeTab by remember { mutableIntStateOf(0) }
    val itemsToShow = if (activeTab == 0) recentItems else bookmarkedItems

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .padding(top = contentPadding.calculateTopPadding() + 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = tokens.screenPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.history_title),
                    style = MaterialTheme.typography.headlineMedium
                )
                if (activeTab == 0 && recentItems.any { !it.isBookmarked }) {
                    TextButton(onClick = onClearAll) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.history_clear_all))
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            TonalSegmentedTabs(
                items = listOf(
                    SegmentedTabItem("${stringResource(R.string.history_tab_recent)} (${recentItems.size})"),
                    SegmentedTabItem("${stringResource(R.string.history_tab_bookmarks)} (${bookmarkedItems.size})")
                ),
                selectedIndex = activeTab,
                onSelect = { activeTab = it },
                modifier = Modifier.padding(horizontal = tokens.screenPadding)
            )

            Spacer(Modifier.height(12.dp))
            if (itemsToShow.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (activeTab == 0) Icons.Rounded.History else Icons.Rounded.BookmarkBorder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(
                            if (activeTab == 0) R.string.history_empty_title else R.string.bookmarks_empty_title
                        ),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(
                            if (activeTab == 0) R.string.history_empty_desc else R.string.bookmarks_empty_desc
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = tokens.screenPadding,
                        end = tokens.screenPadding,
                        bottom = contentPadding.calculateBottomPadding() + 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(if (tokens.isUltraMinimal) 0.dp else 10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(itemsToShow, key = { it.id }) { entry ->
                        Column {
                            HistoryEntryCard(
                                entry = entry,
                                onRescan = { onRescan(entry) },
                                onToggleBookmark = { onToggleBookmark(entry) },
                                onDelete = { onDelete(entry.id) }
                            )
                            if (tokens.isUltraMinimal) {
                                HorizontalDivider(
                                    thickness = 0.6.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryEntryCard(
    entry: GalleryHistoryEntity,
    onRescan: () -> Unit,
    onToggleBookmark: () -> Unit,
    onDelete: () -> Unit
) {
    val tokens = LocalStyleTokens.current
    val dateText = remember(entry.timestamp) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(entry.timestamp))
    }

    val rowContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (tokens.isUltraMinimal) {
                        Modifier
                            .clickable(onClick = onRescan)
                            .padding(vertical = 10.dp)
                    } else {
                        Modifier.padding(12.dp)
                    }
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val context = androidx.compose.ui.platform.LocalContext.current
            var thumbError by remember(entry.thumbnailUrl) { androidx.compose.runtime.mutableStateOf(false) }
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape((tokens.imageCardCorner - 6.dp).coerceAtLeast(8.dp)))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                if (!entry.thumbnailUrl.isNullOrBlank() && !thumbError) {
                    val req = remember(entry.thumbnailUrl, entry.url) {
                        SpriteCropHelper.buildImageRequest(
                            context = context,
                            imageUrl = entry.thumbnailUrl,
                            cropRect = null,
                            referer = entry.url,
                            isThumbnail = true
                        )
                    }
                    AsyncImage(
                        model = req,
                        contentDescription = entry.title,
                        contentScale = ContentScale.Crop,
                        onError = { thumbError = true },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = if (thumbError) Icons.Rounded.BrokenImage else Icons.Rounded.Public,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = entry.domain,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MiniBadge(
                        text = stringResource(R.string.history_images_count, entry.imageCount),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = dateText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onToggleBookmark) {
                    Icon(
                        imageVector = if (entry.isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = stringResource(
                            if (entry.isBookmarked) R.string.bookmark_remove else R.string.bookmark_add
                        ),
                        tint = if (entry.isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onRescan) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.history_rescan),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.history_delete),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }

    if (tokens.isUltraMinimal) {
        rowContent()
    } else {
        StyledCard(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            onClick = onRescan,
            modifier = Modifier.fillMaxWidth()
        ) {
            rowContent()
        }
    }
}
