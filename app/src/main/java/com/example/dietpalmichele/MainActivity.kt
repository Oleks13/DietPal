package com.example.dietpalmichele

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import java.io.File
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.dietpalmichele.dati.DietPalDatabase
import com.example.dietpalmichele.dati.EsitoAnalisi
import com.example.dietpalmichele.dati.RisultatoRiconoscimento
import com.example.dietpalmichele.dati.Server
import com.example.dietpalmichele.dati.avvisaCenaDiIeri
import com.example.dietpalmichele.dati.cenaDopoMezzanotte
import com.example.dietpalmichele.dati.preparaFotoPerServer
import com.example.dietpalmichele.schermate.AccessoScreen
import com.example.dietpalmichele.schermate.AiChatScreen
import com.example.dietpalmichele.schermate.DiarioScreen
import com.example.dietpalmichele.schermate.ProfiloScreen
import com.example.dietpalmichele.schermate.RisultatoScreen
import com.example.dietpalmichele.schermate.ScannerScreen
import com.example.dietpalmichele.schermate.CalendarioScreen
import com.example.dietpalmichele.schermate.RicercaAlimentoScreen
import com.example.dietpalmichele.ui.theme.DietPalMicheleTheme
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.DisposableEffect
import com.example.dietpalmichele.schermate.StatoChat
import androidx.compose.runtime.LaunchedEffect
data class Sezione(val titolo: String, val icona: ImageVector)

val sezioni = listOf(
    Sezione("Diario", Icons.Filled.Home),
    Sezione("Scanner", Icons.Filled.Add),
    Sezione("AI Chat", Icons.Filled.Face),
    Sezione("Calendario", Icons.Filled.DateRange),
    Sezione("Profilo", Icons.Filled.Person)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DietPalMicheleTheme {
                var utenteEntrato by remember {
                    mutableStateOf(FirebaseAuth.getInstance().currentUser != null)
                }
                if (utenteEntrato) {
                    DietPalApp(onEsci = { utenteEntrato = false })
                } else {
                    AccessoScreen(onAccessoRiuscito = { utenteEntrato = true })
                }
            }
        }
    }
}

@Composable
fun DietPalApp(onEsci: () -> Unit) {
    var selezionata by remember { mutableIntStateOf(0) }
    var risultato by remember { mutableStateOf<RisultatoRiconoscimento?>(null) }
    var inAttesa by remember { mutableStateOf(false) }
    var erroreServer by remember { mutableStateOf<String?>(null) }
    var pastoRicerca by remember { mutableStateOf<String?>(null) }
    var giornoAperto by remember { mutableStateOf<String?>(null) }
    var meseCalendario by remember { mutableStateOf(java.time.YearMonth.now()) }

    val context = LocalContext.current
    val database = remember { DietPalDatabase.ottieni(context) }
    val scope = rememberCoroutineScope()
    val statoChat = remember { StatoChat(scope, context.applicationContext) }
    DisposableEffect(Unit) {
        onDispose { statoChat.chiudi() }
    }

    // manda una foto al server (vale per la fotocamera e per la galleria)
    fun analizza(file: File) {
        scope.launch {
            inAttesa = true
            erroreServer = null
            val jpeg = withContext(Dispatchers.IO) { preparaFotoPerServer(file) }
            if (jpeg == null) {
                erroreServer = "Non riesco a leggere la foto: riprova."
            } else {
                when (val esito = Server.analizzaFoto(jpeg)) {
                    is EsitoAnalisi.Ok -> {
                        val senzaValori = esito.risultato.alimenti.any { voce ->
                            val a: Any? = voce.alimento
                            a == null
                        }
                        if (esito.risultato.alimenti.isEmpty()) {
                            erroreServer = "Cibo non riconosciuto, riprova."
                        } else if (senzaValori) {
                            erroreServer = "Non riesco a calcolare i valori nutritivi in questo momento. Riprova più tardi."
                        } else {
                            risultato = esito.risultato
                        }
                    }
                    is EsitoAnalisi.Errore -> erroreServer = esito.messaggio
                }
            }
            file.delete()
            inAttesa = false
        }
    }

    // apre la galleria del telefono per scegliere una foto
    val galleria = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val file = withContext(Dispatchers.IO) { copiaInFile(context, uri) }
                if (file == null) {
                    erroreServer = "Non riesco a leggere la foto: scegline un'altra."
                } else {
                    analizza(file)
                }
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar {
                sezioni.forEachIndexed { indice, sezione ->
                    NavigationBarItem(
                        selected = selezionata == indice,
                        onClick = {
                            selezionata = indice
                            risultato = null
                            pastoRicerca = null   // chiude anche la ricerca, se era aperta
                            giornoAperto = null
                        },
                        icon = { Icon(sezione.icona, contentDescription = sezione.titolo) },
                        label = { Text(sezione.titolo) }
                    )
                }
            }
        }
    ) { innerPadding ->
        val modifier = Modifier.padding(innerPadding)
        val risultatoCorrente = risultato

        val pastoCorrente = pastoRicerca
        if (pastoCorrente != null) {
            RicercaAlimentoScreen(
                tipoPasto = pastoCorrente,
                giorno = giornoAperto ?: java.time.LocalDate.now().toString(),
                onIndietro = { pastoRicerca = null },
                onSalvato = { pastoRicerca = null },
                modifier = modifier
            )
        } else if (risultatoCorrente != null) {
            RisultatoScreen(
                risultato = risultatoCorrente,
                modifier = modifier,
                // il tasto "indietro" riporta allo Scanner
                onIndietro = {
                    risultato = null
                    selezionata = 1
                },
                onConferma = { voci ->
                    scope.launch { database.diarioDao().inserisci(voci) }
                    if (voci.any { cenaDopoMezzanotte(it.tipoPasto, it.ora) }) avvisaCenaDiIeri(context)
                    risultato = null
                    selezionata = 0
                }
            )
        } else {
            when (selezionata) {
                0 -> DiarioScreen(modifier, onAggiungi = { pastoRicerca = it })
                1 -> Box(modifier = modifier) {
                    ScannerScreen(
                        modifier = Modifier.fillMaxSize(),
                        onFotoScattata = { file -> analizza(file) }
                    )
                    Button(
                        onClick = {
                            galleria.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.align(Alignment.TopCenter).padding(16.dp)
                    ) {
                        Text("Scegli dalla galleria")
                    }
                    if (inAttesa || erroreServer != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.6f))
                                .clickable(enabled = true, onClick = {}),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                if (inAttesa) {
                                    CircularProgressIndicator()
                                    Spacer(Modifier.height(12.dp))
                                    Text("Analizzo il piatto... può volerci qualche secondo", color = Color.White)
                                } else {
                                    Text(erroreServer ?: "", color = Color.White)
                                    Spacer(Modifier.height(12.dp))
                                    Button(onClick = { erroreServer = null }) { Text("OK") }
                                }
                            }
                        }
                    }
                }
                2 -> AiChatScreen(statoChat, modifier)
                3 -> {
                    val giorno = giornoAperto
                    if (giorno == null) {
                        CalendarioScreen(
                            modifier = modifier,
                            meseIniziale = meseCalendario,
                            onGiorno = { scelto ->
                                meseCalendario = java.time.YearMonth.from(scelto)
                                giornoAperto = scelto.toString()
                            }
                        )
                    } else {
                        DiarioScreen(
                            modifier = modifier,
                            onAggiungi = { pastoRicerca = it },
                            giorno = giorno,
                            onIndietro = { giornoAperto = null }
                        )
                    }
                }
                else -> {
                    // la chat si riaprirà con i dati nuovi del profilo
                    LaunchedEffect(Unit) { statoChat.chiudi() }
                    ProfiloScreen(modifier, onEsci)
                }
            }
        }
    }
}

// Copia la foto scelta in un file temporaneo dell'app. La foto originale non viene toccata.
private fun copiaInFile(context: Context, uri: Uri): File? = try {
    val file = File.createTempFile("galleria", ".jpg", context.cacheDir)
    context.contentResolver.openInputStream(uri)?.use { ingresso ->
        file.outputStream().use { uscita -> ingresso.copyTo(uscita) }
    }
    if (file.length() > 0) {
        file
    } else {
        file.delete()
        null
    }
} catch (e: Exception) {
    null
}