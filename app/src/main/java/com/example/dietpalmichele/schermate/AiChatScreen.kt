package com.example.dietpalmichele.schermate

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.dietpalmichele.R
import com.example.dietpalmichele.dati.AperturaChatRichiesta
import com.example.dietpalmichele.dati.EsitoApertura
import com.example.dietpalmichele.dati.EventoChat
import com.example.dietpalmichele.dati.PastoChat
import com.example.dietpalmichele.dati.ProfiloChat
import com.example.dietpalmichele.dati.Server
import com.example.dietpalmichele.dati.caricaDatiChat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

data class MessaggioChat(val daUtente: Boolean, val testo: String)

// Il "contenitore" della conversazione: vive finché l'utente è dentro l'app
class StatoChat(
    private val scope: CoroutineScope,
    private val context: Context
) {
    val messaggi = mutableStateListOf<MessaggioChat>()

    var idChat by mutableStateOf<String?>(null)
        private set
    var inApertura by mutableStateOf(false)
        private set
    var inRisposta by mutableStateOf(false)
        private set
    var errore by mutableStateOf<String?>(null)
        private set

    // profilo e diario mandati all'apertura: servono per capire se nel frattempo sono cambiati
    private var datiInviati: Pair<ProfiloChat?, List<PastoChat>>? = null

    // Apre la chat se non è già aperta (il saluto parte solo la prima volta).
    // Se è già aperta ma il diario è cambiato, la riapre con i dati nuovi.
    fun avvia() {
        if (inApertura) return
        if (idChat == null) {
            apri(saluto = messaggi.isEmpty())
            return
        }
        if (inRisposta) return
        scope.launch {
            val attuali = caricaDatiChat(context)
            // ricontrollo: mentre leggevo il diario la chat può essere cambiata
            if (attuali != datiInviati && idChat != null && !inApertura && !inRisposta) {
                chiudi()
                apri(saluto = false)
            }
        }
    }

    fun invia(testo: String) {
        val pulito = testo.trim()
        if (pulito.isEmpty() || inRisposta || inApertura) return
        messaggi.add(MessaggioChat(daUtente = true, testo = pulito))
        if (idChat == null) apri(saluto = false) { rispondi(pulito) } else rispondi(pulito)
    }

    fun chiudi() {
        idChat?.let { Server.chiudiChat(it) }
        idChat = null
    }

    private fun apri(saluto: Boolean, dopo: (() -> Unit)? = null) {
        inApertura = true
        errore = null
        scope.launch {
            try {
                val dati = caricaDatiChat(context)
                val (profilo, diario) = dati
                when (val esito = Server.apriChat(AperturaChatRichiesta(profilo, diario, saluto))) {
                    is EsitoApertura.Ok -> {
                        idChat = esito.idChat
                        datiInviati = dati
                        esito.messaggioIniziale?.let {
                            messaggi.add(MessaggioChat(daUtente = false, testo = it))
                        }
                        dopo?.invoke()
                    }
                    is EsitoApertura.Errore -> {
                        errore = esito.messaggio
                    }
                }
            } finally {
                inApertura = false
            }
        }
    }

    private fun rispondi(domanda: String) {
        val id = idChat ?: return
        inRisposta = true
        errore = null
        messaggi.add(MessaggioChat(daUtente = false, testo = ""))   // fumetto vuoto che si riempie
        val indice = messaggi.lastIndex
        scope.launch {
            var scaduta = false
            try {
                Server.domandaChat(id, domanda).collect { evento ->
                    when (evento) {
                        is EventoChat.Testo -> {
                            messaggi[indice] = messaggi[indice].copy(
                                testo = messaggi[indice].testo + evento.pezzo
                            )
                        }
                        is EventoChat.Errore -> {
                            errore = evento.messaggio
                        }
                        EventoChat.Scaduta -> {
                            scaduta = true
                        }
                        EventoChat.Fine -> {}
                    }
                }
            } finally {
                val fumetto = messaggi.getOrNull(indice)
                if (fumetto != null && fumetto.testo.isEmpty()) messaggi.removeAt(indice)
                inRisposta = false
            }
            if (scaduta) {
                // la chat è stata chiusa dal server per inattività: la riapro in silenzio
                idChat = null
                apri(saluto = false) { rispondi(domanda) }
            }
        }
    }
}

@Composable
fun AiChatScreen(stato: StatoChat, modifier: Modifier = Modifier) {
    var testo by remember { mutableStateOf("") }
    val lista = rememberLazyListState()

    // all'ingresso e alla fine di ogni risposta controlla che la chat abbia i dati aggiornati
    LaunchedEffect(stato.inRisposta) { stato.avvia() }

    // scorre in fondo a ogni nuovo messaggio o pezzo di risposta
    LaunchedEffect(stato.messaggi.size, stato.messaggi.lastOrNull()?.testo?.length) {
        if (stato.messaggi.isNotEmpty()) lista.scrollToItem(stato.messaggi.lastIndex)
    }

    fun inviaDomanda() {
        stato.invia(testo)
        testo = ""
    }

    Column(modifier = modifier.fillMaxSize().imePadding()) {
        Intestazione(
            "AI Chat",
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 8.dp)
        )

        LazyColumn(
            state = lista,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(stato.messaggi) { messaggio -> Fumetto(messaggio) }
            if (stato.inApertura) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.size(12.dp))
                        TestoSecondario("Sto leggendo il tuo diario… può volerci qualche secondo")
                    }
                }
            }
            stato.errore?.let { messaggioErrore ->
                item {
                    Column {
                        Text(messaggioErrore, color = MaterialTheme.colorScheme.error)
                        if (stato.idChat == null && !stato.inApertura) {
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = { stato.avvia() }) { Text("Riprova") }
                        }
                    }
                }
            }
        }

        AvvisoMedico(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))

        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = testo,
                onValueChange = { testo = it },
                placeholder = { Text("Scrivi una domanda") },
                maxLines = 3,
                enabled = stato.idChat != null && !stato.inRisposta,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.size(8.dp))
            FilledIconButton(
                onClick = { inviaDomanda() },
                enabled = stato.idChat != null && !stato.inRisposta && testo.isNotBlank(),
                modifier = Modifier.size(52.dp)
            ) {
                Icon(painterResource(R.drawable.ic_invia), contentDescription = "Invia")
            }
        }
    }
}

// Un messaggio: quelli dell'utente a destra in indaco, le risposte a sinistra
@Composable
private fun Fumetto(messaggio: MessaggioChat) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (messaggio.daUtente) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Surface(
            color = if (messaggio.daUtente) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.surfaceContainer,
            contentColor = if (messaggio.daUtente) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurface,
            // l'angolo meno arrotondato indica chi parla
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomEnd = if (messaggio.daUtente) 4.dp else 18.dp,
                bottomStart = if (messaggio.daUtente) 18.dp else 4.dp
            ),
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            Text(
                text = if (messaggio.testo.isEmpty()) "…" else messaggio.testo,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
    }
}
