package com.example.smarthelmet

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.example.smarthelmet.ObjectDetectorHelper
import com.example.smarthelmet.OverlayView
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity(), ObjectDetectorHelper.DetectorListener {

    private lateinit var viewFinder: PreviewView
    private lateinit var tvDetectionStatus: TextView
    private lateinit var tvWarning: TextView
    private lateinit var overlayBackground: View
    private lateinit var overlayView: OverlayView

    private lateinit var cameraExecutor: ExecutorService
    private var objectDetectorHelper: ObjectDetectorHelper? = null
    
    private var lastDetectionTime: Long = 0
    private val WARNING_PERSISTENCE_MS = 10000 // 10 seconds

    private val requestPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted: Boolean ->
            if (isGranted) {
                startCamera()
            } else {
                Toast.makeText(this, "Camera permission required", Toast.LENGTH_LONG).show()
                finish()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        viewFinder = findViewById(R.id.viewFinder)
        tvDetectionStatus = findViewById(R.id.tvDetectionStatus)
        tvWarning = findViewById(R.id.tvWarning)
        overlayBackground = findViewById(R.id.overlayBackground)
        
        overlayView = findViewById(R.id.overlayView)

        objectDetectorHelper = ObjectDetectorHelper(this, this)

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            requestPermissionLauncher.launch(Manifest.permission.CAMERA)
        }

        cameraExecutor = Executors.newSingleThreadExecutor()
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)

        cameraProviderFuture.addListener({
            val cameraProvider: ProcessCameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder()
                .build()
                .also {
                    it.setSurfaceProvider(viewFinder.surfaceProvider)
                }

            val imageAnalyzer = ImageAnalysis.Builder()
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also {
                    it.setAnalyzer(cameraExecutor) { imageProxy ->
                        processImageProxy(imageProxy)
                    }
                }

            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    this, cameraSelector, preview, imageAnalyzer)
                
            } catch (exc: Exception) {
                Log.e("SmartHelmet", "Use case binding failed", exc)
            }

        }, ContextCompat.getMainExecutor(this))
    }

    private fun processImageProxy(imageProxy: ImageProxy) {
        val bitmap = try {
             imageProxy.toBitmap()
        } catch (e: Exception) {
            null
        }

        if (bitmap != null) {
            objectDetectorHelper?.detect(bitmap, imageProxy.imageInfo.rotationDegrees)
        }
        
        imageProxy.close()
    }

    override fun onResults(results: List<ObjectDetectorHelper.DetectionResult>, inferenceTime: Long) {
        runOnUiThread {
            val fps = if (inferenceTime > 0) 1000 / inferenceTime else 0
            
            overlayView.setResults(results, 640, 640)

            var noHelmetDetected = false
            var maxConfidence = 0f
            
            for (result in results) {
                if (result.classIndex == 1) { // No Helmet
                    noHelmetDetected = true
                    if (result.score > maxConfidence) maxConfidence = result.score
                }
            }
            
            val currentTime = System.currentTimeMillis()

            if (noHelmetDetected) {
                lastDetectionTime = currentTime
            }

            val showWarning = noHelmetDetected || (currentTime - lastDetectionTime < WARNING_PERSISTENCE_MS)

            if (showWarning) {
                tvWarning.visibility = View.VISIBLE
                tvWarning.text = "⚠️ NO HELMET DETECTED"
                overlayBackground.setBackgroundColor(0x88FF0000.toInt())
                
                if (noHelmetDetected) {
                    tvDetectionStatus.text = "Nearby rider without helmet detected! (${(maxConfidence * 100).toInt()}%)"
                } else {
                    tvDetectionStatus.text = "Warning Persisting... (Recent Detection)"
                }
                
            } else {
                tvWarning.visibility = View.GONE
                overlayBackground.setBackgroundColor(0x88000000.toInt())
                tvDetectionStatus.text = "Monitoring for helmet compliance...\nFPS: $fps"
            }
        }
    }

    override fun onError(error: String) {
        runOnUiThread {
            Toast.makeText(this, error, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }
}
