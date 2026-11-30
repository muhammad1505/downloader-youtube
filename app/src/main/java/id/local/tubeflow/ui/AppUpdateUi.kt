package id.local.tubeflow.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.local.tubeflow.core.AppRelease
import id.local.tubeflow.core.AppUpdate
import kotlinx.coroutines.launch

/**
 * Dialog pembaruan: menampilkan poin rilis, mengunduh APK bertanda tangan, memverifikasi
 * SHA-256, lalu membuka pemasang Android. Bila izin "pasang aplikasi tak dikenal" belum
 * diberikan, pengguna diarahkan ke pengaturan izin aplikasi ini.
 */
@Composable
fun UpdatePromptDialog(update: AppRelease, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val errorText = error
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Pembaruan ${update.version} tersedia") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                update.notes.take(5).forEach { note ->
                    Text("• $note", style = MaterialTheme.typography.bodySmall)
                }
                val sizeMb = update.size / (1024.0 * 1024.0)
                if (update.size > 0) Text(
                    "Ukuran unduhan %.1f MB · APK bertanda tangan dari halaman rilis resmi.".format(sizeMb),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                progress?.let { value ->
                    LinearProgressIndicator(progress = { value.coerceIn(0f, 1f) }, modifier = Modifier)
                }
                if (busy && progress == null) LinearProgressIndicator(modifier = Modifier)
                if (errorText != null) Text(
                    errorText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Start,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy,
                onClick = {
                    if (!AppUpdate.canInstall(context)) {
                        AppUpdate.openInstallPermission(context)
                        return@TextButton
                    }
                    scope.launch {
                        busy = true
                        error = null
                        runCatching {
                            val apk = AppUpdate.download(context, update) { done, total ->
                                progress = if (total > 0) done.toFloat() / total else null
                            }
                            AppUpdate.install(context, apk).getOrThrow()
                        }.onFailure { failure ->
                            error = failure.message ?: "Pembaruan belum dapat dipasang."
                        }
                        busy = false
                    }
                },
            ) { Text(if (busy) "Mengunduh…" else "Unduh & pasang") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Nanti") } },
    )
}
