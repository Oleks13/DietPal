/*
   COSA FA QUESTO FILE
   Disegna il grafico delle calorie sotto il Calendario, per settimana o per mese.
   Le colonne le disegna una libreria già pronta, chiamata Vico: noi prepariamo i numeri
   e l'aspetto.
   Le parole di Kotlin sono spiegate all'inizio di MainActivity.kt.
*/
package com.example.dietpalmichele.schermate

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.dietpalmichele.dati.DiarioDao
import com.example.dietpalmichele.dati.fabbisognoGiornaliero
import com.example.dietpalmichele.dati.leggiProfilo
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberBottom
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberStart
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.common.ProvideVicoTheme
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.fill
import com.patrykandpatrick.vico.compose.m3.common.rememberM3VicoTheme
import com.patrykandpatrick.vico.core.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.core.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.core.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.core.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.core.cartesian.data.columnSeries
import com.patrykandpatrick.vico.core.cartesian.decoration.HorizontalLine
import com.patrykandpatrick.vico.core.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.core.common.shape.CorneredShape
import com.patrykandpatrick.vico.core.common.shape.DashedShape
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters
import kotlin.math.ceil

// Prepara i numeri e scrive la media.
@Composable
fun GraficoCalorie(dao: DiarioDao, meseVisibile: YearMonth) {
    val context = LocalContext.current
    val obiettivo = remember { leggiProfilo(context)?.let { fabbisognoGiornaliero(it) } }
    // false = settimana, true = mese
    var mensile by remember { mutableStateOf(false) }

    // quali giorni mostrare: la settimana di oggi (da lunedì) o tutto il mese aperto
    val primo = if (mensile) meseVisibile.atDay(1)
    else LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val quanti = if (mensile) meseVisibile.lengthOfMonth() else 7
    val giorni = (0 until quanti).map { primo.plusDays(it.toLong()) }

    val flusso = remember(primo, quanti) {
        dao.totaliPerGiorno(giorni.first().toString(), giorni.last().toString())
    }
    val totali by flusso.collectAsState(initial = emptyList())

    // le calorie di ogni giorno; 0 se quel giorno non c'è niente
    val valori = giorni.map { g -> totali.firstOrNull { it.data == g.toString() }?.kcal ?: 0.0 }
    val etichette = if (mensile) giorni.map { it.dayOfMonth.toString() }
    else listOf("Lun", "Mar", "Mer", "Gio", "Ven", "Sab", "Dom")
    // la media conta solo i giorni in cui hai registrato qualcosa
    val registrati = valori.filter { it > 0 }

    if (registrati.isEmpty()) {
        Text("Calorie", style = MaterialTheme.typography.titleMedium)
        TestoSecondario("Nessun pasto registrato in questo periodo")
    } else {
        NumeroGrande(intero(registrati.average()), "kcal al giorno in media")
        TestoSecondario("Contano solo i giorni in cui hai registrato qualcosa")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = !mensile, onClick = { mensile = false }, label = { Text("Settimana") })
        FilterChip(selected = mensile, onClick = { mensile = true }, label = { Text("Mese") })
    }
    TestoSecondario(
        if (obiettivo != null) "Linea tratteggiata: il tuo obiettivo, ${intero(obiettivo)} kcal"
        else "Imposta il profilo per vedere l'obiettivo"
    )
    Spacer(Modifier.height(8.dp))

    // "key" ricrea il grafico da capo quando si passa da settimana a mese
    key(mensile) {
        Colonne(valori, etichette, obiettivo, mensile)
    }
}

// Il disegno del grafico: le colonne e la linea tratteggiata dell'obiettivo.
@Composable
private fun Colonne(
    valori: List<Double>,
    etichette: List<String>,
    obiettivo: Double?,
    mensile: Boolean
) {
    val produttore = remember { CartesianChartModelProducer() }
    // passa i numeri al grafico ogni volta che cambiano
    LaunchedEffect(valori) {
        produttore.runTransaction { columnSeries { series(valori) } }
    }

    // fin dove arriva il grafico in altezza: un po' sopra il valore più alto,
    // arrotondato a un multiplo di 500 (ceil arrotonda sempre in su)
    val cima = ceil(maxOf(valori.maxOrNull() ?: 0.0, obiettivo ?: 0.0, 500.0) * 1.1 / 500) * 500
    val intervallo = remember(cima) { CartesianLayerRangeProvider.fixed(minY = 0.0, maxY = cima) }
    val formato = remember(etichette) {
        CartesianValueFormatter { _, x, _ -> etichette.getOrNull(x.toInt()) ?: "-" }
    }
    // nel mese scrivo un giorno ogni 5, altrimenti i numeri si sovrappongono
    val posizioni = remember(mensile) {
        HorizontalAxis.ItemPlacer.aligned(spacing = { if (mensile) 5 else 1 })
    }

    ProvideVicoTheme(rememberM3VicoTheme()) {
        val colonna = rememberLineComponent(
            fill = fill(MaterialTheme.colorScheme.primary),
            thickness = if (mensile) 6.dp else 20.dp,
            shape = CorneredShape.rounded(allPercent = 30)
        )
        val tratteggio = rememberLineComponent(
            fill = fill(MaterialTheme.colorScheme.error),
            thickness = 2.dp,
            shape = DashedShape()
        )
        val linee = remember(obiettivo, tratteggio) {
            if (obiettivo != null) listOf(HorizontalLine(y = { obiettivo }, line = tratteggio))
            else emptyList()
        }

        CartesianChartHost(
            chart = rememberCartesianChart(
                rememberColumnCartesianLayer(
                    columnProvider = ColumnCartesianLayer.ColumnProvider.series(colonna),
                    rangeProvider = intervallo
                ),
                startAxis = VerticalAxis.rememberStart(),
                bottomAxis = HorizontalAxis.rememberBottom(
                    valueFormatter = formato,
                    guideline = null,
                    itemPlacer = posizioni
                ),
                decorations = linee
            ),
            modelProducer = produttore,
            modifier = Modifier.fillMaxWidth().height(220.dp),
            scrollState = rememberVicoScrollState(scrollEnabled = false)
        )
    }
}
