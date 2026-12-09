package com.example.photobooth

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import android.print.PrintAttributes
import android.print.PrintManager
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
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

class MainActivity : ComponentActivity() {
    private lateinit var preview: PreviewView; private lateinit var status: TextView; private lateinit var start: Button; private lateinit var print: Button; private lateinit var reset: Button; private lateinit var image: ImageView
    private var capture: ImageCapture? = null; private var provider: ProcessCameraProvider? = null; private var executor: ExecutorService = Executors.newSingleThreadExecutor(); private var stripFile: File? = null
    private val photos = mutableListOf<File>(); private val sessionDir get() = File(cacheDir, "session")
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) bindCamera() else showError("برای گرفتن عکس، دسترسی دوربین لازم است. از تنظیمات برنامه آن را فعال کنید.") }
    override fun onCreate(state: Bundle?) { super.onCreate(state); buildUi(); if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) bindCamera() else permission.launch(Manifest.permission.CAMERA) }
    private fun buildUi() {
        val layout = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(24,20,24,20); setBackgroundColor(0xFFFFF8FF.toInt()) }
        status = TextView(this).apply { text="برای شروع آماده است"; textSize=20f; gravity=Gravity.CENTER; setPadding(8,8,8,16) }; layout.addView(status, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT))
        preview = PreviewView(this); layout.addView(preview, LinearLayout.LayoutParams(-1,0,1f))
        image = ImageView(this).apply { visibility=View.GONE; scaleType=ImageView.ScaleType.FIT_CENTER }; layout.addView(image, LinearLayout.LayoutParams(-1,0,1f))
        start=button("شروع جلسه"); print=button("چاپ نوار", false); reset=button("شروع دوباره", false); layout.addView(start); layout.addView(print); layout.addView(reset); setContentView(layout)
        start.setOnClickListener { startSequence() }; print.setOnClickListener { printStrip() }; reset.setOnClickListener { resetSession() }
    }
    private fun button(label:String, enabled:Boolean=true)=Button(this).apply { text=label; isEnabled=enabled; textSize=17f }
    private fun bindCamera() { val future=ProcessCameraProvider.getInstance(this); future.addListener({ try { provider=future.get(); val p=Preview.Builder().build().also{it.setSurfaceProvider(preview.surfaceProvider)}; capture=ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build(); provider!!.unbindAll(); provider!!.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA,p,capture) } catch(e:Exception){showError("راه‌اندازی دوربین ممکن نشد: ${e.message}")} }, ContextCompat.getMainExecutor(this)) }
    private fun startSequence() { if (capture==null) { showError("دوربین آماده نیست"); return }; clearFiles(); start.isEnabled=false; print.isEnabled=false; preview.visibility=View.VISIBLE; image.visibility=View.GONE; captureOne(0) }
    private fun captureOne(index:Int) { if(index>=4){ finishSession(); return }; status.text="عکس ${index+1} از ۴ — ۳"; lifecycleScope.launch { for(n in 3 downTo 1){ status.text="عکس ${index+1} از ۴ — $n"; kotlinx.coroutines.delay(1000) }; val file=File(sessionDir,"photo_${index+1}.jpg"); file.parentFile?.mkdirs(); val options=ImageCapture.OutputFileOptions.Builder(file).build(); capture!!.takePicture(options,executor,object:ImageCapture.OnImageSavedCallback{ override fun onError(e:ImageCaptureException){runOnUiThread{showError("گرفتن عکس ${index+1} ناموفق بود: ${e.message}"); start.isEnabled=true}}; override fun onImageSaved(r:ImageCapture.OutputFileResults){runOnUiThread{photos.add(file); captureOne(index+1)}} }) } }
    private fun finishSession(){ status.text="در حال آماده‌سازی نوار…"; lifecycleScope.launch { try { val out=File(sessionDir,"strip.jpg"); val bmp=StripRenderer.render(photos,out); withContext(Dispatchers.Main){stripFile=out; image.setImageBitmap(bmp); preview.visibility=View.GONE; image.visibility=View.VISIBLE; print.isEnabled=true; reset.isEnabled=true; status.text="۴ عکس آماده است. چاپ را انتخاب کنید."} } catch(e:Exception){showError("ساخت نوار ناموفق بود: ${e.message}")}; start.isEnabled=true } }
    private fun printStrip(){ val file=stripFile ?: return; val pm=getSystemService(PrintManager::class.java); val attrs=PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize("PHOTOBOOTH_2X6","نوار ۲×۶ عمودی",2000,6000)).setResolution(PrintAttributes.Resolution("PHOTOBOOTH_300DPI","300 dpi",300,300)).setMinMargins(PrintAttributes.Margins.NO_MARGINS).build(); pm.print("نوار عکس فتوبوث",PrintStripAdapter(file),attrs) }
    private fun resetSession(){ clearFiles(); stripFile=null; image.setImageDrawable(null); image.visibility=View.GONE; preview.visibility=View.VISIBLE; print.isEnabled=false; reset.isEnabled=false; start.isEnabled=true; status.text="برای شروع آماده است" }
    private fun clearFiles(){ photos.clear(); sessionDir.deleteRecursively() }
    private fun showError(msg:String){ status.text=msg; Toast.makeText(this,msg,Toast.LENGTH_LONG).show(); reset.isEnabled=true }
    override fun onDestroy(){ super.onDestroy(); provider?.unbindAll(); executor.shutdown(); clearFiles() }
}
