package io.github.amirgamet1144.imagegrab.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.amirgamet1144.imagegrab.R
import io.github.amirgamet1144.imagegrab.domain.model.DiagnosticIssue
import io.github.amirgamet1144.imagegrab.domain.model.DiagnosticIssueType
import io.github.amirgamet1144.imagegrab.ui.theme.LocalStyleTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiagnosticBannerHost(
    issues: List<DiagnosticIssue>,
    onQuickFix: (DiagnosticIssue) -> Unit,
    onOpenSetting: (String) -> Unit,
    onDismiss: (DiagnosticIssue) -> Unit,
    modifier: Modifier = Modifier
) {
    val active = issues.firstOrNull()
    AnimatedVisibility(
        visible = active != null,
        enter = slideInVertically { -it / 2 } + fadeIn(),
        exit = slideOutVertically { -it / 2 } + fadeOut(),
        modifier = modifier
    ) {
        if (active != null) {
            AnimatedContent(
                targetState = active,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "diagnosticBannerSwap"
            ) { issue ->
                DiagnosticBannerCard(
                    issue = issue,
                    queueSize = issues.size,
                    onQuickFix = { onQuickFix(issue) },
                    onOpenSetting = { onOpenSetting(issue.targetSettingKey) },
                    onDismiss = { onDismiss(issue) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiagnosticBannerCard(
    issue: DiagnosticIssue,
    queueSize: Int = 1,
    onQuickFix: () -> Unit,
    onOpenSetting: () -> Unit,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val tokens = LocalStyleTokens.current
    val isErrorTone = issue.type == DiagnosticIssueType.HIGH_ERROR_RATE ||
        issue.type == DiagnosticIssueType.REFERER_BLOCKED
    val containerColor = when {
        isErrorTone -> MaterialTheme.colorScheme.errorContainer
        issue.type == DiagnosticIssueType.SLOW_THROTTLED_BATCH -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.tertiaryContainer
    }
    val contentColor = when {
        isErrorTone -> MaterialTheme.colorScheme.onErrorContainer
        issue.type == DiagnosticIssueType.SLOW_THROTTLED_BATCH -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onTertiaryContainer
    }
    val accentColor = when {
        isErrorTone -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }
    val icon = when (issue.type) {
        DiagnosticIssueType.HIGH_ERROR_RATE -> Icons.Rounded.ErrorOutline
        DiagnosticIssueType.REFERER_BLOCKED -> Icons.Rounded.Shield
        DiagnosticIssueType.DEEP_SCAN_LIMIT_HIT,
        DiagnosticIssueType.MAX_GALLERY_PAGES_HIT -> Icons.Rounded.TravelExplore
        DiagnosticIssueType.JS_FALLBACK_OFF -> Icons.Rounded.AutoAwesome
        DiagnosticIssueType.SLOW_THROTTLED_BATCH -> Icons.Rounded.Speed
    }
    val messageText = when (issue.type) {
        DiagnosticIssueType.DEEP_SCAN_LIMIT_HIT ->
            stringResource(R.string.diag_deep_limit_msg, issue.primaryCount, issue.secondaryCount)
        DiagnosticIssueType.MAX_GALLERY_PAGES_HIT ->
            stringResource(R.string.diag_max_pages_msg, issue.primaryCount, issue.secondaryCount)
        DiagnosticIssueType.HIGH_ERROR_RATE ->
            stringResource(R.string.diag_high_errors_msg, issue.primaryCount)
        DiagnosticIssueType.JS_FALLBACK_OFF ->
            stringResource(R.string.diag_js_off_msg, issue.primaryCount)
        DiagnosticIssueType.REFERER_BLOCKED ->
            stringResource(R.string.diag_referer_403_msg, issue.primaryCount)
        DiagnosticIssueType.SLOW_THROTTLED_BATCH ->
            stringResource(R.string.diag_slow_delay_msg, issue.primaryCount)
    }
    val quickFixLabel = when (issue.type) {
        DiagnosticIssueType.DEEP_SCAN_LIMIT_HIT -> stringResource(R.string.diag_action_scan_all)
        DiagnosticIssueType.MAX_GALLERY_PAGES_HIT -> stringResource(R.string.diag_action_scan_more)
        DiagnosticIssueType.HIGH_ERROR_RATE -> stringResource(R.string.diag_action_safe_mode)
        DiagnosticIssueType.JS_FALLBACK_OFF -> stringResource(R.string.diag_action_run_js)
        DiagnosticIssueType.REFERER_BLOCKED -> stringResource(R.string.diag_action_no_referer)
        DiagnosticIssueType.SLOW_THROTTLED_BATCH -> stringResource(R.string.diag_action_speed_up)
    }

    val border = if (tokens.showHairlineBorder) {
        BorderStroke(tokens.borderWidth, contentColor.copy(alpha = 0.25f))
    } else null

    Surface(
        shape = RoundedCornerShape(tokens.cardCorner),
        color = containerColor,
        border = border,
        tonalElevation = tokens.cardElevation,
        modifier = modifier
            .fillMaxWidth()
            .testTag("diagnostic_banner_${issue.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = messageText,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor,
                    modifier = Modifier.weight(1f)
                )
                if (queueSize > 1) {
                    Spacer(Modifier.width(6.dp))
                    MiniBadge(
                        text = "1/$queueSize",
                        containerColor = contentColor.copy(alpha = 0.14f),
                        contentColor = contentColor
                    )
                }
                if (onDismiss != null) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("diagnostic_dismiss_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.clipboard_dismiss),
                            tint = contentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    Spacer(Modifier.width(8.dp))
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(end = 8.dp)
            ) {
                Button(
                    onClick = onQuickFix,
                    shape = RoundedCornerShape(tokens.buttonCorner),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = if (isErrorTone) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("diagnostic_quick_fix_button")
                ) {
                    Text(
                        text = quickFixLabel,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                OutlinedButton(
                    onClick = onOpenSetting,
                    shape = RoundedCornerShape(tokens.buttonCorner),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    border = BorderStroke(1.dp, contentColor.copy(alpha = 0.45f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = contentColor),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("diagnostic_open_setting_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.diag_action_open_setting),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}
