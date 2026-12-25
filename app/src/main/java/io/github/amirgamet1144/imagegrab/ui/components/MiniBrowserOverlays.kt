package io.github.amirgamet1144.imagegrab.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import io.github.amirgamet1144.imagegrab.R
import io.github.amirgamet1144.imagegrab.ui.theme.LocalStyleTokens
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MiniBrowserActionSheet(
    currentUrl: String,
    desktopSiteEnabled: Boolean,
    trackerBlockerEnabled: Boolean,
    blockedCount: Int,
    onToggleDesktopSite: () -> Unit,
    onFindInPage: () -> Unit,
    onToggleTrackerBlocker: () -> Unit,
    onOpenExternal: () -> Unit,
    onCopyUrl: () -> Unit,
    onShareUrl: () -> Unit,
    onClearSiteCookies: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalStyleTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = tokens.sheetCorner, topEnd = tokens.sheetCorner),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = displayDomainOf(currentUrl).ifBlank { stringResource(R.string.mini_browser_title) },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )

            Surface(
                shape = RoundedCornerShape(tokens.cardCorner),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = if (tokens.showHairlineBorder && tokens.borderWidth > 0.dp) {
                    BorderStroke(tokens.borderWidth, MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.borderAlpha))
                } else null
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    BrowserSheetToggleRow(
                        icon = Icons.Rounded.DesktopWindows,
                        title = stringResource(R.string.mini_browser_menu_desktop_site),
                        subtitle = stringResource(R.string.mini_browser_menu_desktop_site_desc),
                        checked = desktopSiteEnabled,
                        testTag = "mini_browser_desktop_toggle",
                        onToggle = onToggleDesktopSite
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    BrowserSheetToggleRow(
                        icon = Icons.Rounded.Shield,
                        title = stringResource(R.string.mini_browser_menu_blocker),
                        subtitle = stringResource(R.string.mini_browser_menu_blocker_desc, blockedCount),
                        checked = trackerBlockerEnabled,
                        testTag = "mini_browser_blocker_toggle",
                        onToggle = onToggleTrackerBlocker
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(tokens.cardCorner),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = if (tokens.showHairlineBorder && tokens.borderWidth > 0.dp) {
                    BorderStroke(tokens.borderWidth, MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.borderAlpha))
                } else null
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    BrowserSheetActionRow(
                        icon = Icons.Rounded.Search,
                        title = stringResource(R.string.mini_browser_menu_find),
                        testTag = "mini_browser_action_find",
                        onClick = {
                            onDismiss()
                            onFindInPage()
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    BrowserSheetActionRow(
                        icon = Icons.Rounded.OpenInBrowser,
                        title = stringResource(R.string.mini_browser_menu_open_external),
                        testTag = "mini_browser_action_external",
                        onClick = {
                            onDismiss()
                            onOpenExternal()
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    BrowserSheetActionRow(
                        icon = Icons.Rounded.ContentCopy,
                        title = stringResource(R.string.mini_browser_menu_copy_url),
                        testTag = "mini_browser_action_copy",
                        onClick = {
                            onDismiss()
                            onCopyUrl()
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    BrowserSheetActionRow(
                        icon = Icons.Rounded.Share,
                        title = stringResource(R.string.mini_browser_menu_share_url),
                        testTag = "mini_browser_action_share",
                        onClick = {
                            onDismiss()
                            onShareUrl()
                        }
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(tokens.cardCorner),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                border = if (tokens.showHairlineBorder && tokens.borderWidth > 0.dp) {
                    BorderStroke(tokens.borderWidth, MaterialTheme.colorScheme.error.copy(alpha = 0.25f))
                } else null
            ) {
                BrowserSheetActionRow(
                    icon = Icons.Rounded.Cookie,
                    title = stringResource(R.string.mini_browser_menu_clear_site_cookies),
                    tint = MaterialTheme.colorScheme.error,
                    testTag = "mini_browser_action_clear_cookies",
                    onClick = {
                        onDismiss()
                        onClearSiteCookies()
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MiniBrowserPaginationChoiceSheet(
    detectedCount: Int,
    onThisPageOnly: () -> Unit,
    onFullGallery: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalStyleTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = tokens.sheetCorner, topEnd = tokens.sheetCorner),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                Text(
                    text = stringResource(R.string.mini_browser_grab_choice_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.mini_browser_grab_choice_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                onClick = {
                    onDismiss()
                    onThisPageOnly()
                },
                shape = RoundedCornerShape(tokens.cardCorner),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = if (tokens.showHairlineBorder && tokens.borderWidth > 0.dp) {
                    BorderStroke(tokens.borderWidth, MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.borderAlpha))
                } else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("mini_browser_grab_this_page_btn")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Image,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (detectedCount > 0) {
                                "${stringResource(R.string.mini_browser_grab_this_page)} ($detectedCount)"
                            } else {
                                stringResource(R.string.mini_browser_grab_this_page)
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = stringResource(R.string.mini_browser_grab_this_page_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Surface(
                onClick = {
                    onDismiss()
                    onFullGallery()
                },
                shape = RoundedCornerShape(tokens.cardCorner),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("mini_browser_grab_full_gallery_btn")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.AutoAwesomeMotion,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.mini_browser_grab_full_gallery),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = stringResource(R.string.mini_browser_grab_full_gallery_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MiniBrowserImageContextSheet(
    target: MiniBrowserHitTarget,
    referer: String,
    isPrivateMode: Boolean = false,
    onSaveImage: () -> Unit,
    onPreviewImage: () -> Unit,
    onCopyImageUrl: () -> Unit,
    onOpenLink: ((String) -> Unit)?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalStyleTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = tokens.sheetCorner, topEnd = tokens.sheetCorner),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(target.imageUrl)
                        .diskCachePolicy(if (isPrivateMode) CachePolicy.DISABLED else CachePolicy.ENABLED)
                        .apply {
                            if (referer.isNotBlank()) addHeader("Referer", referer)
                        }
                        .crossfade(true)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayDomainOf(target.imageUrl),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = target.imageUrl,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(tokens.cardCorner),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = if (tokens.showHairlineBorder && tokens.borderWidth > 0.dp) {
                    BorderStroke(tokens.borderWidth, MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.borderAlpha))
                } else null
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    BrowserSheetActionRow(
                        icon = Icons.Rounded.Download,
                        title = stringResource(R.string.mini_browser_img_save),
                        testTag = "mini_browser_ctx_save",
                        onClick = {
                            onDismiss()
                            onSaveImage()
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    BrowserSheetActionRow(
                        icon = Icons.Rounded.Fullscreen,
                        title = stringResource(R.string.mini_browser_img_preview),
                        testTag = "mini_browser_ctx_preview",
                        onClick = {
                            onDismiss()
                            onPreviewImage()
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    BrowserSheetActionRow(
                        icon = Icons.Rounded.ContentCopy,
                        title = stringResource(R.string.mini_browser_img_copy_url),
                        testTag = "mini_browser_ctx_copy",
                        onClick = {
                            onDismiss()
                            onCopyImageUrl()
                        }
                    )
                    if (!target.linkUrl.isNullOrBlank() && onOpenLink != null) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        BrowserSheetActionRow(
                            icon = Icons.Rounded.Link,
                            title = stringResource(R.string.mini_browser_img_open_link),
                            testTag = "mini_browser_ctx_open_link",
                            onClick = {
                                val link = target.linkUrl
                                onDismiss()
                                onOpenLink(link)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun MiniBrowserImagePreviewOverlay(
    imageUrl: String,
    referer: String,
    isPrivateMode: Boolean = false,
    onSaveImage: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var dismissDragY by remember { mutableFloatStateOf(0f) }

    val backdropAlpha = (1f - (abs(dismissDragY) / 700f)).coerceIn(0.35f, 1f)
    val dragScale = (1f - (abs(dismissDragY) / 1400f)).coerceIn(0.78f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = backdropAlpha))
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.2f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.4f
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, 5f)
                    scale = newScale
                    if (newScale > 1.05f) dismissDragY = 0f
                    offset = if (newScale > 1.01f) {
                        offset + pan
                    } else {
                        Offset.Zero
                    }
                }
            }
            .pointerInput(scale) {
                if (scale <= 1.05f) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (abs(dismissDragY) > 180f) {
                                onClose()
                            } else {
                                dismissDragY = 0f
                            }
                        },
                        onDragCancel = { dismissDragY = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            dismissDragY += dragAmount
                        }
                    )
                }
            }
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(imageUrl)
                .diskCachePolicy(if (isPrivateMode) CachePolicy.DISABLED else CachePolicy.ENABLED)
                .apply {
                    if (referer.isNotBlank()) addHeader("Referer", referer)
                }
                .crossfade(true)
                .build(),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale * dragScale
                    scaleY = scale * dragScale
                    translationX = offset.x
                    translationY = offset.y + dismissDragY
                }
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.55f)
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("mini_browser_preview_close")
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.content_desc_close),
                        tint = Color.White
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.55f)
            ) {
                IconButton(
                    onClick = onSaveImage,
                    modifier = Modifier.testTag("mini_browser_preview_save")
                ) {
                    Icon(
                        Icons.Rounded.Download,
                        contentDescription = stringResource(R.string.mini_browser_img_save),
                        tint = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun BrowserSheetToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = { onToggle() }
        )
    }
}

@Composable
private fun BrowserSheetActionRow(
    icon: ImageVector,
    title: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}
