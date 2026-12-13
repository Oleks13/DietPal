package com.example.dietpalmichele.schermate

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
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
import androidx.lifecycle.LifecycleOwner
import java.io.File

@Composable
fun ScannerScreen(
    modifier: Modifier = Modifier,
    onFotoScattata: (File) -> Unit = {}
) {
    val context = LocalContext.current

    var permessoConcesso by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
        )
    }

    val richiediPermesso = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { concesso ->
        permessoConcesso = concesso
    }

    LaunchedEffect(Unit) {
        if (!permessoConcesso) {
            richiediPermesso.launch(Manifest.permission.CAMERA)
        }
    }

    if (permessoConcesso) {
        FotocameraConScatto(
            modifier = modifier.fillMaxSize(),
            onFotoScattata = onFotoScattata
        )
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Per fotografare il pasto serve il permesso per la fotocamera.")
            Button(onClick = { richiediPermesso.launch(Manifest.permission.CAMERA) }) {
                Text("Concedi permesso")
            }
        }
    }
}

@Composable
fun FotocameraConScatto(
    modifier: Modifier = Modifier,
    onFotoScattata: (File) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = context as LifecycleOwner
    val imageCapture = remember { ImageCapture.Builder().build() }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val previewView = PreviewView(ctx)
                val futuroProvider = ProcessCameraProvider.getInstance(ctx)

                futuroProvider.addListener({
                    val provider = futuroProvider.get()
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
                    provider.unbindAll()
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageCapture
                    )
                }, ContextCompat.getMainExecutor(ctx))

                previewView
            }
        )

        Button(
            onClick = { scattaFoto(context, imageCapture, onFotoScattata) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp)
        ) {
            Text("Scatta")
        }
    }
}

private fun scattaFoto(
    context: Context,
    imageCapture: ImageCapture,
    onFatto: (File) -> Unit
) {
    val file = File(context.cacheDir, "pasto_${System.currentTimeMillis()}.jpg")
    val opzioni = ImageCapture.OutputFileOptions.Builder(file).build()

    imageCapture.takePicture(
        opzioni,
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                onFatto(file)
            }

            override fun onError(exception: ImageCaptureException) {
                Toast.makeText(
                    context,
                    "Errore: ${exception.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    )
}
