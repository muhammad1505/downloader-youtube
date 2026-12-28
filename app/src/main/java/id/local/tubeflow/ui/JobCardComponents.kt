package id.local.tubeflow.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.basicMarquee
import androidx.core.net.toUri
import id.local.tubeflow.core.songIdentity
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import id.local.tubeflow.ui.theme.LocalCyberpunkTheme
import id.local.tubeflow.ui.theme.LocalTransformersTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.local.tubeflow.R
import id.local.tubeflow.core.BstationUrls
import id.local.tubeflow.core.DownloadPhase
import id.local.tubeflow.core.sourcePlatform
import id.local.tubeflow.core.DownloadJob
import id.local.tubeflow.core.Format
import id.local.tubeflow.core.JobState
import id.local.tubeflow.core.LyricStatus
import id.local.tubeflow.core.MediaMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Baris antrean putar bersama pemutar audio dan video: sampul 48 dp, judul, keterangan opsional,
 * status lampiran, dan label "Sedang diputar" bila kartu aktif (fill+border aksen). Lembar video
 * mengirim warnanya sendiri karena selalu tampil gelap di semua tema; pemutar audio memakai
 * warna tema lewat default. Aksi per item (menu ⋮) tetap milik pemanggil — jangan menyalin aksi
 * khusus audio ke video demi menyamakan jumlah tombol.
 */
@Composable
fun QueueRow(
    coverPath: String,
    mode: MediaMode,
    title: String,
    current: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    meta: String? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    metaColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    playingLabel: String = "Sedang diputar",
    onClickLabel: String = "Putar dari antrean",
    attachments: @Composable () -> Unit = {},
    trailing: (@Composable () -> Unit)? = null,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (current) accent.copy(alpha = 0.12f).compositeOver(containerColor) else containerColor,
        border = if (current) BorderStroke(1.dp, accent.copy(alpha = 0.30f)) else null,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f).clickable(onClickLabel = onClickLabel, onClick = onClick).padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverThumb(coverPath, "", mode, Modifier.size(48.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        title,
                        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (current) FontWeight.Bold else FontWeight.Medium,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (meta != null) Text(
                        meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = metaColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    attachments()
                    if (current) Text(
                        playingLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                    )
                }
            }
            trailing?.invoke()
        }
    }
}

private fun formatMeta(job: DownloadJob): String {
    val base = if (job.mode == MediaMode.VIDEO)
        "${if (job.quality == 0) "Auto" else "${job.quality}p"} · ${job.format.uppercase(Locale.ROOT)}"
    else
        "${if (job.bitrate == 0) "Auto" else "${job.bitrate} kbps"} · ${job.format.uppercase(Locale.ROOT)}"
    val extras = buildList {
        val lang = if (job.subtitles == "asli") "bahasa asli" else job.subtitles
        // Lirik audio selalu dari penyedia lirik tanpa pilihan bahasa — jangan tampilkan bahasa yang tak dipakai (BUG-009).
        if (job.subtitles.isNotEmpty()) add(
            if (job.mode == MediaMode.AUDIO) "Lirik"
            else (if (job.subtitles == ".*") "Semua CC" else "CC $lang"),
        )
        if (job.embedSubs) add("CC tertanam")
        if (job.embedThumb) add(if (job.thumbnail) "Thumb+" else "Sampul")
        else if (job.thumbnail) add("Thumb")
    }
    return if (extras.isEmpty()) base else "$base · ${extras.joinToString(" · ")}"
}

/**
 * Panel aksi baris unduhan: SATU menu ⋮ untuk Antrean maupun Riwayat. Aksi mengikuti status
 * (Jeda/Lanjutkan/Batalkan/Coba lagi/Hapus) atau daftar aksi hasil selesai dengan grup yang sama,
 * sehingga tinggi baris, ikon, dan susunan menunya tidak lagi berbeda antar-tab.
 */
@Composable
private fun JobRowMenu(
    job: DownloadJob,
    pause: (() -> Unit)?,
    resume: (() -> Unit)?,
    cancel: () -> Unit,
    retry: () -> Unit,
    remove: (() -> Unit)?,
    completedSpecs: List<MediaActionSpec>,
    completedEnabled: (MediaActionKind) -> Boolean,
    onCompletedAction: (MediaActionKind) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val destructive = MaterialTheme.colorScheme.error
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Outlined.MoreVert, "Aksi unduhan") }
        DropdownMenu(open, onDismissRequest = { open = false }, modifier = Modifier.heightIn(max = 420.dp)) {
            when (job.state) {
                JobState.QUEUED, JobState.RUNNING -> {
                    pause?.let { action ->
                        DropdownMenuItem(
                            text = { Text("Jeda") },
                            leadingIcon = { Icon(Icons.Outlined.Pause, null) },
                            onClick = { open = false; action() },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Batalkan", color = destructive) },
                        leadingIcon = { Icon(Icons.Outlined.Close, null, tint = destructive) },
                        onClick = { open = false; cancel() },
                    )
                }
                JobState.PAUSED -> {
                    resume?.let { action ->
                        DropdownMenuItem(
                            text = { Text("Lanjutkan") },
                            leadingIcon = { Icon(Icons.Outlined.PlayArrow, null) },
                            onClick = { open = false; action() },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Batalkan", color = destructive) },
                        leadingIcon = { Icon(Icons.Outlined.Close, null, tint = destructive) },
                        onClick = { open = false; cancel() },
                    )
                }
                JobState.FAILED, JobState.CANCELLED -> {
                    DropdownMenuItem(
                        text = { Text("Coba lagi") },
                        leadingIcon = { Icon(Icons.Outlined.Refresh, null) },
                        onClick = { open = false; retry() },
                    )
                    remove?.let { action ->
                        DropdownMenuItem(
                            text = { Text("Hapus", color = destructive) },
                            leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = destructive) },
                            onClick = { open = false; action() },
                        )
                    }
                }
                JobState.COMPLETED -> {
                    // Grup dan urutan sama dengan menu baris Koleksi agar panel terbaca seragam.
                    var currentGroup: String? = null
                    completedSpecs.forEach { spec ->
                        if (spec.group != null && spec.group != currentGroup) {
                            Text(
                                spec.group,
                                Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            currentGroup = spec.group
                        }
                        val isDestructive = MediaCardPlan.destructive(spec.kind)
                        DropdownMenuItem(
                            text = {
                                Text(
                                    MediaCardPlan.label(spec.kind, job.mode == MediaMode.AUDIO),
                                    color = if (isDestructive) destructive else Color.Unspecified,
                                )
                            },
                            onClick = { open = false; onCompletedAction(spec.kind) },
                            enabled = completedEnabled(spec.kind),
                            leadingIcon = {
                                Icon(
                                    MediaCardPlan.icon(spec.kind),
                                    null,
                                    tint = if (isDestructive) destructive else LocalContentColor.current,
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun JobCard(job: DownloadJob, cancel: () -> Unit, retry: () -> Unit, modifier: Modifier = Modifier, remove: (() -> Unit)? = null, pause: (() -> Unit)? = null, resume: (() -> Unit)? = null, refetchLyrics: ((String) -> Unit)? = null, play: (() -> Unit)? = null, searchLyrics: ((String) -> Unit)? = null, enqueue: (() -> Unit)? = null, playNext: (() -> Unit)? = null, editLyricTiming: (() -> Unit)? = null, highlighted: Boolean = false, compact: Boolean = false, queuedHint: String? = null) {
    val context = LocalContext.current
    var openError by remember { mutableStateOf<String?>(null) }
    // Cyberpunk memakai palet tetapnya: aksen sampul tidak mengganti warna tema.
    val accent=if (LocalCyberpunkTheme.current) MaterialTheme.colorScheme.primary else rememberCoverAccent(job.coverPath)
    val song=job.songIdentity()
    val audio = job.mode == MediaMode.AUDIO
    val attachments = attachmentUris(job.sidecarUris)
    // Aksi kartu selesai dipakai di dua tempat: menu titik tiga baris ringkas atau deret bawah.
    val completedSpecs = MediaCardPlan.history(
        audio = audio,
        hasThumbnail = attachments.containsKey(ATTACHMENT_THUMBNAIL),
        hasSubtitle = hasSubtitleAttachment(audio, job.sidecarUris),
        hasLyrics = job.lyricStatus == LyricStatus.SAVED,
    ).filter { spec ->
        // Aksi hanya muncul bila pemanggil menyediakan jalurnya.
        when (spec.kind) {
            MediaActionKind.PLAY -> play != null
            MediaActionKind.FIND_LYRICS -> searchLyrics != null
            MediaActionKind.ENQUEUE -> enqueue != null
            MediaActionKind.PLAY_NEXT -> playNext != null
            MediaActionKind.EDIT_LYRIC_TIMING -> editLyricTiming != null
            MediaActionKind.DELETE -> remove != null
            else -> true
        }
    }
    val completedEnabled: (MediaActionKind) -> Boolean = { kind ->
        when (kind) {
            MediaActionKind.PLAY, MediaActionKind.OPEN, MediaActionKind.SHARE,
            MediaActionKind.FIND_LYRICS -> job.outputUri != null
            else -> true
        }
    }
    val onCompletedAction: (MediaActionKind) -> Unit = { kind ->
        when (kind) {
            MediaActionKind.PLAY -> play?.invoke()
            MediaActionKind.ENQUEUE -> enqueue?.invoke()
            MediaActionKind.PLAY_NEXT -> playNext?.invoke()
            MediaActionKind.OPEN -> openError = launchFile(context, job, false)
            MediaActionKind.SHARE -> openError = launchFile(context, job, true)
            MediaActionKind.FIND_LYRICS -> searchLyrics?.invoke(job.id)
            MediaActionKind.EDIT_LYRIC_TIMING -> editLyricTiming?.invoke()
            MediaActionKind.REDOWNLOAD -> retry()
            MediaActionKind.DELETE -> remove?.invoke()
            MediaActionKind.OPEN_THUMBNAIL -> attachments[ATTACHMENT_THUMBNAIL]?.let {
                openError = openSidecar(context, it, ATTACHMENT_THUMBNAIL)
            }
            MediaActionKind.OPEN_SUBTITLE -> attachments.entries
                .firstOrNull { it.key != ATTACHMENT_THUMBNAIL }
                ?.let { (sidecarKind, uri) -> openError = openSidecar(context, uri, sidecarKind) }
            else -> Unit
        }
    }
    val completedActions: @Composable () -> Unit = {
        MediaActionBar(
            audio = audio,
            compact = compact,
            specs = completedSpecs,
            enabled = completedEnabled,
            onClick = onCompletedAction,
        )
    }
    Card(
        modifier.fillMaxWidth().clickable(
            enabled = job.state == JobState.COMPLETED && !job.outputUri.isNullOrBlank() && play != null,
            onClickLabel = if (job.mode == MediaMode.AUDIO) "Putar lagu" else "Putar video",
        ) { play?.invoke() },
        colors = mediaCardColors(accent),
        border = if (highlighted) BorderStroke(2.dp, accent) else null,
    ) {
        Column(
            Modifier.padding(if (compact) 12.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                CoverThumb(job.coverPath, job.thumbnailUrl, job.mode, Modifier.size(if (compact) 52.dp else 56.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        Format.musicLabel(song),
                        style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                        fontWeight = if (compact) FontWeight.SemiBold else FontWeight.Bold,
                        maxLines = if (compact) 1 else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val credit=song.artist.orEmpty().ifBlank { song.remixer }
                    if (compact) {
                        // Satu baris keterangan seragam dengan daftar Koleksi: artis · opsi unduhan · platform.
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            PlatformBrandLogo(job.sourcePlatform, Modifier.size(14.dp))
                            Text(
                                listOfNotNull(credit.takeIf { it.isNotBlank() }, formatMeta(job), job.sourcePlatform.label)
                                    .joinToString(" · "),
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        if (credit.isNotBlank()) Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Outlined.Person,null,Modifier.size(14.dp)); Text(credit,style=MaterialTheme.typography.bodySmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                        }
                        // Platform asal tautan (mis. SoundCloud, TikTok) + ikonnya — dikirim oleh Antrean & Riwayat (P2).
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            PlatformBrandLogo(job.sourcePlatform, Modifier.size(14.dp))
                            Text(
                                formatMeta(job) + " · ${job.sourcePlatform.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                // Baris ringkas: satu panel ⋮ untuk semua status — Antrean, Riwayat, dan Koleksi seragam.
                when {
                    compact -> JobRowMenu(
                        job = job,
                        pause = pause,
                        resume = resume,
                        cancel = cancel,
                        retry = retry,
                        remove = remove,
                        completedSpecs = if (job.state == JobState.COMPLETED) completedSpecs else emptyList(),
                        completedEnabled = completedEnabled,
                        onCompletedAction = onCompletedAction,
                    )
                    else -> StateChip(job.state)
                }
            }
            when (job.state) {
                JobState.RUNNING -> {
                    if (job.progress >= 0f) {
                        LinearProgressIndicator(
                            progress = { (job.progress / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp), color=accent, trackColor=MaterialTheme.colorScheme.surfaceContainerHighest,
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(6.dp),color=accent,trackColor=MaterialTheme.colorScheme.surfaceContainerHighest)
                    }
                    val transferring = DownloadPhase.isTransfer(job.phase)
                    val speed = if (transferring) Format.speedLabel(job.speed) else null
                    val eta = if (transferring) Format.eta(job.eta) else ""
                    val parts = listOfNotNull(
                        DownloadPhase.label(job.phase),
                        job.progress.takeIf { it >= 0f }?.let { "${it.toInt()}%" },
                        speed,
                        eta.takeIf { it.isNotBlank() }?.let { "sisa $it" },
                    )
                    Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                JobState.COMPLETED -> Text(
                    // Waktu publikasi sungguhan; baris lama (sebelum migrasi 5) jatuh ke createdAt (BUG-023).
                    "Selesai · ${SimpleDateFormat("dd MMM yyyy · HH:mm", Locale.forLanguageTag("id")).format(Date(job.completedAt.takeIf { it > 0 } ?: job.createdAt))}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
                JobState.FAILED -> {
                    JobFailureDetails(job)
                    job.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                    if (job.partialBytes > 0) Text(
                        "${Format.bytes(job.partialBytes)} disimpan; Coba lagi memeriksa dukungan lanjut dari sumber.",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (job.resumeNotice.isNotBlank()) Text(job.resumeNotice, style = MaterialTheme.typography.labelSmall)

                }
                JobState.QUEUED -> Text(queuedHint ?: "Menunggu giliran · antrean berjalan otomatis", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                JobState.PAUSED -> {
                    if (job.progress >= 0f) {
                        LinearProgressIndicator(
                            progress = { (job.progress / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp), color=accent, trackColor=MaterialTheme.colorScheme.surfaceContainerHighest,
                        )
                    }
                    val position = if (job.progress >= 0f) " · ${job.progress.toInt()}%" else ""
                    Text("Dijeda · ${DownloadPhase.label(job.phase)}$position · ketuk Lanjutkan untuk melanjutkan", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                JobState.CANCELLED -> Text("Dibatalkan oleh kamu", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (job.state != JobState.FAILED && job.resumeNotice.isNotBlank())
                Text(job.resumeNotice, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (job.state == JobState.COMPLETED) job.outputUri?.let { raw ->
                AttachmentInfo(raw, job.mode == MediaMode.AUDIO, sidecars = job.sidecarUris,
                    revision = job.lyricStatus to job.completedAt)
            }
            // Status lirik terpisah dari status audio: audio sukses tetap "Selesai" walau lirik tidak ada (BUG-014).
            if (job.processingNotice.isNotBlank()) Text(job.processingNotice, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            if (job.state == JobState.COMPLETED && job.mode == MediaMode.AUDIO && job.lyricStatus.isNotBlank() && job.lyricStatus != LyricStatus.SAVED) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Icon(
                        if (job.lyricStatus == LyricStatus.SAVED) Icons.Outlined.Lyrics else Icons.Outlined.Warning,
                        null,
                        Modifier.size(15.dp),
                        tint = when (job.lyricStatus) {
                            LyricStatus.SAVED -> MaterialTheme.colorScheme.secondary
                            LyricStatus.NETWORK, LyricStatus.SAVE_FAILED -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Text(
                        LyricStatus.label(job.lyricStatus),
                        style = MaterialTheme.typography.labelMedium,
                        color = when (job.lyricStatus) {
                            LyricStatus.SAVED -> MaterialTheme.colorScheme.secondary
                            LyricStatus.NETWORK, LyricStatus.SAVE_FAILED -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.weight(1f),
                    )
                    if (id.local.tubeflow.core.FailureDetails.isLyricFailure(job.lyricStatus)) {
                        JobFailureDetails(job, lyrics = true, compact = true)
                    }
                    if (refetchLyrics != null && LyricStatus.retryable(job.lyricStatus)) {
                        IconAction(Icons.Outlined.Refresh, "Cari ulang", { refetchLyrics(job.id) })
                    }
                }
            }
            openError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            // Baris ringkas menaruh semua aksi di ujung baris; hanya kartu besar memakai deret ikon bawah.
            if (!compact) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                when (job.state) {
                    JobState.QUEUED, JobState.RUNNING -> {
                        pause?.let { onClick -> IconAction(Icons.Outlined.Pause, "Jeda", onClick) }
                        IconAction(Icons.Outlined.Close, "Batalkan", cancel, destructive = true)
                    }
                    JobState.PAUSED -> {
                        resume?.let { onClick -> IconAction(Icons.Outlined.PlayArrow, "Lanjutkan", onClick) }
                        IconAction(Icons.Outlined.Close, "Batalkan", cancel, destructive = true)
                    }
                    JobState.FAILED, JobState.CANCELLED -> {
                        IconAction(Icons.Outlined.Refresh, "Coba lagi", retry)
                        remove?.let { IconAction(Icons.Outlined.Delete, "Hapus", it, destructive = true) }
                    }
                    JobState.COMPLETED -> completedActions()
                }
            }
        }
    }
}
