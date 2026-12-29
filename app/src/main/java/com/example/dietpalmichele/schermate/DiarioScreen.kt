/*
   COSA FA QUESTO FILE
   Disegna il Diario: in alto le calorie e i macronutrienti, sotto un riquadro per ogni pasto.
   La stessa schermata serve per oggi e per i giorni aperti dal Calendario.

   I dati arrivano da dati/Diario.kt, gli obiettivi da dati/Profilo.kt e dati/Macro.kt.
   Le parole di Kotlin sono spiegate all'inizio di MainActivity.kt.
*/
package com.example.dietpalmichele.schermate

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.dietpalmichele.R
import com.example.dietpalmichele.dati.DietPalDatabase
import com.example.dietpalmichele.dati.ObiettivoMacro
import com.example.dietpalmichele.dati.VoceDiario
import com.example.dietpalmichele.dati.cenaDopoMezzanotte
import com.example.dietpalmichele.dati.fabbisognoGiornaliero
import com.example.dietpalmichele.dati.leggiProfilo
import com.example.dietpalmichele.dati.obiettivoMacro
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// I pasti nell'ordine della giornata, ognuno con il suo disegno.
// "to" unisce due cose in una coppia: il nome e l'icona
private val pasti = listOf(
    "colazione" to R.drawable.ic_colazione,
    "pranzo" to R.drawable.ic_pranzo,
    "spuntino" to R.drawable.ic_spuntino,
    "cena" to R.drawable.ic_cena
)

// La schermata.
// "onAggiungi" è l'azione del pulsante "+", "giorno" è la data da mostrare,
// "onIndietro" c'è solo quando si arriva dal Calendario.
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
    // Gli alimenti del giorno, sempre aggiornati. null finché il diario non è stato letto
    val vociLette by flusso.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    var mostraInfo by remember { mutableStateOf(false) }
    // gli obiettivi del giorno; restano null se il profilo non è compilato
    val fabbisogno = remember { leggiProfilo(context)?.let { fabbisognoGiornaliero(it) } }
    val macro = remember { leggiProfilo(context)?.let { obiettivoMacro(it) } }

    val eOggi = giorno == LocalDate.now().toString()
    // il titolo è "Oggi" oppure la data, es. "7 dicembre 2026"
    val titolo = if (eOggi) {
        "Oggi"
    } else {
        LocalDate.parse(giorno)
            .format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ITALIAN))
    }

    // il tasto "indietro" del telefono torna al calendario
    BackHandler(enabled = onIndietro != null) { onIndietro?.invoke() }

    if (mostraInfo) {
        InformazioniDialog(onChiudi = { mostraInfo = false })
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Intestazione(titolo, onIndietro = onIndietro) {
            IconButton(onClick = { mostraInfo = true }) {
                Icon(
                    painterResource(R.drawable.ic_info),
                    contentDescription = "Informazioni e fonti dei dati",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        val voci = vociLette
        if (voci != null) {
            RiquadroCalorie(voci, fabbisogno, macro, eOggi)

            // un riquadro per ognuno dei quattro pasti
            pasti.forEach { (tipo, icona) ->
                RiquadroPasto(
                    nome = tipo.replaceFirstChar { it.uppercase() },
                    icona = icona,
                    // filter tiene solo gli alimenti di questo pasto; sortedBy mette in fondo
                    // la cena dopo mezzanotte, che altrimenti finirebbe prima di quella delle 20
                    voci = voci.filter { it.tipoPasto == tipo }
                        .sortedBy { cenaDopoMezzanotte(it.tipoPasto, it.ora) },
                    onAggiungi = { onAggiungi(tipo) },
                    onElimina = { voce -> scope.launch { dao.elimina(voce) } }
                )
            }
        }
    }
}

// Il riquadro in alto: prima le calorie, poi i macronutrienti.
// sumOf somma le calorie di tutti gli alimenti del giorno
@Composable
private fun RiquadroCalorie(
    voci: List<VoceDiario>,
    fabbisogno: Double?,
    macro: ObiettivoMacro?,
    eOggi: Boolean
) {
    val assunte = voci.sumOf { it.kcal }
    Riquadro {
        Column(modifier = Modifier.padding(16.dp)) {
            if (fabbisogno != null) {
                // quante calorie mancano per arrivare al fabbisogno
                val resto = fabbisogno - assunte
                if (resto > 0) {
                    NumeroGrande(
                        intero(resto),
                        if (eOggi) "kcal rimaste" else "kcal sotto il fabbisogno"
                    )
                } else {
                    NumeroGrande(intero(assunte), "kcal assunte")
                }
                Spacer(Modifier.height(8.dp))
                Barra(assunte, fabbisogno)
                Spacer(Modifier.height(6.dp))
                TestoSecondario("${intero(assunte)} di ${intero(fabbisogno)} kcal")
                if (resto <= 0) {
                    TestoSecondario("Fabbisogno giornaliero raggiunto")
                }
            } else {
                NumeroGrande(intero(assunte), "kcal assunte")
                TestoSecondario("Imposta il tuo profilo per vedere il fabbisogno.")
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Macro("Proteine", voci.sumOf { it.proteine }, macro?.proteineG, Modifier.weight(1f))
                Macro("Carboidrati", voci.sumOf { it.carboidrati }, macro?.carboidratiG, Modifier.weight(1f))
                Macro("Grassi", voci.sumOf { it.grassi }, macro?.grassiG, Modifier.weight(1f))
            }
        }
    }
}

// Un pasto: icona, nome, pulsante "+" e sotto gli alimenti registrati
@Composable
private fun RiquadroPasto(
    nome: String,
    @DrawableRes icona: Int,
    voci: List<VoceDiario>,
    onAggiungi: () -> Unit,
    onElimina: (VoceDiario) -> Unit
) {
    Riquadro {
        Column(
            modifier = Modifier
                // il riquadro cambia altezza dolcemente quando si aggiunge o si elimina un alimento
                .animateContentSize()
                .padding(start = 16.dp, top = 8.dp, end = 8.dp, bottom = 8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painterResource(icona),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(nome, style = MaterialTheme.typography.titleMedium)
                    if (voci.isEmpty()) {
                        TestoSecondario("Pasto non registrato")
                    }
                }
                FilledIconButton(
                    onClick = onAggiungi,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                ) {
                    Icon(
                        painterResource(R.drawable.ic_aggiungi),
                        contentDescription = "Aggiungi a $nome"
                    )
                }
            }
            // una riga per ogni alimento: nome, ora, grammi, calorie e cestino
            voci.forEach { voce ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(voce.nome, style = MaterialTheme.typography.bodyLarge)
                        TestoSecondario("${voce.ora} · ${intero(voce.grammi)} g")
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("${intero(voce.kcal)} kcal", style = MaterialTheme.typography.labelLarge)
                    IconButton(onClick = { onElimina(voce) }) {
                        Icon(
                            painterResource(R.drawable.ic_cestino),
                            contentDescription = "Elimina ${voce.nome}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

// Una colonna con nome, barra e grammi mangiati / grammi obiettivo
@Composable
private fun Macro(nome: String, assunti: Double, obiettivo: Double?, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(nome, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        if (obiettivo == null) {
            // senza profilo non c'è un obiettivo: mostro solo quanto ho mangiato
            TestoSecondario("${intero(assunti)} g")
        } else {
            Barra(assunti, obiettivo)
            Spacer(Modifier.height(4.dp))
            TestoSecondario("${intero(assunti)} / ${intero(obiettivo)} g")
        }
    }
}

// La barra verde. "quota" è la parte raggiunta: 0 = vuota, 0.5 = metà, 1 = piena.
// coerceIn la tiene tra 0 e 1, così la barra non esce dallo schermo
@Composable
private fun Barra(valore: Double, obiettivo: Double) {
    val quota = if (obiettivo > 0) (valore / obiettivo).toFloat().coerceIn(0f, 1f) else 0f
    var partita by remember { mutableStateOf(false) }
    // la barra parte vuota e si riempie in 700 millesimi di secondo
    LaunchedEffect(Unit) { partita = true }
    val riempimento by animateFloatAsState(
        targetValue = if (partita) quota else 0f,
        animationSpec = tween(durationMillis = 700),
        label = "barra"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.tertiaryContainer)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(riempimento)
                .background(MaterialTheme.colorScheme.tertiary, CircleShape)
        )
    }
}

// La finestra che si apre con il pulsante "i": fonti dei dati, privacy e avviso medico.
// Se cambiano i dati mandati al server, va aggiornato anche questo testo.
@Composable
private fun InformazioniDialog(onChiudi: () -> Unit) {
    AlertDialog(
        onDismissRequest = onChiudi,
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
            TextButton(onClick = onChiudi) { Text("Chiudi") }
        }
    )
}
