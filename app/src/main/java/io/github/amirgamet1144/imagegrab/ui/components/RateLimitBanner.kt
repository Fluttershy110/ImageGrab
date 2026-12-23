package io.github.amirgamet1144.imagegrab.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.amirgamet1144.imagegrab.data.network.RateLimitGate
import io.github.amirgamet1144.imagegrab.data.network.RateLimitState
import kotlinx.coroutines.delay

@Composable
fun RateLimitBanner(modifier: Modifier = Modifier) {
    val state by RateLimitGate.state.collectAsState()
    val (host, until, gaveUp) = when (val s = state) {
        RateLimitState.Normal -> return
        is RateLimitState.Cooling -> Triple(s.host, s.untilMs, false)
        is RateLimitState.GaveUp -> Triple(s.host, s.untilMs, true)
    }
    val left by produceState(0L, until) {
        while (true) {
            value = ((until - System.currentTimeMillis() + 999) / 1000).coerceAtLeast(0)
            if (value == 0L) break
            delay(1_000)
        }
    }
    if (left == 0L) return
    Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = modifier.fillMaxWidth()) {
        Column {
            Text(
                text = if (gaveUp) "$host دانلود را محدود کرده است. حدود $left ثانیه دیگر دوباره امتحان کنید."
                else "محدودیت $host؛ ادامه تا $left ثانیه دیگر",
                modifier = Modifier.padding(12.dp)
            )
            if (!gaveUp) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}
