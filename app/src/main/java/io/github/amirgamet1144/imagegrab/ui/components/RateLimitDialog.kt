package io.github.amirgamet1144.imagegrab.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.amirgamet1144.imagegrab.R
import io.github.amirgamet1144.imagegrab.data.network.RateLimitGate
import io.github.amirgamet1144.imagegrab.data.network.RateLimitState

/** برای هر بار محدود شدن یک سایت فقط یک بار نمایش داده می‌شود. */
@Composable
fun RateLimitDialog() {
    val state by RateLimitGate.state.collectAsState()
    var dismissedHost by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(state) {
        if (state == RateLimitState.Normal) dismissedHost = null
    }
    val host = when (val s = state) {
        RateLimitState.Normal -> return
        is RateLimitState.Cooling -> s.host
        is RateLimitState.GaveUp -> s.host
    }
    if (host == dismissedHost) return
    AlertDialog(
        onDismissRequest = { dismissedHost = host },
        title = { Text(stringResource(R.string.rate_limit_title)) },
        text = { Text(stringResource(R.string.rate_limit_message, host)) },
        confirmButton = {
            TextButton(onClick = { dismissedHost = host }) {
                Text(stringResource(R.string.rate_limit_ok))
            }
        }
    )
}
