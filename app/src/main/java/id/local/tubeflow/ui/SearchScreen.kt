package id.local.tubeflow.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import id.local.tubeflow.core.Format
import id.local.tubeflow.core.InspectionPhase
import id.local.tubeflow.core.MediaMode
import id.local.tubeflow.core.PlatformSearch
import id.local.tubeflow.core.PlatformSearchState
import id.local.tubeflow.core.SearchCollection
import id.local.tubeflow.core.SearchPlatform
import id.local.tubeflow.core.SearchRow
import id.local.tubeflow.core.VideoMetadata

/**
 * Pencarian video langsung dari aplikasi. Platform bisa diganti sebelum atau sesudah mencari;
 * mengetuk hasil langsung memutar lewat jalur streaming, sedangkan menu ⋮ menyediakan unduhan
 * cepat dan "Pilih format…" yang mengisi kolom tautan Download. Mengetuk playlist atau Mix memutar
 * seluruh isinya berurutan; menu ⋮-nya menyediakan unduh semua dan pemilih video.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    state: PlatformSearchState,
    onPlatform: (SearchPlatform) -> Unit,
    onSearch: (String) -> Unit,
    onCancel: () -> Unit,
    onClose: () -> Unit,
    onPick: (String) -> Unit,
    onDownload: (VideoMetadata, MediaMode) -> Unit,
    onPlay: (VideoMetadata) -> Unit,
    onPlayCollection: (SearchCollection) -> Unit,
    onDownloadCollection: (SearchCollection, MediaMode) -> Unit,
    onPickCollection: (SearchCollection) -> Unit,
) {
    var keyword by rememberSaveable { mutableStateOf(state.query) }
    BackHandler { onClose() }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(
                title = { Text("Cari video", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, "Tutup pencarian") }
                },
            )
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = UiSpacing.screen),
                verticalArrangement = Arrangement.spacedBy(UiSpacing.item),
            ) {
                OutlinedTextField(
                    value = keyword,
                    onValueChange = { keyword = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Kata kunci") },
                    placeholder = { Text("Judul lagu, video, atau channel") },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch(keyword) }),
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (keyword.isNotEmpty()) IconButton(onClick = { keyword = "" }) {
                                Icon(Icons.Outlined.Close, "Hapus teks")
                            }
                            TextButton(
                                onClick = { onSearch(keyword) },
                                enabled = !state.busy && PlatformSearch.ready(keyword),
                            ) { Text("Cari") }
                        }
                    },
                )
                ScrollRow {
                    SearchPlatform.entries.forEach { platform ->
                        FilterChip(
                            selected = state.platform == platform,
                            onClick = { onPlatform(platform) },
                            enabled = !state.busy,
                            label = { Text(platform.label) },
                        )
                    }
                }
                val errorText = state.error
                val rows = remember(state.results, state.collections) {
                    PlatformSearch.rows(state.results, state.collections)
                }
                when {
                    state.busy -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(UiSpacing.item),
                    ) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            if (state.phase == InspectionPhase.SEARCHING) "Mencari di ${state.platform.label}…"
                            else state.phase?.let { InspectionPhase.label(it) } ?: "Mencari…",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        TextButton(onClick = onCancel) { Text("Hentikan") }
                    }
                    errorText != null -> Text(
                        errorText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    rows.isEmpty() && state.searched -> Text(
                        "Tidak ada hasil. Coba kata kunci lain atau ganti platform.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    rows.isEmpty() -> Text(
                        "Pilih platform, lalu cari video. Ketuk hasil untuk memutar langsung; menu ⋮ untuk mengunduh atau memilih format. Ketuk playlist atau Mix (YouTube) untuk memutar semuanya; menu ⋮ untuk mengunduh.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                LazyColumn(
                    Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = UiSpacing.group),
                ) {
                    items(rows, key = { it.key }) { row ->
                        when (row) {
                            is SearchRow.Video -> SearchResultRow(row.video, onPick, onDownload, onPlay)
                            is SearchRow.Playlist -> CollectionRow(
                                row.collection,
                                onPlayCollection,
                                onDownloadCollection,
                                onPickCollection,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultRow(
    result: VideoMetadata,
    onPick: (String) -> Unit,
    onDownload: (VideoMetadata, MediaMode) -> Unit,
    onPlay: (VideoMetadata) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var menuOpen by remember { mutableStateOf(false) }
    Surface(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onPlay(result) },
        shape = RoundedCornerShape(12.dp),
        color = scheme.surfaceContainerLow,
    ) {
        Row(
            Modifier.padding(UiSpacing.item),
            horizontalArrangement = Arrangement.spacedBy(UiSpacing.item),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.width(88.dp).aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(8.dp)).background(scheme.surfaceVariant),
            ) {
                if (result.thumbnail.isNotBlank()) {
                    AsyncImage(
                        model = result.thumbnail,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    result.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                val meta = listOf(
                    result.uploader,
                    if (result.durationSeconds > 0) Format.duration(result.durationSeconds) else "",
                ).filter { it.isNotBlank() }.joinToString(" · ")
                if (meta.isNotBlank()) Text(
                    meta,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Outlined.MoreVert, "Pilihan lain ${result.title}")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Putar sekarang") },
                        onClick = { menuOpen = false; onPlay(result) },
                    )
                    DropdownMenuItem(
                        text = { Text("Unduh video · terbaik") },
                        onClick = { menuOpen = false; onDownload(result, MediaMode.VIDEO) },
                    )
                    DropdownMenuItem(
                        text = { Text("Unduh audio · MP3 320") },
                        onClick = { menuOpen = false; onDownload(result, MediaMode.AUDIO) },
                    )
                    DropdownMenuItem(
                        text = { Text("Pilih format…") },
                        onClick = { menuOpen = false; onPick(result.url) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CollectionRow(
    collection: SearchCollection,
    onPlay: (SearchCollection) -> Unit,
    onDownload: (SearchCollection, MediaMode) -> Unit,
    onPick: (SearchCollection) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var menuOpen by remember { mutableStateOf(false) }
    val kind = if (collection.mix) "Mix" else "Playlist"
    Surface(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onPlay(collection) },
        shape = RoundedCornerShape(12.dp),
        color = scheme.surfaceContainerLow,
    ) {
        Row(
            Modifier.padding(UiSpacing.item),
            horizontalArrangement = Arrangement.spacedBy(UiSpacing.item),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.width(88.dp).aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(8.dp)).background(scheme.surfaceVariant),
            ) {
                if (collection.thumbnail.isNotBlank()) {
                    AsyncImage(
                        model = collection.thumbnail,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
                Text(
                    kind,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(3.dp)
                        .clip(RoundedCornerShape(4.dp)).background(Color.Black.copy(alpha = 0.78f))
                        .padding(horizontal = 4.dp),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    collection.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                val meta = listOf(
                    collection.uploader,
                    if (collection.itemCount > 0) "${collection.itemCount} video" else "",
                ).filter { it.isNotBlank() }.joinToString(" · ")
                if (meta.isNotBlank()) Text(
                    meta,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Outlined.MoreVert, "Pilihan lain $kind ${collection.title}")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Putar semua") },
                        onClick = { menuOpen = false; onPlay(collection) },
                    )
                    DropdownMenuItem(
                        text = { Text("Unduh semua video · terbaik") },
                        onClick = { menuOpen = false; onDownload(collection, MediaMode.VIDEO) },
                    )
                    DropdownMenuItem(
                        text = { Text("Unduh semua audio · MP3 320") },
                        onClick = { menuOpen = false; onDownload(collection, MediaMode.AUDIO) },
                    )
                    DropdownMenuItem(
                        text = { Text("Pilih video & format…") },
                        onClick = { menuOpen = false; onPick(collection) },
                    )
                }
            }
        }
    }
}
