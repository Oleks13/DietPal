package com.example.dietpalmichele

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.annotation.DrawableRes
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import java.io.File
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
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
// Una voce del menu in basso: nome e icona
data class Sezione(val titolo: String, @DrawableRes val icona: Int)

// Le sezioni, numerate da 0: 0 Diario, 1 Scanner, 2 AI Chat, 3 Calendario, 4 Profilo
val sezioni = listOf(
    Sezione("Diario", R.drawable.ic_diario),
    Sezione("Scanner", R.drawable.ic_fotocamera),
    Sezione("AI Chat", R.drawable.ic_chat),
    Sezione("Calendario", R.drawable.ic_calendario),
    Sezione("Profilo", R.drawable.ic_profilo)
)

// L'ordine delle sezioni nel menu: lo Scanner (1) sta al centro
val ordineMenu = listOf(0, 3, 1, 2, 4)

// Il punto di partenza: mostra l'accesso oppure l'app
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DietPalMicheleTheme {
                var utenteEntrato by remember {
                    mutableStateOf(FirebaseAuth.getInstance().currentUser != null)
                }
                // lo sfondo dell'app: serve anche alla schermata di accesso, chiara o scura
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (utenteEntrato) {
                        DietPalApp(onEsci = { utenteEntrato = false })
                    } else {
                        AccessoScreen(onAccessoRiuscito = { utenteEntrato = true })
                    }
                }
            }
        }
    }
}

// L'app dopo l'accesso: menu in basso, schermata scelta e invio della foto
@Composable
fun DietPalApp(onEsci: () -> Unit) {
    var selezionata by remember { mutableIntStateOf(0) }
    // il risultato dell'ultima foto (null = nessuno)
    var risultato by remember { mutableStateOf<RisultatoRiconoscimento?>(null) }
    var inAttesa by remember { mutableStateOf(false) }
    var erroreServer by remember { mutableStateOf<String?>(null) }
    // il pasto a cui si aggiunge un alimento a mano (null = ricerca chiusa)
    var pastoRicerca by remember { mutableStateOf<String?>(null) }
    // il giorno aperto dal Calendario (null = nessuno)
    var giornoAperto by remember { mutableStateOf<String?>(null) }
    // la sezione del menu verso cui si vuole uscire dal risultato di una foto
    var uscitaVerso by remember { mutableStateOf<Int?>(null) }
    var meseCalendario by remember { mutableStateOf(java.time.YearMonth.now()) }

    val context = LocalContext.current
    val database = remember { DietPalDatabase.ottieni(context) }
    val scope = rememberCoroutineScope()
    val statoChat = remember { StatoChat(scope, context.applicationContext) }
    DisposableEffect(Unit) {
        onDispose { statoChat.chiudi() }
    }

    // Manda una foto al server e ne mostra il risultato
    fun analizza(file: File) {
        // una foto alla volta: se ne sto già analizzando una, scarto la nuova
        if (inAttesa) {
            file.delete()
            return
        }
        inAttesa = true
        erroreServer = null
        scope.launch {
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

    // Apre la galleria del telefono per scegliere una foto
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

    // Apre una sezione del menu e chiude quello che era aperto sopra
    fun vaiA(indice: Int) {
        selezionata = indice
        risultato = null
        pastoRicerca = null   // chiude anche la ricerca, se era aperta
        giornoAperto = null
    }

    // Chiede conferma prima di perdere il risultato di una foto
    val destinazione = uscitaVerso
    if (destinazione != null) {
        AlertDialog(
            onDismissRequest = { uscitaVerso = null },
            title = { Text("Uscire senza salvare?") },
            text = { Text("Il risultato di questa foto andrà perso.") },
            confirmButton = {
                TextButton(onClick = {
                    uscitaVerso = null
                    vaiA(destinazione)
                }) { Text("Esci") }
            },
            dismissButton = {
                TextButton(onClick = { uscitaVerso = null }) { Text("Resta") }
            }
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar {
                ordineMenu.forEach { indice ->
                    val sezione = sezioni[indice]
                    val eScanner = indice == 1
                    NavigationBarItem(
                        selected = selezionata == indice,
                        onClick = {
                            if (risultato != null) uscitaVerso = indice else vaiA(indice)
                        },
                        icon = {
                            if (eScanner) {
                                // lo Scanner è l'azione principale: un cerchio pieno, sempre in evidenza
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painterResource(sezione.icona),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            } else {
                                Icon(painterResource(sezione.icona), contentDescription = null)
                            }
                        },
                        label = { Text(sezione.titolo, maxLines = 1) },
                        colors = if (eScanner) {
                            NavigationBarItemDefaults.colors(indicatorColor = Color.Transparent)
                        } else {
                            NavigationBarItemDefaults.colors()
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        // consumeWindowInsets: quando si apre la tastiera lo spazio del menu non si conta due volte
        val modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding)
        val risultatoCorrente = risultato

        // mostra la ricerca a mano, oppure il risultato di una foto, oppure la sezione scelta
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
                // il tasto "indietro" riporta allo Scanner, dopo la conferma
                onIndietro = { uscitaVerso = 1 },
                onConferma = { voci ->
                    scope.launch { database.diarioDao().inserisci(voci) }
                    if (voci.any { cenaDopoMezzanotte(it.tipoPasto, it.ora) }) avvisaCenaDiIeri(context)
                    risultato = null
                    selezionata = 0
                }
            )
        } else {
            // le schermate si danno il cambio con una breve dissolvenza
            Crossfade(
                targetState = Schermata(selezionata, giornoAperto),
                animationSpec = tween(durationMillis = 200),
                label = "schermate"
            ) { (sezione, giorno) ->
                when (sezione) {
                    0 -> DiarioScreen(modifier, onAggiungi = { pastoRicerca = it })
                    1 -> Box(modifier = modifier) {
                        ScannerScreen(
                            modifier = Modifier.fillMaxSize(),
                            onFotoScattata = { file -> analizza(file) },
                            onGalleria = {
                                galleria.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        )
                        if (inAttesa || erroreServer != null) {
                            AvvisoAnalisi(
                                inAttesa = inAttesa,
                                errore = erroreServer ?: "",
                                onChiudi = { erroreServer = null }
                            )
                        }
                    }
                    2 -> AiChatScreen(statoChat, modifier)
                    3 -> if (giorno == null) {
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
                    else -> {
                        // la chat si riaprirà con i dati nuovi del profilo
                        LaunchedEffect(Unit) { statoChat.chiudi() }
                        ProfiloScreen(modifier, onEsci)
                    }
                }
            }
        }
    }
}

// La schermata da mostrare: la sezione e, nel Calendario, il giorno aperto
private data class Schermata(val sezione: Int, val giorno: String?)

// Il riquadro sopra lo Scanner mentre si analizza la foto, o se qualcosa è andato storto
@Composable
private fun AvvisoAnalisi(inAttesa: Boolean, errore: String, onChiudi: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            .clickable(enabled = true, onClick = {}),
        contentAlignment = Alignment.Center
    ) {
        Card(modifier = Modifier.padding(32.dp)) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (inAttesa) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(16.dp))
                    Text("Analizzo il piatto…", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text("Può volerci qualche secondo", style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text(
                        errore,
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onChiudi) { Text("OK") }
                }
            }
        }
    }
}

// Copia la foto scelta in un file temporaneo dell'app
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