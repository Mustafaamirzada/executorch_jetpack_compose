package com.example.imgpreds.viewmodel

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.imgpreds.data.PhotoModelExecutor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.opencv.core.Rect
import java.util.concurrent.atomic.AtomicBoolean

class CameraViewModel: ViewModel() {
    private lateinit var modelExecutor: PhotoModelExecutor
    private var isProcessing = AtomicBoolean(false)
    private var processingJob: Job? = null

    var uiState by mutableStateOf<UiState>(UiState.Idle)
        private set

    var currentPrediction by mutableStateOf("")
        private set

    var confidence by mutableStateOf(0f)
        private set

    var inferenceTime by mutableStateOf(0L)
        private set

    var isModelReady by mutableStateOf(false)
        private set

    var fps by mutableStateOf(0f)
        private set

    private var frameCount = 0
    private var lastFpsUpdate = System.currentTimeMillis()

    data class FrameResult(
        val bitmap: Bitmap,
        val handBbox: Rect?,
        val prediction: PhotoModelExecutor.Prediction?,
        val inferenceTime: Long
    )

    // load the model in app view model scope
    fun initializeModel(context: Context) {
        viewModelScope.launch {
            uiState = UiState.Loading
            try {
                withContext(Dispatchers.IO) {
                    modelExecutor = PhotoModelExecutor(context)
                }
                isModelReady = modelExecutor.isReady()

                if (isModelReady) {
                    uiState = UiState.Ready
                    currentPrediction = "Loaded Show a sign!"
                } else {
                    uiState = UiState.Error("Failed to load model")
                }
            } catch (e: Exception) {
                uiState = UiState.Error("Error: ${e.message}")
            }
        }
    }

    // processing the video frames
    fun processFrame(bitmap: Bitmap) {
        // Update FPS
        frameCount++
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastFpsUpdate >= 1000) {
            fps = frameCount * 1000f / (currentTime - lastFpsUpdate)
            frameCount = 0
            lastFpsUpdate = currentTime
        }

        // Skip if already processing or model not ready
        if (!isModelReady || isProcessing.getAndSet(true)) {
            return
        }

        processingJob?.cancel()
        processingJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val result = modelExecutor.analyzePhoto(bitmap)

                withContext(Dispatchers.Main) {
                    if (result?.error == null && result?.predictions?.isNotEmpty() == true) {
                        val topPrediction = result.predictions.first()
                        currentPrediction = topPrediction.label
                        confidence = topPrediction.confidence
                        inferenceTime = result.inferenceTime

                        uiState = UiState.Success(
                            predictions = result.predictions,
                            inferenceTime = result.inferenceTime
                        )
                    } else if (result?.error != null) {
                        uiState = UiState.Error("Inference error: ${result.error}")
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    uiState = UiState.Error("Processing failed: ${e.message}")
                }
            } finally {
                isProcessing.set(false)
            }
        }
    }

    // stop the processing
    fun stopProcessing() {
        processingJob?.cancel()
        isProcessing.set(false)
    }

    // the app ui state
    sealed class UiState {
        object Idle : UiState()
        object Loading : UiState()
        object Ready : UiState()
        data class Success(
            val predictions: List<PhotoModelExecutor.Prediction>,
            val inferenceTime: Long
        ) : UiState()

        data class Error(val message: String) : UiState()
    }
}
