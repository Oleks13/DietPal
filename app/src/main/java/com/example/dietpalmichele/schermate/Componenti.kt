/*
   COSA FA QUESTO FILE
   Contiene i "mattoncini" usati da più schermate: titolo, riquadro, pulsante...
   Cambiandone uno qui, cambia in tutta l'app.

   "internal" vuol dire che si possono usare in tutta l'app.
   Le altre parole di Kotlin sono spiegate all'inizio di MainActivity.kt.
*/
package com.example.dietpalmichele.schermate

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.dietpalmichele.R
import java.util.Locale


// Scrive un numero senza decimali e con il punto delle migliaia: 1250.4 diventa "1.250"
internal fun intero(valore: Double): String = "%,.0f".format(Locale.ITALIAN, valore)

// Il titolo in cima alla schermata, con la freccia "indietro" quando serve.
// "azione" è lo spazio a destra del titolo
@Composable
internal fun Intestazione(
    titolo: String,
    modifier: Modifier = Modifier,
    onIndietro: (() -> Unit)? = null,
    azione: @Composable () -> Unit = {}
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onIndietro != null) {
            // spostata un po' a sinistra, così la freccia è allineata ai riquadri
            IconButton(onClick = onIndietro, modifier = Modifier.offset(x = (-12).dp)) {
                Icon(painterResource(R.drawable.ic_indietro), contentDescription = "Indietro")
            }
        }
        Text(
            titolo,
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.weight(1f)
        )
        azione()
    }
}

// Il riquadro arrotondato che contiene le informazioni.
// "contenuto" è quello che ogni schermata ci mette dentro
@Composable
internal fun Riquadro(
    modifier: Modifier = Modifier,
    contenuto: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        content = contenuto
    )
}

// Il pulsante più importante della schermata: largo e facile da toccare
@Composable
internal fun PulsantePrincipale(
    testo: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().heightIn(min = 52.dp)
    ) {
        Text(testo, style = MaterialTheme.typography.titleMedium)
    }
}

// La zona fissa in fondo alla schermata, sempre visibile mentre il resto scorre
@Composable
internal fun BarraInBasso(contenuto: @Composable ColumnScope.() -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            content = contenuto
        )
    }
}

// Un numero in grande, con accanto che cosa indica
@Composable
internal fun NumeroGrande(numero: String, descrizione: String) {
    Row {
        Text(
            numero,
            style = MaterialTheme.typography.displaySmall,
            modifier = Modifier.alignByBaseline()
        )
        Spacer(Modifier.width(8.dp))
        Text(
            descrizione,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.alignByBaseline()
        )
    }
}

// Un testo piccolo e grigio, per i dettagli
@Composable
internal fun TestoSecondario(testo: String, modifier: Modifier = Modifier) {
    Text(
        testo,
        modifier = modifier,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

// Più valori affiancati, ognuno con il suo nome sopra (es. Proteine, Carboidrati, Grassi).
// weight(1f) divide lo spazio in parti uguali
@Composable
internal fun ValoriAffiancati(vararg valori: Pair<String, String>, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        valori.forEach { (nome, valore) ->
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    nome,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(valore, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
