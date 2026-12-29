/*
   COSA FA QUESTO FILE
   Disegna lo Scanner: chiede il permesso di usare la fotocamera, mostra
   l'inquadratura e scatta la foto.
   L'invio al server NON è qui: la foto scattata passa a MainActivity.kt.

   CameraX è lo strumento di Android che comanda la fotocamera.
   Le parole di Kotlin sono spiegate all'inizio di MainActivity.kt.
*/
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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.example.dietpalmichele.R
import java.io.File

// Lo sfondo dei testi sopra la fotocamera: nero, visibile al 55%
private val SfondoSuFoto = Color.Black.copy(alpha = 0.55f)

// La schermata. "onFotoScattata" e "onGalleria" sono le azioni decise da MainActivity.kt.
@Composable
fun ScannerScreen(
    modifier: Modifier = Modifier,
    onFotoScattata: (File) -> Unit = {},
    onGalleria: () -> Unit = {}
) {
    val context = LocalContext.current

    // true se l'utente ha già dato il permesso per la fotocamera
    var permessoConcesso by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
        )
    }

    // la finestra di Android che chiede il permesso; "concesso" è la risposta
    val richiediPermesso = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { concesso ->
        permessoConcesso = concesso
    }

    // se il permesso manca, lo chiedo appena si apre lo Scanner
    LaunchedEffect(Unit) {
        if (!permessoConcesso) {
            richiediPermesso.launch(Manifest.permission.CAMERA)
        }
    }

    // con il permesso mostro la fotocamera, senza permesso una spiegazione
    if (permessoConcesso) {
        FotocameraConScatto(
            modifier = modifier.fillMaxSize(),
            onFotoScattata = onFotoScattata,
            onGalleria = onGalleria
        )
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                painterResource(R.drawable.ic_fotocamera),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp)
            )
            Spacer(Modifier.height(16.dp))
            Text(
                "Per fotografare il pasto serve il permesso per la fotocamera.",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
            PulsantePrincipale(
                "Concedi permesso",
                onClick = { richiediPermesso.launch(Manifest.permission.CAMERA) }
            )
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onGalleria) { Text("Scegli dalla galleria") }
        }
    }
}

// L'inquadratura con sopra la cornice, la galleria e il pulsante di scatto
@Composable
fun FotocameraConScatto(
    modifier: Modifier = Modifier,
    onFotoScattata: (File) -> Unit = {},
    onGalleria: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = context as LifecycleOwner
    // imageCapture scatta la foto, previewView mostra l'inquadratura
    val imageCapture = remember { ImageCapture.Builder().build() }
    val previewView = remember {
        PreviewView(context).apply {
            // serve perché l'immagine segua la dissolvenza quando si cambia schermata
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    // true mentre la foto viene salvata: così due tocchi veloci non mandano due foto
    var scattoInCorso by remember { mutableStateOf(false) }

    // Accende la fotocamera quando si apre lo Scanner.
    // onDispose (più sotto) la spegne quando si esce
    DisposableEffect(lifecycleOwner) {
        var uscito = false
        var provider: ProcessCameraProvider? = null
        val futuroProvider = ProcessCameraProvider.getInstance(context)

        futuroProvider.addListener({
            // la fotocamera impiega un attimo: se l'utente è già uscito, non la accendo
            if (!uscito) {
                val pronto = futuroProvider.get()
                provider = pronto
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                pronto.unbindAll()
                pronto.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageCapture
                )
            }
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            uscito = true
            provider?.unbindAll()
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { previewView }
        )

        Text(
            "Inquadra tutto il piatto",
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 24.dp)
                .background(SfondoSuFoto, CircleShape)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        )

        // la cornice aiuta solo a centrare il piatto: la foto comprende anche quello che sta fuori
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(260.dp)
                .border(3.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(32.dp))
        )

        // in basso: la galleria a sinistra e il pulsante di scatto al centro
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 24.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .clip(RoundedCornerShape(16.dp))
                    .background(SfondoSuFoto)
                    .clickable(role = Role.Button, onClick = onGalleria)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Icon(
                    painterResource(R.drawable.ic_galleria),
                    contentDescription = null,
                    tint = Color.White
                )
                Text("Galleria", style = MaterialTheme.typography.labelMedium, color = Color.White)
            }

            PulsanteScatto(
                attivo = !scattoInCorso,
                modifier = Modifier.align(Alignment.Center),
                onClick = {
                    scattoInCorso = true
                    scattaFoto(
                        context,
                        imageCapture,
                        onFatto = { file ->
                            onFotoScattata(file)
                            scattoInCorso = false
                        },
                        onErrore = { scattoInCorso = false }
                    )
                }
            )
        }
    }
}

// Il cerchio bianco per scattare: mentre lo si tocca si rimpicciolisce all'88%
@Composable
private fun PulsanteScatto(attivo: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val tocco = remember { MutableInteractionSource() }
    val premuto by tocco.collectIsPressedAsState()
    val grandezza by animateFloatAsState(if (premuto) 0.88f else 1f, label = "scatto")
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(76.dp)
            .clip(CircleShape)
            .border(4.dp, Color.White, CircleShape)
            .clickable(
                interactionSource = tocco,
                indication = null,
                enabled = attivo,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { contentDescription = "Scatta la foto" }
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .scale(grandezza)
                .background(Color.White.copy(alpha = if (attivo) 1f else 0.5f), CircleShape)
        )
    }
}

// Scatta e salva la foto in un file temporaneo dell'app.
// Il nome contiene l'ora esatta, così ogni foto ha un nome diverso.
private fun scattaFoto(
    context: Context,
    imageCapture: ImageCapture,
    onFatto: (File) -> Unit,
    onErrore: () -> Unit
) {
    val file = File(context.cacheDir, "pasto_${System.currentTimeMillis()}.jpg")
    val opzioni = ImageCapture.OutputFileOptions.Builder(file).build()

    imageCapture.takePicture(
        opzioni,
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageSavedCallback {
            // la foto è stata salvata
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                onFatto(file)
            }

            // la foto non è riuscita: mostro un breve messaggio
            override fun onError(exception: ImageCaptureException) {
                onErrore()
                Toast.makeText(
                    context,
                    "Errore: ${exception.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    )
}
