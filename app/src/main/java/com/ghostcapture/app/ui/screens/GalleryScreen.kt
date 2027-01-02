package com.ghostcapture.app.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil3.ImageLoader
import coil3.compose.AsyncImage
import com.ghostcapture.app.GhostCaptureApp
import com.ghostcapture.app.data.CapturedMediaItem
import com.ghostcapture.app.data.CapturedMediaType
import com.ghostcapture.app.data.MediaRepository
import com.ghostcapture.app.ui.components.GhostConfirmDialog
import com.ghostcapture.app.ui.components.GhostEmptyState
import com.ghostcapture.app.ui.components.GhostErrorState
import com.ghostcapture.app.ui.components.GhostSkeletonGrid
import com.ghostcapture.app.ui.theme.GhostRadii
import com.ghostcapture.app.ui.theme.GhostSpacing
import com.ghostcapture.app.ui.theme.GhostTheme
import com.ghostcapture.app.ui.theme.TabularNumberStyle
import com.ghostcapture.app.util.CaptureMath
import com.ghostcapture.app.util.runSafely
import kotlinx.coroutines.launch

private enum class GalleryFilter(val label: String) {
    ALL("All"),
    SCREENSHOTS("Photos"),
    RECORDINGS("Videos")
}

private val stringSetSaver = listSaver<Set<String>, String>(
    save = { it.toList() },
    restore = { it.toSet() }
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    mediaChangeCounter: Long,
    onStatusMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = GhostTheme.colors

    var items by remember { mutableStateOf<List<CapturedMediaItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isRefreshing by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }

    var filterName by rememberSaveable { mutableStateOf(GalleryFilter.ALL.name) }
    val filter = GalleryFilter.entries.firstOrNull { it.name == filterName } ?: GalleryFilter.ALL

    var selectedItem by remember { mutableStateOf<CapturedMediaItem?>(null) }
    var pendingDeleteItems by remember { mutableStateOf<List<CapturedMediaItem>>(emptyList()) }
    var selectionMode by rememberSaveable { mutableStateOf(false) }
    var selectedKeys by rememberSaveable(stateSaver = stringSetSaver) { mutableStateOf(emptySet()) }

    val imageLoader = remember(context) {
        (context.applicationContext as GhostCaptureApp).imageLoader
    }

    fun itemKey(item: CapturedMediaItem): String = "${item.type.name}_${item.id}"

    suspend fun loadGallery(asRefresh: Boolean = false) {
        if (asRefresh) isRefreshing = true else isLoading = true
        loadError = null
        MediaRepository.loadCapturesResult(context)
            .onSuccess { loaded ->
                items = loaded
                // Drop stale selection keys if items were deleted externally
                val validKeys = loaded.map { itemKey(it) }.toSet()
                selectedKeys = selectedKeys.intersect(validKeys)
                if (selectedKeys.isEmpty()) selectionMode = false
            }
            .onFailure { err ->
                loadError = err.message ?: "Could not read captures from storage."
            }
        isLoading = false
        isRefreshing = false
    }

    LaunchedEffect(mediaChangeCounter) {
        loadGallery(asRefresh = false)
    }

    val filtered = remember(items, filter) {
        when (filter) {
            GalleryFilter.ALL -> items
            GalleryFilter.SCREENSHOTS -> items.filter { it.type == CapturedMediaType.SCREENSHOT }
            GalleryFilter.RECORDINGS -> items.filter { it.type == CapturedMediaType.RECORDING }
        }
    }

    val selectedMediaItems = remember(filtered, selectedKeys) {
        filtered.filter { itemKey(it) in selectedKeys }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = GhostSpacing.Base, vertical = GhostSpacing.Md)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(GhostSpacing.Sm),
            modifier = Modifier.fillMaxWidth()
        ) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                GalleryFilter.entries.forEachIndexed { index, tab ->
                    SegmentedButton(
                        selected = filter == tab,
                        onClick = {
                            if (filterName != tab.name) {
                                filterName = tab.name
                                selectionMode = false
                                selectedKeys = emptySet()
                            }
                        },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = GalleryFilter.entries.size
                        ),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = colors.surfaceElevated,
                            activeContentColor = colors.textPrimary,
                            inactiveContainerColor = colors.surfaceDefault,
                            inactiveContentColor = colors.textSecondary,
                            activeBorderColor = colors.borderStrong,
                            inactiveBorderColor = colors.borderSubtle
                        ),
                        label = {
                            Text(
                                text = tab.label,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }

            if (filtered.isNotEmpty()) {
                IconButton(
                    onClick = {
                        if (selectionMode) {
                            selectionMode = false
                            selectedKeys = emptySet()
                        } else {
                            selectionMode = true
                        }
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (selectionMode) Icons.Outlined.Close else Icons.Outlined.SelectAll,
                        contentDescription = if (selectionMode) "Cancel selection" else "Select multiple",
                        tint = if (selectionMode) colors.accent else colors.textSecondary
                    )
                }
            }
        }

        if (selectionMode) {
            Spacer(Modifier.height(GhostSpacing.Sm))
            Surface(
                shape = RoundedCornerShape(GhostRadii.Control),
                color = colors.surfaceElevated,
                border = BorderStroke(1.dp, colors.borderStrong),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = GhostSpacing.Md, vertical = 4.dp)
                ) {
                    Text(
                        text = "${selectedMediaItems.size} selected",
                        style = MaterialTheme.typography.bodyMedium.merge(TabularNumberStyle),
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        enabled = selectedMediaItems.isNotEmpty(),
                        onClick = { shareMultipleMedia(context, selectedMediaItems) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = "Share selected",
                            tint = if (selectedMediaItems.isNotEmpty()) colors.textPrimary else colors.textMuted
                        )
                    }
                    IconButton(
                        enabled = selectedMediaItems.isNotEmpty(),
                        onClick = { pendingDeleteItems = selectedMediaItems },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "Delete selected",
                            tint = if (selectedMediaItems.isNotEmpty()) colors.record else colors.textMuted
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(GhostSpacing.Md))

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { scope.launch { loadGallery(asRefresh = true) } },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            when {
                isLoading && items.isEmpty() -> {
                    GhostSkeletonGrid(count = 6)
                }

                loadError != null -> {
                    GhostErrorState(
                        title = "Could not load captures",
                        message = loadError ?: "Unknown storage error",
                        onRetry = { scope.launch { loadGallery(asRefresh = false) } }
                    )
                }

                filtered.isEmpty() -> {
                    val hasOtherMedia = items.isNotEmpty()
                    when (filter) {
                        GalleryFilter.SCREENSHOTS -> GhostEmptyState(
                            icon = Icons.Outlined.CameraAlt,
                            title = "No screenshots yet",
                            subtitle = "Single-tap the Ghost Trigger or use Quick Shot to capture a PNG.",
                            actionLabel = if (hasOtherMedia) "Show All Captures" else null,
                            onAction = if (hasOtherMedia) {
                                { filterName = GalleryFilter.ALL.name }
                            } else {
                                null
                            }
                        )
                        GalleryFilter.RECORDINGS -> GhostEmptyState(
                            icon = Icons.Outlined.Videocam,
                            title = "No recordings yet",
                            subtitle = "Double-tap the Ghost Trigger or tap Record to save an MP4.",
                            actionLabel = if (hasOtherMedia) "Show All Captures" else null,
                            onAction = if (hasOtherMedia) {
                                { filterName = GalleryFilter.ALL.name }
                            } else {
                                null
                            }
                        )
                        GalleryFilter.ALL -> GhostEmptyState(
                            icon = Icons.Outlined.PhotoLibrary,
                            title = "No captures yet",
                            subtitle = "Single-tap the Ghost Trigger for PNGs or double-tap for MP4 recordings."
                        )
                    }
                }

                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 160.dp),
                        contentPadding = PaddingValues(bottom = GhostSpacing.Base),
                        verticalArrangement = Arrangement.spacedBy(GhostSpacing.Md),
                        horizontalArrangement = Arrangement.spacedBy(GhostSpacing.Md),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filtered, key = { itemKey(it) }) { item ->
                            val key = itemKey(item)
                            val isSelected = key in selectedKeys
                            MediaGridCard(
                                item = item,
                                imageLoader = imageLoader,
                                selectionMode = selectionMode,
                                isSelected = isSelected,
                                onClick = {
                                    if (selectionMode) {
                                        selectedKeys = if (isSelected) selectedKeys - key else selectedKeys + key
                                        if (selectedKeys.isEmpty()) selectionMode = false
                                    } else {
                                        selectedItem = item
                                    }
                                },
                                onLongClick = {
                                    selectionMode = true
                                    selectedKeys = selectedKeys + key
                                },
                                onShare = { shareMedia(context, item) },
                                onDelete = { pendingDeleteItems = listOf(item) }
                            )
                        }
                    }
                }
            }
        }
    }

    selectedItem?.let { item ->
        MediaPreviewDialog(
            item = item,
            imageLoader = imageLoader,
            onDismiss = { selectedItem = null },
            onShare = { shareMedia(context, item) },
            onDelete = { pendingDeleteItems = listOf(item) }
        )
    }

    if (pendingDeleteItems.isNotEmpty()) {
        val targets = pendingDeleteItems
        val isSingle = targets.size == 1
        GhostConfirmDialog(
            title = if (isSingle) "Delete Capture?" else "Delete ${targets.size} Captures?",
            body = if (isSingle) {
                "Permanently delete \"${targets.first().displayName}\" from your device? This cannot be undone."
            } else {
                "Permanently delete ${targets.size} selected captures from your device? This cannot be undone."
            },
            confirmLabel = "Delete",
            destructive = true,
            onDismiss = { pendingDeleteItems = emptyList() },
            onConfirm = {
                pendingDeleteItems = emptyList()
                val targetKeys = targets.map { itemKey(it) }.toSet()
                if (selectedItem != null && itemKey(selectedItem!!) in targetKeys) {
                    selectedItem = null
                }
                scope.launch {
                    var deletedCount = 0
                    targets.forEach { target ->
                        if (MediaRepository.deleteCapture(context, target.uri)) {
                            deletedCount++
                        }
                    }
                    selectedKeys = selectedKeys - targetKeys
                    if (selectedKeys.isEmpty()) selectionMode = false
                    val msg = when {
                        deletedCount == 0 -> "Could not delete selected capture(s)."
                        isSingle -> "Deleted ${targets.first().displayName}"
                        else -> "Deleted $deletedCount captures."
                    }
                    onStatusMessage(msg)
                    loadGallery(asRefresh = false)
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaGridCard(
    item: CapturedMediaItem,
    imageLoader: ImageLoader,
    selectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = GhostTheme.colors
    Surface(
        shape = RoundedCornerShape(GhostRadii.Card),
        color = colors.surfaceDefault,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) colors.accent else colors.borderSubtle
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(GhostRadii.Card))
            .semantics {
                if (selectionMode) {
                    stateDescription = if (isSelected) "Selected" else "Not selected"
                }
            }
            .combinedClickable(
                onClickLabel = if (selectionMode) {
                    if (isSelected) "Deselect ${item.displayName}" else "Select ${item.displayName}"
                } else {
                    "Preview ${item.displayName}"
                },
                onLongClickLabel = "Select multiple captures",
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.85f)
                    .background(colors.previewBackdrop)
            ) {
                AsyncImage(
                    model = item.uri,
                    imageLoader = imageLoader,
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                if (selectionMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(GhostSpacing.Sm)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.65f))
                            .padding(2.dp)
                    ) {
                        Icon(
                            imageVector = if (isSelected) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                            contentDescription = if (isSelected) "Selected" else "Not selected",
                            tint = if (isSelected) colors.accent else Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                if (item.type == CapturedMediaType.RECORDING) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PlayCircleOutline,
                            contentDescription = "Play video",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    if (item.durationMs > 0L) {
                        Text(
                            text = CaptureMath.formatDuration(item.durationMs / 1000L),
                            style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                            color = Color.White,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(GhostSpacing.Sm)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.Black.copy(alpha = 0.75f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = GhostSpacing.Md, end = GhostSpacing.Xs, top = 2.dp, bottom = 2.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (item.type == CapturedMediaType.SCREENSHOT) "PNG" else "MP4",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary
                    )
                    Text(
                        text = CaptureMath.formatFileSize(item.sizeBytes),
                        style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!selectionMode) {
                    IconButton(onClick = onShare, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = "Share ${item.displayName}",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "Delete ${item.displayName}",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaPreviewDialog(
    item: CapturedMediaItem,
    imageLoader: ImageLoader,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val colors = GhostTheme.colors
    var playbackError by remember(item.uri) { mutableStateOf<String?>(null) }
    var retryNonce by remember(item.uri) { mutableIntStateOf(0) }

    val metadataSummary = remember(item) {
        buildList {
            if (item.width > 0 && item.height > 0) {
                add("${item.width} × ${item.height}")
            }
            add(CaptureMath.formatFileSize(item.sizeBytes))
            if (item.type == CapturedMediaType.RECORDING && item.durationMs > 0L) {
                add(CaptureMath.formatDuration(item.durationMs / 1000L))
            }
            if (item.dateAddedSec > 0L) {
                add(CaptureMath.formatTimestamp(item.dateAddedSec))
            }
        }.joinToString(" • ")
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            color = Color.Black,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = GhostSpacing.Sm, vertical = GhostSpacing.Sm)
                ) {
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close preview", tint = Color.White)
                    }
                    Text(
                        text = item.displayName,
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onShare, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.Share, contentDescription = "Share capture", tint = Color.White)
                    }
                    Spacer(Modifier.width(GhostSpacing.Xs))
                    IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete capture", tint = colors.record)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    if (item.type == CapturedMediaType.SCREENSHOT) {
                        AsyncImage(
                            model = item.uri,
                            imageLoader = imageLoader,
                            contentDescription = item.displayName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (playbackError != null) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(GhostSpacing.Sm),
                            modifier = Modifier.padding(GhostSpacing.Lg)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = colors.record,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = "Could not play recording",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = playbackError ?: "The file may have been moved or corrupted.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.75f),
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(GhostSpacing.Xs))
                            Button(
                                onClick = {
                                    playbackError = null
                                    retryNonce++
                                },
                                shape = RoundedCornerShape(GhostRadii.Control),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Retry Playback")
                            }
                        }
                    } else {
                        val player = remember(item.uri, retryNonce) {
                            ExoPlayer.Builder(context).build().apply {
                                addListener(object : Player.Listener {
                                    override fun onPlayerError(error: PlaybackException) {
                                        playbackError = error.localizedMessage ?: "Playback failed"
                                    }
                                })
                                setMediaItem(MediaItem.fromUri(item.uri))
                                prepare()
                                playWhenReady = true
                            }
                        }
                        DisposableEffect(player) {
                            onDispose { player.release() }
                        }
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    this.player = player
                                    useController = true
                                }
                            },
                            update = { view -> view.player = player },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                // Clean metadata footer
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.85f))
                        .padding(horizontal = GhostSpacing.Base, vertical = GhostSpacing.Md)
                ) {
                    Text(
                        text = metadataSummary,
                        style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun shareMedia(context: Context, item: CapturedMediaItem) {
    val mime = if (item.type == CapturedMediaType.SCREENSHOT) "image/png" else "video/mp4"
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, item.uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runSafely {
        context.startActivity(Intent.createChooser(intent, "Share ${item.displayName}"))
    }
}

private fun shareMultipleMedia(context: Context, items: List<CapturedMediaItem>) {
    if (items.size == 1) {
        shareMedia(context, items.first())
        return
    }
    val uris = ArrayList<Uri>(items.map { it.uri })
    val allImages = items.all { it.type == CapturedMediaType.SCREENSHOT }
    val allVideos = items.all { it.type == CapturedMediaType.RECORDING }
    val mime = when {
        allImages -> "image/png"
        allVideos -> "video/mp4"
        else -> "*/*"
    }
    val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = mime
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runSafely {
        context.startActivity(Intent.createChooser(intent, "Share ${items.size} captures"))
    }
}
