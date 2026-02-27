package com.example.imgpreds.ui.screens.camera

import android.Manifest
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Build
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.imgpreds.viewmodel.PhotoViewModel
import androidx.compose.material.icons.filled.CameraFront
import androidx.compose.material.icons.filled.CameraRear
import androidx.compose.material3.IconButton
import androidx.exifinterface.media.ExifInterface
import java.io.File
import android.graphics.BitmapFactory
import android.os.Bundle
import android.widget.Toast

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun CameraCaptureScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val viewModel: PhotoViewModel = viewModel()
    val uiState = viewModel.uiState
    val showResultsDialog = viewModel.showResultsDialog
    val analysisResult = viewModel.analysisResult

    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var hasCameraPermission by remember { mutableStateOf(false) }
    var isFrontCamera by remember { mutableStateOf(false) } // Track camera facing

    var cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
    // Initialize model
    LaunchedEffect(Unit) {
        viewModel.initializeModel(context)
    }

    // Camera permission launcher
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasCameraPermission = isGranted
        if (isGranted) {
            setupCamera(previewView, lifecycleOwner, context, isFrontCamera) { ic ->
                imageCapture = ic
            }
        }
    }

    // Check permission on start
    LaunchedEffect(Unit) {
        val permissionCheck = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        )
        hasCameraPermission = permissionCheck == android.content.pm.PackageManager.PERMISSION_GRANTED

        if (!hasCameraPermission) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Gallery picker launcher
    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let { selectedUri ->
            // Load and analyze the selected image
            val bitmap = context.contentResolver.openInputStream(selectedUri)?.use { inputStream ->
                BitmapFactory.decodeStream(inputStream)
            }
            bitmap?.let { viewModel.analyzePhoto(it) }
        }
    }

    Scaffold(
        bottomBar = {
            CameraControls(
                onCaptureClick = {
                    capturePhoto(imageCapture, context, isFrontCamera) { bitmap ->
                        viewModel.analyzePhoto(bitmap)
                    }
                },
                onGalleryClick = {
                    galleryLauncher.launch("image/*")
                },
                onSwitchCamera = {
                    isFrontCamera = !isFrontCamera
                    // Reinitialize camera with new facing
                    setupCamera(previewView, lifecycleOwner, context, isFrontCamera) { ic ->
                        imageCapture = ic
                    }
                },
                isProcessing = uiState is PhotoViewModel.UiState.Processing,
                isFrontCamera = isFrontCamera
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            if (hasCameraPermission) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            previewView = this
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    update = { pv ->
                        if (imageCapture == null) {
                            setupCamera(pv, lifecycleOwner, context, isFrontCamera) { ic ->
                                imageCapture = ic
                            }
                        }
                    }
                )
            } else {
                // Permission denied view
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("Camera permission required")
                    Text("Please grant camera permission to use camera")
                }
            }

            // Loading overlay
            if (uiState is PhotoViewModel.UiState.Processing) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(48.dp),
                            strokeWidth = 4.dp
                        )
                        Text(
                            text = "Analyzing Photo...",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }
        }
    }

    // Show results dialog
    if (showResultsDialog && analysisResult != null) {
        PhotoAnalysisDialog(
            result = analysisResult,
            onDismiss = { viewModel.dismissResultsDialog() }
        )
    }
}

private fun setupCamera(
    previewView: PreviewView?,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    context: Context,
    useFrontCamera: Boolean = false,
    onImageCaptureCreated: (ImageCapture) -> Unit = {}
) {
    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)

    cameraProviderFuture.addListener({
        val cameraProvider = cameraProviderFuture.get()

        // Preview
        val preview = Preview.Builder().build()
        preview.surfaceProvider = previewView?.surfaceProvider

        // Image capture
        val imageCapture = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()

        onImageCaptureCreated(imageCapture)

        // Select camera based on preference
        val cameraSelector = if (useFrontCamera) {
            CameraSelector.DEFAULT_FRONT_CAMERA
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }

        try {
            cameraProvider.unbindAll()
            cameraProvider.bindToLifecycle(
                lifecycleOwner,
                cameraSelector,
                preview,
                imageCapture
            )
        } catch (e: Exception) {
            Log.e("CameraSetup", "Failed to bind camera", e)
        }
    }, ContextCompat.getMainExecutor(context))
}

@RequiresApi(Build.VERSION_CODES.O)
private fun capturePhoto(
    imageCapture: ImageCapture?,
    context: Context,
    isFrontCamera: Boolean = false,
    onPhotoCaptured: (Bitmap) -> Unit
) {
    if (imageCapture == null) return

    // Create temp file
    val tempFile = kotlin.io.path.createTempFile(
        directory = context.cacheDir.toPath(),
        prefix = "capture_",
        suffix = ".jpg"
    ).toFile()

    val outputOptions = ImageCapture.OutputFileOptions.Builder(tempFile).build()

    imageCapture.takePicture(
        outputOptions,
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                val msg = "Photo Captured Successfully: ${output.savedUri}"

                val uriFilePath = output.savedUri?.path
                val path: String = uriFilePath.toString()

                val bundle = Bundle()
                bundle.putString("image", path)
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()

                // Load bitmap with proper rotation
                val bitmap = loadBitmapWithRotation(tempFile, context, isFrontCamera)
                bitmap?.let {onPhotoCaptured(it)}

                // Load bitmap from saved file
                // val originalBitmap = android.graphics.BitmapFactory.decodeFile(tempFile.absolutePath)
            }
            override fun onError(exception: ImageCaptureException) {
                Log.e("CameraCapture", "Photo capture failed", exception)
            }
        }
    )

}

private fun Bitmap.rotate(degrees: Int): Bitmap {
    if (degrees == 0) return this
    val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
    return Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
}

private fun loadBitmapWithRotation(
    file: File,
    context: Context,
    isFrontCamera: Boolean = false
): Bitmap? {
    return try {
        // First, read the EXIF orientation
        val exif = android.media.ExifInterface(file.absolutePath)
        val orientation = exif.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )

        // Load the bitmap
        val options = android.graphics.BitmapFactory.Options().apply {
            inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
        }
        val originalBitmap = android.graphics.BitmapFactory.decodeFile(file.absolutePath, options)
            ?: return null

        // Apply rotation based on EXIF data
        val rotatedBitmap = rotateBitmap(originalBitmap, orientation)

        // If using front camera, also flip horizontally
        val finalBitmap = if (isFrontCamera) {
            flipBitmapHorizontally(rotatedBitmap)
        } else {
            rotatedBitmap
        }

        // Clean up
        originalBitmap.recycle()

        finalBitmap
    } catch (e: Exception) {
        Log.e("BitmapLoader", "Failed to load bitmap with rotation", e)
        null
    }
}

private fun rotateBitmap(bitmap: Bitmap, orientation: Int): Bitmap {
    val matrix = android.graphics.Matrix()

    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> {
            matrix.postRotate(90f)
        }
        ExifInterface.ORIENTATION_ROTATE_180 -> {
            matrix.postRotate(180f)
        }
        ExifInterface.ORIENTATION_ROTATE_270 -> {
            matrix.postRotate(270f)
        }
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> {
            matrix.preScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
            matrix.preScale(1f, -1f)
        }
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postRotate(90f)
            matrix.preScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postRotate(270f)
            matrix.preScale(-1f, 1f)
        }
        // ORIENTATION_NORMAL and ORIENTATION_UNDEFINED - do nothing
    }

    return if (matrix.isIdentity) {
        // No transformation needed
        bitmap
    } else {
        Bitmap.createBitmap(
            bitmap,
            0, 0,
            bitmap.width,
            bitmap.height,
            matrix,
            true
        ).also {
            // Recycle the original bitmap if we created a new one
            if (it != bitmap) {
                bitmap.recycle()
            }
        }
    }
}
private fun flipBitmapHorizontally(bitmap: Bitmap): Bitmap {
    val matrix = android.graphics.Matrix().apply {
        preScale(-1f, 1f) // Horizontal flip
    }

    return Bitmap.createBitmap(
        bitmap,
        0, 0,
        bitmap.width,
        bitmap.height,
        matrix,
        true
    )
}

@Composable
fun CameraControls(
    onCaptureClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onSwitchCamera: () -> Unit,
    isProcessing: Boolean,
    isFrontCamera: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Camera switch button
        IconButton(
            onClick = onSwitchCamera,
            enabled = !isProcessing,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                if (isFrontCamera)
                    Icons.Filled.CameraRear
                else
                    Icons.Filled.CameraFront,
                contentDescription = "Switch Camera",
                modifier = Modifier.size(32.dp)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Capture button
        Button(
            onClick = onCaptureClick,
            enabled = !isProcessing,
            modifier = Modifier.fillMaxWidth(0.8f)
        ) {
            Icon(
                Icons.Filled.PhotoCamera,
                contentDescription = "Capture",
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.size(8.dp))
            Text("Capture Photo")
        }

        // Gallery button
//        Button(
//            onClick = onGalleryClick,
//            enabled = !isProcessing,
//            modifier = Modifier.fillMaxWidth(0.8f),
//            colors = ButtonDefaults.buttonColors(
//                containerColor = MaterialTheme.colorScheme.secondary
//            )
//        ) {
//            Icon(
//                Icons.Filled.PhotoLibrary,
//                contentDescription = "Gallery",
//                modifier = Modifier.size(24.dp)
//            )
//            Spacer(modifier = Modifier.size(8.dp))
//            Text("Choose from Gallery")
//        }
    }
}
