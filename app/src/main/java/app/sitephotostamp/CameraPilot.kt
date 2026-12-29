package app.sitephotostamp

import android.content.Context
import android.view.Surface
import androidx.activity.ComponentActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.camera.view.RotationProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import java.util.concurrent.TimeUnit

private const val FOCUS_SECONDS = 4L

/** The only class that talks to the camera. What the camera is doing is published in [status]. */
class CameraPilot(private val activity: ComponentActivity, private val onFailure: (Throwable) -> Unit) {
    private val main = ContextCompat.getMainExecutor(activity)
    private val rotation = RotationProvider(activity)
    private val rotationListener = RotationProvider.Listener { status = status.copy(rotation = degreesOf(it)) }
    private var view: PreviewView? = null
    private var ready = false
    private var focusRound = 0
    private var wanted = CameraSettings()

    val controller = LifecycleCameraController(activity).apply {
        setEnabledUseCases(CameraController.IMAGE_CAPTURE)
        cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
        imageCaptureMode = ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
        isPinchToZoomEnabled = false // both are done here, so that the screen can show them
        isTapToFocusEnabled = false
    }
    var status by mutableStateOf(CameraStatus())
        private set

    fun start() {
        apply(wanted)
        controller.zoomState.observe(activity) { z ->
            status = status.copy(zoom = z.zoomRatio, minZoom = z.minZoomRatio, maxZoom = z.maxZoomRatio)
            readCamera()
        }
        controller.bindToLifecycle(activity)
        controller.initializationFuture.addListener({
            try {
                controller.initializationFuture.get()
                ready = true
                apply(wanted)
            } catch (e: Exception) {
                onFailure(e.cause ?: e)
            }
        }, main)
    }

    fun preview(context: Context) = PreviewView(context).also {
        it.scaleType = PreviewView.ScaleType.FIT_CENTER // show exactly what is captured
        it.controller = controller
        view = it
    }

    fun apply(settings: CameraSettings) {
        val before = wanted
        wanted = settings
        val strategy = if (settings.tall) AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY else AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
        if (controller.previewResolutionSelector?.aspectRatioStrategy != strategy) {
            val shape = ResolutionSelector.Builder().setAspectRatioStrategy(strategy).build()
            controller.previewResolutionSelector = shape
            controller.imageCaptureResolutionSelector = shape
        }
        controller.imageCaptureFlashMode = when (settings.flash) {
            Flash.AUTO -> ImageCapture.FLASH_MODE_AUTO
            Flash.ON -> ImageCapture.FLASH_MODE_ON
            Flash.OFF, Flash.TORCH -> ImageCapture.FLASH_MODE_OFF
        }
        if (!ready) return
        val back = controller.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
        val front = controller.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
        val selector = if (front && (settings.front || !back)) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        if (controller.cameraSelector != selector) {
            forgetFocus()
            controller.cameraSelector = selector
        }
        if ((settings.flash == Flash.TORCH) != (before.flash == Flash.TORCH)) controller.enableTorch(settings.flash == Flash.TORCH)
        status = status.copy(hasBothCameras = back && front)
        readCamera()
    }

    private fun readCamera() {
        val info = controller.cameraInfo ?: return
        val e = info.exposureState
        status = status.copy(
            hasFlash = info.hasFlashUnit(),
            brightnessRange = if (e.isExposureCompensationSupported) e.exposureCompensationRange.run { lower..upper } else 0..0,
            brightnessStep = e.exposureCompensationStep.toFloat(),
        )
    }

    fun zoom(to: Float) {
        controller.setZoomRatio(to.coerceIn(status.minZoom, status.maxZoom))
    }

    /** [x] and [y] are parts of the picture, from 0 to 1. A tap while locked only unlocks. */
    fun focus(x: Float, y: Float, lock: Boolean) {
        val view = view ?: return
        val camera = controller.cameraControl ?: return
        val wasLocked = status.focus?.state == FocusState.LOCKED
        releaseFocus()
        if (wasLocked && !lock) return
        val round = ++focusRound
        val action = FocusMeteringAction.Builder(view.meteringPointFactory.createPoint(x * view.width, y * view.height)).apply {
            if (lock) disableAutoCancel().setLockingMode(FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
            else setAutoCancelDuration(FOCUS_SECONDS, TimeUnit.SECONDS)
        }.build()
        status = status.copy(focus = FocusMark(x, y, FocusState.FOCUSING))
        val result = camera.startFocusAndMetering(action)
        result.addListener({
            if (round != focusRound) return@addListener // replaced by a newer tap
            val sharp = runCatching { result.get().isFocusSuccessful }.getOrDefault(false)
            val state = if (!sharp) FocusState.FAILED else if (lock) FocusState.LOCKED else FocusState.FOCUSED
            status = status.copy(focus = FocusMark(x, y, state))
            if (state == FocusState.LOCKED) return@addListener
            view.postDelayed({
                // Once the brightness has been changed the ring stays, so it can be seen and undone.
                if (round == focusRound && status.brightness == 0) status = status.copy(focus = null)
            }, FOCUS_SECONDS * 1000)
        }, main)
    }

    fun brightness(index: Int) {
        val i = index.coerceIn(status.brightnessRange)
        if (i == status.brightness) return
        controller.cameraControl?.setExposureCompensationIndex(i)
        status = status.copy(brightness = i)
    }

    private fun releaseFocus() {
        if (status.focus != null) controller.cameraControl?.cancelFocusAndMetering()
        brightness(0)
        forgetFocus()
    }

    private fun forgetFocus() {
        focusRound++
        status = status.copy(focus = null, brightness = 0)
    }

    fun onStart() {
        rotation.addListener(main, rotationListener)
    }

    /** The camera closes in the background and forgets all this, so the screen must too. */
    fun onStop() {
        rotation.removeListener(rotationListener)
        releaseFocus()
    }

    private fun degreesOf(surfaceRotation: Int) = when (surfaceRotation) {
        Surface.ROTATION_90 -> 90f
        Surface.ROTATION_180 -> 180f
        Surface.ROTATION_270 -> -90f
        else -> 0f
    }
}
