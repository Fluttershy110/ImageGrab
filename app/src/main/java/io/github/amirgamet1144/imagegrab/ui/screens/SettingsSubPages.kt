package io.github.amirgamet1144.imagegrab.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import io.github.amirgamet1144.imagegrab.BuildConfig
import io.github.amirgamet1144.imagegrab.ImageGrabApp
import io.github.amirgamet1144.imagegrab.R
import io.github.amirgamet1144.imagegrab.data.network.HttpClientProvider
import io.github.amirgamet1144.imagegrab.data.update.GitHubReleaseInfo
import io.github.amirgamet1144.imagegrab.data.update.GitHubUpdater
import io.github.amirgamet1144.imagegrab.data.update.UpdateCheckResult
import io.github.amirgamet1144.imagegrab.domain.model.AppLanguage
import io.github.amirgamet1144.imagegrab.domain.model.AppPreferences
import io.github.amirgamet1144.imagegrab.domain.model.ColorPaletteSeed
import io.github.amirgamet1144.imagegrab.domain.model.ThemeMode
import io.github.amirgamet1144.imagegrab.domain.model.VisualStyle
import io.github.amirgamet1144.imagegrab.ui.MainGrabViewModel
import io.github.amirgamet1144.imagegrab.ui.components.CustomThemeStudioSection
import io.github.amirgamet1144.imagegrab.ui.components.SegmentedTabItem
import io.github.amirgamet1144.imagegrab.ui.components.SettingToggleRow
import io.github.amirgamet1144.imagegrab.ui.components.StyledCard
import io.github.amirgamet1144.imagegrab.ui.components.TonalSegmentedTabs
import io.github.amirgamet1144.imagegrab.ui.theme.CuratedPalettePreviews
import io.github.amirgamet1144.imagegrab.ui.theme.LocalStyleTokens
import io.github.amirgamet1144.imagegrab.ui.theme.PalettePreviewColors
import io.github.amirgamet1144.imagegrab.util.DiagnosticLogger
import io.github.amirgamet1144.imagegrab.util.LogExportFormat
import io.github.amirgamet1144.imagegrab.util.LogExportHelper
import io.github.amirgamet1144.imagegrab.util.LogFilter
import io.github.amirgamet1144.imagegrab.util.LogLevel
import io.github.amirgamet1144.imagegrab.util.StructuredLogEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun LookAndFeelSubPage(
    preferences: AppPreferences,
    viewModel: MainGrabViewModel
) {
    val tokens = LocalStyleTokens.current
    val dynamicSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    var showThemeModeDialog by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Live Layout Preview Card (visibly reflects card, button & bottom bar structure for each mode)
        StyledCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.look_preview_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = when (preferences.visualStyle) {
                            VisualStyle.IOS_GLASS -> stringResource(R.string.style_ios_glass)
                            VisualStyle.ULTRA_MINIMALIST -> stringResource(R.string.style_ultra_minimal)
                            VisualStyle.CLASSIC -> stringResource(R.string.style_classic)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Mini phone frame showing actual structural layout + live custom theme tweaks
                val previewCorner = if (preferences.customTheme.enabled && preferences.customTheme.cornerRadiusOverrideDp != null) {
                    tokens.cardCorner
                } else when (preferences.visualStyle) {
                    VisualStyle.IOS_GLASS -> 22.dp
                    VisualStyle.ULTRA_MINIMALIST -> 10.dp
                    VisualStyle.CLASSIC -> 18.dp
                }
                val previewButtonCorner = if (preferences.customTheme.enabled && preferences.customTheme.cornerRadiusOverrideDp != null) {
                    tokens.buttonCorner
                } else when (preferences.visualStyle) {
                    VisualStyle.IOS_GLASS -> 999.dp
                    VisualStyle.ULTRA_MINIMALIST -> 6.dp
                    VisualStyle.CLASSIC -> 999.dp
                }
                val previewBorder = if (tokens.showHairlineBorder) {
                    BorderStroke(
                        tokens.borderWidth.coerceAtLeast(0.6.dp),
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.borderAlpha.coerceIn(0.35f, 0.9f))
                    )
                } else null
                Surface(
                    shape = RoundedCornerShape(previewCorner),
                    color = MaterialTheme.colorScheme.background,
                    border = previewBorder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("live_layout_preview_frame")
                ) {
                    AnimatedContent(
                        targetState = preferences.visualStyle,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                        label = "live_layout_preview_anim"
                    ) { previewStyle ->
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            when (previewStyle) {
                                VisualStyle.IOS_GLASS -> {
                                    // Top Dynamic Island mini pill (hairline border keeps visibility in OLED black)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = if (tokens.isDark && tokens.oledTrueBlack) Color(0xFF121314) else Color(0xFF121C20),
                                            border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.22f))
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(6.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (tokens.isDark) MaterialTheme.colorScheme.primary
                                                            else MaterialTheme.colorScheme.inversePrimary
                                                        )
                                                )
                                                Text(
                                                    text = "24 / 80",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White
                                                )
                                            }
                                        }
                                    }

                                    // Frosted URL capsule card + CTA
                                    Surface(
                                        shape = RoundedCornerShape((previewCorner - 4.dp).coerceAtLeast(6.dp)),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = tokens.glassSurfaceAlpha),
                                        border = if (tokens.showHairlineBorder) {
                                            BorderStroke(
                                                tokens.borderWidth,
                                                if (tokens.isDark) Color.White.copy(alpha = (tokens.borderAlpha * 0.4f).coerceAtMost(0.65f))
                                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.borderAlpha)
                                            )
                                        } else null,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(26.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f))
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(previewButtonCorner),
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(width = 48.dp, height = 26.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Download,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onPrimary,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Compact Scan mode: Smart Auto › pill
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f),
                                        border = BorderStroke(
                                            0.75.dp,
                                            if (tokens.isDark) Color.White.copy(alpha = 0.12f)
                                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = stringResource(R.string.scan_mode_pill_label, stringResource(R.string.scan_preset_smart_auto)),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }

                                    // Detached floating capsule bottom nav bar
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = if (tokens.isDark) {
                                                if (tokens.oledTrueBlack) Color(0xF2101112) else Color(0xEE151E22)
                                            } else Color(0xF2FFFFFF),
                                            border = BorderStroke(
                                                0.75.dp,
                                                if (tokens.isDark) Color.White.copy(alpha = 0.16f)
                                                else Color.Black.copy(alpha = 0.09f)
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 6.dp, vertical = 5.dp),
                                                horizontalArrangement = Arrangement.SpaceEvenly,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = MaterialTheme.colorScheme.primaryContainer
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.ImageSearch,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp).size(15.dp)
                                                    )
                                                }
                                                Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                                                Icon(Icons.Rounded.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                                            }
                                        }
                                    }
                                }

                                VisualStyle.ULTRA_MINIMALIST -> {
                                    Spacer(Modifier.height(4.dp))
                                    // Stripped flat URL input & crisp rectangular button (no outer card)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(28.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .border(0.6.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(previewButtonCorner),
                                            color = MaterialTheme.colorScheme.onBackground,
                                            modifier = Modifier.size(width = 44.dp, height = 28.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Download,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.background,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                    HorizontalDivider(
                                        thickness = 0.6.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                        modifier = Modifier.padding(horizontal = 12.dp)
                                    )
                                    // Borderless distraction-free gallery strip preview
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        repeat(3) {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(34.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Image,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                    // Flat hairline bottom bar with active dot
                                    Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                                        HorizontalDivider(thickness = 0.6.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 9.dp),
                                            horizontalArrangement = Arrangement.SpaceEvenly,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Icon(Icons.Rounded.ImageSearch, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(15.dp))
                                                Box(Modifier.size(width = 12.dp, height = 2.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                                            }
                                            Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f), modifier = Modifier.size(15.dp))
                                            Icon(Icons.Rounded.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f), modifier = Modifier.size(15.dp))
                                        }
                                    }
                                }

                                VisualStyle.CLASSIC -> {
                                    Spacer(Modifier.height(4.dp))
                                    // Rounded M3 card with header + progress
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.look_preview_title),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Surface(
                                                    shape = CircleShape,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(22.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Download,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onPrimary,
                                                            modifier = Modifier.size(12.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            // 3 inline extraction switch rows preview (Classic signature layout)
                                            repeat(3) { idx ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth(if (idx == 0) 0.56f else if (idx == 1) 0.48f else 0.42f)
                                                            .height(6.dp)
                                                            .clip(CircleShape)
                                                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f))
                                                    )
                                                    Box(
                                                        modifier = Modifier
                                                            .size(width = 22.dp, height = 12.dp)
                                                            .clip(CircleShape)
                                                            .background(
                                                                if (idx < 2) MaterialTheme.colorScheme.primary
                                                                else MaterialTheme.colorScheme.outlineVariant
                                                            )
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    // Docked full-width M3 NavigationBar
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceEvenly,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.secondaryContainer
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ImageSearch,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp).size(15.dp)
                                                )
                                            }
                                            Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                                            Icon(Icons.Rounded.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Visual Layout Mode selector card
        StyledCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.visual_style_label),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                TonalSegmentedTabs(
                    items = listOf(
                        SegmentedTabItem(stringResource(R.string.style_ios_glass)),
                        SegmentedTabItem(stringResource(R.string.style_ultra_minimal)),
                        SegmentedTabItem(stringResource(R.string.style_classic))
                    ),
                    selectedIndex = VisualStyle.entries.indexOf(preferences.visualStyle).coerceAtLeast(0),
                    onSelect = { idx ->
                        viewModel.setVisualStyle(VisualStyle.entries.getOrElse(idx) { VisualStyle.IOS_GLASS })
                    },
                    modifier = Modifier.testTag("visual_style_selector")
                )
                Text(
                    text = when (preferences.visualStyle) {
                        VisualStyle.IOS_GLASS -> stringResource(R.string.style_ios_glass_desc)
                        VisualStyle.ULTRA_MINIMALIST -> stringResource(R.string.style_ultra_minimal_desc)
                        VisualStyle.CLASSIC -> stringResource(R.string.style_classic_desc)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Swipeable 4-segment circular Color Palette Swatches pager
        StyledCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.palette_picker_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                if (dynamicSupported) {
                    SettingToggleRow(
                        title = stringResource(R.string.dynamic_color_label),
                        subtitle = stringResource(R.string.dynamic_color_hint),
                        checked = preferences.dynamicColor,
                        onCheckedChange = viewModel::setDynamicColor
                    )
                }

                val pages = remember { CuratedPalettePreviews.chunked(4) }
                val safePageCount = pages.size.coerceAtLeast(1)
                val initialPage = CuratedPalettePreviews
                    .indexOfFirst { it.seed == preferences.colorPalette }
                    .let { if (it >= 0) (it / 4).coerceIn(0, safePageCount - 1) else 0 }
                val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { safePageCount })

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxWidth()
                ) { pageIndex ->
                    val chunk = pages.getOrElse(pageIndex) { emptyList() }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        chunk.forEach { preview ->
                            val isSelected = !preferences.dynamicColor && preferences.colorPalette == preview.seed
                            val scale by animateFloatAsState(
                                targetValue = if (isSelected) 1.08f else 1f,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "swatchScale"
                            )
                            PaletteSwatchCircle(
                                preview = preview,
                                selected = isSelected,
                                enabled = !preferences.dynamicColor || !dynamicSupported,
                                onClick = {
                                    if (preferences.dynamicColor && dynamicSupported) {
                                        viewModel.setDynamicColor(false)
                                    }
                                    viewModel.setColorPalette(preview.seed)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .scale(scale)
                            )
                        }
                    }
                }

                // Dot pagination indicator
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(safePageCount) { idx ->
                        val active = pagerState.currentPage == idx
                        val dotColor by animateColorAsState(
                            targetValue = if (active) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant,
                            label = "pagerDotColor"
                        )
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .size(if (active) 10.dp else 7.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                }
            }
        }

        // Custom Theme Studio (expandable)
        val themeContext = LocalContext.current
        val resetToast = stringResource(R.string.custom_theme_reset_toast)
        CustomThemeStudioSection(
            customTheme = preferences.customTheme,
            onUpdate = viewModel::setCustomTheme,
            onResetAll = {
                viewModel.resetCustomTheme()
                Toast.makeText(themeContext, resetToast, Toast.LENGTH_SHORT).show()
            }
        )

        // Split-row Dark Theme Control + Independent OLED True Black toggle
        val isDarkActive = preferences.themeMode == ThemeMode.DARK
        StyledCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { showThemeModeDialog = true }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DarkMode,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.dark_theme_split_title),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = when (preferences.themeMode) {
                                    ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
                                    ThemeMode.DARK -> stringResource(R.string.theme_dark)
                                    ThemeMode.LIGHT -> stringResource(R.string.theme_light)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    VerticalDivider(
                        modifier = Modifier.height(34.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Switch(
                            checked = isDarkActive,
                            onCheckedChange = { checked ->
                                viewModel.setThemeMode(if (checked) ThemeMode.DARK else ThemeMode.LIGHT)
                            },
                            modifier = Modifier.testTag("dark_theme_split_switch")
                        )
                    }
                }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Box(
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("oled_true_black_toggle")
                ) {
                    SettingToggleRow(
                        title = stringResource(R.string.oled_true_black_title),
                        subtitle = stringResource(R.string.oled_true_black_desc),
                        checked = preferences.oledTrueBlack,
                        onCheckedChange = viewModel::setOledTrueBlack
                    )
                }
            }
        }

        // Privacy-First Private Scan (Incognito) toggle card
        StyledCard(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("settings_private_scan_toggle")
            ) {
                SettingToggleRow(
                    title = stringResource(R.string.privacy_scan_title),
                    subtitle = stringResource(R.string.privacy_scan_desc),
                    checked = preferences.privateScanEnabled,
                    onCheckedChange = viewModel::setPrivateScanEnabled
                )
            }
        }

        // Language picker
        StyledCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.language_label),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                TonalSegmentedTabs(
                    items = listOf(
                        SegmentedTabItem(stringResource(R.string.lang_persian)),
                        SegmentedTabItem(stringResource(R.string.lang_english))
                    ),
                    selectedIndex = AppLanguage.entries.indexOf(preferences.language).coerceAtLeast(0),
                    onSelect = { idx ->
                        viewModel.setLanguage(AppLanguage.entries.getOrElse(idx) { AppLanguage.PERSIAN })
                    }
                )
            }
        }
    }

    if (showThemeModeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeModeDialog = false },
            title = { Text(stringResource(R.string.theme_mode_label)) },
            text = {
                Column {
                    listOf(
                        ThemeMode.SYSTEM to R.string.theme_system,
                        ThemeMode.LIGHT to R.string.theme_light,
                        ThemeMode.DARK to R.string.theme_dark
                    ).forEach { (mode, labelRes) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setThemeMode(mode)
                                    showThemeModeDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = preferences.themeMode == mode,
                                onClick = {
                                    viewModel.setThemeMode(mode)
                                    showThemeModeDialog = false
                                }
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(labelRes))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeModeDialog = false }) {
                    Text(stringResource(R.string.btn_done))
                }
            }
        )
    }
}

@Composable
private fun PaletteSwatchCircle(
    preview: PalettePreviewColors,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val labelRes = when (preview.seed) {
        ColorPaletteSeed.TEAL -> R.string.palette_teal
        ColorPaletteSeed.OCEAN -> R.string.palette_ocean
        ColorPaletteSeed.INDIGO -> R.string.palette_indigo
        ColorPaletteSeed.FOREST -> R.string.palette_forest
        ColorPaletteSeed.ROSE -> R.string.palette_rose
        ColorPaletteSeed.CRIMSON -> R.string.palette_crimson
        ColorPaletteSeed.CORAL -> R.string.palette_coral
        ColorPaletteSeed.AMBER -> R.string.palette_amber
        ColorPaletteSeed.GOLD -> R.string.palette_gold
        ColorPaletteSeed.EMERALD -> R.string.palette_emerald
        ColorPaletteSeed.SAGE -> R.string.palette_sage
        ColorPaletteSeed.MINT -> R.string.palette_mint
        ColorPaletteSeed.CYAN -> R.string.palette_cyan
        ColorPaletteSeed.VIOLET -> R.string.palette_violet
        ColorPaletteSeed.LAVENDER -> R.string.palette_lavender
        ColorPaletteSeed.SLATE -> R.string.palette_slate
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .then(
                    if (selected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                    else Modifier
                )
                .padding(4.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(44.dp)) {
                val diameter = size.minDimension
                val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                val arcSize = Size(diameter, diameter)
                val alpha = if (enabled) 1f else 0.55f
                drawArc(preview.primary.copy(alpha = alpha), -90f, 90f, true, topLeft, arcSize)
                drawArc(preview.secondary.copy(alpha = alpha), 0f, 90f, true, topLeft, arcSize)
                drawArc(preview.tertiary.copy(alpha = alpha), 90f, 90f, true, topLeft, arcSize)
                drawArc(preview.container.copy(alpha = alpha), 180f, 90f, true, topLeft, arcSize)
            }
            if (selected) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun CookiesManagerSubPage() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val tokens = LocalStyleTokens.current
    var cookiesMap by remember { mutableStateOf(HttpClientProvider.getCookiesByDomain()) }
    var importDomain by remember { mutableStateOf("") }
    var importValue by remember { mutableStateOf("") }

    val importNetscapeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val raw = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        }.getOrNull().orEmpty()
        val result = HttpClientProvider.importNetscapeCookies(raw)
        if (result.entries.isNotEmpty()) {
            cookiesMap = HttpClientProvider.getCookiesByDomain()
            Toast.makeText(
                context,
                context.getString(R.string.cookies_netscape_imported_toast, result.entries.size, result.domainsCount),
                Toast.LENGTH_SHORT
            ).show()
        } else {
            Toast.makeText(context, context.getString(R.string.cookies_import_error_toast), Toast.LENGTH_SHORT).show()
        }
    }

    val exportNetscapeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val content = HttpClientProvider.exportNetscapeCookies()
        val ok = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.flush()
            } != null
        }.getOrDefault(false)
        Toast.makeText(
            context,
            context.getString(if (ok) R.string.cookies_netscape_exported_toast else R.string.cookies_export_failed_toast),
            Toast.LENGTH_SHORT
        ).show()
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StyledCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.cookies_import_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = importDomain,
                    onValueChange = { importDomain = it },
                    label = { Text(stringResource(R.string.cookies_domain_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(tokens.inputCorner),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = importValue,
                    onValueChange = { importValue = it },
                    label = { Text(stringResource(R.string.cookies_header_or_netscape_hint)) },
                    minLines = 2,
                    maxLines = 5,
                    shape = RoundedCornerShape(tokens.inputCorner),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cookies_import_input")
                )
                val looksNetscape = remember(importValue) {
                    io.github.amirgamet1144.imagegrab.data.network.NetscapeCookieHelper.looksLikeNetscapeFormat(importValue)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { importNetscapeLauncher.launch(arrayOf("text/plain", "*/*")) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cookies_import_file_btn")
                    ) {
                        Text(stringResource(R.string.cookies_import_file_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { exportNetscapeLauncher.launch("cookies.txt") },
                        enabled = cookiesMap.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cookies_export_file_btn")
                    ) {
                        Text(stringResource(R.string.cookies_export_file_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row {
                        TextButton(
                            onClick = {
                                HttpClientProvider.clearCookies()
                                cookiesMap = HttpClientProvider.getCookiesByDomain()
                                Toast.makeText(context, context.getString(R.string.cookies_cleared_all_toast), Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Text(stringResource(R.string.cookies_clear_all))
                        }
                        if (cookiesMap.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(HttpClientProvider.exportNetscapeCookies()))
                                    Toast.makeText(context, context.getString(R.string.cookies_netscape_copied_toast), Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Text(stringResource(R.string.cookies_copy_netscape_btn))
                            }
                        }
                    }
                    Button(
                        onClick = {
                            if (looksNetscape) {
                                val res = HttpClientProvider.importNetscapeCookies(importValue)
                                if (res.entries.isNotEmpty()) {
                                    importDomain = ""
                                    importValue = ""
                                    cookiesMap = HttpClientProvider.getCookiesByDomain()
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.cookies_netscape_imported_toast, res.entries.size, res.domainsCount),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    Toast.makeText(context, context.getString(R.string.cookies_import_error_toast), Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                val ok = HttpClientProvider.importCookieHeaderForDomain(importDomain, importValue)
                                if (ok) {
                                    importDomain = ""
                                    importValue = ""
                                    cookiesMap = HttpClientProvider.getCookiesByDomain()
                                    Toast.makeText(context, context.getString(R.string.cookies_imported_toast), Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, context.getString(R.string.cookies_import_error_toast), Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        enabled = importValue.isNotBlank() && (looksNetscape || importDomain.isNotBlank())
                    ) {
                        Text(stringResource(R.string.cookies_import_btn))
                    }
                }
            }
        }

        if (cookiesMap.isEmpty()) {
            StyledCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cookie,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = stringResource(R.string.cookies_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            cookiesMap.forEach { (domain, header) ->
                StyledCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = domain, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = header,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = {
                            clipboard.setText(AnnotatedString(header))
                            Toast.makeText(context, context.getString(R.string.toast_url_copied), Toast.LENGTH_SHORT).show()
                        }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = stringResource(R.string.btn_copy_log), modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = {
                            HttpClientProvider.clearCookiesForDomain(domain)
                            cookiesMap = HttpClientProvider.getCookiesByDomain()
                        }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.content_desc_delete), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalCoilApi::class, ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TroubleshootingSubPage(
    preferences: AppPreferences,
    viewModel: MainGrabViewModel
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    val logVersion by DiagnosticLogger.versionFlow.collectAsStateWithLifecycle()
    var selectedFilter by remember { mutableStateOf(LogFilter.ALL) }
    var showFullLogSheet by remember { mutableStateOf(false) }
    val filteredEntries = remember(logVersion, selectedFilter) {
        DiagnosticLogger.getEntries(selectedFilter)
    }
    val totalLogCount = remember(logVersion) { DiagnosticLogger.totalCount() }
    val previewText = remember(filteredEntries) {
        filteredEntries.takeLast(8).joinToString("\n") { e ->
            "[${e.timestamp}] [${e.level}] [${e.category}] ${e.message}"
        }
    }
    var crashLog by remember {
        mutableStateOf(LogExportHelper.scrubSensitiveData(ImageGrabApp.readLastCrashLog(context)))
    }
    var pendingExport by remember { mutableStateOf<Pair<LogExportFormat, List<StructuredLogEntry>>?>(null) }

    fun savePendingExport(uri: Uri?) {
        val request = pendingExport
        pendingExport = null
        if (uri == null || request == null) return
        val (format, entries) = request
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                val formatted = LogExportHelper.formatLogs(entries, format)
                LogExportHelper.writeToUri(context, uri, formatted)
            }
            val msgRes = if (ok) R.string.troubleshoot_log_exported_toast else R.string.troubleshoot_log_export_failed_toast
            Toast.makeText(context, context.getString(msgRes), Toast.LENGTH_SHORT).show()
        }
    }

    val exportTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(LogExportFormat.TXT.mimeType)
    ) { savePendingExport(it) }
    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(LogExportFormat.JSON.mimeType)
    ) { savePendingExport(it) }
    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(LogExportFormat.CSV.mimeType)
    ) { savePendingExport(it) }

    fun launchExport(logType: String, format: LogExportFormat, entries: List<StructuredLogEntry>) {
        if (entries.isEmpty()) return
        pendingExport = format to entries
        val fileName = LogExportHelper.defaultFileName(logType, format)
        runCatching {
            when (format) {
                LogExportFormat.TXT -> exportTxtLauncher.launch(fileName)
                LogExportFormat.JSON -> exportJsonLauncher.launch(fileName)
                LogExportFormat.CSV -> exportCsvLauncher.launch(fileName)
            }
        }.onFailure {
            pendingExport = null
            Toast.makeText(context, context.getString(R.string.troubleshoot_log_export_failed_toast), Toast.LENGTH_SHORT).show()
        }
    }

    fun shareSanitizedText(text: String) {
        val scrubbed = LogExportHelper.scrubSensitiveData(text)
        if (scrubbed.isBlank()) return
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, scrubbed)
        }
        runCatching {
            context.startActivity(Intent.createChooser(shareIntent, null))
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StyledCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.troubleshoot_self_test_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.troubleshoot_self_test_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = {
                        testing = true
                        scope.launch {
                            val resultText = withContext(Dispatchers.IO) {
                                val netOk = runCatching {
                                    val req = okhttp3.Request.Builder().url("https://api.github.com").head().build()
                                    HttpClientProvider.http1FallbackClientForTimeout(8).newCall(req).execute().use { it.code in 200..499 }
                                }.getOrDefault(false)
                                val cacheWritable = runCatching {
                                    val probe = File(context.cacheDir, "ig_probe.tmp")
                                    probe.writeText("ok")
                                    val exists = probe.exists()
                                    probe.delete()
                                    exists
                                }.getOrDefault(false)
                                if (netOk && cacheWritable) context.getString(R.string.troubleshoot_test_ok)
                                else context.getString(
                                    R.string.troubleshoot_test_issue,
                                    if (netOk) "OK" else "FAIL",
                                    if (cacheWritable) "OK" else "FAIL"
                                )
                            }
                            testResult = resultText
                            testing = false
                        }
                    },
                    enabled = !testing,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (testing) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.troubleshoot_run_test_btn))
                }
                testResult?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.imageLoader.memoryCache?.clear()
                            context.imageLoader.diskCache?.clear()
                        }
                        Toast.makeText(context, context.getString(R.string.troubleshoot_cache_cleared_toast), Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.troubleshoot_clear_cache_btn))
                }
                var showClearAllPrivacyDialog by remember { mutableStateOf(false) }
                FilledTonalButton(
                    onClick = { showClearAllPrivacyDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("troubleshoot_clear_all_privacy_btn")
                ) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.troubleshoot_clear_all_btn),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (showClearAllPrivacyDialog) {
                    AlertDialog(
                        onDismissRequest = { showClearAllPrivacyDialog = false },
                        title = { Text(stringResource(R.string.troubleshoot_clear_all_btn)) },
                        text = { Text(stringResource(R.string.troubleshoot_clear_all_confirm_desc)) },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    showClearAllPrivacyDialog = false
                                    viewModel.clearHistoryCacheAndCookies(context) {
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.troubleshoot_clear_all_done_toast),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            ) {
                                Text(
                                    text = stringResource(R.string.troubleshoot_clear_all_confirm_action),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showClearAllPrivacyDialog = false }) {
                                Text(stringResource(R.string.btn_cancel))
                            }
                        }
                    )
                }
            }
        }

        StyledCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("diagnostic_log_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.troubleshoot_log_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.troubleshoot_log_count_label, filteredEntries.size, totalLogCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(modifier = Modifier.testTag("verbose_debug_logging_toggle")) {
                    SettingToggleRow(
                        title = stringResource(R.string.troubleshoot_verbose_title),
                        subtitle = stringResource(R.string.troubleshoot_verbose_desc),
                        checked = preferences.verboseDebugLogging,
                        onCheckedChange = { viewModel.setVerboseDebugLogging(it) }
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                LogFilterBar(
                    selected = selectedFilter,
                    onSelect = { selectedFilter = it }
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val emptyText = if (totalLogCount == 0) {
                        stringResource(R.string.troubleshoot_log_empty)
                    } else {
                        stringResource(R.string.troubleshoot_log_filter_empty)
                    }
                    Text(
                        text = previewText.ifBlank { emptyText },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 8,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(12.dp)
                    )
                }
                OutlinedButton(
                    onClick = { showFullLogSheet = true },
                    enabled = totalLogCount > 0,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("diag_log_view_all_btn")
                ) {
                    Text(
                        text = stringResource(R.string.troubleshoot_view_all_logs, filteredEntries.size),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                LogActionButtonsRow(
                    enabled = totalLogCount > 0,
                    tagPrefix = "diag_log",
                    onCopy = {
                        val fresh = DiagnosticLogger.getFormattedText(LogFilter.ALL)
                        clipboard.setText(AnnotatedString(fresh))
                        Toast.makeText(context, context.getString(R.string.toast_log_copied), Toast.LENGTH_SHORT).show()
                    },
                    onClear = {
                        DiagnosticLogger.clear()
                        Toast.makeText(context, context.getString(R.string.troubleshoot_log_cleared_toast), Toast.LENGTH_SHORT).show()
                    },
                    onExport = { format ->
                        val entries = DiagnosticLogger.getEntries(LogFilter.ALL)
                        launchExport("diagnostic", format, entries)
                    },
                    onShare = {
                        val fresh = DiagnosticLogger.getFormattedText(LogFilter.ALL)
                        shareSanitizedText(fresh)
                    }
                )
            }
        }

        if (showFullLogSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showFullLogSheet = false },
                sheetState = sheetState,
                modifier = Modifier.testTag("full_log_viewer_sheet")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.85f)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.troubleshoot_full_log_sheet_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.troubleshoot_log_count_label, filteredEntries.size, totalLogCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LogFilterBar(
                        selected = selectedFilter,
                        onSelect = { selectedFilter = it }
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        if (filteredEntries.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(R.string.troubleshoot_log_filter_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(filteredEntries.asReversed()) { entry ->
                                    val levelColor = when (entry.level) {
                                        LogLevel.ERROR.name -> MaterialTheme.colorScheme.error
                                        LogLevel.WARN.name -> MaterialTheme.colorScheme.tertiary
                                        LogLevel.DEBUG.name -> MaterialTheme.colorScheme.onSurfaceVariant
                                        else -> MaterialTheme.colorScheme.primary
                                    }
                                    Text(
                                        text = "[${entry.timestamp}] [${entry.level}] [${entry.category}] ${entry.message}",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                            lineHeight = 15.sp
                                        ),
                                        color = levelColor
                                    )
                                }
                            }
                        }
                    }
                    LogActionButtonsRow(
                        enabled = totalLogCount > 0,
                        tagPrefix = "sheet_diag_log",
                        onCopy = {
                            val fresh = DiagnosticLogger.getFormattedText(LogFilter.ALL)
                            clipboard.setText(AnnotatedString(fresh))
                            Toast.makeText(context, context.getString(R.string.toast_log_copied), Toast.LENGTH_SHORT).show()
                        },
                        onClear = {
                            DiagnosticLogger.clear()
                            Toast.makeText(context, context.getString(R.string.troubleshoot_log_cleared_toast), Toast.LENGTH_SHORT).show()
                        },
                        onExport = { format ->
                            val entries = DiagnosticLogger.getEntries(LogFilter.ALL)
                            launchExport("diagnostic", format, entries)
                        },
                        onShare = {
                            val fresh = DiagnosticLogger.getFormattedText(LogFilter.ALL)
                            shareSanitizedText(fresh)
                        }
                    )
                }
            }
        }

        StyledCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("last_crash_log_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.troubleshoot_crash_log_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = crashLog.ifBlank { stringResource(R.string.troubleshoot_crash_log_empty) },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 10,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(12.dp)
                    )
                }
                LogActionButtonsRow(
                    enabled = crashLog.isNotBlank(),
                    tagPrefix = "crash_log",
                    onCopy = {
                        val fresh = LogExportHelper.scrubSensitiveData(ImageGrabApp.readLastCrashLog(context))
                        crashLog = fresh
                        clipboard.setText(AnnotatedString(fresh))
                        Toast.makeText(context, context.getString(R.string.toast_log_copied), Toast.LENGTH_SHORT).show()
                    },
                    onClear = {
                        ImageGrabApp.clearLastCrashLog(context)
                        crashLog = ""
                        Toast.makeText(context, context.getString(R.string.troubleshoot_crash_log_cleared_toast), Toast.LENGTH_SHORT).show()
                    },
                    onExport = { format ->
                        val fresh = LogExportHelper.scrubSensitiveData(ImageGrabApp.readLastCrashLog(context))
                        crashLog = fresh
                        val entries = LogExportHelper.parseRawLogEntries(fresh, defaultCategory = "CRASH")
                        launchExport("crash", format, entries)
                    },
                    onShare = {
                        val fresh = LogExportHelper.scrubSensitiveData(ImageGrabApp.readLastCrashLog(context))
                        crashLog = fresh
                        shareSanitizedText(fresh)
                    }
                )
            }
        }
    }
}

@Composable
private fun LogFilterBar(
    selected: LogFilter,
    onSelect: (LogFilter) -> Unit
) {
    val items = listOf(
        LogFilter.ALL to stringResource(R.string.troubleshoot_filter_all),
        LogFilter.ERRORS_WARNINGS to stringResource(R.string.troubleshoot_filter_errors),
        LogFilter.NETWORK to stringResource(R.string.troubleshoot_filter_network),
        LogFilter.DEEP_SCAN to stringResource(R.string.troubleshoot_filter_deep_scan),
        LogFilter.DOWNLOADS to stringResource(R.string.troubleshoot_filter_downloads)
    )
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(items) { (filter, label) ->
            FilterChip(
                selected = selected == filter,
                onClick = { onSelect(filter) },
                label = { Text(text = label, maxLines = 1) },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("log_filter_${filter.name.lowercase()}")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LogActionButtonsRow(
    enabled: Boolean,
    tagPrefix: String,
    onCopy: () -> Unit,
    onClear: () -> Unit,
    onExport: (LogExportFormat) -> Unit,
    onShare: () -> Unit
) {
    var exportMenuExpanded by remember { mutableStateOf(false) }

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(
            onClick = onCopy,
            enabled = enabled,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier
                .height(48.dp)
                .testTag("${tagPrefix}_copy_btn")
        ) {
            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text(stringResource(R.string.btn_copy_log), maxLines = 1, style = MaterialTheme.typography.labelMedium)
        }
        OutlinedButton(
            onClick = onClear,
            enabled = enabled,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier
                .height(48.dp)
                .testTag("${tagPrefix}_clear_btn")
        ) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text(stringResource(R.string.troubleshoot_crash_log_clear), maxLines = 1, style = MaterialTheme.typography.labelMedium)
        }
        Box {
            OutlinedButton(
                onClick = { exportMenuExpanded = true },
                enabled = enabled,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("${tagPrefix}_export_btn")
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text(stringResource(R.string.troubleshoot_export_log), maxLines = 1, style = MaterialTheme.typography.labelMedium)
                Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            DropdownMenu(
                expanded = exportMenuExpanded,
                onDismissRequest = { exportMenuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.troubleshoot_export_txt)) },
                    onClick = {
                        exportMenuExpanded = false
                        onExport(LogExportFormat.TXT)
                    },
                    modifier = Modifier.testTag("${tagPrefix}_export_txt_item")
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.troubleshoot_export_json)) },
                    onClick = {
                        exportMenuExpanded = false
                        onExport(LogExportFormat.JSON)
                    },
                    modifier = Modifier.testTag("${tagPrefix}_export_json_item")
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.troubleshoot_export_csv)) },
                    onClick = {
                        exportMenuExpanded = false
                        onExport(LogExportFormat.CSV)
                    },
                    modifier = Modifier.testTag("${tagPrefix}_export_csv_item")
                )
            }
        }
        OutlinedButton(
            onClick = onShare,
            enabled = enabled,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier
                .height(48.dp)
                .testTag("${tagPrefix}_share_btn")
        ) {
            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text(stringResource(R.string.troubleshoot_share_log), maxLines = 1, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun AboutAndUpdatesSubPage(
    preferences: AppPreferences,
    viewModel: MainGrabViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var releaseInfo by remember { mutableStateOf<GitHubReleaseInfo?>(null) }
    var noReleaseFound by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StyledCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.about_version_label, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = stringResource(R.string.about_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        StyledCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.updater_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            checking = true
                            noReleaseFound = false
                            errorMessage = null
                            releaseInfo = null
                            scope.launch {
                                when (val res = GitHubUpdater.checkLatestRelease()) {
                                    is UpdateCheckResult.Success -> releaseInfo = res.release
                                    UpdateCheckResult.NoReleaseFound -> noReleaseFound = true
                                    is UpdateCheckResult.Error -> errorMessage = res.message
                                }
                                checking = false
                            }
                        },
                        enabled = !checking && !downloading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("check_updates_button")
                    ) {
                        if (checking) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.updater_check_btn),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://github.com/${GitHubUpdater.REPOSITORY_SLUG}")
                            )
                            runCatching { context.startActivity(intent) }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.updater_open_github),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                if (noReleaseFound) {
                    Text(
                        text = stringResource(R.string.updater_no_release_found),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                errorMessage?.let { err ->
                    Text(
                        text = stringResource(R.string.updater_error, err),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                releaseInfo?.let { info ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Text(
                        text = if (info.isNewerThanCurrent) {
                            stringResource(R.string.updater_new_version, BuildConfig.VERSION_NAME, info.tagName)
                        } else {
                            stringResource(R.string.updater_up_to_date, info.tagName)
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = if (info.isNewerThanCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                    if (info.releaseNotes.isNotBlank()) {
                        Text(
                            text = info.releaseNotes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 8,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (downloading) {
                        if (downloadProgress >= 0f) {
                            LinearProgressIndicator(progress = { downloadProgress }, modifier = Modifier.fillMaxWidth())
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    } else if (info.isNewerThanCurrent && info.apkDownloadUrl != null) {
                        FilledTonalButton(
                            onClick = {
                                if (!GitHubUpdater.canRequestPackageInstalls(context)) {
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.updater_allow_unknown_sources_toast),
                                        Toast.LENGTH_LONG
                                    ).show()
                                    GitHubUpdater.openUnknownSourcesSettings(context)
                                    return@FilledTonalButton
                                }
                                downloading = true
                                downloadProgress = 0f
                                scope.launch {
                                    val result = GitHubUpdater.downloadApk(
                                        context = context,
                                        downloadUrl = info.apkDownloadUrl,
                                        fileName = info.apkName ?: "ImageGrab-${info.tagName}.apk",
                                        onProgress = { frac, _, _ -> downloadProgress = frac }
                                    )
                                    downloading = false
                                    result.onSuccess { file ->
                                        val launched = GitHubUpdater.launchApkInstaller(context, file)
                                        if (!launched) {
                                            Toast.makeText(context, context.getString(R.string.updater_install_failed_toast), Toast.LENGTH_SHORT).show()
                                        }
                                    }.onFailure { ex ->
                                        errorMessage = ex.localizedMessage ?: "Download error"
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.updater_download_install))
                        }
                    }
                }
            }
        }
    }
}
