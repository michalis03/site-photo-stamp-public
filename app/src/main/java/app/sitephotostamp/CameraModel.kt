package app.sitephotostamp

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Size
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.LifecycleCameraController
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.graphics.scale
import androidx.lifecycle.AndroidViewModel
import java.io.ByteArrayOutputStream
import java.time.LocalDateTime
import java.util.concurrent.Executors

/** Sharp enough to zoom in on, small enough to keep a few in memory. */
private const val SCREEN_PHOTO_SIDE = 2560

/** A photo as it was when the shutter was pressed, kept until it is safely saved. */
private class Shot(val jpeg: ByteArray, val headline: String, val baseName: String, val note: String, val maxSide: Int, val scale: Float, val time: LocalDateTime)

/** The photo shown beside the shutter. [fresh] means it was taken just now, not found from before. */
data class SavedPhoto(val uri: Uri, val thumbnail: Bitmap, val fresh: Boolean = true)

/** [canRetry] means the photo itself is still held and saving can be tried again. */
data class Problem(val message: String, val canRetry: Boolean)

class CameraModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("choices", Context.MODE_PRIVATE)
    private val sitesStore = SitesStore(prefs)
    private val settingsStore = CameraSettingsStore(prefs)
    private val styleStore = StampStyleStore(prefs)
    private val photoStore = PhotoStore(app.contentResolver, app.cacheDir)
    private val library = PhotoLibrary(app.contentResolver)
    private val main = ContextCompat.getMainExecutor(app)
    private val worker = Executors.newSingleThreadExecutor()
    private val reader = Executors.newSingleThreadExecutor()
    private var unsaved: Shot? = null

    /** Null until the first project is set up. */
    var sites by mutableStateOf(sitesStore.load())
        private set
    var settings by mutableStateOf(settingsStore.load())
        private set
    var style by mutableStateOf(styleStore.load())
        private set
    var photos by mutableStateOf(emptyList<Photo>())
        private set
    var marks by mutableStateOf(emptyList<Mark>())
    var savingMarks by mutableStateOf(false)
        private set
    var timer by mutableIntStateOf(0)
    val countdown = Countdown()
    var busy by mutableStateOf(false)
        private set
    var lastPhoto by mutableStateOf<SavedPhoto?>(null)
        private set
    var problem by mutableStateOf<Problem?>(null)
        private set

    fun change(new: Sites?) {
        sites = new
        sitesStore.save(new)
    }

    fun change(new: CameraSettings) {
        settings = new
        settingsStore.save(new)
    }

    fun change(new: StampStyle) {
        style = new
        styleStore.save(new)
    }

    /** Photos may also have been deleted in another app, so this runs each time the app comes back. */
    fun refreshPhotos() = reader.execute {
        val list = runCatching { library.list() }.getOrNull() ?: return@execute
        val keep = lastPhoto?.takeIf { last -> list.any { it.uri == last.uri } }
        val last = keep ?: list.firstOrNull()?.let { p -> thumbnail(p)?.let { SavedPhoto(p.uri, it, fresh = false) } }
        main.execute {
            photos = list
            if (lastPhoto?.uri == keep?.uri || list.none { it.uri == lastPhoto?.uri }) lastPhoto = last
        }
    }

    fun delete(gone: List<Photo>) {
        photos = photos - gone.toSet() // at once on the screen; the list is read again afterwards
        reader.execute {
            runCatching { library.delete(gone) }.onFailure { fail("Not every photo could be deleted.", it, canRetry = false) }
            refreshPhotos()
        }
    }

    /** Null if the photo can not be read. */
    fun picture(photo: Photo): Bitmap? = readOrNull { library.load(photo.uri, SCREEN_PHOTO_SIDE) }

    fun thumbnail(photo: Photo): Bitmap? = readOrNull { getApplication<Application>().contentResolver.loadThumbnail(photo.uri, Size(320, 320), null) }

    private fun readOrNull(read: () -> Bitmap): Bitmap? = try {
        read()
    } catch (_: Exception) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }

    /** On failure the drawing is kept, so saving can be tried again. */
    fun saveMarks(photo: Photo, onSaved: (Uri) -> Unit) {
        if (savingMarks) return
        savingMarks = true
        val drawn = marks
        worker.execute {
            try {
                val uri = saveMarked(library, photoStore, photo, drawn)
                val list = library.list()
                main.execute {
                    photos = list
                    marks = emptyList()
                    savingMarks = false
                    buzz()
                    onSaved(uri)
                }
            } catch (e: Exception) {
                marksFailed(e)
            } catch (e: OutOfMemoryError) {
                marksFailed(e)
            }
        }
    }

    private fun marksFailed(e: Throwable) = main.execute {
        savingMarks = false
        problem = Problem("The copy was NOT saved. Your drawing is still here.\n\n${e.message ?: e.javaClass.simpleName}", canRetry = false)
    }

    /** The shutter button: takes a photo, starts the timer, or stops a running timer. */
    fun shutter(controller: LifecycleCameraController) = when {
        countdown.left != null -> countdown.cancel()
        busy -> Unit
        timer > 0 -> countdown.start(timer) { takePhoto(controller) }
        else -> takePhoto(controller)
    }

    private fun takePhoto(controller: LifecycleCameraController) {
        val project = sites?.current ?: return
        if (busy) return
        val time = LocalDateTime.now()
        val style = this.style
        busy = true
        val buffer = ByteArrayOutputStream()
        val callback = object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(result: ImageCapture.OutputFileResults) =
                saveNow(Shot(buffer.toByteArray(), stampHeadline(project, time, style), photoBaseName(project, time), project.note, if (settings.small) SMALL_PHOTO_SIDE else Int.MAX_VALUE, style.text.scale, time))

            override fun onError(e: ImageCaptureException) =
                fail("The camera could not take the photo.", e, canRetry = false)
        }
        try {
            controller.takePicture(ImageCapture.OutputFileOptions.Builder(buffer).build(), worker, callback)
        } catch (e: IllegalStateException) {
            fail("The camera is not ready.", e, canRetry = false)
        }
    }

    fun retry() {
        val shot = unsaved ?: return
        problem = null
        busy = true
        worker.execute { saveNow(shot) }
    }

    fun dismissProblem() {
        unsaved = null
        problem = null
    }

    fun cameraFailed(e: Throwable) = fail("The camera could not be started.", e, canRetry = false)

    private fun saveNow(shot: Shot) {
        try {
            val stamped = stampPhoto(shot.jpeg, shot.headline, shot.note, shot.maxSide, shot.scale)
            val uri = photoStore.save(stamped, shot.baseName, shot.time)
            val thumbnail = stamped.scale(160 * stamped.width / stamped.height, 160)
            stamped.recycle()
            main.execute {
                unsaved = null
                lastPhoto = SavedPhoto(uri, thumbnail)
                buzz()
                busy = false
                refreshPhotos()
            }
        } catch (e: Exception) {
            main.execute { unsaved = shot }
            fail("The photo was NOT saved.", e, canRetry = true)
        } catch (e: OutOfMemoryError) {
            main.execute { unsaved = shot }
            fail("The photo was NOT saved.", e, canRetry = true)
        }
    }

    private fun fail(what: String, cause: Throwable, canRetry: Boolean) = main.execute {
        problem = Problem("$what\n\n${cause.message ?: cause.javaClass.simpleName}", canRetry)
        busy = false
    }

    private fun buzz() {
        ContextCompat.getSystemService(getApplication(), Vibrator::class.java)
            ?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
    }

    override fun onCleared() {
        countdown.cancel()
        worker.shutdown()
        reader.shutdown()
    }
}
