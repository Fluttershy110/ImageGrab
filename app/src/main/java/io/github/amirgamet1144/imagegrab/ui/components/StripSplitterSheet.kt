package io.github.amirgamet1144.imagegrab.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import io.github.amirgamet1144.imagegrab.R
import io.github.amirgamet1144.imagegrab.data.extraction.SpriteCropHelper
import io.github.amirgamet1144.imagegrab.domain.model.ExtractedImage
import io.github.amirgamet1144.imagegrab.ui.theme.LocalStyleTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StripSplitterSheet(
    image: ExtractedImage,
    onApplySplit: (columns: Int, rows: Int, hInsetPct: Int, vInsetPct: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalStyleTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var naturalW by remember(image.id) { mutableIntStateOf(image.width ?: 0) }
    var naturalH by remember(image.id) { mutableIntStateOf(image.height ?: 0) }
    var autoApplied by remember(image.id) { mutableStateOf(false) }

    val initialGrid = remember(image.id) {
        if (naturalW > 0 && naturalH > 0) SpriteCropHelper.suggestGrid(naturalW, naturalH) else 4 to 1
    }
    var columns by remember(image.id) { mutableIntStateOf(initialGrid.first) }
    var rows by remember(image.id) { mutableIntStateOf(initialGrid.second) }
    var hInsetPct by remember(image.id) { mutableIntStateOf(0) }
    var vInsetPct by remember(image.id) { mutableIntStateOf(0) }

    val totalTiles = columns * rows
    val aspectRatio = remember(naturalW, naturalH) {
        if (naturalW > 0 && naturalH > 0) {
            (naturalW.toFloat() / naturalH.toFloat()).coerceIn(0.6f, 6.5f)
        } else 2.6f
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = tokens.sheetCorner, topEnd = tokens.sheetCorner),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.splitter_sheet_title),
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = stringResource(R.string.splitter_sheet_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                AssistChip(
                    onClick = {
                        val (c, r) = SpriteCropHelper.suggestGrid(naturalW, naturalH)
                        columns = c
                        rows = r
                        hInsetPct = 0
                        vInsetPct = 0
                    },
                    label = { Text(stringResource(R.string.splitter_auto_detect)) },
                    leadingIcon = {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                )
            }

            // Live preview box with drawn cut grid overlay
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(RoundedCornerShape(tokens.imageCardCorner))
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                val currentPrefs = io.github.amirgamet1144.imagegrab.data.network.HttpClientProvider.currentPrefs
                val previewModel = remember(image.url, image.referer, currentPrefs.privateScanEnabled) {
                    val isPrivate = currentPrefs.privateScanEnabled
                    ImageRequest.Builder(context)
                        .data(image.url)
                        .addHeader("User-Agent", io.github.amirgamet1144.imagegrab.data.network.HttpClientProvider.resolveUserAgentForUrl(image.url))
                        .apply {
                            if (currentPrefs.sendRefererHeader && !image.referer.isNullOrBlank()) {
                                addHeader("Referer", image.referer)
                            }
                            if (isPrivate) {
                                diskCachePolicy(coil.request.CachePolicy.DISABLED)
                                networkCachePolicy(coil.request.CachePolicy.ENABLED)
                            }
                        }
                        .size(coil.size.Size.ORIGINAL)
                        .crossfade(true)
                        .build()
                }
                val accent = MaterialTheme.colorScheme.primary
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(aspectRatio, matchHeightConstraintsFirst = aspectRatio < 1.2f)
                        .padding(4.dp)
                ) {
                    AsyncImage(
                        model = previewModel,
                        contentDescription = image.filename,
                        contentScale = ContentScale.FillBounds,
                        onSuccess = { state ->
                            val dw = state.result.drawable.intrinsicWidth
                            val dh = state.result.drawable.intrinsicHeight
                            if (dw > 0 && dh > 0) {
                                naturalW = dw
                                naturalH = dh
                                if (!autoApplied) {
                                    autoApplied = true
                                    val (c, r) = SpriteCropHelper.suggestGrid(dw, dh)
                                    columns = c
                                    rows = r
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val hi = (hInsetPct / 100f) * size.width
                        val vi = (vInsetPct / 100f) * size.height
                        val usableW = (size.width - hi * 2f).coerceAtLeast(1f)
                        val usableH = (size.height - vi * 2f).coerceAtLeast(1f)

                        // Dim cropped outer margin if present
                        if (hi > 0.5f) {
                            drawRect(Color.Black.copy(alpha = 0.55f), Offset.Zero, Size(hi, size.height))
                            drawRect(Color.Black.copy(alpha = 0.55f), Offset(size.width - hi, 0f), Size(hi, size.height))
                        }
                        if (vi > 0.5f) {
                            drawRect(Color.Black.copy(alpha = 0.55f), Offset(hi, 0f), Size(usableW, vi))
                            drawRect(Color.Black.copy(alpha = 0.55f), Offset(hi, size.height - vi), Size(usableW, vi))
                        }

                        // Outer frame
                        drawRect(
                            color = accent,
                            topLeft = Offset(hi, vi),
                            size = Size(usableW, usableH),
                            style = Stroke(width = 2.5f)
                        )

                        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                        // Column dividers
                        for (c in 1 until columns) {
                            val x = hi + (usableW * c / columns)
                            drawLine(
                                color = Color.White,
                                start = Offset(x, vi),
                                end = Offset(x, vi + usableH),
                                strokeWidth = 2f,
                                pathEffect = dash
                            )
                        }
                        // Row dividers
                        for (r in 1 until rows) {
                            val y = vi + (usableH * r / rows)
                            drawLine(
                                color = Color.White,
                                start = Offset(hi, y),
                                end = Offset(hi + usableW, y),
                                strokeWidth = 2f,
                                pathEffect = dash
                            )
                        }
                    }
                }
            }

            if (naturalW > 0 && naturalH > 0) {
                Text(
                    text = "${naturalW}×${naturalH}px  →  ${((naturalW * (1f - hInsetPct / 50f)) / columns).toInt().coerceAtLeast(1)}×${((naturalH * (1f - vInsetPct / 50f)) / rows).toInt().coerceAtLeast(1)}px",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            SettingSliderRow(
                label = stringResource(R.string.splitter_columns_label, columns),
                value = columns.toFloat(),
                valueRange = 1f..25f,
                steps = 23,
                onValueChange = { columns = it.toInt().coerceIn(1, 25) }
            )

            SettingSliderRow(
                label = stringResource(R.string.splitter_rows_label, rows),
                value = rows.toFloat(),
                valueRange = 1f..10f,
                steps = 8,
                onValueChange = { rows = it.toInt().coerceIn(1, 10) }
            )

            SettingSliderRow(
                label = stringResource(R.string.splitter_margin_h_label, hInsetPct),
                value = hInsetPct.toFloat(),
                valueRange = 0f..15f,
                onValueChange = { hInsetPct = it.toInt().coerceIn(0, 15) }
            )

            SettingSliderRow(
                label = stringResource(R.string.splitter_margin_v_label, vInsetPct),
                value = vInsetPct.toFloat(),
                valueRange = 0f..15f,
                onValueChange = { vInsetPct = it.toInt().coerceIn(0, 15) }
            )

            Spacer(Modifier.height(4.dp))
            Button(
                onClick = { onApplySplit(columns, rows, hInsetPct, vInsetPct) },
                enabled = totalTiles >= 2,
                shape = RoundedCornerShape(tokens.buttonCorner),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("apply_strip_split_button")
            ) {
                Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.splitter_apply_btn, totalTiles),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
