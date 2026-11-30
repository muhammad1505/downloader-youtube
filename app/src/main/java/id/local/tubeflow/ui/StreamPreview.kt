package id.local.tubeflow.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.PlayerView
import id.local.tubeflow.core.StreamState
import id.local.tubeflow.core.StreamTarget

/**
 * Pratinjau streaming satu video tanpa menyimpan berkas.
 *
 * Tautan media diambil dari mesin (bukan dari halaman web), dan header HTTP yang diminta sumber
 * diteruskan ke ExoPlayer supaya CDN yang mewajibkan Referer/User-Agent tetap dapat memutar.
 * Sesi pemutar dilepas saat dialog ditutup; tidak ada antrean, riwayat, atau notifikasi.
 */
@Composable
fun StreamPreviewDialog(state: StreamState, onClose: () -> Unit) {
    val target = state.target
    if (target != null) {
        FullScreenStream(target, onClose)
        return
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    if (state.error != null) "Tidak dapat memutar" else "Menyiapkan pemutaran…",
                    style = MaterialTheme.typography.titleSmall,
                )
                if (state.error != null) {
                    Text(
                        state.error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            "Mengambil tautan media dari sumber. Setelah siap, video diputar langsung tanpa diunduh.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxSize()) {
                    TextButton(onClick = onClose) { Text("Tutup") }
                }
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun FullScreenStream(target: StreamTarget, onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val player = remember(target.url) {
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(target.headers["User-Agent"] ?: Util.getUserAgent(context, "TubeFlow"))
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
        if (target.headers.isNotEmpty()) http.setDefaultRequestProperties(target.headers)
        val source = ProgressiveMediaSource.Factory(DefaultDataSource.Factory(context, http))
            .createMediaSource(MediaItem.fromUri(target.url))
        ExoPlayer.Builder(context).build().apply {
            setMediaSource(source)
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                factory = { view -> PlayerView(view).apply { this.player = player } },
                modifier = Modifier.fillMaxSize(),
            )
            Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.TopEnd) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Outlined.Close, "Tutup pemutaran", tint = Color.White)
                }
            }
        }
    }
}
