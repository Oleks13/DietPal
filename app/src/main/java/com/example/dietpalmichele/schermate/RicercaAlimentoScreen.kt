package com.example.dietpalmichele.schermate

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.dietpalmichele.dati.DietPalDatabase
import com.example.dietpalmichele.dati.EsitoRicerca
import com.example.dietpalmichele.dati.Server
import com.example.dietpalmichele.dati.VoceBancaDati
import com.example.dietpalmichele.dati.VoceDiario
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RicercaAlimentoScreen(
    onIndietro: () -> Unit,
    modifier: Modifier = Modifier,
    tipoPasto: String = "",
    giorno: String = "",
    onSalvato: () -> Unit = {},
    // se c'è, l'alimento scelto viene restituito a chi ha aperto la ricerca, senza salvarlo
    onScelto: ((VoceBancaDati, Double) -> Unit)? = null
) {
    val context = LocalContext.current
    val dao = remember { DietPalDatabase.ottieni(context).diarioDao() }
    val scope = rememberCoroutineScope()

    var testo by remember { mutableStateOf("") }
    var inCaricamento by remember { mutableStateOf(false) }
    var errore by remember { mutableStateOf<String?>(null) }
    var risultati by remember { mutableStateOf<List<VoceBancaDati>?>(null) }
    var scelto by remember { mutableStateOf<VoceBancaDati?>(null) }
    var grammiTesto by remember { mutableStateOf("100") }
    var erroreGrammi by remember { mutableStateOf<String?>(null) }

    // Il tasto "indietro" del telefono: dal dettaglio torna alla lista, dalla lista esce
    BackHandler {
        if (scelto != null) scelto = null else onIndietro()
    }

    // Parte mezzo secondo dopo che l'utente smette di scrivere
    LaunchedEffect(testo) {
        val pulito = testo.trim()
        if (pulito.length < 2) {
            risultati = null
            errore = null
            inCaricamento = false
            return@LaunchedEffect
        }
        delay(500)
        inCaricamento = true
        errore = null
        when (val esito = Server.cercaAlimenti(pulito)) {
            is EsitoRicerca.Ok -> risultati = esito.risultati
            is EsitoRicerca.Errore -> {
                errore = esito.messaggio
                risultati = null
            }
        }
        inCaricamento = false
    }

    val voce = scelto

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        TextButton(onClick = { if (voce != null) scelto = null else onIndietro() }) {
            Text("← Indietro")
        }
        Text(
            if (onScelto != null) "Aggiungi al pasto"
            else "Aggiungi a ${tipoPasto.replaceFirstChar { it.uppercase() }}",
            style = MaterialTheme.typography.headlineSmall
        )
        Spacer(Modifier.height(12.dp))

        if (voce == null) {
            // ----- Vista 1: ricerca -----
            OutlinedTextField(
                value = testo,
                onValueChange = { testo = it },
                label = { Text("Cerca un alimento") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))

            if (inCaricamento) {
                CircularProgressIndicator()
            }
            errore?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            val lista = risultati
            if (lista != null && !inCaricamento) {
                if (lista.isEmpty()) {
                    Text("Nessun alimento trovato. Prova con altre parole, anche in inglese.")
                } else {
                    lista.forEach { opzione ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .clickable {
                                    scelto = opzione
                                    grammiTesto = "100"
                                    erroreGrammi = null
                                }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(opzione.nome, fontWeight = FontWeight.Bold)
                                Text("${"%.0f".format(opzione.per_100g.kcal ?: 0.0)} kcal ogni 100 g")
                            }
                        }
                    }
                }
            } else if (lista == null && !inCaricamento && errore == null) {
                Text("Scrivi almeno 2 lettere per cercare.")
            }
        } else {
            // ----- Vista 2: scelta dei grammi -----
            val g = grammiTesto.replace(',', '.').toDoubleOrNull() ?: 0.0
            val f = g / 100.0
            val v = voce.per_100g

            Text(voce.nome, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = grammiTesto,
                onValueChange = {
                    grammiTesto = it
                    erroreGrammi = null
                },
                label = { Text("Peso in grammi") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true
            )
            erroreGrammi?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.height(8.dp))
            Text(
                "${"%.0f".format((v.kcal ?: 0.0) * f)} kcal | " +
                        "P ${"%.1f".format((v.proteine ?: 0.0) * f)} g | " +
                        "C ${"%.1f".format((v.carboidrati ?: 0.0) * f)} g | " +
                        "G ${"%.1f".format((v.grassi ?: 0.0) * f)} g"
            )
            Spacer(Modifier.height(16.dp))
            AvvisoMedico()
            Spacer(Modifier.height(12.dp))
            Button(onClick = {
                if (g <= 0.0 || g > 5000.0) {
                    erroreGrammi = "Inserisci un peso tra 1 e 5000 grammi."
                } else if (onScelto != null) {
                    onScelto(voce, g)
                } else {
                    val adesso = Date()
                    val nuova = VoceDiario(
                        data = giorno,
                        ora = SimpleDateFormat("HH:mm", Locale.US).format(adesso),
                        tipoPasto = tipoPasto,
                        nome = voce.nome,
                        grammi = g,
                        fonte = voce.fonte,
                        codice = voce.codice,
                        kcal = (v.kcal ?: 0.0) * f,
                        proteine = (v.proteine ?: 0.0) * f,
                        carboidrati = (v.carboidrati ?: 0.0) * f,
                        grassi = (v.grassi ?: 0.0) * f,
                        fibre = (v.fibre ?: 0.0) * f,
                        zuccheri = (v.zuccheri ?: 0.0) * f,
                        sodioMg = (v.sodio_mg ?: 0.0) * f
                    )
                    scope.launch {
                        dao.inserisci(listOf(nuova))
                        onSalvato()
                    }
                }
            }) {
                Text(if (onScelto != null) "Aggiungi al pasto" else "Aggiungi al diario")
            }
        }
    }
}