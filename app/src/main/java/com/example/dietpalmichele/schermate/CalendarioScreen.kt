/*
   COSA FA QUESTO FILE
   Disegna il Calendario del mese e, sotto, il grafico delle calorie.
   La griglia dei giorni la disegna una libreria già pronta (HorizontalCalendar):
   noi decidiamo solo l'aspetto di ogni giorno.
   Le parole di Kotlin sono spiegate all'inizio di MainActivity.kt.
*/
package com.example.dietpalmichele.schermate

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.dietpalmichele.R
import com.example.dietpalmichele.dati.DietPalDatabase
import com.kizitonwose.calendar.compose.HorizontalCalendar
import com.kizitonwose.calendar.compose.rememberCalendarState
import com.kizitonwose.calendar.core.CalendarDay
import com.kizitonwose.calendar.core.DayPosition
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
// La schermata. "onGiorno" è l'azione da fare quando si tocca un giorno.
@Composable
fun CalendarioScreen(
    modifier: Modifier = Modifier,
    meseIniziale: YearMonth = YearMonth.now(),
    onGiorno: (LocalDate) -> Unit = {}
) {
    val context = LocalContext.current
    val dao = remember { DietPalDatabase.ottieni(context).diarioDao() }
    val flusso = remember { dao.giorniConVoci() }
    // i giorni che hanno almeno un pasto registrato
    val giorniConPasti = flusso.collectAsState(initial = emptyList())

    val oggi = remember { LocalDate.now() }
    val meseCorrente = remember { YearMonth.now() }
    // si può tornare indietro fino a 24 mesi fa
    val primoMese = remember { meseCorrente.minusMonths(24) }
    val stato = rememberCalendarState(
        startMonth = primoMese,
        endMonth = meseCorrente,
        firstVisibleMonth = meseIniziale,
        firstDayOfWeek = DayOfWeek.MONDAY
    )
    val scope = rememberCoroutineScope()

    val meseVisibile = stato.firstVisibleMonth.yearMonth
    // il nome del mese in italiano, con la prima lettera maiuscola
    val nomeMese = meseVisibile.month
        .getDisplayName(TextStyle.FULL, Locale.ITALIAN)
        .replaceFirstChar { it.uppercase() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Intestazione("Calendario")

        Riquadro {
            Column(modifier = Modifier.padding(8.dp)) {
                // la riga in alto: freccia, mese e anno, freccia
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { scope.launch { stato.animateScrollToMonth(meseVisibile.minusMonths(1)) } },
                        enabled = meseVisibile > primoMese
                    ) {
                        Icon(painterResource(R.drawable.ic_precedente), contentDescription = "Mese precedente")
                    }
                    Text(
                        "$nomeMese ${meseVisibile.year}",
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { scope.launch { stato.animateScrollToMonth(meseVisibile.plusMonths(1)) } },
                        enabled = meseVisibile < meseCorrente
                    ) {
                        Icon(painterResource(R.drawable.ic_successivo), contentDescription = "Mese successivo")
                    }
                }

                // i nomi dei giorni della settimana
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    listOf("Lun", "Mar", "Mer", "Gio", "Ven", "Sab", "Dom").forEach { nome ->
                        Text(
                            nome,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // la griglia del mese: disegna una CasellaGiorno per ogni giorno
                HorizontalCalendar(
                    state = stato,
                    dayContent = { giorno ->
                        val haPasti = giorno.date.toString() in giorniConPasti.value
                        CasellaGiorno(giorno, oggi, haPasti, onGiorno)
                    }
                )
                TestoSecondario(
                    "I giorni colorati hanno pasti registrati. Tocca un giorno per aprirlo.",
                    modifier = Modifier.padding(8.dp)
                )
            }
        }

        Riquadro {
            Column(modifier = Modifier.padding(16.dp)) {
                GraficoCalorie(dao, meseVisibile)
            }
        }
    }
}

// Un giorno del calendario. Oggi ha il cerchio pieno, i giorni con pasti
// un cerchio chiaro. I giorni futuri non si possono toccare.
@Composable
private fun CasellaGiorno(
    giorno: CalendarDay,
    oggi: LocalDate,
    haPasti: Boolean,
    onGiorno: (LocalDate) -> Unit
) {
    val delMese = giorno.position == DayPosition.MonthDate
    val eOggi = giorno.date == oggi
    val sfondo = when {
        !delMese -> Color.Transparent
        eOggi -> MaterialTheme.colorScheme.primary
        haPasti -> MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
        else -> Color.Transparent
    }
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .padding(4.dp)
            .clip(CircleShape)
            .background(sfondo)
            .clickable(enabled = delMese && !giorno.date.isAfter(oggi)) { onGiorno(giorno.date) },
        contentAlignment = Alignment.Center
    ) {
        // le caselle dei mesi vicini restano vuote
        if (delMese) {
            Text(
                giorno.date.dayOfMonth.toString(),
                color = when {
                    eOggi -> MaterialTheme.colorScheme.onPrimary
                    giorno.date.isAfter(oggi) -> MaterialTheme.colorScheme.outline
                    else -> MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}