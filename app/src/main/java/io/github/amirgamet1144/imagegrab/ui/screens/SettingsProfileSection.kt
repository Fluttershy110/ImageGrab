package io.github.amirgamet1144.imagegrab.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.amirgamet1144.imagegrab.R
import io.github.amirgamet1144.imagegrab.domain.model.BuiltInSiteProfiles
import io.github.amirgamet1144.imagegrab.domain.model.GalleryOverrides
import io.github.amirgamet1144.imagegrab.domain.model.SiteProfilePreset
import io.github.amirgamet1144.imagegrab.ui.components.SettingSliderRow
import io.github.amirgamet1144.imagegrab.ui.components.StyledCard
import io.github.amirgamet1144.imagegrab.ui.theme.LocalStyleTokens
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SiteProfilesSection(
    customProfiles: List<SiteProfilePreset>,
    domainProfiles: Map<String, GalleryOverrides>,
    onApplyProfileGlobally: (SiteProfilePreset) -> Unit,
    onBindProfileToDomain: (String, SiteProfilePreset) -> Unit,
    onRemoveDomainBinding: (String) -> Unit,
    onSaveCustomProfile: (SiteProfilePreset) -> Unit,
    onDeleteCustomProfile: (String) -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalStyleTokens.current
    val allProfiles = remember(customProfiles) { BuiltInSiteProfiles.all + customProfiles }
    var domainToBind by remember { mutableStateOf("") }
    var selectedBindProfileId by remember { mutableStateOf(BuiltInSiteProfiles.ID_CAUTIOUS) }
    var showCreateDialog by remember { mutableStateOf(false) }

    StyledCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.site_profiles_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                TextButton(onClick = { showCreateDialog = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.site_profile_new))
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                allProfiles.forEach { preset ->
                    val displayName = builtInProfileLocalizedName(preset)
                    FilterChip(
                        selected = selectedBindProfileId == preset.id,
                        onClick = { selectedBindProfileId = preset.id },
                        label = { Text(displayName) }
                    )
                }
            }

            val selectedPreset = allProfiles.firstOrNull { it.id == selectedBindProfileId } ?: BuiltInSiteProfiles.all.first()
            val selectedPresetLabel = builtInProfileLocalizedName(selectedPreset)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onApplyProfileGlobally(selectedPreset)
                        Toast.makeText(
                            context,
                            context.getString(R.string.site_profile_applied_toast, selectedPresetLabel),
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.site_profile_apply_global), maxLines = 1)
                }
                if (!selectedPreset.isBuiltIn) {
                    IconButton(onClick = { onDeleteCustomProfile(selectedPreset.id) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.content_desc_delete))
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Text(
                text = stringResource(R.string.site_profile_bind_title),
                style = MaterialTheme.typography.labelLarge
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = domainToBind,
                    onValueChange = { domainToBind = it },
                    placeholder = { Text("example.com") },
                    singleLine = true,
                    shape = RoundedCornerShape(tokens.inputCorner),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val clean = domainToBind.trim().removePrefix("https://").removePrefix("http://")
                            .substringBefore('/').lowercase().removePrefix("www.")
                        if (clean.isNotBlank()) {
                            onBindProfileToDomain(clean, selectedPreset)
                            domainToBind = ""
                            Toast.makeText(
                                context,
                                context.getString(R.string.overrides_saved_domain_toast, clean),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    enabled = domainToBind.isNotBlank()
                ) {
                    Text(stringResource(R.string.site_profile_bind_btn))
                }
            }

            if (domainProfiles.isNotEmpty()) {
                domainProfiles.forEach { (domain, ov) ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = domain, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = ov.profileName ?: stringResource(R.string.site_profile_custom),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onRemoveDomainBinding(domain) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.content_desc_delete), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var workers by remember { mutableIntStateOf(2) }
        var delayMs by remember { mutableIntStateOf(400) }
        var http1Safe by remember { mutableStateOf(true) }
        var useProxy by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text(stringResource(R.string.site_profile_new)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.site_profile_name_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    SettingSliderRow(
                        label = stringResource(R.string.deep_scan_workers_label, workers),
                        value = workers.toFloat(),
                        valueRange = 1f..6f,
                        steps = 4,
                        onValueChange = { workers = it.toInt() }
                    )
                    SettingSliderRow(
                        label = stringResource(R.string.download_delay_label, delayMs),
                        value = delayMs.toFloat(),
                        valueRange = 0f..1500f,
                        onValueChange = { delayMs = it.toInt() }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.overrides_http1_safe_title))
                        Switch(checked = http1Safe, onCheckedChange = { http1Safe = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.overrides_use_proxy_title))
                        Switch(checked = useProxy, onCheckedChange = { useProxy = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = name.trim()
                        if (trimmed.isNotBlank()) {
                            onSaveCustomProfile(
                                SiteProfilePreset(
                                    id = "custom_${UUID.randomUUID()}",
                                    name = trimmed,
                                    isBuiltIn = false,
                                    overrides = GalleryOverrides(
                                        profileName = trimmed,
                                        concurrentWorkers = workers,
                                        requestDelayMs = delayMs,
                                        http1SafeMode = http1Safe,
                                        sendReferer = true,
                                        useProxy = useProxy.takeIf { it }
                                    )
                                )
                            )
                            showCreateDialog = false
                        }
                    },
                    enabled = name.isNotBlank()
                ) {
                    Text(stringResource(R.string.btn_done))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }
}

@Composable
private fun builtInProfileLocalizedName(preset: SiteProfilePreset): String = when (preset.id) {
    BuiltInSiteProfiles.ID_FAST -> stringResource(R.string.profile_fast)
    BuiltInSiteProfiles.ID_BALANCED -> stringResource(R.string.profile_balanced)
    BuiltInSiteProfiles.ID_CAUTIOUS -> stringResource(R.string.profile_cautious)
    BuiltInSiteProfiles.ID_PERSISTENT -> stringResource(R.string.profile_persistent)
    else -> preset.name
}
