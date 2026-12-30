package id.local.tubeflow.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Typeface
import android.media.AudioManager
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.LayoutInflater
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.FastRewind
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.ScreenLockLandscape
import androidx.compose.material.icons.outlined.ScreenLockPortrait
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SurroundSound
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.net.toUri
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import id.local.tubeflow.core.VideoAspect
import id.local.tubeflow.core.VideoBrightnessMode
import id.local.tubeflow.core.Format
import id.local.tubeflow.core.MediaMode
import id.local.tubeflow.core.VideoBrightnessPolicy
import id.local.tubeflow.core.VideoVolumePolicy
import id.local.tubeflow.core.VideoAudioEffect
import id.local.tubeflow.core.VideoDecoderMode
import id.local.tubeflow.core.VideoEnhance
import id.local.tubeflow.core.VideoEqualizer
import id.local.tubeflow.core.VideoOrientation
import id.local.tubeflow.core.SettingsStore
import id.local.tubeflow.core.VideoPip
import id.local.tubeflow.core.WatchAlerts
import id.local.tubeflow.core.VideoPlayback
import id.local.tubeflow.core.VideoPlayerViewModel
import id.local.tubeflow.core.VideoRepeat
import id.local.tubeflow.core.VideoScreenshot
import id.local.tubeflow.core.VideoSubtitle
import id.local.tubeflow.core.VideoSubtitleBackground
import id.local.tubeflow.core.VideoSubtitlePosition
import id.local.tubeflow.core.VideoSubtitleSize
import id.local.tubeflow.core.VideoSubtitleStyle
import id.local.tubeflow.ui.theme.LocalTransformersTheme
import kotlin.math.abs
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoOptionsSheet(
    kind: VideoSheet,
    state: VideoPlayerViewModel.State,
    video: VideoPlayerViewModel,
    orientation: VideoOrientation,
    supportsPip: Boolean,
    brightnessOverride: Float,
    onPickSubtitle: () -> Unit,
    onScreenshot: () -> Unit,
    onOpen: (VideoSheet) -> Unit,
    onOrientation: (VideoOrientation) -> Unit,
    onEnterPip: () -> Unit,
    onLock: () -> Unit,
    onDismiss: () -> Unit,
) {
    val host = LocalActivity.current
    val transformers = LocalTransformersTheme.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = if (transformers) CutCornerShape(topStart = 28.dp, topEnd = 0.dp, bottomEnd = 0.dp, bottomStart = 0.dp) else BottomSheetDefaults.ExpandedShape,
        containerColor = playerSheet(),
        contentColor = PlayerContent,
        dragHandle = {
            if (transformers) {
                Box(
                    Modifier.padding(top = 10.dp, bottom = 2.dp).width(48.dp).height(4.dp).background(
                        Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.primary)),
                        CutCornerShape(topStart = 2.dp, bottomEnd = 2.dp),
                    ),
                )
            } else {
                BottomSheetDefaults.DragHandle(color = PlayerContent.copy(alpha = 0.4f))
            }
        },
    ) {
        VideoDialogBrightness((LocalView.current.parent as? DialogWindowProvider)?.window, brightnessOverride)
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 20.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (kind != VideoSheet.MORE) {
                    IconButton(onClick = { onOpen(VideoSheet.MORE) }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Kembali", tint = PlayerContent)
                    }
                }
                Text(
                    when (kind) {
                        VideoSheet.SPEED -> "Kecepatan putar"
                        VideoSheet.SUBTITLES -> "Subtitle"
                        VideoSheet.AUDIO -> "Track audio"
                        VideoSheet.QUALITY -> "Kualitas video"
                        VideoSheet.DISPLAY -> "Tampilan"
                        VideoSheet.EFFECTS -> "Suara & gambar"
                        VideoSheet.DECODER -> "Dekoder video"
                        // Bilah atas sudah menyebut posisi; lembar ini mengulanginya agar pengguna
                        // tidak perlu menutup sheet untuk tahu sedang di video ke berapa.
                        VideoSheet.QUEUE -> if (state.queueSize > 1) {
                            "Antrean video · ${state.queueIndex + 1} dari ${state.queueSize}"
                        } else {
                            "Antrean video"
                        }
                        VideoSheet.MORE -> "Opsi pemutar"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = if (kind == VideoSheet.MORE) 16.dp else 4.dp),
                )
            }
            when (kind) {
                VideoSheet.SPEED -> {
                    SheetSection("Kecepatan")
                    FlowRow(
                        Modifier.fillMaxWidth().padding(horizontal = UiSpacing.screen),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VideoPlayback.speeds.forEach { speed ->
                            ChoicePill(
                                label = VideoPlayback.speedLabel(speed),
                                selected = abs(state.speed - speed) < 0.001f,
                                onClick = { video.setSpeed(speed) },
                            )
                        }
                    }
                }
                VideoSheet.SUBTITLES -> {
                    SheetChoice(
                        label = "Nonaktif",
                        selected = state.subtitlesDisabled,
                        onClick = { video.disableSubtitles(); onDismiss() },
                    )
                    SheetChoice(
                        label = "Otomatis",
                        selected = !state.subtitlesDisabled && state.textTracks.none { it.selected },
                        onClick = { video.automaticTracks(androidx.media3.common.C.TRACK_TYPE_TEXT); onDismiss() },
                    )
                    SheetSection("Subtitle tambahan")
                    OutlinedButton(
                        onClick = onPickSubtitle,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = UiSpacing.screen),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PlayerContent),
                    ) {
                        Text("Pilih berkas SRT / VTT / ASS / TTML")
                    }
                    if (state.textTracks.isEmpty()) {
                        SheetHint("Subtitle belum terbaca. Tunggu video siap, lalu buka lagi.")
                    } else {
                        SheetSection("Tersedia")
                        state.textTracks.forEach { track ->
                            SheetChoice(
                                label = track.label,
                                selected = !state.subtitlesDisabled && track.selected,
                                onClick = { video.selectSubtitle(track); onDismiss() },
                            )
                        }
                    }
                    SheetSection("Ukuran teks")
                    FlowRow(
                        Modifier.fillMaxWidth().padding(horizontal = UiSpacing.screen),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VideoSubtitleSize.entries.forEach { size ->
                            ChoicePill(size.label, state.subtitleSize == size) { video.setSubtitleSize(size) }
                        }
                    }
                    SheetSection("Gaya teks")
                    FlowRow(
                        Modifier.fillMaxWidth().padding(horizontal = UiSpacing.screen),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VideoSubtitleStyle.entries.forEach { style ->
                            ChoicePill(style.label, state.subtitleStyle == style) { video.setSubtitleStyle(style) }
                        }
                    }
                    SheetSection("Posisi vertikal")
                    FlowRow(
                        Modifier.fillMaxWidth().padding(horizontal = UiSpacing.screen),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VideoSubtitlePosition.entries.forEach { position ->
                            ChoicePill(position.label, state.subtitlePosition == position) {
                                video.setSubtitlePosition(position)
                            }
                        }
                    }
                    SheetSection("Latar teks")
                    FlowRow(
                        Modifier.fillMaxWidth().padding(horizontal = UiSpacing.screen),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VideoSubtitleBackground.entries.forEach { background ->
                            ChoicePill(background.label, state.subtitleBackground == background) {
                                video.setSubtitleBackground(background)
                            }
                        }
                    }
                    SheetHint("Transparan menyisakan garis tepi saja, sehingga kotak latar tidak menutupi bagian video.")
                    SheetSection("Delay subtitle")
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = UiSpacing.screen),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { video.adjustSubtitleDelay(-VideoPlayback.SUBTITLE_DELAY_STEP_MS) },
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PlayerContent),
                        ) { Text("−0,25 dtk") }
                        Text(
                            VideoPlayback.subtitleDelayLabel(state.subtitleDelayMs),
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelLarge,
                            color = PlayerContent,
                        )
                        OutlinedButton(
                            onClick = { video.adjustSubtitleDelay(VideoPlayback.SUBTITLE_DELAY_STEP_MS) },
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PlayerContent),
                        ) { Text("+0,25 dtk") }
                    }
                    if (state.subtitleDelayMs != 0) {
                        TextButton(
                            onClick = video::resetSubtitleDelay,
                            modifier = Modifier.padding(horizontal = 10.dp),
                        ) { Text("Kembalikan ke 0", color = PlayerContent) }
                    }
                    SheetHint("Positif membuat subtitle lebih lambat, negatif lebih cepat. Berlaku untuk subtitle sidecar maupun track di dalam video.")
                }
                VideoSheet.QUALITY -> {
                    SheetSection("Resolusi streaming")
                    if (state.streamQualities.isEmpty()) {
                        SheetHint("Pilihan resolusi hanya tersedia untuk video streaming yang menyediakan beberapa mutu.")
                    } else {
                        SheetChoice(
                            label = if (state.streamAutoHeight > 0) "Otomatis (${state.streamAutoHeight}p)" else "Otomatis",
                            selected = state.streamQualityHeight == 0,
                            onClick = { video.setStreamQuality(0); onDismiss() },
                        )
                        state.streamQualities.forEach { variant ->
                            SheetChoice(
                                label = "${variant.height}p",
                                selected = state.streamQualityHeight == variant.height,
                                onClick = { video.setStreamQuality(variant.height); onDismiss() },
                            )
                        }
                        SheetHint("Otomatis memilih hingga 720p agar hemat data. Resolusi lebih tinggi memakai data dan memori lebih besar; pemutaran dilanjutkan dari posisi yang sama.")
                    }
                }
                VideoSheet.AUDIO -> {
                    SheetChoice(
                        label = "Otomatis",
                        selected = !state.audioTracks.any { it.selected },
                        onClick = { video.automaticTracks(androidx.media3.common.C.TRACK_TYPE_AUDIO); onDismiss() },
                    )
                    state.audioTracks.forEach { track ->
                        SheetChoice(
                            label = track.label,
                            selected = track.selected,
                            onClick = { video.selectAudio(track); onDismiss() },
                        )
                    }
                    if (state.audioTracks.isEmpty()) SheetHint("Track audio belum terbaca.")
                }
                VideoSheet.DISPLAY -> {
                    SheetSection(androidx.compose.ui.res.stringResource(id.local.tubeflow.R.string.video_brightness_title))
                    FlowRow(
                        Modifier.fillMaxWidth().padding(horizontal = UiSpacing.screen),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ChoicePill(androidx.compose.ui.res.stringResource(id.local.tubeflow.R.string.video_brightness_auto), state.brightnessMode == VideoBrightnessMode.AUTO) {
                            video.setBrightnessMode(VideoBrightnessMode.AUTO, currentVideoBrightness(host))
                        }
                        ChoicePill(androidx.compose.ui.res.stringResource(id.local.tubeflow.R.string.video_brightness_manual), state.brightnessMode == VideoBrightnessMode.MANUAL) {
                            video.setBrightnessMode(VideoBrightnessMode.MANUAL, currentVideoBrightness(host))
                        }
                    }
                    if (state.brightnessMode == VideoBrightnessMode.MANUAL) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = UiSpacing.screen), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(UiSpacing.item)) {
                            Text("${(state.manualBrightness * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                            Scrubber(value = state.manualBrightness * 100, duration = 100f,
                                onScrub = { video.setManualBrightness(it / 100, persist = false) },
                                onScrubFinished = { video.setManualBrightness(video.state.value.manualBrightness) },
                                contentColor = MaterialTheme.colorScheme.primary, touchHeight = 48.dp,
                                contentDescription = androidx.compose.ui.res.stringResource(id.local.tubeflow.R.string.video_brightness_title),
                                modifier = Modifier.weight(1f))
                        }
                    }
                    SheetHint(androidx.compose.ui.res.stringResource(if (state.brightnessMode == VideoBrightnessMode.AUTO)
                        id.local.tubeflow.R.string.video_brightness_auto_help else id.local.tubeflow.R.string.video_brightness_manual_help))
                    SheetSection("Rasio layar")
                    FlowRow(
                        Modifier.fillMaxWidth().padding(horizontal = UiSpacing.screen),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VideoAspect.entries.forEach { aspect ->
                            ChoicePill(aspect.label, state.aspect == aspect) { video.setAspect(aspect) }
                        }
                    }
                    SheetHint(
                        when (state.aspect) {
                            VideoAspect.PERCENT_100 -> "Ukuran piksel asli 1:1. Pada video beresolusi tinggi, sebagian gambar bisa keluar dari layar."
                            VideoAspect.FIT -> "Seluruh gambar terlihat. Bilah hitam hanya muncul bila bentuk video berbeda dari layar."
                            VideoAspect.STRETCH -> "Memenuhi seluruh layar tanpa memotong gambar; rasio video ikut direntangkan."
                            VideoAspect.CROP -> "Memenuhi seluruh layar dengan memotong tepi gambar secara merata di tengah."
                        },
                    )
                    SheetSection("Rotasi layar")
                    FlowRow(
                        Modifier.fillMaxWidth().padding(horizontal = UiSpacing.screen),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VideoOrientation.entries.forEach { option ->
                            ChoicePill(option.label, orientation == option) { onOrientation(option) }
                        }
                    }
                    SheetHint("Otomatis mengikuti sensor dan mengabaikan kunci rotasi sistem saat pemutar terbuka.")
                    SheetSection("Ulangi")
                    FlowRow(
                        Modifier.fillMaxWidth().padding(horizontal = UiSpacing.screen),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VideoRepeat.entries.forEach { repeat ->
                            ChoicePill(repeat.label, state.repeat == repeat) { video.setRepeat(repeat) }
                        }
                    }
                }
                VideoSheet.EFFECTS -> {
                    SheetSection(androidx.compose.ui.res.stringResource(id.local.tubeflow.R.string.video_volume_boost_title))
                    FlowRow(Modifier.fillMaxWidth().padding(horizontal = UiSpacing.screen),
                        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        VideoVolumePolicy.steps.forEach { db ->
                            ChoicePill(if (db == 0) androidx.compose.ui.res.stringResource(id.local.tubeflow.R.string.video_volume_normal)
                                else androidx.compose.ui.res.stringResource(id.local.tubeflow.R.string.video_volume_boost_db, db), state.volumeBoostDb == db) {
                                video.setVolumeBoost(db)
                            }
                        }
                    }
                    SheetHint(androidx.compose.ui.res.stringResource(when {
                        state.volumeBoostDb == 0 -> id.local.tubeflow.R.string.video_volume_boost_help
                        state.volumeBoostAvailable == false -> id.local.tubeflow.R.string.video_volume_boost_unavailable
                        state.volumeBoostAvailable == true -> id.local.tubeflow.R.string.video_volume_boost_active
                        else -> id.local.tubeflow.R.string.video_volume_boost_pending
                    }))
                    SheetSection("Equalizer")
                    FlowRow(
                        Modifier.fillMaxWidth().padding(horizontal = UiSpacing.screen),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VideoEqualizer.entries.forEach { preset ->
                            ChoicePill(preset.label, state.equalizer == preset) { video.setEqualizer(preset) }
                        }
                    }
                    SheetSection("Efek audio")
                    FlowRow(
                        Modifier.fillMaxWidth().padding(horizontal = UiSpacing.screen),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VideoAudioEffect.entries.forEach { effect ->
                            ChoicePill(effect.label, state.audioEffect == effect) { video.setAudioEffect(effect) }
                        }
                    }
                    SheetHint("Bass Boost dan Ruang bergantung pada dukungan audiofx perangkat. Equalizer video terpisah dari equalizer lagu.")
                    SheetSection("Smart Enhance")
                    if (id.local.tubeflow.core.PlaybackPower.saving) SheetHint(androidx.compose.ui.res.stringResource(id.local.tubeflow.R.string.power_saver_effects))
                    FlowRow(
                        Modifier.fillMaxWidth().padding(horizontal = UiSpacing.screen),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VideoEnhance.entries.forEach { preset ->
                            ChoicePill(preset.label, state.enhance == preset) { video.setEnhance(preset) }
                        }
                    }
                    SheetHint("Warna dan kontras diproses di GPU. Jika perangkat tidak mendukung efek video, video tetap diputar tanpa efek.")
                }
                VideoSheet.DECODER -> {
                    VideoDecoderMode.entries.forEach { mode ->
                        SheetChoice(
                            label = when (mode) {
                                VideoDecoderMode.AUTO -> "Otomatis · perangkat lalu software"
                                VideoDecoderMode.HARDWARE -> "Perangkat saja"
                                VideoDecoderMode.SOFTWARE -> "Software (FFmpeg/dav1d)"
                            },
                            selected = state.decoderMode == mode,
                            onClick = { video.setDecoderMode(mode) },
                        )
                    }
                    SheetHint("Mengganti dekoder membuka ulang video pada posisi yang sama. Mode Perangkat tidak jatuh ke software otomatis; dari layar error tersedia tombol Coba dekoder software.")
                }
                VideoSheet.QUEUE -> {
                    // Baris memakai QueueRow yang sama dengan antrean audio (sampul, judul,
                    // status lampiran, label "Sedang diputar"); warna tetap palet pemutar.
                    LazyColumn(
                        Modifier.fillMaxWidth().heightIn(max = 360.dp).padding(horizontal = UiSpacing.screen),
                        state = rememberQueueListState(state),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 8.dp),
                    ) {
                        videoQueueItems(state) {
                            video.jumpTo(it)
                            onDismiss()
                        }
                    }
                    if (state.queueSize <= 1) {
                        SheetHint("Belum ada video lain di antrean. Antrean diisi dari Koleksi atau Riwayat.")
                    }
                }
                VideoSheet.MORE -> {
                    val audioLabel = state.audioTracks.firstOrNull { it.selected }?.label ?: "Otomatis"
                    val subtitleLabel = when {
                        state.subtitlesDisabled -> "Nonaktif"
                        else -> state.textTracks.firstOrNull { it.selected }?.label ?: "Otomatis"
                    }
                    SheetChoice("Kecepatan · ${VideoPlayback.speedLabel(state.speed)}", false) { onOpen(VideoSheet.SPEED) }
                    SheetChoice("Subtitle · $subtitleLabel", false) { onOpen(VideoSheet.SUBTITLES) }
                    SheetChoice("Track audio · $audioLabel", false) { onOpen(VideoSheet.AUDIO) }
                    if (state.streamQualities.isNotEmpty()) {
                        val qualityLabel = when {
                            state.streamQualityHeight > 0 -> "${state.streamQualityHeight}p"
                            state.streamAutoHeight > 0 -> "Otomatis (${state.streamAutoHeight}p)"
                            else -> "Otomatis"
                        }
                        SheetChoice("Kualitas · $qualityLabel", false) { onOpen(VideoSheet.QUALITY) }
                    }
                    SheetSection("Gambar & suara")
                    SheetChoice("Tampilan · ${state.aspect.label} · ${orientation.label}", false) { onOpen(VideoSheet.DISPLAY) }
                    SheetChoice("Equalizer & efek audio · ${state.equalizer.label} · ${state.audioEffect.label}", false) {
                        onOpen(VideoSheet.EFFECTS)
                    }
                    SheetChoice("Smart Enhance · ${state.enhance.label}", false) { onOpen(VideoSheet.EFFECTS) }
                    SheetChoice("Dekoder · ${state.decoderMode.label}", false) { onOpen(VideoSheet.DECODER) }
                    SheetChoice("Antrean · ${state.queueIndex + 1} dari ${state.queueSize}", false) { onOpen(VideoSheet.QUEUE) }
                    SheetSection("Tangkapan & jendela")
                    SheetChoice("Ambil screenshot", false, onScreenshot)
                    SheetChoice("Kunci kontrol", false, onLock)
                    if (supportsPip) {
                        SheetChoice("Putar di jendela kecil", false, onEnterPip)
                    }
                    SheetHint("Tombol cepat di bawah pemutar berputar satu ketuk. Audio tetap memakai pemutar lagu terpisah; menutup video tidak mengubah antrean audio.")
                }
            }
        }
    }
}

/**
 * Antrean video sebagai kartu di sisi kanan pemutar, bukan lembar bawah yang menutupi gambar.
 * Baris memakai QueueRow yang sama dengan antrean audio/video agar konsisten.
 */
@Composable
internal fun VideoQueuePanel(
    state: VideoPlayerViewModel.State,
    onJump: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Lebar harus dihitung sebelum modifier width; `fillMaxWidth().widthIn(max=...)`
        // tidak bisa mengecilkan lagi karena fillMaxWidth sudah mengunci minimum.
        val panelWidth = id.local.tubeflow.core.VideoPlayback.queuePanelWidthDp(maxWidth.value).dp
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)).clickable(onClick = onDismiss),
        )
        Surface(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                // Panel ringkas: di portrait memakai 76% layar, sedangkan di lanskap lebarnya
                // dibatasi 320 dp supaya gambar yang sedang diputar tidak tertutup separuh layar.
                .width(panelWidth)
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .pointerInput(Unit) { detectTapGestures { } },
            color = playerSheet(),
            contentColor = PlayerContent,
            shape = MaterialTheme.shapes.large,
            shadowElevation = 18.dp,
        ) {
            Column(Modifier.fillMaxSize().padding(vertical = 8.dp)) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "Antrean video",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "${state.queueIndex + 1} dari ${state.queueSize} · ketuk untuk memutar",
                            style = MaterialTheme.typography.labelSmall,
                            color = PlayerMuted,
                        )
                    }
                    TextButton(onClick = onDismiss) { Text("Tutup", color = PlayerContent) }
                }
                LazyColumn(
                    Modifier.fillMaxWidth().weight(1f),
                    state = rememberQueueListState(state),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    videoQueueItems(state, onJump)
                }
            }
        }
    }
}

/** Playlist panjang dibuka langsung di video yang sedang diputar. */
@Composable
private fun rememberQueueListState(state: VideoPlayerViewModel.State): LazyListState =
    rememberLazyListState(initialFirstVisibleItemIndex = state.playlist?.index ?: 0)

/**
 * Isi antrean, dipakai lembar bawah dan panel samping. Playlist/Mix menampilkan seluruh daftarnya
 * walau pemutar hanya memegang item aktif; status lampiran tidak diperiksa untuk tautan streaming.
 */
private fun LazyListScope.videoQueueItems(state: VideoPlayerViewModel.State, onJump: (Int) -> Unit) {
    val playlist = state.playlist
    if (playlist != null) {
        itemsIndexed(playlist.items, key = { index, item -> "${item.id}#$index" }) { index, item ->
            QueueRow(
                coverPath = "",
                mode = MediaMode.VIDEO,
                title = item.title,
                current = index == playlist.index,
                accent = playerAccent(),
                containerColor = playerSheet(),
                contentColor = PlayerContent,
                metaColor = PlayerMuted,
                meta = listOf(
                    item.uploader,
                    if (item.durationSeconds > 0) Format.duration(item.durationSeconds) else "",
                ).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { null },
                onClick = { onJump(index) },
            )
        }
        return
    }
    itemsIndexed(state.entries, key = { index, entry -> "${entry.uri}#$index" }) { index, entry ->
        QueueRow(
            coverPath = "",
            mode = MediaMode.VIDEO,
            title = entry.displayTitle,
            current = index == state.index,
            accent = playerAccent(),
            containerColor = playerSheet(),
            contentColor = PlayerContent,
            metaColor = PlayerMuted,
            onClick = { onJump(index) },
            attachments = {
                AttachmentInfo(entry.uri, false, sidecars = entry.subtitles.joinToString("\n") { "sub|${it.uri}" })
            },
        )
    }
}

@Composable
private fun SheetSection(text: String) {
    Text(
        text,
        Modifier.padding(start = UiSpacing.screen, end = UiSpacing.screen, top = 10.dp, bottom = 4.dp),
        style = MaterialTheme.typography.labelMedium,
        color = PlayerMuted,
    )
}

@Composable
private fun SheetHint(text: String) {
    Text(
        text,
        Modifier.padding(horizontal = UiSpacing.screen, vertical = 12.dp),
        style = MaterialTheme.typography.bodySmall,
        color = PlayerMuted,
    )
}

@Composable
private fun SheetChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick).padding(horizontal = UiSpacing.screen, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = PlayerContent,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (selected) Icon(Icons.Outlined.Check, null, tint = playerAccent())
    }
}

@Composable
private fun ChoicePill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 48.dp).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = if (selected) PlayerContent else Color.Transparent,
            contentColor = if (selected) PlayerBackground else PlayerContent,
            border = if (selected) null else BorderStroke(1.dp, PlayerContent.copy(alpha = 0.35f)),
        ) {
            Text(
                label,
                Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
