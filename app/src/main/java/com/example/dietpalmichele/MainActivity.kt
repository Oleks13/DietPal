/*
   COMINCIA A LEGGERE DA QUI

   COSA FA QUESTO FILE
   È il punto di partenza dell'app. Decide quale schermata mostrare, disegna il menu
   in basso e gestisce il percorso di una foto: scatto, invio al server, risultato.

   DOVE SONO LE ALTRE COSE
      dati/        i calcoli, il diario salvato nel telefono e il collegamento al server
      schermate/   quello che si vede: un file per ogni schermata
      ui/theme/    colori e caratteri

   PICCOLO DIZIONARIO DI KOTLIN (vale per tutti i file)
      // testo          un commento: spiega il codice, il telefono lo ignora
      import            prende in prestito codice già scritto da altri
      val               un valore con un nome, che non viene sostituito
      var               un valore che può cambiare
      fun               una funzione: un gruppo di istruzioni con un nome
      private           si può usare solo dentro questo file (o questa classe)
      class             un modello che unisce dati e azioni
      data class        una scheda con delle caselle, che contiene solo dati
      if / else         "se è vero fai questo, altrimenti quello"
      when              una scelta tra più casi
      ==   !=           "è uguale a"   "è diverso da"
      &&   ||   !       "e"   "oppure"   "non"
      null              "niente", "manca"
      Double?           con il punto interrogativo il valore può mancare
      ?:                "se manca, usa quello che segue"
      ?.                "se c'è, continua; se manca, fermati qui"
      { ... }           un blocco di istruzioni
      it                l'elemento di cui si sta parlando in quel blocco

   COME SI DISEGNA UNA SCHERMATA (con Jetpack Compose)
      @Composable       segnala una funzione che disegna qualcosa sullo schermo
      Column / Row      mette gli elementi uno sotto l'altro / uno accanto all'altro
      Box               mette gli elementi uno sopra l'altro
      Text, Button...   un testo, un pulsante...
      Spacer            uno spazio vuoto
      Modifier          l'aspetto di un elemento: grandezza, margini, sfondo
      dp                unità di misura delle grandezze, uguale su tutti i telefoni
      onClick, onXxx    che cosa fare quando succede qualcosa (es. un tocco)
      remember          ricorda un valore mentre la schermata è aperta
      mutableStateOf    un valore "vivo": quando cambia, lo schermo si ridisegna da solo

   LAVORI CHE RICHIEDONO TEMPO (internet, lettura del diario)
      suspend           una funzione che può aspettare senza bloccare lo schermo
      scope.launch      fa partire uno di questi lavori mentre l'app resta usabile
      LaunchedEffect    fa partire un lavoro quando si apre una parte dello schermo
*/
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

// Una voce del menu in basso: il nome e il disegno
data class Sezione(val titolo: String, @DrawableRes val icona: Int)

// Le cinque sezioni. Il programma le conta partendo da 0:
// 0 = Diario, 1 = Scanner, 2 = AI Chat, 3 = Calendario, 4 = Profilo
val sezioni = listOf(
    Sezione("Diario", R.drawable.ic_diario),
    Sezione("Scanner", R.drawable.ic_fotocamera),
    Sezione("AI Chat", R.drawable.ic_chat),
    Sezione("Calendario", R.drawable.ic_calendario),
    Sezione("Profilo", R.drawable.ic_profilo)
)

// L'ordine in cui si vedono nel menu, da sinistra a destra: lo Scanner (1) sta al centro
val ordineMenu = listOf(0, 3, 1, 2, 4)

// La finestra dell'app. Android chiama onCreate quando l'app si apre.
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DietPalMicheleTheme {
                // true se l'utente ha già fatto l'accesso in passato
                var utenteEntrato by remember {
                    mutableStateOf(FirebaseAuth.getInstance().currentUser != null)
                }
                // lo sfondo di tutta l'app, chiaro o scuro come il telefono
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    // se l'utente è entrato mostro l'app, altrimenti la schermata di accesso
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

// L'app vera e propria, dopo l'accesso.
// Qui sotto ci sono prima le cose da ricordare, poi le azioni, poi il disegno.
@Composable
fun DietPalApp(onEsci: () -> Unit) {
    // la sezione aperta (0 = Diario)
    var selezionata by remember { mutableIntStateOf(0) }
    // il risultato dell'ultima foto; null = nessun risultato da mostrare
    var risultato by remember { mutableStateOf<RisultatoRiconoscimento?>(null) }
    // true mentre aspettiamo la risposta del server
    var inAttesa by remember { mutableStateOf(false) }
    // la frase da mostrare se la foto non è andata bene
    var erroreServer by remember { mutableStateOf<String?>(null) }
    // il pasto a cui si sta aggiungendo un alimento a mano; null = ricerca chiusa
    var pastoRicerca by remember { mutableStateOf<String?>(null) }
    // il giorno aperto dal Calendario; null = si vede il calendario
    var giornoAperto by remember { mutableStateOf<String?>(null) }
    // la sezione verso cui si vuole andare mentre c'è un risultato non salvato:
    // se non è null, compare la domanda "Uscire senza salvare?"
    var uscitaVerso by remember { mutableStateOf<Int?>(null) }
    // il mese da mostrare quando si torna al Calendario
    var meseCalendario by remember { mutableStateOf(java.time.YearMonth.now()) }

    // "context" è il collegamento con il telefono: serve per file, archivi e messaggi
    val context = LocalContext.current
    val database = remember { DietPalDatabase.ottieni(context) }
    val scope = rememberCoroutineScope()
    // la conversazione con l'AI: sta qui, così non si perde cambiando schermata
    val statoChat = remember { StatoChat(scope, context.applicationContext) }
    // quando si esce dall'app, chiude la chat anche sul server
    DisposableEffect(Unit) {
        onDispose { statoChat.chiudi() }
    }

    // Manda una foto al server. Vale sia per la fotocamera sia per la galleria.
    fun analizza(file: File) {
        // una foto alla volta: se ne sto già analizzando una, elimino la copia nuova
        if (inAttesa) {
            file.delete()
            return
        }
        inAttesa = true
        erroreServer = null
        scope.launch {
            // 1) raddrizzo e rimpicciolisco la foto (vedi dati/Foto.kt)
            val jpeg = withContext(Dispatchers.IO) { preparaFotoPerServer(file) }
            if (jpeg == null) {
                erroreServer = "Non riesco a leggere la foto: riprova."
            } else {
                // 2) la mando al server e guardo com'è andata
                when (val esito = Server.analizzaFoto(jpeg)) {
                    is EsitoAnalisi.Ok -> {
                        // controllo di sicurezza: true se a un alimento manca la voce della banca dati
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

    // Apre la galleria del telefono. "uri" è l'indirizzo della foto scelta:
    // è null se l'utente torna indietro senza scegliere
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

    // Se c'è un risultato non salvato, chiede conferma prima di uscire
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

    // Scaffold è l'impalcatura della schermata: il menu in basso e, sopra, il contenuto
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
                            // con un risultato aperto chiede conferma, altrimenti cambia subito sezione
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
        // innerPadding è lo spazio occupato dal menu: il contenuto non deve finirci sotto.
        // consumeWindowInsets evita di contarlo due volte quando si apre la tastiera
        val modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding)
        val risultatoCorrente = risultato

        // Che cosa mostrare, in ordine di importanza:
        // 1) la ricerca a mano, 2) il risultato di una foto, 3) la sezione scelta nel menu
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
                // il tasto "indietro" riporta allo Scanner (1), dopo la conferma
                onIndietro = { uscitaVerso = 1 },
                onConferma = { voci ->
                    // salva gli alimenti e torna al Diario
                    scope.launch { database.diarioDao().inserisci(voci) }
                    if (voci.any { cenaDopoMezzanotte(it.tipoPasto, it.ora) }) avvisaCenaDiIeri(context)
                    risultato = null
                    selezionata = 0
                }
            )
        } else {
            // Crossfade: le schermate si danno il cambio con una breve dissolvenza (200 millesimi di secondo)
            Crossfade(
                targetState = Schermata(selezionata, giornoAperto),
                animationSpec = tween(durationMillis = 200),
                label = "schermate"
            ) { (sezione, giorno) ->
                when (sezione) {
                    // 0 = Diario
                    0 -> DiarioScreen(modifier, onAggiungi = { pastoRicerca = it })
                    // 1 = Scanner, con sopra l'avviso di attesa o di errore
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
                    // 2 = AI Chat
                    2 -> AiChatScreen(statoChat, modifier)
                    // 3 = Calendario; se è stato toccato un giorno, il diario di quel giorno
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
                    // tutto il resto, cioè 4 = Profilo
                    else -> {
                        // chiudo la chat: si riaprirà con i dati nuovi del profilo
                        LaunchedEffect(Unit) { statoChat.chiudi() }
                        ProfiloScreen(modifier, onEsci)
                    }
                }
            }
        }
    }
}

// Quale schermata mostrare: la sezione del menu e, nel Calendario, il giorno aperto
private data class Schermata(val sezione: Int, val giorno: String?)

// Il riquadro sopra lo Scanner: la rotellina mentre si analizza la foto,
// oppure la frase di errore con il pulsante OK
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

// Copia la foto scelta in un file temporaneo dell'app: l'originale non viene toccato.
// Restituisce null se la foto non si riesce a leggere.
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