package com.example.dietpalmichele.schermate

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.dietpalmichele.dati.DietPalDatabase
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch
import androidx.compose.material3.LinearProgressIndicator
import com.example.dietpalmichele.dati.fabbisognoGiornaliero
import com.example.dietpalmichele.dati.leggiProfilo

@Composable
fun DiarioScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val dao = remember { DietPalDatabase.ottieni(context).diarioDao() }
    val oggi = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val flusso = remember { dao.vociDelGiorno(oggi) }
    val voci by flusso.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val fabbisogno = remember { leggiProfilo(context)?.let { fabbisognoGiornaliero(it) } }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("Diario di oggi", style = MaterialTheme.typography.headlineSmall)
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
                if (resto > 0) "Restano circa ${"%.0f".format(resto)} kcal"
                else "Fabbisogno giornaliero raggiunto"
            )
        } else {
            Text("Calorie assunte: ${"%.0f".format(assunte)} kcal")
            Text("Imposta il tuo profilo per vedere il fabbisogno.")
        }
        Spacer(Modifier.height(16.dp))

        listOf("colazione", "pranzo", "cena", "spuntino").forEach { tipo ->
            val vociPasto = voci.filter { it.tipoPasto == tipo }
            Text(
                tipo.replaceFirstChar { it.uppercase() },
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
            Spacer(Modifier.height(12.dp))
        }
    }
}

