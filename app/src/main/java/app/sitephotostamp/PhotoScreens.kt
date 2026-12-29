package app.sitephotostamp

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import java.util.Locale

/** All photos by day. A long press starts selecting several. [load] gives a small picture. */
@Composable
fun PhotoGrid(
    photos: List<Photo>,
    style: StampStyle,
    load: suspend (Photo) -> Bitmap?,
    onOpen: (Photo) -> Unit,
    onShare: (List<Photo>) -> Unit,
    onDelete: (List<Photo>) -> Unit,
    onBack: () -> Unit,
) {
    var picked by remember { mutableStateOf(emptySet<Uri>()) }
    var deleting by remember { mutableStateOf(false) }
    val selection = photos.filter { it.uri in picked }
    val back = { if (selection.isEmpty()) onBack() else picked = emptySet() }
    BackHandler(onBack = back)

    Column(Modifier.fillMaxSize()) {
        ScreenBar(if (selection.isEmpty()) "Photos" else "${selection.size} selected", back) {
            if (selection.isNotEmpty()) {
                BarIcon(R.drawable.ic_share, "Share") { onShare(selection) }
                BarIcon(R.drawable.ic_delete, "Delete") { deleting = true }
            }
        }
        if (photos.isEmpty()) Text("No photos yet.", Modifier.padding(16.dp))
        LazyVerticalGrid(
            GridCells.Adaptive(110.dp),
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            photos.groupBy { it.time.toLocalDate() }.forEach { (day, ofDay) ->
                item(key = "$day", span = { GridItemSpan(maxLineSpan) }) {
                    Text(style.day.format(day), Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium)
                }
                items(ofDay, key = { "${it.uri}" }) { photo ->
                    val on = photo.uri in picked
                    val toggle = { picked = if (on) picked - photo.uri else picked + photo.uri }
                    Thumbnail(
                        photo, on, load,
                        Modifier.combinedClickable(onLongClick = toggle) { if (selection.isEmpty()) onOpen(photo) else toggle() },
                    )
                }
            }
        }
    }
    if (deleting) DeleteDialog(selection.size, { deleting = false }) { deleting = false; picked = emptySet(); onDelete(selection) }
}

@Composable
private fun Thumbnail(photo: Photo, on: Boolean, load: suspend (Photo) -> Bitmap?, modifier: Modifier) {
    val picture by produceState<Bitmap?>(null, photo.uri) { value = load(photo) }
    val frame = if (on) Modifier.border(5.dp, MaterialTheme.colorScheme.primary) else Modifier
    Box(
        modifier.aspectRatio(1f).background(MaterialTheme.colorScheme.surfaceVariant)
            .semantics { contentDescription = photo.name; selected = on },
    ) {
        picture?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        Box(Modifier.fillMaxSize().then(frame))
        if (on) Text("✓", Modifier.background(MaterialTheme.colorScheme.primary).padding(horizontal = 8.dp), color = MaterialTheme.colorScheme.onPrimary)
    }
}

/** One photo at a time; swipe for the others. [onShown] tells which one, so it can be found again. */
@Composable
fun PhotoViewer(
    photos: List<Photo>,
    start: Uri,
    load: suspend (Photo) -> Bitmap?,
    onShown: (Photo) -> Unit,
    onShare: (List<Photo>) -> Unit,
    onDelete: (List<Photo>) -> Unit,
    onDraw: (Photo) -> Unit,
    onAll: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    if (photos.isEmpty()) return
    val pager = rememberPagerState(photos.indexOfFirst { it.uri == start }.coerceAtLeast(0)) { photos.size }
    val photo = photos[pager.currentPage.coerceIn(photos.indices)]
    var zoomedIn by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf(false) }
    LaunchedEffect(photo.uri) { onShown(photo) }

    Column(Modifier.fillMaxSize()) {
        ScreenBar("${photos.indexOf(photo) + 1} of ${photos.size}", onBack) { BarIcon(R.drawable.ic_grid, "All photos", onClick = onAll) }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), key = { "${photos[it].uri}" }, userScrollEnabled = !zoomedIn) { page ->
            val shown = photos[page]
            Page(shown, load) { if (shown.uri == photo.uri) zoomedIn = it }
        }
        Row(Modifier.fillMaxWidth().padding(8.dp), Arrangement.SpaceEvenly) {
            BarIcon(R.drawable.ic_share, "Share") { onShare(listOf(photo)) }
            BarIcon(R.drawable.ic_pen, "Draw") { onDraw(photo) }
            BarIcon(R.drawable.ic_info, "Details") { details = true }
            BarIcon(R.drawable.ic_delete, "Delete") { deleting = true }
        }
    }
    if (deleting) DeleteDialog(1, { deleting = false }) { deleting = false; onDelete(listOf(photo)) }
    if (details) AlertDialog(
        onDismissRequest = { details = false },
        title = { Text("Details") },
        text = {
            Text(
                "${photo.name}\n\nTaken: ${StampStyle().dayAndTime.format(photo.time)}\n" +
                    "Size: ${photo.width} x ${photo.height}, ${String.format(Locale.ROOT, "%.1f", photo.bytes / 1e6)} MB\nAlbum: $ALBUM",
            )
        },
        confirmButton = { TextButton({ details = false }) { Text("OK") } },
    )
}

@Composable
private fun Page(photo: Photo, load: suspend (Photo) -> Bitmap?, onZoomed: (Boolean) -> Unit) {
    val zoom = remember(photo.uri) { ZoomState() }
    LaunchedEffect(zoom.scale > 1f) { onZoomed(zoom.scale > 1f) }
    Box(
        Modifier.fillMaxSize().clipToBounds()
            .pointerInput(zoom) {
                detectTapGestures(onDoubleTap = { zoom.change(it, Offset.Zero, if (zoom.scale > 1f) 0f else 3f, size.toSize()) })
            }
            .zoomWithFingers(zoom)
            .semantics { contentDescription = photo.name },
        Alignment.Center,
    ) { Picture(photo, load, Modifier.fillMaxSize().zoomed(zoom)) }
}

/** The photo once it is loaded, or why it is not there. */
@Composable
fun Picture(photo: Photo, load: suspend (Photo) -> Bitmap?, modifier: Modifier) {
    var failed by remember(photo.uri) { mutableStateOf(false) }
    val picture by produceState<Bitmap?>(null, photo.uri) { value = load(photo); failed = value == null }
    val ready = picture
    when {
        ready != null -> Image(ready.asImageBitmap(), null, modifier, contentScale = ContentScale.Fit)
        failed -> Text("This photo can't be opened.")
        else -> CircularProgressIndicator()
    }
}

@Composable
private fun DeleteDialog(count: Int, onKeep: () -> Unit, onDelete: () -> Unit) = AlertDialog(
    onDismissRequest = onKeep,
    title = { Text(if (count == 1) "Delete this photo?" else "Delete $count photos?") },
    text = { Text("They are removed from the phone for good.".takeIf { count > 1 } ?: "It is removed from the phone for good.") },
    confirmButton = { TextButton(onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
    dismissButton = { TextButton(onKeep) { Text("Keep") } },
)

@Composable
fun ScreenBar(title: String, onBack: () -> Unit, buttons: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        BarIcon(R.drawable.ic_back, "Back", onClick = onBack)
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        buttons()
    }

@Composable
fun BarIcon(icon: Int, description: String, enabled: Boolean = true, onClick: () -> Unit) =
    IconButton(onClick, Modifier.size(56.dp).semantics { contentDescription = description }, enabled) { Icon(painterResource(icon), null) }
