package com.example.photobooth

import android.app.AlertDialog
import android.os.Bundle
import android.os.CountDownTimer
import android.print.PrintAttributes
import android.print.PrintManager
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var cameraExecutor: ExecutorService
    private var imageCapture: ImageCapture? = null
    private lateinit var previewView: PreviewView
    private lateinit var countdownText: TextView
    private lateinit var captureBtn: Button
    private lateinit var settingsBtn: ImageButton

    private lateinit var settingsManager: SettingsManager
    private val capturedPhotos = mutableListOf<File>()
    private var currentFilter = PhotoFilter.NORMAL

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settingsManager = SettingsManager(this)
        currentFilter = settingsManager.getSettings().defaultFilter

        val rootLayout = FrameLayout(this)
        previewView = PreviewView(this)
        rootLayout.addView(
            previewView,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )

        countdownText = TextView(this).apply {
            textSize = 72f
            setTextColor(android.graphics.Color.YELLOW)
            visibility = View.GONE
            gravity = Gravity.CENTER
        }
        rootLayout.addView(
            countdownText,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER
            }
        )

        // دکمه شات اصلی
        captureBtn = Button(this).apply {
            text = "شروع عکاسی (۴ شات)"
            setBackgroundColor(android.graphics.Color.parseColor("#4A148C"))
            setTextColor(android.graphics.Color.WHITE)
            setOnClickListener { startPhotoSession() }
        }
        rootLayout.addView(
            captureBtn,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                setMargins(0, 0, 0, 80)
            }
        )

        // دکمه تنظیمات ادمین (گوشه بالا راست)
        settingsBtn = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_manage)
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            setOnClickListener { showAdminSettingsDialog() }
        }
        rootLayout.addView(
            settingsBtn,
            FrameLayout.LayoutParams(120, 120).apply {
                gravity = Gravity.TOP or Gravity.END
                setMargins(0, 50, 40, 0)
            }
        )

        setContentView(rootLayout)

        cameraExecutor = Executors.newSingleThreadExecutor()
        startCamera()
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }
            imageCapture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()

            val cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA
            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageCapture)
            } catch (exc: Exception) {
                // در صورت نبود دوربین جلو، سوئیچ به دوربین پشت
                cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun startPhotoSession() {
        capturedPhotos.clear()
        captureBtn.isEnabled = false
        settingsBtn.visibility = View.GONE
        takeNextPhoto(1)
    }

    private fun takeNextPhoto(index: Int) {
        if (index > 4) {
            onSessionComplete()
            return
        }

        val seconds = settingsManager.getSettings().countdownSeconds
        countdownText.visibility = View.VISIBLE

        object : CountDownTimer((seconds * 1000).toLong(), 1000) {
            override fun onTick(millisUntilFinished: Long) {
                val secLeft = (millisUntilFinished / 1000) + 1
                countdownText.text = "$secLeft"
            }

            override fun onFinish() {
                countdownText.text = "لبخند! 📸"
                captureSingleShot { file ->
                    capturedPhotos.add(file)
                    countdownText.postDelayed({
                        countdownText.visibility = View.GONE
                        takeNextPhoto(index + 1)
                    }, 800)
                }
            }
        }.start()
    }

    private fun captureSingleShot(onSaved: (File) -> Unit) {
        val capture = imageCapture ?: return
        val photoFile = File(
            outputDirectory,
            "SHOT_${System.currentTimeMillis()}.jpg"
        )
        val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()

        capture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    onSaved(photoFile)
                }
                override fun onError(exception: ImageCaptureException) {
                    Toast.makeText(this@MainActivity, "خطا در ثبت شات", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    private fun onSessionComplete() {
        captureBtn.isEnabled = true
        settingsBtn.visibility = View.VISIBLE
        countdownText.visibility = View.GONE

        // باز کردن پاپ‌آپ انتخاب فیلتر توسط مهمان قبل از چاپ
        showFilterChoiceDialog()
    }

    private fun showFilterChoiceDialog() {
        val filters = arrayOf(
            "رنگ طبیعی (Normal)",
            "سیاه و سفید پرکنتراست (Glam B&W)",
            "نوستالژیک گرم (Sepia)",
            "وینتیج مات (Cool Vintage)"
        )

        AlertDialog.Builder(this)
            .setTitle("انتخاب افکت و استایل چاپ")
            .setItems(filters) { _, which ->
                currentFilter = when (which) {
                    1 -> PhotoFilter.BW_GLAM
                    2 -> PhotoFilter.SEPIA
                    3 -> PhotoFilter.COOL_VINTAGE
                    else -> PhotoFilter.NORMAL
                }
                renderAndPrint()
            }
            .setCancelable(false)
            .show()
    }

    private fun renderAndPrint() {
        val settings = settingsManager.getSettings()
        val stripFile = File(outputDirectory, "STRIP_${System.currentTimeMillis()}.jpg")

        val success = StripRenderer.renderStrip(
            inputFiles = capturedPhotos,
            outputFile = stripFile,
            settings = settings,
            activeFilter = currentFilter
        )

        if (success) {
            val printManager = getSystemService(PRINT_SERVICE) as PrintManager
            val jobName = "${getString(R.string.app_name)} Print"
            val adapter = PrintStripAdapter(this, stripFile)
            printManager.print(jobName, adapter, PrintAttributes.Builder().build())
        } else {
            Toast.makeText(this, "خطا در ترکیب نوار عکس", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showAdminSettingsDialog() {
        val current = settingsManager.getSettings()
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(50, 40, 50, 20)
        }

        val titleInput = EditText(this).apply {
            hint = "عنوان رویداد / نام صاحب مجلس"
            setText(current.eventTitle)
        }
        val venueInput = EditText(this).apply {
            hint = "مکان / باغ تالار"
            setText(current.venueSubtitle)
        }
        val footerInput = EditText(this).apply {
            hint = "متن پاورقی / تاریخ مجلس"
            setText(current.footerText)
        }
        val countdownInput = EditText(this).apply {
            hint = "شمارش معکوس (ثانیه)"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setText(current.countdownSeconds.toString())
        }

        layout.addView(titleInput)
        layout.addView(venueInput)
        layout.addView(footerInput)
        layout.addView(countdownInput)

        AlertDialog.Builder(this)
            .setTitle("تنظیمات اختصاصی مجلس")
            .setView(layout)
            .setPositiveButton("ذخیره") { _, _ ->
                val newSettings = current.copy(
                    eventTitle = titleInput.text.toString(),
                    venueSubtitle = venueInput.text.toString(),
                    footerText = footerInput.text.toString(),
                    countdownSeconds = countdownInput.text.toString().toIntOrNull() ?: 3
                )
                settingsManager.saveSettings(newSettings)
                Toast.makeText(this, "تنظیمات مجلس ذخیره شد", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("انصراف", null)
            .show()
    }

    private val outputDirectory: File
        get() {
            val mediaDir = externalMediaDirs.firstOrNull()?.let {
                File(it, resources.getString(R.string.app_name)).apply { mkdirs() }
            }
            return if (mediaDir != null && mediaDir.exists()) mediaDir else filesDir
        }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }
}
