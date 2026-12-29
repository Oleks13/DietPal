package com.example.dietpalmichele.schermate

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.dietpalmichele.dati.DietPalDatabase
import com.example.dietpalmichele.dati.fabbisognoGiornaliero
import com.example.dietpalmichele.dati.leggiProfilo
import com.example.dietpalmichele.dati.obiettivoMacro
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun DiarioScreen(
    modifier: Modifier = Modifier,
    onAggiungi: (String) -> Unit = {},
    giorno: String = LocalDate.now().toString(),
    onIndietro: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val dao = remember { DietPalDatabase.ottieni(context).diarioDao() }
    val flusso = remember(giorno) { dao.vociDelGiorno(giorno) }
    val voci by flusso.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var mostraInfo by remember { mutableStateOf(false) }
    val fabbisogno = remember { leggiProfilo(context)?.let { fabbisognoGiornaliero(it) } }
    val macro = remember { leggiProfilo(context)?.let { obiettivoMacro(it) } }

    val eOggi = giorno == LocalDate.now().toString()
    val titolo = if (eOggi) {
        "Diario di oggi"
    } else {
        "Diario - " + LocalDate.parse(giorno)
            .format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ITALIAN))
    }

    // il tasto "indietro" del telefono torna al calendario
    BackHandler(enabled = onIndietro != null) { onIndietro?.invoke() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        if (onIndietro != null) {
            TextButton(onClick = onIndietro) { Text("← Calendario") }
        }
        Text(titolo, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = { mostraInfo = true }) {
            Text("Informazioni e fonti dei dati")
        }
        if (mostraInfo) {
            AlertDialog(
                onDismissRequest = { mostraInfo = false },
                title = { Text("Informazioni") },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        Text(
                            "Valori nutrizionali: USDA FoodData Central; " +
                                    "CREA Centro di ricerca Alimenti e Nutrizione, " +
                                    "Tabelle di composizione degli alimenti."
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Il riconoscimento del piatto e le porzioni sono stime indicative: " +
                                    "puoi sempre correggerle."
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Il diario resta salvato sul tuo telefono. Per riconoscere un piatto " +
                                    "inviamo la foto al nostro server, e quando cerchi un alimento " +
                                    "inviamo le parole che scrivi. Se usi la chat inviamo anche il " +
                                    "diario degli ultimi 7 giorni, il tuo obiettivo, i valori " +
                                    "giornalieri indicativi e, se le hai scritte, allergie, " +
                                    "intolleranze e preferenze."
                        )
                        Spacer(Modifier.height(12.dp))
                        Text("DietPal è uno strumento educativo e non sostituisce un medico.")
                    }
                },
                confirmButton = {
                    TextButton(onClick = { mostraInfo = false }) { Text("Chiudi") }
                }
            )
        }
        val assunte = voci.sumOf { it.kcal }
        if (fabbisogno != null) {
            Text("Calorie: ${"%.0f".format(assunte)} / ${"%.0f".format(fabbisogno)} kcal")
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { (assunte / fabbisogno).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth()
            )
            val resto = fabbisogno - assunte
            Text(
                if (resto > 0) {
                    (if (eOggi) "Restano " else "Mancavano ") +
                            "${"%.0f".format(resto)} kcal"
                } else {
                    "Fabbisogno giornaliero raggiunto"
                }
            )
        } else {
            Text("Calorie assunte: ${"%.0f".format(assunte)} kcal")
            Text("Imposta il tuo profilo per vedere il fabbisogno.")
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "Macronutrienti del giorno",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        BarraMacro("Proteine", voci.sumOf { it.proteine }, macro?.proteineG)
        BarraMacro("Carboidrati", voci.sumOf { it.carboidrati }, macro?.carboidratiG)
        BarraMacro("Grassi", voci.sumOf { it.grassi }, macro?.grassiG)
        Spacer(Modifier.height(16.dp))

        listOf("colazione", "pranzo", "cena", "spuntino").forEach { tipo ->
            val vociPasto = voci.filter { it.tipoPasto == tipo }
            val nomePasto = tipo.replaceFirstChar { it.uppercase() }
            Text(
                nomePasto,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            if (vociPasto.isEmpty()) {
                Text("Pasto non registrato")
            } else {
                vociPasto.forEach { voce ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${voce.nome} - ${"%.0f".format(voce.grammi)} g - " +
                                    "${"%.0f".format(voce.kcal)} kcal",
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { scope.launch { dao.elimina(voce) } }) {
                            Text("Elimina")
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            OutlinedButton(
                onClick = { onAggiungi(tipo) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("+ Aggiungi a $nomePasto")
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

// Una riga con nome, grammi mangiati / grammi obiettivo e la barra che si riempie
@Composable
private fun BarraMacro(nome: String, assunti: Double, obiettivo: Double?) {
    if (obiettivo == null) {
        // senza profilo non c'è un obiettivo: mostro solo quanto ho mangiato
        Text("$nome: ${"%.0f".format(assunti)} g")
        return
    }
    Text("$nome: ${"%.0f".format(assunti)} / ${"%.0f".format(obiettivo)} g")
    Spacer(Modifier.height(4.dp))
    LinearProgressIndicator(
        progress = {
            if (obiettivo > 0) (assunti / obiettivo).toFloat().coerceIn(0f, 1f) else 0f
        },
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(8.dp))
}