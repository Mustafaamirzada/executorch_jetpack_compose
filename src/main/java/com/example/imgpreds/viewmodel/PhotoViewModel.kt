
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PhotoViewModel : ViewModel() {

    private lateinit var modelExecutor: PhotoModelExecutor

    var uiState by mutableStateOf<UiState>(UiState.Idle)
        private set

    var analysisResult by mutableStateOf<PhotoModelExecutor.PhotoAnalysisResult?>(null)
        private set

    var isModelReady by mutableStateOf(false)
        private set

    var showResultsDialog by mutableStateOf(false)
        private set

    fun initializeModel(context: Context) {
        viewModelScope.launch {
            uiState = UiState.Loading
            try {
                withContext(Dispatchers.IO) {
                    modelExecutor = PhotoModelExecutor(context)
                }
                isModelReady = modelExecutor.isReady()

                uiState = if (isModelReady) {
                    UiState.Ready
                } else {
                    UiState.Error("Failed to load model")
                }
            } catch (e: Exception) {
                uiState = UiState.Error("Error: ${e.message}")
            }
        }
    }

    fun analyzePhoto(bitmap: Bitmap) {
        if (!isModelReady) return

        viewModelScope.launch {
            uiState = UiState.Processing
            try {
                val result = withContext(Dispatchers.IO) {
                    modelExecutor.analyzePhoto(bitmap)
                }

                analysisResult = result
                showResultsDialog = true
                uiState = if (result?.error == null) {
                    UiState.Success
                } else {
                    UiState.Error(result.error ?: "Analysis failed")
                }
            } catch (e: Exception) {
                uiState = UiState.Error("Analysis error: ${e.message}")
            }
        }
    }

    fun dismissResultsDialog() {
        showResultsDialog = false
        analysisResult = null
    }

    fun resetState() {
        uiState = UiState.Idle
        analysisResult = null
        showResultsDialog = false
    }

    sealed class UiState {
        object Idle : UiState()
        object Loading : UiState()
        object Ready : UiState()
        object Processing : UiState()
        object Success : UiState()
        data class Error(val message: String) : UiState()
    }
}
