package com.example.photobooth

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.CountDownTimer
import android.print.PrintAttributes
import android.print.PrintManager
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var viewFinder: PreviewView
    private lateinit var countdownText: TextView
    private lateinit var statusText: TextView
    private lateinit var actionButton: Button
    private lateinit var printButton: Button
    private lateinit var previewImage: ImageView
    private lateinit var progressBar: ProgressBar

    private var imageCapture: ImageCapture? = null
    private lateinit var cameraExecutor: ExecutorService

    private val capturedFiles = mutableListOf<File>()
    private var generatedStripFile: File? = null
    private var isSessionRunning = false

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            startCamera()
        } else {
            Toast.makeText(this, "برای کارکرد کیوسک، دسترسی دوربین الزامی است.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(createKioskView())

        cameraExecutor = Executors.newSingleThreadExecutor()

        if (allPermissionsGranted()) {
            startCamera()
        } else {
            requestPermissionLauncher.launch(Manifest.permission.CAMERA)
        }

        actionButton.setOnClickListener {
            if (!isSessionRunning) {
                startPhotoSession()
            } else {
                resetKiosk()
            }
        }

        printButton.setOnClickListener {
            val stripFile = generatedStripFile
            if (stripFile != null && stripFile.exists()) {
                val printManager = getSystemService(Context.PRINT_SERVICE) as? PrintManager
                if (printManager != null) {
                    val printAttributes = PrintAttributes.Builder()
                        .setMediaSize(PrintAttributes.MediaSize("PHOTO_STRIP_2X6", "نوار ۲ در ۶", 2000, 6000))
                        .build()
                    // ارسال context و stripFile به صورت صحیح
                    printManager.print("Photobooth_Strip", PrintStripAdapter(this, stripFile), printAttributes)
                } else {
                    Toast.makeText(this, "سرویس پرینت در دسترس نیست", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun allPermissionsGranted() = ContextCompat.checkSelfPermission(
        baseContext, Manifest.permission.CAMERA
    ) == PackageManager.PERMISSION_GRANTED

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider: ProcessCameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(viewFinder.surfaceProvider)
            }

            imageCapture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()

            val cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageCapture)
            } catch (exc: Exception) {
                try {
                    cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
                } catch (e: Exception) {
                    statusText.text = "خطا در اتصال به سنسور دوربین"
                }
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun startPhotoSession() {
        isSessionRunning = true
        actionButton.text = "شروع مجدد"
        printButton.visibility = View.GONE
        previewImage.visibility = View.GONE
        viewFinder.visibility = View.VISIBLE
        capturedFiles.clear()
        cleanOldFiles()
        takeNextPhoto(1)
    }

    private fun takeNextPhoto(photoIndex: Int) {
        if (photoIndex > 4) {
            statusText.text = "در حال ساخت نوار عکس..."
            progressBar.visibility = View.VISIBLE
            renderStrip()
            return
        }

        statusText.text = "آماده برای عکس $photoIndex از ۴"
        countdownText.visibility = View.VISIBLE

        object : CountDownTimer(3200, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                val sec = (millisUntilFinished / 1000)
                countdownText.text = if (sec > 0) sec.toString() else "لبخند بزنید!"
            }

            override fun onFinish() {
                countdownText.visibility = View.GONE
                capturePhoto(photoIndex)
            }
        }.start()
    }

    private fun capturePhoto(photoIndex: Int) {
        val imageCapture = imageCapture ?: return
        val photoFile = File(cacheDir, "shot_${photoIndex}_${System.currentTimeMillis()}.jpg")
        val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()

        imageCapture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onError(exc: ImageCaptureException) {
                    statusText.text = "خطا در ثبت عکس: ${exc.message}"
                }

                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    capturedFiles.add(photoFile)
                    takeNextPhoto(photoIndex + 1)
                }
            }
        )
    }

    private fun renderStrip() {
        lifecycleScope.launch(Dispatchers.IO) {
            val stripFile = File(cacheDir, "strip_${System.currentTimeMillis()}.jpg")
            val success = StripRenderer.renderStrip(capturedFiles, stripFile)

            withContext(Dispatchers.Main) {
                progressBar.visibility = View.GONE
                if (success) {
                    generatedStripFile = stripFile
                    statusText.text = "نوار عکس شما آماده است!"
                    viewFinder.visibility = View.GONE
                    previewImage.visibility = View.VISIBLE
                    previewImage.setImageURI(android.net.Uri.fromFile(stripFile))
                    printButton.visibility = View.VISIBLE
                } else {
                    statusText.text = "خطا در ترکیب عکس‌ها"
                }
                isSessionRunning = false
                actionButton.text = "عکس‌برداری جدید"
            }
        }
    }

    private fun resetKiosk() {
        isSessionRunning = false
        actionButton.text = "شروع عکاسی"
        printButton.visibility = View.GONE
        previewImage.visibility = View.GONE
        viewFinder.visibility = View.VISIBLE
        countdownText.visibility = View.GONE
        progressBar.visibility = View.GONE
        statusText.text = "برای شروع دکمه را لمس کنید"
        cleanOldFiles()
    }

    private fun cleanOldFiles() {
        lifecycleScope.launch(Dispatchers.IO) {
            cacheDir.listFiles()?.forEach { file ->
                if (file.name.startsWith("shot_") || file.name.startsWith("strip_")) {
                    file.delete()
                }
            }
        }
    }

    private fun createKioskView(): View {
        val root = android.widget.RelativeLayout(this).apply {
            setBackgroundColor(android.graphics.Color.parseColor("#121212"))
        }

        viewFinder = PreviewView(this).apply {
            id = View.generateViewId()
            layoutParams = android.widget.RelativeLayout.LayoutParams(
                android.widget.RelativeLayout.LayoutParams.MATCH_PARENT,
                android.widget.RelativeLayout.LayoutParams.MATCH_PARENT
            )
        }
        root.addView(viewFinder)

        previewImage = ImageView(this).apply {
            id = View.generateViewId()
            visibility = View.GONE
            layoutParams = android.widget.RelativeLayout.LayoutParams(
                android.widget.RelativeLayout.LayoutParams.MATCH_PARENT,
                android.widget.RelativeLayout.LayoutParams.MATCH_PARENT
            )
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        root.addView(previewImage)

        countdownText = TextView(this).apply {
            id = View.generateViewId()
            visibility = View.GONE
            textSize = 72f
            setTextColor(android.graphics.Color.WHITE)
            textAlignment = View.TEXT_ALIGNMENT_CENTER
            val params = android.widget.RelativeLayout.LayoutParams(
                android.widget.RelativeLayout.LayoutParams.WRAP_CONTENT,
                android.widget.RelativeLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                addRule(android.widget.RelativeLayout.CENTER_IN_PARENT)
            }
            layoutParams = params
        }
        root.addView(countdownText)

        progressBar = ProgressBar(this).apply {
            id = View.generateViewId()
            visibility = View.GONE
            val params = android.widget.RelativeLayout.LayoutParams(
                android.widget.RelativeLayout.LayoutParams.WRAP_CONTENT,
                android.widget.RelativeLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                addRule(android.widget.RelativeLayout.CENTER_IN_PARENT)
            }
            layoutParams = params
        }
        root.addView(progressBar)

        val bottomPanel = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(32, 24, 32, 32)
            setBackgroundColor(android.graphics.Color.parseColor("#CC000000"))
            val params = android.widget.RelativeLayout.LayoutParams(
                android.widget.RelativeLayout.LayoutParams.MATCH_PARENT,
                android.widget.RelativeLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                addRule(android.widget.RelativeLayout.ALIGN_PARENT_BOTTOM)
            }
            layoutParams = params
        }

        statusText = TextView(this).apply {
            text = "برای شروع دکمه را لمس کنید"
            textSize = 18f
            setTextColor(android.graphics.Color.WHITE)
            textAlignment = View.TEXT_ALIGNMENT_CENTER
            setPadding(0, 0, 0, 16)
        }
        bottomPanel.addView(statusText)

        val buttonsRow = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
        }

        actionButton = Button(this).apply {
            text = "شروع عکاسی"
            textSize = 16f
            layoutParams = android.widget.LinearLayout.LayoutParams(0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        buttonsRow.addView(actionButton)

        printButton = Button(this).apply {
            text = "چاپ نوار عکس"
            textSize = 16f
            visibility = View.GONE
            val lp = android.widget.LinearLayout.LayoutParams(0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            lp.marginStart = 16
            layoutParams = lp
        }
        buttonsRow.addView(printButton)

        bottomPanel.addView(buttonsRow)
        root.addView(bottomPanel)

        return root
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }
}
