package com.example.smarthelmet

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import java.io.IOException
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.support.common.FileUtil
import org.tensorflow.lite.support.common.ops.NormalizeOp
import org.tensorflow.lite.support.image.ImageProcessor
import org.tensorflow.lite.support.image.TensorImage
import org.tensorflow.lite.support.image.ops.ResizeOp
import org.tensorflow.lite.support.image.ops.Rot90Op
import java.util.ArrayList

/**
 * Helper class to wrap TensorFlow Lite object detection logic.
 *
 * Requirements:
 * - Model file in assets: helmet_detector.tflite
 * - Model Input: 300x300 or 224x224 (automatically resized)
 * - Model Output: YOLOv8 [1, 6, 8400]
 *
 * Note: If using a Classification model instead, logic in 'detect' method needs adjustment.
 */
class ObjectDetectorHelper(
    private val context: Context,
    private val listener: DetectorListener
) {

    private var interpreter: Interpreter? = null
    private var inputImageWidth: Int = 0
    private var inputImageHeight: Int = 0

    // Model settings
    private val modelName = "best_float16.tflite"
    private val confidenceThreshold = 0.5f
    private val numThreads = 4

    // TFLite Support Library objects
    private var tfInputImage: TensorImage? = null

    init {
        setupInterpreter()
    }

    private fun setupInterpreter() {
        try {
            val options = Interpreter.Options()
            options.setNumThreads(numThreads)

            // GPU Delegate disabled for stability to prevent NoClassDefFoundError
            // options.addDelegate(GpuDelegate())

            // Load model
            val modelFile = FileUtil.loadMappedFile(context, modelName)
            interpreter = Interpreter(modelFile, options)

            // Read input shape - Safely
            val inputTensor = interpreter?.getInputTensor(0)
            if (inputTensor != null) {
                val inputShape = inputTensor.shape() // {1, height, width, 3}
                inputImageHeight = inputShape[1]
                inputImageWidth = inputShape[2]
                Log.d("ObjectDetector", "Model loaded. Input size: $inputImageWidth x $inputImageHeight")
            } else {
                 listener.onError("Error: Could not read Input Tensor.")
            }

        } catch (e: IOException) {
            listener.onError("Model Missing: Ensure '$modelName' is in assets/ folder.")
            Log.e("ObjectDetector", "TFLite Load Error", e)
        } catch (e: Throwable) { // Changed to Throwable to catch NoClassDefFoundError
            listener.onError("Init Failed: ${e.message}")
            Log.e("ObjectDetector", "General Error", e)
        }
    }

    fun detect(image: Bitmap, rotation: Int) {
        if (interpreter == null) return

        val startTime = SystemClock.uptimeMillis()

        try {
            // 1. Preprocess Image
            val imageProcessor = ImageProcessor.Builder()
                .add(ResizeOp(inputImageHeight, inputImageWidth, ResizeOp.ResizeMethod.BILINEAR))
                .add(Rot90Op(-rotation / 90))
                .add(NormalizeOp(0f, 255f)) // Normalize to [0,1]
                .build()

            tfInputImage = TensorImage.fromBitmap(image)
            tfInputImage = imageProcessor.process(tfInputImage)

            // 2. Prepare Output Buffer for YOLOv8 [1, 6, 8400]
            // Format: [Batch, Channels, Anchors] -> [1, 6, 8400]
            // Channels: 0=x, 1=y, 2=w, 3=h, 4=Class0(Helmet), 5=Class1(No Helmet)
            val outputBuffer = Array(1) { Array(6) { FloatArray(8400) } }

            // 3. Run Inference
            interpreter?.run(tfInputImage?.buffer, outputBuffer)

            // 4. Parse Results (YOLO Post-processing)
            val output = outputBuffer[0] // [6][8400]
            
            val boxes = ArrayList<android.graphics.RectF>()
            val scores = ArrayList<Float>()
            val classes = ArrayList<Int>()

            val numAnchors = 8400
            
            for (i in 0 until numAnchors) {
                // Extract scores
                val scoreHelmet = output[4][i]
                val scoreNoHelmet = output[5][i]
                
                // Determine max score and class
                var maxScore = scoreHelmet
                var classIndex = 0 // 0 = Helmet
                
                if (scoreNoHelmet > scoreHelmet) {
                    maxScore = scoreNoHelmet
                    classIndex = 1 // 1 = No Helmet
                }

                if (maxScore > confidenceThreshold) {
                    val cx = output[0][i]
                    val cy = output[1][i]
                    val w = output[2][i]
                    val h = output[3][i]

                    // YOLO outputs normalized coordinates relative to 640x640 usually, 
                    // or absolute pixels depending on export. 
                    // Usually pixels if not TFLite Metadata normalized. 
                    // Assuming pixels since this is standard export.
                    
                    val left = cx - w / 2
                    val top = cy - h / 2
                    val right = cx + w / 2
                    val bottom = cy + h / 2

                    boxes.add(android.graphics.RectF(left, top, right, bottom))
                    scores.add(maxScore)
                    classes.add(classIndex)
                }
            }

            // 5. Non-Maximum Suppression (NMS)
            val nmsResults = applyNMS(boxes, scores, classes, 0.5f)
            
            val processingTime = SystemClock.uptimeMillis() - startTime
            listener.onResults(nmsResults, processingTime)

        } catch (e: Throwable) {
            Log.e("ObjectDetector", "Inference Error", e)
            listener.onError("Inference Error: ${e.message}")
        }
    }
    
    // Simple NMS Implementation
    private fun applyNMS(
        boxes: ArrayList<android.graphics.RectF>, 
        scores: ArrayList<Float>, 
        classes: ArrayList<Int>, 
        iouThreshold: Float
    ): List<DetectionResult> {
        val results = ArrayList<DetectionResult>()
        val indices = ArrayList<Int>()
        for (i in boxes.indices) indices.add(i)
        
        // Sort by score descending
        indices.sortWith { i1, i2 -> scores[i2].compareTo(scores[i1]) }
        
        while (indices.isNotEmpty()) {
            val current = indices[0]
            val boxCurrent = boxes[current]
            
            results.add(DetectionResult(boxCurrent, scores[current], classes[current]))
            indices.removeAt(0)
            
            val iterator = indices.iterator()
            while (iterator.hasNext()) {
                val next = iterator.next()
                val boxNext = boxes[next]
                
                if (calculateIoU(boxCurrent, boxNext) > iouThreshold) {
                    iterator.remove()
                }
            }
        }
        return results
    }

    private fun calculateIoU(box1: android.graphics.RectF, box2: android.graphics.RectF): Float {
        val left = kotlin.math.max(box1.left, box2.left)
        val top = kotlin.math.max(box1.top, box2.top)
        val right = kotlin.math.min(box1.right, box2.right)
        val bottom = kotlin.math.min(box1.bottom, box2.bottom)

        val intersectionWidth = kotlin.math.max(0f, right - left)
        val intersectionHeight = kotlin.math.max(0f, bottom - top)
        val intersectionArea = intersectionWidth * intersectionHeight

        val box1Area = box1.width() * box1.height()
        val box2Area = box2.width() * box2.height()

        return intersectionArea / (box1Area + box2Area - intersectionArea)
    }

    data class DetectionResult(val box: android.graphics.RectF, val score: Float, val classIndex: Int)

    interface DetectorListener {
        fun onError(error: String)
        fun onResults(results: List<DetectionResult>, inferenceTime: Long)
    }
}