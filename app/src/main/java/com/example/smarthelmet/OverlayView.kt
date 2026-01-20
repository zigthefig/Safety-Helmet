package com.example.smarthelmet

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import java.util.LinkedList

class OverlayView(context: Context?, attrs: AttributeSet?) : View(context, attrs) {

    private var results: List<ObjectDetectorHelper.DetectionResult> = LinkedList()
    private var boxPaint = Paint()
    private var textPaint = Paint()
    private var scaleFactor = 1.0f
    private var bounds = RectF()

    init {
        initPaints()
    }

    fun clear() {
        textPaint.reset()
        boxPaint.reset()
        invalidate()
        initPaints()
    }

    private fun initPaints() {
        boxPaint.color = ContextCompat.getColor(context!!, android.R.color.holo_red_dark)
        boxPaint.style = Paint.Style.STROKE
        boxPaint.strokeWidth = 8f

        textPaint.color = ContextCompat.getColor(context!!, android.R.color.white)
        textPaint.style = Paint.Style.FILL
        textPaint.textSize = 50f
    }

    override fun draw(canvas: Canvas) {
        super.draw(canvas)

        for (result in results) {
            val boundingBox = result.box

            val top = boundingBox.top * scaleFactor
            val bottom = boundingBox.bottom * scaleFactor
            val left = boundingBox.left * scaleFactor
            val right = boundingBox.right * scaleFactor

            // Draw bounding box
            val drawableRect = RectF(left, top, right, bottom)
            canvas.drawRect(drawableRect, boxPaint)

            // Draw text
            val drawableText = "No Helmet: " + String.format("%.2f", result.score)
            canvas.drawText(drawableText, left, top - 10, textPaint)
        }
    }

    fun setResults(
        detectionResults: List<ObjectDetectorHelper.DetectionResult>,
        imageHeight: Int,
        imageWidth: Int,
    ) {
        results = detectionResults

        // Calculate scale factor
        // Only handling common case where image aspect ratio matches view or is close
        // For a perfect implementation, independent x/y scaling might be needed 
        // but typically preview view matches camera aspect ratio.
        scaleFactor =  width.toFloat() / imageWidth.toFloat()
        // Note: Ideally check height scaling too or fit center logic
        
        invalidate()
    }
}
