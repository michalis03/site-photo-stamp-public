package app.sitephotostamp

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

class MainActivity : ComponentActivity() {
    private val model: CameraModel by viewModels()
    private val pilot by lazy { CameraPilot(this) { model.cameraFailed(it) } }
    private val tiltSensor by lazy { TiltSensor(this) }
    private var cameraShown = false
    private var cameraAllowed by mutableStateOf(false)
    private var cameraStarted = false
    private val askForCamera = registerForActivityResult(ActivityResultContracts.RequestPermission()) { updateCamera() }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        super.onCreate(savedInstanceState)
        updateCamera()
        if (model.sites != null && savedInstanceState == null) askForCameraIfNeeded() // otherwise after setup
        setContent {
            SiteTheme { Box(Modifier.fillMaxSize().safeDrawingPadding()) { Screens() } }
        }
    }

    private fun askForCameraIfNeeded() {
        if (!cameraAllowed) askForCamera.launch(Manifest.permission.CAMERA)
    }

    override fun onStart() {
        super.onStart()
        pilot.onStart()
    }

    override fun onPause() {
        super.onPause()
        model.countdown.cancel()
        tiltSensor.stop()
    }

    override fun onStop() {
        super.onStop()
        pilot.onStop()
        if (model.settings.flash == Flash.TORCH) model.change(model.settings.copy(flash = Flash.AUTO))
    }

    /** The volume buttons take the photo while the camera is on the screen. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (!isShutterKey(keyCode)) return super.onKeyDown(keyCode, event)
        if (event.repeatCount == 0) model.shutter(pilot.controller)
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean = isShutterKey(keyCode) || super.onKeyUp(keyCode, event)

    private fun isShutterKey(keyCode: Int) =
        cameraShown && (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)

    private fun followTilt() = if (model.settings.level && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) tiltSensor.start() else tiltSensor.stop()

    override fun onResume() {
        super.onResume()
        updateCamera() // the permission may have been changed in the phone's settings
        followTilt()
        model.refreshPhotos()
    }

    private fun updateCamera() {
        cameraAllowed = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (!cameraAllowed || cameraStarted) return
        cameraStarted = true
        pilot.apply(model.settings)
        pilot.start()
    }

    @Composable
    private fun Screens() {
        var screen by rememberSaveable { mutableStateOf("camera") } // or edit, new, photos, photo, draw, stamp
        var shown by rememberSaveable { mutableStateOf<Uri?>(null) } // the photo being looked at
        val back = { screen = "camera" }
        val sites = model.sites
        when {
            sites == null -> SetupScreen({ model.change(Sites(listOf(it), it.id)); back(); askForCameraIfNeeded() }, onCancel = null)
            screen == "new" -> SetupScreen({ model.change(sites.with(it).select(it.id)); back() }, onCancel = back)
            screen == "edit" -> EditProjectScreen(
                sites.current,
                onSave = { model.change(sites.with(it)); back() },
                onDelete = { model.change(sites.without(sites.current.id)); back() },
                onCancel = back,
            )
            screen == "stamp" -> StampSettingsScreen(model.style, sites.current, model::change, back)
            screen == "photos" -> PhotoGrid(
                model.photos, model.style, ::loadThumbnail,
                onOpen = { shown = it.uri; screen = "photo" },
                onShare = ::share,
                onDelete = model::delete,
                onBack = back,
            )
            screen == "photo" -> {
                PhotoViewer(
                    model.photos, shown ?: Uri.EMPTY, ::loadPicture,
                    onShown = { shown = it.uri },
                    onShare = ::share,
                    onDelete = { if (model.photos.size <= it.size) back(); model.delete(it) },
                    onDraw = { shown = it.uri; model.marks = emptyList(); screen = "draw" },
                    onAll = { screen = "photos" },
                    onBack = back,
                )
            }
            screen == "draw" -> {
                val photo = model.photos.firstOrNull { it.uri == shown }
                val leave = { model.marks = emptyList(); screen = "photo" }
                if (photo == null) BackHandler(onBack = leave)
                else DrawScreen(
                    photo, ::loadPicture, model.marks, { model.marks = it }, model.savingMarks,
                    onSave = { model.saveMarks(photo) { shown = it; screen = "photo" } },
                    onBack = leave,
                )
            }
            !cameraAllowed -> NoCamera()
            else -> Camera(
                sites,
                onEditProject = { screen = "edit" }, onNewProject = { screen = "new" }, onStampSettings = { screen = "stamp" },
                onAllPhotos = { screen = "photos" }, onPhoto = { shown = it; screen = "photo" },
            )
        }
        val problem = model.problem
        if (problem != null && screen != "camera") ProblemDialog(problem, model::retry, model::dismissProblem)
    }

    @Composable
    private fun Camera(
        sites: Sites, onEditProject: () -> Unit, onNewProject: () -> Unit, onStampSettings: () -> Unit,
        onAllPhotos: () -> Unit, onPhoto: (Uri) -> Unit,
    ) {
        DisposableEffect(Unit) {
            cameraShown = true
            onDispose { cameraShown = false; model.countdown.cancel() }
        }
        LaunchedEffect(model.settings) { pilot.apply(model.settings) }
        LaunchedEffect(model.settings.level) { followTilt() }
        // For the time in the live stamp.
        val now by produceState(LocalDateTime.now()) {
            while (true) {
                value = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES)
                delay(1000)
            }
        }
        CameraScreen(
            ScreenState(
                sites, model.busy, model.lastPhoto, model.problem, model.settings,
                pilot.status.copy(hasLevel = tiltSensor.available), model.timer, model.countdown.left, now, model.style,
            ),
            ScreenActions(
                change = model::change,
                shutter = { model.shutter(pilot.controller) },
                openPhoto = { onPhoto(it.uri) },
                sharePhoto = { shareAll(listOf(it.uri)) },
                retry = model::retry,
                dismissProblem = model::dismissProblem,
                editProject = onEditProject,
                newProject = onNewProject,
                allPhotos = onAllPhotos,
                stampSettings = onStampSettings,
                settings = model::change,
                zoom = pilot::zoom,
                focus = pilot::focus,
                brightness = pilot::brightness,
                timer = { model.timer = it },
            ),
            tilt = { tiltSensor.tilt },
        ) { AndroidView(factory = pilot::preview, modifier = Modifier.fillMaxSize()) }
    }

    private suspend fun loadPicture(photo: Photo) = withContext(Dispatchers.IO) { model.picture(photo) }

    private suspend fun loadThumbnail(photo: Photo) = withContext(Dispatchers.IO) { model.thumbnail(photo) }

    private fun share(photos: List<Photo>) = shareAll(photos.map { it.uri })

    private fun shareAll(uris: List<Uri>) {
        val send = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        // The clip gives the receiving app the right to read the photos.
        send.clipData = ClipData.newRawUri(null, uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        open(Intent.createChooser(send.setType("image/jpeg").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
    }

    @Composable
    private fun NoCamera() = Column(
        Modifier.fillMaxSize().padding(32.dp),
        Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Text("The app needs the camera to take photos. Allow it in the phone's settings, under Permissions.")
        Button({ open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))) }) {
            Text("Open settings")
        }
    }

    private fun open(intent: Intent) = try {
        startActivity(intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, "No app on this phone can open that", Toast.LENGTH_LONG).show()
    }
}
