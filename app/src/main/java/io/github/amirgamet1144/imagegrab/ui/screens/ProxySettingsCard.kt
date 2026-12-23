package io.github.amirgamet1144.imagegrab.ui.screens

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.github.amirgamet1144.imagegrab.R
import io.github.amirgamet1144.imagegrab.data.network.HttpClientProvider
import io.github.amirgamet1144.imagegrab.data.network.ProxyTestResult
import io.github.amirgamet1144.imagegrab.domain.model.ProxyConfig
import io.github.amirgamet1144.imagegrab.domain.model.ProxyMode
import io.github.amirgamet1144.imagegrab.domain.model.ProxyType
import io.github.amirgamet1144.imagegrab.ui.components.SettingToggleRow
import io.github.amirgamet1144.imagegrab.ui.components.StyledCard
import io.github.amirgamet1144.imagegrab.ui.theme.LocalStyleTokens
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProxySettingsCard(
    proxyConfig: ProxyConfig,
    onProxyConfigChange: (ProxyConfig) -> Unit
) {
    val tokens = LocalStyleTokens.current
    val scope = rememberCoroutineScope()

    var hostText by remember(proxyConfig.host) { mutableStateOf(proxyConfig.host) }
    var portText by remember(proxyConfig.port) { mutableStateOf(proxyConfig.port.toString()) }
    var userText by remember(proxyConfig.username) { mutableStateOf(proxyConfig.username) }
    var passText by remember(proxyConfig.password) { mutableStateOf(proxyConfig.password) }
    var showPassword by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<ProxyTestResult?>(null) }

    fun currentDraft(): ProxyConfig {
        val parsedPort = portText.trim().toIntOrNull()?.coerceIn(1, 65535) ?: 10808
        return proxyConfig.copy(
            host = hostText.trim(),
            port = parsedPort,
            username = userText.trim(),
            password = passText
        )
    }

    StyledCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.proxy_section_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )

            SettingToggleRow(
                title = stringResource(R.string.proxy_enable_title),
                subtitle = stringResource(R.string.proxy_enable_desc),
                checked = proxyConfig.enabled,
                onCheckedChange = { enabled ->
                    onProxyConfigChange(currentDraft().copy(enabled = enabled))
                }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Text(
                text = stringResource(R.string.proxy_mode_label),
                style = MaterialTheme.typography.labelLarge
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = proxyConfig.mode == ProxyMode.GLOBAL,
                    onClick = { onProxyConfigChange(currentDraft().copy(mode = ProxyMode.GLOBAL)) },
                    label = { Text(stringResource(R.string.proxy_mode_global)) }
                )
                FilterChip(
                    selected = proxyConfig.mode == ProxyMode.PER_DOMAIN,
                    onClick = { onProxyConfigChange(currentDraft().copy(mode = ProxyMode.PER_DOMAIN)) },
                    label = { Text(stringResource(R.string.proxy_mode_per_domain)) }
                )
            }
            Text(
                text = stringResource(R.string.proxy_per_domain_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = stringResource(R.string.proxy_type_label),
                style = MaterialTheme.typography.labelLarge
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = proxyConfig.type == ProxyType.HTTP,
                    onClick = { onProxyConfigChange(currentDraft().copy(type = ProxyType.HTTP)) },
                    label = { Text("HTTP") }
                )
                FilterChip(
                    selected = proxyConfig.type == ProxyType.SOCKS5,
                    onClick = { onProxyConfigChange(currentDraft().copy(type = ProxyType.SOCKS5)) },
                    label = { Text("SOCKS5") }
                )
                AssistChip(
                    onClick = {
                        hostText = "127.0.0.1"
                        portText = "10808"
                        testResult = null
                        onProxyConfigChange(
                            currentDraft().copy(
                                type = ProxyType.SOCKS5,
                                host = "127.0.0.1",
                                port = 10808
                            )
                        )
                    },
                    label = { Text(stringResource(R.string.proxy_local_preset)) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = hostText,
                    onValueChange = {
                        hostText = it
                        testResult = null
                        onProxyConfigChange(currentDraft().copy(host = it.trim()))
                    },
                    label = { Text(stringResource(R.string.proxy_host_label)) },
                    placeholder = { Text("127.0.0.1") },
                    singleLine = true,
                    shape = RoundedCornerShape(tokens.inputCorner),
                    modifier = Modifier.weight(1.7f)
                )
                OutlinedTextField(
                    value = portText,
                    onValueChange = { raw ->
                        val digits = raw.filter { ch -> ch.isDigit() }.take(5)
                        portText = digits
                        testResult = null
                        digits.toIntOrNull()?.takeIf { it in 1..65535 }?.let { validPort ->
                            onProxyConfigChange(currentDraft().copy(port = validPort))
                        }
                    },
                    label = { Text(stringResource(R.string.proxy_port_label)) },
                    placeholder = { Text("10808") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(tokens.inputCorner),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = userText,
                    onValueChange = {
                        userText = it
                        onProxyConfigChange(currentDraft().copy(username = it.trim()))
                    },
                    label = { Text(stringResource(R.string.proxy_username_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(tokens.inputCorner),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = passText,
                    onValueChange = {
                        passText = it
                        onProxyConfigChange(currentDraft().copy(password = it))
                    },
                    label = { Text(stringResource(R.string.proxy_password_label)) },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = null
                            )
                        }
                    },
                    shape = RoundedCornerShape(tokens.inputCorner),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    enabled = !testing && hostText.trim().isNotBlank(),
                    onClick = {
                        val draft = currentDraft()
                        onProxyConfigChange(draft)
                        testing = true
                        testResult = null
                        scope.launch {
                            testResult = HttpClientProvider.testProxyConnection(draft)
                            testing = false
                        }
                    },
                    modifier = Modifier.testTag("test_proxy_button")
                ) {
                    if (testing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.proxy_test_btn))
                }

                testResult?.let { res ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (res.ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = if (res.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (res.ok) {
                                stringResource(R.string.proxy_test_ok, res.latencyMs)
                            } else {
                                stringResource(R.string.proxy_test_fail, res.error ?: "Error")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (res.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            maxLines = 2
                        )
                    }
                }
            }
        }
    }
}
