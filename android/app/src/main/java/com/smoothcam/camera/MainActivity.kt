package com.smoothcam.camera

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var statusText: TextView
    private lateinit var shutterButton: TextView
    private lateinit var modeButton: TextView
    private lateinit var flashButton: TextView
    private lateinit var zoomBar: SeekBar
    private lateinit var cameraExecutor: ExecutorService

    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var activeRecording: Recording? = null
    private var isVideoMode = false
    private var isFrontCamera = false
    private var flashEnabled = false
    private var isRecording = false

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants[Manifest.permission.CAMERA] == true) startCamera()
        else showMessage("Izin kamera diperlukan untuk menggunakan SmoothCam")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = Color.rgb(8, 9, 11)
        window.navigationBarColor = Color.rgb(8, 9, 11)
        cameraExecutor = Executors.newSingleThreadExecutor()
        buildCameraUi()
        requestCameraPermissionIfNeeded()
    }

    private fun buildCameraUi() {
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        previewView = PreviewView(this).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
        root.addView(previewView, FrameLayout.LayoutParams(-1, -1))

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(12))
            setBackgroundColor(0x66000000)
        }
        val brand = label("SMOOTHCAM", 17f, Color.WHITE, true)
        top.addView(brand, LinearLayout.LayoutParams(0, dp(42), 1f))
        statusText = label("PHOTO  ·  READY", 11f, 0xFFD6FF54.toInt(), true)
        top.addView(statusText)
        root.addView(top, FrameLayout.LayoutParams(-1, dp(70), Gravity.TOP))

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(14), dp(18), dp(22))
            setBackgroundColor(0xCC08090B.toInt())
        }
        val zoomRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        zoomRow.addView(label("1×", 12f, Color.WHITE, true))
        zoomBar = SeekBar(this).apply { max = 100; progress = 0; thumbTintList = android.content.res.ColorStateList.valueOf(0xFFD6FF54.toInt()); progressTintList = thumbTintList }
        zoomRow.addView(zoomBar, LinearLayout.LayoutParams(0, dp(34), 1f).apply { leftMargin = dp(12); rightMargin = dp(12) })
        zoomRow.addView(label("ZOOM", 10f, 0xFFB8BBC2.toInt(), true))
        bottom.addView(zoomRow, LinearLayout.LayoutParams(-1, dp(40)))

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(4))
        }
        flashButton = control("FLASH OFF")
        controls.addView(flashButton, LinearLayout.LayoutParams(0, dp(48), 1f))
        shutterButton = TextView(this).apply {
            text = "●"
            textSize = 34f
            gravity = Gravity.CENTER
            setTextColor(0xFFD6FF54.toInt())
            background = roundBackground(0xFF202329.toInt(), 0xFFD6FF54.toInt(), dp(40))
            contentDescription = "Ambil foto atau mulai rekam"
        }
        controls.addView(shutterButton, LinearLayout.LayoutParams(dp(76), dp(76)).apply { leftMargin = dp(12); rightMargin = dp(12) })
        val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        val switchButton = control("FLIP")
        right.addView(switchButton, LinearLayout.LayoutParams(dp(82), dp(42)))
        modeButton = control("PHOTO")
        right.addView(modeButton, LinearLayout.LayoutParams(dp(82), dp(36)))
        controls.addView(right, LinearLayout.LayoutParams(0, dp(82), 1f))
        bottom.addView(controls, LinearLayout.LayoutParams(-1, dp(92)))
        val hint = label("Tap layar untuk fokus  ·  Geser untuk zoom", 10f, 0xFFB8BBC2.toInt(), false)
        hint.gravity = Gravity.CENTER
        bottom.addView(hint, LinearLayout.LayoutParams(-1, dp(24)))
        root.addView(bottom, FrameLayout.LayoutParams(-1, dp(190), Gravity.BOTTOM))

        setContentView(root)
        shutterButton.setOnClickListener { if (isVideoMode) toggleRecording() else takePhoto() }
        modeButton.setOnClickListener {
            if (isRecording) return@setOnClickListener
            isVideoMode = !isVideoMode
            modeButton.text = if (isVideoMode) "VIDEO" else "PHOTO"
            shutterButton.text = if (isVideoMode) "▶" else "●"
            statusText.text = if (isVideoMode) "VIDEO  ·  READY" else "PHOTO  ·  READY"
        }
        switchButton.setOnClickListener {
            if (isRecording) return@setOnClickListener
            isFrontCamera = !isFrontCamera
            startCamera()
        }
        flashButton.setOnClickListener { toggleFlash() }
        zoomBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val state = camera?.cameraInfo?.zoomState?.value ?: return
                val ratio = state.minZoomRatio + (state.maxZoomRatio - state.minZoomRatio) * (progress / 100f)
                camera?.cameraControl?.setZoomRatio(ratio)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })
        previewView.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_UP) {
                val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
                    .setAutoCancelDuration(3, TimeUnit.SECONDS).build()
                camera?.cameraControl?.startFocusAndMetering(action)
            }
            true
        }
    }

    private fun requestCameraPermissionIfNeeded() {
        val permissions = mutableListOf(Manifest.permission.CAMERA)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            permissions.add(Manifest.permission.RECORD_AUDIO)
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) startCamera()
        else permissionLauncher.launch(permissions.toTypedArray())
    }

    private fun startCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                val selector = if (isFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                if (!provider.hasCamera(selector)) {
                    isFrontCamera = false
                    showMessage("Kamera yang dipilih tidak tersedia")
                    return@addListener
                }
                val previewBuilder = Preview.Builder().setTargetRotation(previewView.display?.rotation ?: android.view.Surface.ROTATION_0)
                // Ask Camera2 for hardware video stabilization when the camera driver supports it.
                try {
                    Camera2Interop.Extender(previewBuilder).setCaptureRequestOption(
                        android.hardware.camera2.CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                        android.hardware.camera2.CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON
                    )
                } catch (_: Exception) { /* Device may not expose this Camera2 control. */ }
                val preview = previewBuilder.build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setTargetRotation(previewView.display?.rotation ?: android.view.Surface.ROTATION_0)
                    .build()
                val recorder = Recorder.Builder()
                    .setQualitySelector(QualitySelector.from(Quality.FHD, androidx.camera.video.FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)))
                    .build()
                val videoBuilder = VideoCapture.Builder(recorder)
                try {
                    Camera2Interop.Extender(videoBuilder).setCaptureRequestOption(
                        android.hardware.camera2.CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                        android.hardware.camera2.CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON
                    )
                } catch (_: Exception) { /* Stabilization is device-dependent. */ }
                val videoUseCase = videoBuilder.build()
                videoCapture = videoUseCase
                provider.unbindAll()
                camera = try {
                    provider.bindToLifecycle(this, selector, preview, imageCapture, videoUseCase)
                } catch (_: Exception) {
                    // Some entry-level phones cannot stream preview, photo and video together.
                    videoCapture = null
                    showMessage("Perangkat membatasi kombinasi kamera; mode foto tetap tersedia")
                    provider.bindToLifecycle(this, selector, preview, imageCapture)
                }
                flashEnabled = false
                flashButton.text = if (camera?.cameraInfo?.hasFlashUnit() == true) "FLASH OFF" else "NO FLASH"
                zoomBar.progress = 0
            } catch (error: Exception) {
                showMessage("Kamera gagal dibuka: ${error.localizedMessage ?: "perangkat tidak mendukung"}")
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun takePhoto() {
        val capture = imageCapture ?: run { showMessage("Kamera sedang disiapkan"); return }
        val name = "SmoothCam_${timestamp()}"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "$name.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SmoothCam")
        }
        val output = ImageCapture.OutputFileOptions.Builder(contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values).build()
        capture.takePicture(output, cameraExecutor, object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                runOnUiThread { showMessage("Foto tersimpan di Galeri · Pictures/SmoothCam") }
            }
            override fun onError(exception: ImageCaptureException) {
                runOnUiThread { showMessage("Gagal mengambil foto: ${exception.message}") }
            }
        })
    }

    private fun toggleRecording() {
        if (isRecording) {
            activeRecording?.stop()
            return
        }
        val capture = videoCapture ?: run { showMessage("Video belum siap"); return }
        val name = "SmoothCam_${timestamp()}"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "$name.mp4")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/SmoothCam")
        }
        val output = MediaStoreOutputOptions.Builder(contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            .setContentValues(values).build()
        var pending = capture.output.prepareRecording(this, output)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            pending = pending.withAudioEnabled()
        }
        activeRecording = pending.start(ContextCompat.getMainExecutor(this)) { event ->
            when (event) {
                is VideoRecordEvent.Start -> {
                    isRecording = true
                    shutterButton.text = "■"
                    statusText.text = "●  RECORDING"
                }
                is VideoRecordEvent.Finalize -> {
                    isRecording = false
                    activeRecording = null
                    shutterButton.text = "▶"
                    statusText.text = "VIDEO  ·  READY"
                    if (event.hasError()) showMessage("Video gagal disimpan (${event.error})")
                    else showMessage("Video tersimpan di Galeri · Movies/SmoothCam")
                }
            }
        }
    }

    private fun toggleFlash() {
        val activeCamera = camera ?: return
        if (!activeCamera.cameraInfo.hasFlashUnit()) {
            showMessage("Flash tidak tersedia pada kamera ini")
            return
        }
        flashEnabled = !flashEnabled
        activeCamera.cameraControl.enableTorch(flashEnabled)
        imageCapture?.flashMode = if (flashEnabled) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
        flashButton.text = if (flashEnabled) "FLASH ON" else "FLASH OFF"
    }

    private fun timestamp(): String = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(System.currentTimeMillis())
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun label(text: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        this.text = text; textSize = size; setTextColor(color)
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun control(text: String) = TextView(this).apply {
        this.text = text; textSize = 10f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
        background = roundBackground(0xFF24272D.toInt(), 0xFF454A53.toInt(), dp(24))
        isClickable = true; isFocusable = true
    }

    private fun roundBackground(fill: Int, stroke: Int, radius: Int) = android.graphics.drawable.GradientDrawable().apply {
        setColor(fill); cornerRadius = radius.toFloat(); setStroke(dp(1), stroke)
    }

    private fun showMessage(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    override fun onDestroy() {
        activeRecording?.stop()
        cameraExecutor.shutdown()
        super.onDestroy()
    }
}
