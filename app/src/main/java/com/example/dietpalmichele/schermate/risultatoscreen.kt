package com.example.dietpalmichele.schermate

import com.example.dietpalmichele.dati.VoceDiario
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.dietpalmichele.dati.RisultatoRiconoscimento
import com.example.dietpalmichele.dati.Valori
import com.example.dietpalmichele.dati.Voce
import com.example.dietpalmichele.dati.VoceBancaDati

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
    // gli alimenti del pasto: quelli riconosciuti dall'AI più quelli aggiunti a mano
    val alimenti = remember(risultato) {
        mutableStateListOf<Voce>().apply { addAll(risultato.alimenti) }
    }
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
    // per ogni alimento: true se l'utente lo ha tolto dal pasto
    val rimosse = remember(risultato) {
        mutableStateListOf<Boolean>().apply { repeat(risultato.alimenti.size) { add(false) } }
    }
    var messaggioErrore by remember(risultato) { mutableStateOf<String?>(null) }

    // true mentre è aperta la ricerca per aggiungere un alimento
    var cercando by remember(risultato) { mutableStateOf(false) }
    // ricorda a che punto della pagina eravamo
    val scorrimento = rememberScrollState()

    // aggiunge al pasto l'alimento scelto nella ricerca
    fun aggiungi(scelta: VoceBancaDati, grammi: Double) {
        scelte.add(0)
        testiGrammi.add(if (grammi % 1.0 == 0.0) grammi.toInt().toString() else grammi.toString())
        rimosse.add(false)
        alimenti.add(
            Voce(
                nome = scelta.nome,
                nome_en = scelta.nome_en ?: "",
                grammi = grammi,
                confidenza = null,
                alimento = scelta,
                alternative = emptyList()
            )
        )
        messaggioErrore = null
        cercando = false
    }

    // accetta sia la virgola sia il punto
    fun grammiDi(i: Int): Double = testiGrammi[i].replace(',', '.').toDoubleOrNull() ?: 0.0

    fun pesoValido(i: Int): Boolean {
        val g = grammiDi(i)
        return g > 0.0 && g <= 5000.0
    }

    // gli indici degli alimenti non rimossi
    fun presenti(): List<Int> = alimenti.indices.filter { !rimosse[it] }

    fun valoriScelti(i: Int): Valori {
        val voce = alimenti[i]
        val opzioni = listOf(voce.alimento) + voce.alternative
        return opzioni[scelte[i]].per_100g
    }

    fun totale(estrai: (Valori) -> Double?): Double =
        presenti().sumOf { i ->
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
        return presenti().map { i ->
            val voce = alimenti[i]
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

    // se sto cercando, mostro la ricerca al posto del risultato
    if (cercando) {
        RicercaAlimentoScreen(
            onIndietro = { cercando = false },
            modifier = modifier,
            onScelto = { scelta, grammi -> aggiungi(scelta, grammi) }
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(scorrimento)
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

            alimenti.forEachIndexed { i, voce ->
                if (!rimosse[i]) {
                    val opzioni = listOf(voce.alimento) + voce.alternative
                    val valori = valoriScelti(i)
                    val fattore = grammiDi(i) / 100.0

                    Card(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    voce.nome,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = {
                                    rimosse[i] = true
                                    messaggioErrore = null
                                }) {
                                    Text("Rimuovi")
                                }
                            }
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
                                onValueChange = {
                                    testiGrammi[i] = it
                                    messaggioErrore = null
                                },
                                label = { Text("Peso in grammi") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                isError = !pesoValido(i),
                                supportingText = {
                                    if (!pesoValido(i)) Text("Inserisci un peso tra 1 e 5000 g")
                                }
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
            }

            OutlinedButton(
                onClick = { cercando = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("+ Aggiungi alimento")
            }
            Spacer(Modifier.height(12.dp))

            if (presenti().isEmpty()) {
                Text("Hai tolto tutti gli alimenti di questo pasto.")
                Spacer(Modifier.height(12.dp))
                Button(onClick = { onConferma(emptyList()) }) { Text("Torna indietro") }
            } else {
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

                messaggioErrore?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.error)
                }

                Spacer(Modifier.height(16.dp))
                AvvisoMedico()
                Spacer(Modifier.height(12.dp))
                Button(onClick = {
                    if (presenti().any { !pesoValido(it) }) {
                        messaggioErrore = "Controlla i pesi: devono essere tra 1 e 5000 grammi."
                    } else {
                        messaggioErrore = null
                        onConferma(creaVoci())
                    }
                }) { Text("Conferma") }
            }
        }
    }
}