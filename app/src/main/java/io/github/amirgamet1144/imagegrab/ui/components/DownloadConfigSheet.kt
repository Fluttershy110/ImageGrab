package io.github.amirgamet1144.imagegrab.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.amirgamet1144.imagegrab.R
import io.github.amirgamet1144.imagegrab.data.extraction.UrlUtils
import io.github.amirgamet1144.imagegrab.domain.model.AppPreferences
import io.github.amirgamet1144.imagegrab.domain.model.DiagnosticIssue
import io.github.amirgamet1144.imagegrab.domain.model.DownloadConfig
import io.github.amirgamet1144.imagegrab.domain.model.DownloadProgressState
import io.github.amirgamet1144.imagegrab.domain.model.FileNamingTemplate
import io.github.amirgamet1144.imagegrab.domain.model.MaxWidthOption
import io.github.amirgamet1144.imagegrab.domain.model.OutputFormat
import io.github.amirgamet1144.imagegrab.domain.model.ProjectNameMode
import io.github.amirgamet1144.imagegrab.domain.model.QualityPreset
import io.github.amirgamet1144.imagegrab.domain.model.ZeroPadWidth
import io.github.amirgamet1144.imagegrab.ui.theme.LocalStyleTokens

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DownloadConfigSheet(
    pageTitle: String,
    sourceUrl: String,
    visibleCount: Int,
    selectedCount: Int,
    preferences: AppPreferences,
    onPickCustomFolder: (Uri?) -> Unit,
    onDismiss: () -> Unit,
    onStartDownload: (DownloadConfig) -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalStyleTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val domainName = remember(sourceUrl) { UrlUtils.extractDomain(sourceUrl) }
    val sanitizedTitle = remember(pageTitle, domainName) {
        UrlUtils.sanitizeFolderName(pageTitle, domainName)
    }

    var selectedOnly by remember { mutableStateOf(selectedCount > 0) }
    var nameMode by remember {
        mutableStateOf(
            if (preferences.projectSubfolderPattern == ProjectNameMode.ASK_EVERY_TIME) ProjectNameMode.CUSTOM
            else preferences.projectSubfolderPattern
        )
    }
    var customProjectName by remember { mutableStateOf(sanitizedTitle) }
    var qualityPreset by remember { mutableStateOf(preferences.defaultQualityPreset) }
    var maxWidth by remember { mutableStateOf(preferences.defaultMaxWidth) }
    var outputFormat by remember { mutableStateOf(preferences.defaultOutputFormat) }
    var skipDuplicates by remember { mutableStateOf(preferences.skipDuplicates) }
    var exportZip by remember { mutableStateOf(preferences.exportZipByDefault) }
    var namingTemplate by remember { mutableStateOf(preferences.fileNamingTemplate) }
    var zeroPadWidth by remember { mutableStateOf(preferences.zeroPadWidth) }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            onPickCustomFolder(uri)
        }
    }

    val datePrefix = remember {
        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
    }
    val effectiveProjectName = when (nameMode) {
        ProjectNameMode.PAGE_TITLE -> sanitizedTitle
        ProjectNameMode.DOMAIN -> UrlUtils.sanitizeFolderName(domainName, "Gallery")
        ProjectNameMode.DATE_TITLE -> UrlUtils.sanitizeFolderName("${datePrefix}_$sanitizedTitle", domainName)
        ProjectNameMode.ASK_EVERY_TIME, ProjectNameMode.CUSTOM -> UrlUtils.sanitizeFolderName(customProjectName, sanitizedTitle)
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
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = stringResource(R.string.download_sheet_title),
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(Modifier.height(12.dp))

            // Scope chips (All visible vs Selected)
            if (selectedCount > 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !selectedOnly,
                        onClick = { selectedOnly = false },
                        label = { Text(stringResource(R.string.download_scope_all, visibleCount)) }
                    )
                    FilterChip(
                        selected = selectedOnly,
                        onClick = { selectedOnly = true },
                        label = { Text(stringResource(R.string.download_scope_selected, selectedCount)) }
                    )
                }
                Spacer(Modifier.height(12.dp))
            }

            // Project subfolder section
            Text(
                text = stringResource(R.string.project_folder_label),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = nameMode == ProjectNameMode.PAGE_TITLE,
                    onClick = { nameMode = ProjectNameMode.PAGE_TITLE },
                    label = { Text(stringResource(R.string.project_name_title_chip)) }
                )
                FilterChip(
                    selected = nameMode == ProjectNameMode.DOMAIN,
                    onClick = { nameMode = ProjectNameMode.DOMAIN },
                    label = { Text(stringResource(R.string.project_name_domain_chip)) }
                )
                FilterChip(
                    selected = nameMode == ProjectNameMode.DATE_TITLE,
                    onClick = { nameMode = ProjectNameMode.DATE_TITLE },
                    label = { Text(stringResource(R.string.pattern_date_title)) }
                )
                FilterChip(
                    selected = nameMode == ProjectNameMode.CUSTOM,
                    onClick = { nameMode = ProjectNameMode.CUSTOM },
                    label = { Text(stringResource(R.string.project_name_custom_chip)) }
                )
            }
            Spacer(Modifier.height(8.dp))
            if (nameMode == ProjectNameMode.CUSTOM) {
                OutlinedTextField(
                    value = customProjectName,
                    onValueChange = { customProjectName = it },
                    label = { Text(stringResource(R.string.project_name_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(tokens.inputCorner),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("project_name_input")
                )
                Spacer(Modifier.height(8.dp))
            }

            // Base folder display & SAF picker
            StyledCard(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.base_folder_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${preferences.baseFolderDisplay}/$effectiveProjectName",
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(onClick = { folderPicker.launch(null) }) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.btn_choose_folder))
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(14.dp))

            // Quality Preset
            Text(
                text = stringResource(R.string.quality_preset_label),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                QualityPreset.entries.forEach { preset ->
                    val labelRes = when (preset) {
                        QualityPreset.ORIGINAL -> R.string.quality_original
                        QualityPreset.HIGH -> R.string.quality_high
                        QualityPreset.MEDIUM -> R.string.quality_medium
                        QualityPreset.LOW -> R.string.quality_low
                    }
                    FilterChip(
                        selected = qualityPreset == preset,
                        onClick = { qualityPreset = preset },
                        label = { Text(stringResource(labelRes)) }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            // Max Width Resize
            Text(
                text = stringResource(R.string.max_width_label),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MaxWidthOption.entries.forEach { opt ->
                    FilterChip(
                        selected = maxWidth == opt,
                        onClick = { maxWidth = opt },
                        label = {
                            Text(opt.maxWidthPx?.let { "${it}px" } ?: stringResource(R.string.quality_original))
                        }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            // Output Format
            Text(
                text = stringResource(R.string.output_format_label),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                OutputFormat.entries.forEach { fmt ->
                    FilterChip(
                        selected = outputFormat == fmt,
                        onClick = { outputFormat = fmt },
                        label = {
                            Text(fmt.extension?.uppercase() ?: stringResource(R.string.quality_original))
                        }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            // File Naming Template override
            Text(
                text = stringResource(R.string.naming_template_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(6.dp))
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
                        selected = namingTemplate == tpl,
                        onClick = { namingTemplate = tpl },
                        label = { Text(stringResource(labelRes)) }
                    )
                }
            }
            if (namingTemplate != FileNamingTemplate.ORIGINAL) {
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ZeroPadWidth.entries.forEach { pad ->
                        val label = when (pad) {
                            ZeroPadWidth.AUTO -> stringResource(R.string.zero_pad_auto)
                            ZeroPadWidth.TWO -> "2 (01)"
                            ZeroPadWidth.THREE -> "3 (001)"
                            ZeroPadWidth.FOUR -> "4 (0001)"
                        }
                        FilterChip(
                            selected = zeroPadWidth == pad,
                            onClick = { zeroPadWidth = pad },
                            label = { Text(label) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            // Toggles: Skip duplicates & Export ZIP
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.skip_duplicates_label),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Switch(checked = skipDuplicates, onCheckedChange = { skipDuplicates = it })
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Archive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.export_zip_label),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(checked = exportZip, onCheckedChange = { exportZip = it })
            }

            Spacer(Modifier.height(18.dp))
            val targetCount = if (selectedOnly && selectedCount > 0) selectedCount else visibleCount
            Button(
                onClick = {
                    onStartDownload(
                        DownloadConfig(
                            projectName = effectiveProjectName,
                            baseFolderDisplay = preferences.baseFolderDisplay,
                            customBaseFolderUri = preferences.customBaseFolderUri,
                            qualityPreset = qualityPreset,
                            maxWidth = maxWidth,
                            outputFormat = outputFormat,
                            skipDuplicates = skipDuplicates,
                            exportAsZip = exportZip,
                            selectedOnly = selectedOnly && selectedCount > 0,
                            concurrentDownloads = preferences.concurrentDownloads,
                            downloadDelayMs = preferences.downloadDelayMs,
                            useForegroundService = preferences.useForegroundService,
                            fileNamingTemplate = namingTemplate,
                            customFileNamePattern = preferences.customFileNamePattern,
                            zeroPadWidth = zeroPadWidth
                        )
                    )
                },
                shape = RoundedCornerShape(tokens.buttonCorner),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("start_batch_download_button")
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${stringResource(R.string.btn_start_download)} ($targetCount)",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
fun DownloadSummaryDialog(
    state: DownloadProgressState,
    onRetryFailed: () -> Unit,
    onDismiss: () -> Unit,
    diagnosticIssue: DiagnosticIssue? = null,
    onQuickFixDiagnostic: (DiagnosticIssue) -> Unit = {},
    onOpenDiagnosticSetting: (String) -> Unit = {},
    onUseCautiousProfile: () -> Unit = {},
    onEnableHttp1SafeMode: () -> Unit = {}
) {
    if (!state.isComplete || state.isRunning) return
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val tokens = LocalStyleTokens.current
    val urlCopiedMsg = stringResource(R.string.toast_url_copied)

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(tokens.sheetCorner),
        icon = {
            Icon(
                imageVector = if (state.failedCount == 0) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = if (state.failedCount == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(32.dp)
            )
        },
        title = { Text(stringResource(R.string.download_summary_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    SummaryStatPill(stringResource(R.string.download_summary_saved), state.savedCount, MaterialTheme.colorScheme.primary)
                    SummaryStatPill(stringResource(R.string.download_summary_skipped), state.skippedCount, MaterialTheme.colorScheme.secondary)
                    SummaryStatPill(stringResource(R.string.download_summary_failed), state.failedCount, MaterialTheme.colorScheme.error)
                }

                if (!state.exportedZipName.isNullOrBlank()) {
                    Text(
                        text = stringResource(R.string.zip_created_label, state.exportedZipName),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (diagnosticIssue != null) {
                    DiagnosticBannerCard(
                        issue = diagnosticIssue,
                        queueSize = 1,
                        onQuickFix = {
                            onDismiss()
                            onQuickFixDiagnostic(diagnosticIssue)
                        },
                        onOpenSetting = {
                            onDismiss()
                            onOpenDiagnosticSetting(diagnosticIssue.targetSettingKey)
                        },
                        onUseCautiousProfile = {
                            onDismiss()
                            onUseCautiousProfile()
                        },
                        onEnableHttp1SafeMode = {
                            onDismiss()
                            onEnableHttp1SafeMode()
                        },
                        onRetryFailedItems = {
                            onDismiss()
                            onRetryFailed()
                        }
                    )
                }

                if (state.failedItems.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = stringResource(R.string.download_failed_section),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = stringResource(R.string.download_smart_retry_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    state.failedItems.take(8).forEach { failed ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = failed.filename,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = failed.reason,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(failed.url))
                                    Toast.makeText(context, urlCopiedMsg, Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Icon(
                                    Icons.Rounded.ContentCopy,
                                    contentDescription = stringResource(R.string.viewer_copy_url),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(failed.url)))
                                    }
                                }
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = stringResource(R.string.viewer_open_browser),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(tokens.buttonCorner)
            ) {
                Text(stringResource(R.string.btn_done))
            }
        },
        dismissButton = if (state.failedItems.isNotEmpty()) {
            {
                OutlinedButton(
                    onClick = onRetryFailed,
                    shape = RoundedCornerShape(tokens.buttonCorner)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.btn_retry_failed, state.failedItems.size))
                }
            }
        } else null
    )
}

@Composable
private fun SummaryStatPill(label: String, count: Int, tint: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.headlineSmall,
            color = tint
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
