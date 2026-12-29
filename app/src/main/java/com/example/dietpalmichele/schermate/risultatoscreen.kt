package com.example.dietpalmichele.schermate

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.dietpalmichele.R
import com.example.dietpalmichele.dati.RisultatoRiconoscimento
import com.example.dietpalmichele.dati.Valori
import com.example.dietpalmichele.dati.Voce
import com.example.dietpalmichele.dati.VoceBancaDati
import com.example.dietpalmichele.dati.VoceDiario
import com.example.dietpalmichele.dati.giornoDelPasto
import com.example.dietpalmichele.dati.oraAdesso
import com.example.dietpalmichele.dati.pastoDelleOre

// Il valore della porzione: valore per 100 g x grammi / 100 (null conta come 0)
private fun porzione(valore: Double?, fattore: Double): Double = (valore ?: 0.0) * fattore

// Il valore della porzione scritto come testo, "n.d." se manca
internal fun testoValore(valore: Double?, fattore: Double, decimali: Int, unita: String): String =
    if (valore == null) "n.d." else "%.${decimali}f $unita".format(valore * fattore)

internal const val NOTA_ND = "n.d. = valore non disponibile. Nel diario viene contato come 0."

// Il nome da mostrare e salvare: quello dell'AI, o quello dell'alternativa se è stata scelta
private fun nomeScelto(voce: Voce, scelta: Int): String =
    if (scelta == 0) voce.nome else voce.alternative[scelta - 1].nome

// La schermata con il risultato di una foto, da controllare e salvare
@Composable
fun RisultatoScreen(
    risultato: RisultatoRiconoscimento,
    modifier: Modifier = Modifier,
    onIndietro: () -> Unit = {},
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

    // Aggiunge al pasto l'alimento scelto nella ricerca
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

    // Il peso scritto, trasformato in numero (accetta virgola e punto)
    fun grammiDi(i: Int): Double = testiGrammi[i].replace(',', '.').toDoubleOrNull() ?: 0.0

    // Controlla che il peso sia tra 0 e 5000 grammi
    fun pesoValido(i: Int): Boolean {
        val g = grammiDi(i)
        return g > 0.0 && g <= 5000.0
    }

    // Gli alimenti non rimossi
    fun presenti(): List<Int> = alimenti.indices.filter { !rimosse[it] }

    // I valori nutrizionali della voce scelta
    fun valoriScelti(i: Int): Valori {
        val voce = alimenti[i]
        val opzioni = listOf(voce.alimento) + voce.alternative
        return opzioni[scelte[i]].per_100g
    }

    // Il totale del pasto, con "(incompleto)" se a qualche alimento manca il valore
    fun totale(decimali: Int, unita: String, estrai: (Valori) -> Double?): String {
        val noti = presenti().filter { estrai(valoriScelti(it)) != null }
        if (noti.isEmpty()) return "n.d."
        val somma = noti.sumOf { i -> porzione(estrai(valoriScelti(i)), grammiDi(i) / 100.0) }
        val nota = if (noti.size < presenti().size) " (incompleto)" else ""
        return testoValore(somma, 1.0, decimali, unita) + nota
    }

    // Dice se a qualche alimento manca un valore
    fun mancanoValori(): Boolean = presenti().any { i ->
        val v = valoriScelti(i)
        listOf(v.kcal, v.proteine, v.carboidrati, v.grassi, v.fibre, v.zuccheri, v.sodio_mg)
            .any { it == null }
    }

    // Prepara gli alimenti da salvare nel diario
    fun creaVoci(): List<VoceDiario> {
        val ora = oraAdesso()
        val tipo = pastoDelleOre(ora.take(2).toInt())
        val data = giornoDelPasto(tipo, ora)
        return presenti().map { i ->
            val voce = alimenti[i]
            val scelta = (listOf(voce.alimento) + voce.alternative)[scelte[i]]
            val g = grammiDi(i)
            val f = g / 100.0
            VoceDiario(
                data = data,
                ora = ora,
                tipoPasto = tipo,
                nome = nomeScelto(voce, scelte[i]),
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

    // il tasto "indietro" del telefono: la conferma la chiede MainActivity
    BackHandler { onIndietro() }

    Column(modifier = modifier.fillMaxSize().imePadding()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scorrimento)
                .padding(16.dp)
        ) {
            Intestazione("Il tuo piatto")

            if (alimenti.isEmpty()) {
                Text("Cibo non riconosciuto, riprova.")
            } else {
                Text(risultato.piatto, style = MaterialTheme.typography.bodyLarge)
                TestoSecondario("Controlla alimenti e pesi, e correggi se serve.")
                if (risultato.avvisi.isNotEmpty()) {
                    TestoSecondario(risultato.avvisi.joinToString("\n"))
                }
                Spacer(Modifier.height(12.dp))

                alimenti.forEachIndexed { i, voce ->
                    AnimatedVisibility(visible = !rimosse[i]) {
                        RiquadroAlimento(
                            voce = voce,
                            scelta = scelte[i],
                            onScelta = { scelte[i] = it },
                            testoGrammi = testiGrammi[i],
                            onGrammi = {
                                testiGrammi[i] = it
                                messaggioErrore = null
                            },
                            pesoValido = pesoValido(i),
                            fattore = grammiDi(i) / 100.0,
                            onRimuovi = {
                                rimosse[i] = true
                                messaggioErrore = null
                            },
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                    }
                }

                OutlinedButton(
                    onClick = { cercando = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(painterResource(R.drawable.ic_aggiungi), contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Aggiungi alimento")
                }
                Spacer(Modifier.height(12.dp))

                if (presenti().isEmpty()) {
                    Text("Hai tolto tutti gli alimenti di questo pasto.")
                } else {
                    Riquadro {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column {
                                Text("Totale del pasto", style = MaterialTheme.typography.titleMedium)
                                TestoSecondario("Stima indicativa")
                            }
                            ValoriAffiancati(
                                "Proteine" to totale(1, "g") { it.proteine },
                                "Carboidrati" to totale(1, "g") { it.carboidrati },
                                "Grassi" to totale(1, "g") { it.grassi }
                            )
                            ValoriAffiancati(
                                "Fibre" to totale(1, "g") { it.fibre },
                                "Zuccheri" to totale(1, "g") { it.zuccheri },
                                "Sodio" to totale(0, "mg") { it.sodio_mg }
                            )
                            if (mancanoValori()) {
                                TestoSecondario(
                                    "Ad alcuni alimenti manca qualche valore, quindi i totali " +
                                            "possono essere incompleti. " + NOTA_ND
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    AvvisoMedico()
                }
            }
        }

        // sempre visibile: le calorie del pasto e il pulsante per salvare
        BarraInBasso {
            if (presenti().isEmpty()) {
                PulsantePrincipale("Torna indietro", onClick = { onConferma(emptyList()) })
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Calorie del pasto",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        totale(0, "kcal") { it.kcal },
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                messaggioErrore?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(8.dp))
                PulsantePrincipale("Salva nel diario", onClick = {
                    if (presenti().any { !pesoValido(it) }) {
                        messaggioErrore = "Controlla i pesi: devono essere tra 1 e 5000 grammi."
                    } else {
                        messaggioErrore = null
                        onConferma(creaVoci())
                    }
                })
            }
        }
    }
}

// Il riquadro di un alimento: peso, valori e voci tra cui scegliere
@Composable
private fun RiquadroAlimento(
    voce: Voce,
    scelta: Int,
    onScelta: (Int) -> Unit,
    testoGrammi: String,
    onGrammi: (String) -> Unit,
    pesoValido: Boolean,
    fattore: Double,
    onRimuovi: () -> Unit,
    modifier: Modifier = Modifier
) {
    // la voce principale e fino a 2 alternative
    val opzioni = listOf(voce.alimento) + voce.alternative
    val valori = opzioni[scelta].per_100g
    val nome = nomeScelto(voce, scelta)

    Riquadro(modifier = modifier) {
        Column(modifier = Modifier.padding(start = 16.dp, top = 8.dp, end = 8.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(nome, style = MaterialTheme.typography.titleMedium)
                    // la sicurezza riguarda solo il nome riconosciuto dall'AI
                    if (scelta == 0) {
                        voce.confidenza?.let {
                            TestoSecondario("Sicurezza dell'AI: ${(it * 100).toInt()}%")
                        }
                    }
                }
                IconButton(onClick = onRimuovi) {
                    Icon(
                        painterResource(R.drawable.ic_cestino),
                        contentDescription = "Togli $nome",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(
                modifier = Modifier.padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = testoGrammi,
                        onValueChange = onGrammi,
                        label = { Text("Peso") },
                        suffix = { Text("g") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        isError = !pesoValido,
                        modifier = Modifier.width(136.dp)
                    )
                    Text(
                        testoValore(valori.kcal, fattore, 0, "kcal"),
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (!pesoValido) {
                    Text(
                        "Inserisci un peso tra 1 e 5000 g",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                ValoriAffiancati(
                    "Proteine" to testoValore(valori.proteine, fattore, 1, "g"),
                    "Carboidrati" to testoValore(valori.carboidrati, fattore, 1, "g"),
                    "Grassi" to testoValore(valori.grassi, fattore, 1, "g")
                )

                if (opzioni.size == 1) {
                    TestoSecondario("Valori di: ${opzioni[0].nome}")
                } else {
                    Column {
                        Text(
                            "Quale gli somiglia di più?",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(Modifier.height(4.dp))
                        opzioni.forEachIndexed { j, opzione ->
                            RigaScelta(opzione.nome, scelto = scelta == j) { onScelta(j) }
                        }
                    }
                }
            }
        }
    }
}

// Una voce da scegliere: quella scelta ha lo sfondo colorato
@Composable
private fun RigaScelta(testo: String, scelto: Boolean, onClick: () -> Unit) {
    val sfondo = if (scelto) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.small)
            .background(sfondo)
            .selectable(selected = scelto, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        RadioButton(selected = scelto, onClick = null)
        Spacer(Modifier.width(10.dp))
        Text(testo, style = MaterialTheme.typography.bodyMedium)
    }
}
