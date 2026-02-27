package com.example.imgpreds.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import org.pytorch.executorch.Module
import org.pytorch.executorch.Tensor
import org.pytorch.executorch.*
import java.io.File
import java.io.FileOutputStream
import org.pytorch.executorch.EValue
import java.nio.ByteBuffer
import java.nio.ByteOrder
import androidx.core.graphics.scale

class PhotoModelExecutor(private val context: Context) {
    private var module: Module? = null
    private var isInitialized = false

    companion object {
        const val MODEL_NAME = "Pytorch_MyMobile_Net_Original_model_224.pte"
        const val INPUT_SIZE = 224
        const val NUM_CLASSES = 35

        val CLASS_LABELS = listOf(
            "آ", "ا", "ب", "پ", "ت", "ث", "ج", "چ", "ح", "خ",
            "د", "ذ", "ر", "ز", "ژ", "س", "ش", "ص", "ض", "ط",
            "ظ", "ع", "غ", "ف", "ق", "ک", "گ", "ل", "لا", "م",
            "ن", "و", "ها", "ه", "ی"
        )
    }

    init {
        initializeModel()
    }

    private fun initializeModel() {
        try {
            val modelFile = copyAssetToCache(MODEL_NAME)
            module = Module.load(modelFile.absolutePath)
            isInitialized = true
            Log.d("Model", "Model loaded successfully")
        } catch (e: Exception) {
            Log.e("PhotoModel", "Failed to load model", e)
        }
    }

    private fun copyAssetToCache(filename: String): File {
        val cacheFile = File(context.cacheDir, filename)
        if (cacheFile.exists() && cacheFile.length() > 0) {
            return cacheFile
        }

        context.assets.open(filename).use { inputStream ->
            FileOutputStream(cacheFile).use { outputStream ->
                inputStream.copyTo(outputStream)
            }
        }
        return cacheFile
    }

    fun isReady(): Boolean = isInitialized && module != null

    fun analyzePhoto(bitmap: Bitmap): PhotoAnalysisResult? {
        val startTime = System.currentTimeMillis()
        return try {
            // Preprocess the image
            val processedBitmap = preprocessForModel(bitmap)
            Log.d("processed", "{The Processed Bitmap ${processedBitmap.rowBytes}}")

            // Convert to tensor and run inference
            val inputTensor = bitmapToTensor(processedBitmap)
            Log.d("Tensor", "{Tensor Object ${inputTensor.dataAsFloatArray}}")

            // 4. Wrap tensor in EValue for Exe torch API
            val inputEValue = EValue.from(inputTensor)

            val outputs = module?.forward(inputEValue)
                ?: throw IllegalStateException("Model not loaded")
            Log.d("Outputs", "Outputs Tensor ${outputs.indices}")

            // Extract output tensor
            val outputTensor = outputs[0].toTensor()
            Log.d("Inference", "Model Inference : $outputTensor")

            // Process outputs
            val predictions = processOutput(outputTensor)
            Log.d("Prediction", "Output Predictions: $predictions")
            val inferenceTime = System.currentTimeMillis() - startTime

            PhotoAnalysisResult(
                originalBitmap = bitmap,
                processedBitmap = processedBitmap,
                predictions = predictions,
                inferenceTime = inferenceTime,
                error = null
            )

        } catch (e: Exception) {
            Log.e("PhotoModelExecutor", "Analysis error", e)
            PhotoAnalysisResult(
                originalBitmap = bitmap,
                processedBitmap = null,
                predictions = emptyList(),
                inferenceTime = 0,
                error = e.message
            )
        }
    }

    private fun preprocessForModel(bitmap: Bitmap): Bitmap {
        val cropped = centerCrop(bitmap)
        return cropped.scale(INPUT_SIZE, INPUT_SIZE)
    }

    private fun centerCrop(bitmap: Bitmap): Bitmap {
        val size = minOf(bitmap.width, bitmap.height)
        val x = (bitmap.width - size) / 2
        val y = (bitmap.height - size) / 2
        return Bitmap.createBitmap(bitmap, x, y, size, size)
    }

    private fun bitmapToTensor(bitmap: Bitmap): Tensor {
        val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
        bitmap.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)

        val byteBuffer = ByteBuffer
            .allocateDirect(4 * 3 * INPUT_SIZE * INPUT_SIZE) // float = 4 bytes
            .order(ByteOrder.nativeOrder())

        // val floatBuffer = FloatBuffer.allocate(3 * INPUT_SIZE * INPUT_SIZE)
        val floatBuffer = byteBuffer.asFloatBuffer()

        val imageSize = INPUT_SIZE * INPUT_SIZE
        // Normalize pixels to [0, 1] and convert to CHW format
        for (i in 0 until imageSize) {
            val pixel = pixels[i]

            val r = Color.red(pixel) / 255f
            val g = Color.green(pixel) / 255f
            val b = Color.blue(pixel) / 255f

            floatBuffer.put(i, r)
            floatBuffer.put(i + imageSize, g)
            floatBuffer.put(i + imageSize * 2, b)
        }

        return Tensor.fromBlob(
            floatBuffer,
            longArrayOf(1, 3, INPUT_SIZE.toLong(), INPUT_SIZE.toLong())
        )
    }

    private fun processOutput(outputs: Tensor): List<Prediction> {
        // val outputTensor = outputs.firstOrNull() ?: return emptyList()
        val scores = outputs.dataAsFloatArray

        // val outputArray = scores.getDataAsFloatArray()

        // Apply softmax
        val probabilities = softmax(scores)

        // Get top 3 predictions
        return probabilities
            .mapIndexed { index, confidence -> Prediction(CLASS_LABELS.getOrElse(index) { "Class $index" }, confidence) }
            .sortedByDescending { it.confidence }
            .take(3)
            .filter { it.confidence > 0.1f } // Filter low confidence predictions
    }

    private fun softmax(input: FloatArray): FloatArray {
        val max = input.maxOrNull() ?: 0f
        val expValues = FloatArray(input.size)
        var sum = 0f

        for (i in input.indices) {
            expValues[i] = kotlin.math.exp((input[i] - max).toDouble()).toFloat()
            sum += expValues[i]
        }

        if (sum > 0) {
            for (i in expValues.indices) {
                expValues[i] /= sum
            }
        }

        return expValues
    }

    data class PhotoAnalysisResult(
        val originalBitmap: Bitmap,
        val processedBitmap: Bitmap?,
        val predictions: List<Prediction>,
        val inferenceTime: Long,
        val error: String?
    )

    data class Prediction(
        val label: String,
        val confidence: Float
    )
}
