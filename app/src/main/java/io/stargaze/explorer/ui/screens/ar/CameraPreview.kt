package io.stargaze.explorer.ui.screens.ar

import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat

private const val TAG = "CameraPreview"

@Composable
fun CameraPreview(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraProviderFuture = remember { ProcessCameraProvider.getInstance(context) }
    // The preview use case is bound to the Activity lifecycle, so leaving the composable
    // (AR toggle off, tab switch) does not stop the camera by itself. Keep a handle so we can
    // unbind it when this preview leaves composition.
    val preview = remember { Preview.Builder().build() }

    DisposableEffect(lifecycleOwner) {
        onDispose {
            if (cameraProviderFuture.isDone) {
                try {
                    cameraProviderFuture.get().unbind(preview)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to unbind camera preview", e)
                }
            } else {
                // Provider is still initializing; unbind as soon as it is ready so a late
                // bindToLifecycle from the factory below is undone.
                cameraProviderFuture.addListener({
                    try {
                        cameraProviderFuture.get().unbind(preview)
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed to unbind camera preview", e)
                    }
                }, ContextCompat.getMainExecutor(context))
            }
        }
    }

    AndroidView(
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            val executor = ContextCompat.getMainExecutor(ctx)
            cameraProviderFuture.addListener({
                try {
                    val cameraProvider = cameraProviderFuture.get()
                    preview.setSurfaceProvider(previewView.surfaceProvider)
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to bind camera preview", e)
                }
            }, executor)
            previewView
        },
        modifier = modifier
    )
}
