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

@Composable
fun DiarioScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val dao = remember { DietPalDatabase.ottieni(context).diarioDao() }
    val oggi = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val flusso = remember { dao.vociDelGiorno(oggi) }
    val voci by flusso.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("Diario di oggi", style = MaterialTheme.typography.headlineSmall)
        Text("Calorie assunte: ${"%.0f".format(voci.sumOf { it.kcal })} kcal")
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

