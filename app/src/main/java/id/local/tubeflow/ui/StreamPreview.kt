package id.local.tubeflow.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import id.local.tubeflow.core.CollectionDownload
import id.local.tubeflow.core.MediaMode
import id.local.tubeflow.core.StreamState

/**
 * Status singkat saat tautan media disiapkan untuk pemutaran langsung dari layar pencarian.
 *
 * Pemutaran sendiri memakai pemutar video bawaan aplikasi ([VideoPlayerScreen]), jadi dialog ini
 * hanya menampilkan persiapan dan galat. Tidak ada berkas yang ditulis ke disk.
 */
@Composable
fun StreamPreviewDialog(state: StreamState, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    when {
                        state.error != null -> "Tidak dapat memutar"
                        state.loadingPlaylist -> "Menyiapkan playlist…"
                        else -> "Menyiapkan pemutaran…"
                    },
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
                        horizontalArrangement = Arrangement.spacedBy(UiSpacing.item),
                    ) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            if (state.loadingPlaylist) {
                                "Membaca daftar video. Setelah siap, semuanya diputar berurutan di pemutar TubeFlow."
                            } else {
                                "Mengambil tautan media dari sumber. Setelah siap, video dibuka di pemutar TubeFlow."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = onClose) { Text("Tutup") }
                }
            }
        }
    }
}

/** Konfirmasi "Unduh semua": jumlah video ditampilkan dulu karena satu ketukan bisa mengantrekan ratusan. */
@Composable
fun CollectionDownloadDialog(state: CollectionDownload, onConfirm: () -> Unit, onClose: () -> Unit) {
    val count = state.playlist?.entries?.size ?: 0
    val kind = if (state.mode == MediaMode.AUDIO) "audio MP3 320" else "video kualitas terbaik"
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (state.mode == MediaMode.AUDIO) "Unduh semua audio" else "Unduh semua video") },
        text = {
            when {
                state.error != null -> Text(state.error, color = MaterialTheme.colorScheme.error)
                state.playlist != null -> Text("Unduh $count video dari \"${state.title}\" sebagai $kind?")
                else -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(UiSpacing.item),
                ) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("Membaca daftar video…")
                }
            }
        },
        confirmButton = {
            if (state.playlist != null) TextButton(onClick = onConfirm) { Text("Unduh $count") }
        },
        dismissButton = {
            TextButton(onClick = onClose) { Text(if (state.error != null) "Tutup" else "Batal") }
        },
    )
}
