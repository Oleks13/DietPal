package com.example.dietpalmichele.schermate

import com.example.dietpalmichele.dati.VoceDiario
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.dietpalmichele.dati.RisultatoRiconoscimento
import com.example.dietpalmichele.dati.Valori

// valore della porzione = valore per 100 g x grammi / 100 (null conta come 0)
private fun porzione(valore: Double?, fattore: Double): Double = (valore ?: 0.0) * fattore

private fun intero(x: Double): String = "%.0f".format(x)

private fun uno(x: Double): String = "%.1f".format(x)

@Composable
fun RisultatoScreen(
    risultato: RisultatoRiconoscimento,
    modifier: Modifier = Modifier,
    onConferma: (List<VoceDiario>) -> Unit = {}
) {
    // per ogni alimento: quale voce del database è scelta (0 = la principale)
    val scelte = remember(risultato) {
        mutableStateListOf<Int>().apply { repeat(risultato.alimenti.size) { add(0) } }
    }
    // per ogni alimento: il peso scritto nel campo
    val testiGrammi = remember(risultato) {
        mutableStateListOf<String>().apply {
            risultato.alimenti.forEach { add(it.grammi.toInt().toString()) }
        }
    }

    fun grammiDi(i: Int): Double = testiGrammi[i].toDoubleOrNull() ?: 0.0

    fun valoriScelti(i: Int): Valori {
        val voce = risultato.alimenti[i]
        val opzioni = listOf(voce.alimento) + voce.alternative
        return opzioni[scelte[i]].per_100g
    }

    fun totale(estrai: (Valori) -> Double?): Double =
        risultato.alimenti.indices.sumOf { i ->
            porzione(estrai(valoriScelti(i)), grammiDi(i) / 100.0)
        }
    fun creaVoci(): List<VoceDiario> {
        val adesso = Date()
        val data = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(adesso)
        val ora = SimpleDateFormat("HH:mm", Locale.US).format(adesso)
        val oraDelGiorno = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val tipo = when {
            oraDelGiorno < 11 -> "colazione"
            oraDelGiorno < 16 -> "pranzo"
            oraDelGiorno < 18 -> "spuntino"
            else -> "cena"
        }
        return risultato.alimenti.mapIndexed { i, voce ->
            val scelta = (listOf(voce.alimento) + voce.alternative)[scelte[i]]
            val g = grammiDi(i)
            val f = g / 100.0
            VoceDiario(
                data = data,
                ora = ora,
                tipoPasto = tipo,
                nome = voce.nome,
                grammi = g,
                fonte = scelta.fonte,
                codice = scelta.codice,
                kcal = porzione(scelta.per_100g.kcal, f),
                proteine = porzione(scelta.per_100g.proteine, f),
                carboidrati = porzione(scelta.per_100g.carboidrati, f),
                grassi = porzione(scelta.per_100g.grassi, f),
                fibre = porzione(scelta.per_100g.fibre, f),
                zuccheri = porzione(scelta.per_100g.zuccheri, f),
                sodioMg = porzione(scelta.per_100g.sodio_mg, f)
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("Risultato del riconoscimento", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))

        if (risultato.alimenti.isEmpty()) {
            Text("Cibo non riconosciuto, riprova.")
            Spacer(Modifier.height(12.dp))
            Button(onClick = { onConferma(emptyList()) }) { Text("Torna indietro") }
        } else {
            Text(risultato.piatto)
            if (risultato.avvisi.isNotEmpty()) {
                Text(risultato.avvisi.joinToString("\n"))
            }
            Spacer(Modifier.height(12.dp))

            risultato.alimenti.forEachIndexed { i, voce ->
                val opzioni = listOf(voce.alimento) + voce.alternative
                val valori = valoriScelti(i)
                val fattore = grammiDi(i) / 100.0

                Card(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            voce.nome,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        voce.confidenza?.let {
                            Text("Sicurezza dell'AI: ${(it * 100).toInt()}%")
                        }
                        Spacer(Modifier.height(8.dp))

                        Text("Scegli la voce del database:")
                        opzioni.forEachIndexed { j, opzione ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { scelte[i] = j },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = scelte[i] == j,
                                    onClick = { scelte[i] = j }
                                )
                                Text(opzione.nome)
                            }
                        }

                        OutlinedTextField(
                            value = testiGrammi[i],
                            onValueChange = { testiGrammi[i] = it },
                            label = { Text("Peso in grammi") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "${intero(porzione(valori.kcal, fattore))} kcal | " +
                                    "P ${uno(porzione(valori.proteine, fattore))} g | " +
                                    "C ${uno(porzione(valori.carboidrati, fattore))} g | " +
                                    "G ${uno(porzione(valori.grassi, fattore))} g"
                        )
                    }
                }
            }

            Text(
                "Totale del pasto (stima indicativa)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text("Calorie: ${intero(totale { it.kcal })} kcal")
            Text("Proteine: ${uno(totale { it.proteine })} g")
            Text("Carboidrati: ${uno(totale { it.carboidrati })} g")
            Text("Grassi: ${uno(totale { it.grassi })} g")
            Text("Fibre: ${uno(totale { it.fibre })} g")
            Text("Zuccheri: ${uno(totale { it.zuccheri })} g")
            Text("Sodio: ${intero(totale { it.sodio_mg })} mg")

            Spacer(Modifier.height(16.dp))
            Button(onClick = { onConferma(creaVoci()) }) { Text("Conferma") }

            Spacer(Modifier.height(16.dp))
            Text("DietPal è uno strumento educativo e non sostituisce un medico.")
        }
    }
}