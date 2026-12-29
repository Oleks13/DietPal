/*
   COSA FA QUESTO FILE
   Permette di aggiungere un alimento a mano. Ha due viste:
      1. la ricerca: si scrive il nome e compaiono fino a 10 risultati
      2. il dettaglio: si scelgono i grammi e, se serve, l'orario

   Si apre da due punti: dal "+" del Diario (salva subito nel diario) e dal
   risultato di una foto (aggiunge l'alimento a quel pasto).
   Le parole di Kotlin sono spiegate all'inizio di MainActivity.kt.
*/
package com.example.dietpalmichele.schermate

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.dietpalmichele.R
import com.example.dietpalmichele.dati.DietPalDatabase
import com.example.dietpalmichele.dati.EsitoRicerca
import com.example.dietpalmichele.dati.Server
import com.example.dietpalmichele.dati.VoceBancaDati
import com.example.dietpalmichele.dati.VoceDiario
import com.example.dietpalmichele.dati.avvisaCenaDiIeri
import com.example.dietpalmichele.dati.giornoDelPasto
import com.example.dietpalmichele.dati.oraAdesso
import com.example.dietpalmichele.dati.orarioPredefinito
import com.example.dietpalmichele.dati.pastoDelleOre
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

// La schermata. "tipoPasto" e "giorno" dicono dove salvare l'alimento.
@Composable
fun RicercaAlimentoScreen(
    onIndietro: () -> Unit,
    modifier: Modifier = Modifier,
    tipoPasto: String = "",
    giorno: String = "",
    onSalvato: () -> Unit = {},
    // c'è solo quando si arriva dal risultato di una foto:
    // in quel caso l'alimento viene restituito e non salvato
    onScelto: ((VoceBancaDati, Double) -> Unit)? = null
) {
    val context = LocalContext.current
    val dao = remember { DietPalDatabase.ottieni(context).diarioDao() }
    val scope = rememberCoroutineScope()

    // il testo cercato, i risultati trovati e l'alimento scelto (null = nessuno)
    var testo by remember { mutableStateOf("") }
    var inCaricamento by remember { mutableStateOf(false) }
    var errore by remember { mutableStateOf<String?>(null) }
    var risultati by remember { mutableStateOf<List<VoceBancaDati>?>(null) }
    var scelto by remember { mutableStateOf<VoceBancaDati?>(null) }
    var grammiTesto by remember { mutableStateOf("100") }
    var erroreGrammi by remember { mutableStateOf<String?>(null) }
    // true dopo il tocco su "Aggiungi": evita di salvare due volte lo stesso alimento
    var inSalvataggio by remember { mutableStateOf(false) }

    // true se bisogna chiedere l'orario: succede quando adesso non è l'ora di quel pasto,
    // oppure quando si aggiunge a un altro giorno
    val chiediOrario = remember(scelto) {
        val giornoGiusto = giorno == LocalDate.now().toString() ||
                giorno == giornoDelPasto(tipoPasto, oraAdesso())
        onScelto == null && (!giornoGiusto || pastoDelleOre(LocalTime.now().hour) != tipoPasto)
    }
    var orario by remember(scelto) { mutableStateOf(orarioPredefinito(tipoPasto)) }
    // le cifre scritte nel campo, senza i due punti: "13:15" qui è "1315"
    var cifreOrario by remember(scelto) { mutableStateOf(orarioPredefinito(tipoPasto).replace(":", "")) }
    var erroreOrario by remember(scelto) { mutableStateOf<String?>(null) }

    // Il tasto "indietro" del telefono: dal dettaglio torna alla ricerca, dalla ricerca esce
    BackHandler {
        if (scelto != null) scelto = null else onIndietro()
    }

    // Cerca da solo mentre si scrive. A ogni lettera ricomincia da capo e aspetta
    // mezzo secondo (delay 500): così fa una ricerca sola, quando si smette di scrivere
    LaunchedEffect(testo) {
        val pulito = testo.trim()
        if (pulito.length < 2) {
            risultati = null
            errore = null
            inCaricamento = false
            return@LaunchedEffect
        }
        delay(500)
        inCaricamento = true
        errore = null
        when (val esito = Server.cercaAlimenti(pulito)) {
            is EsitoRicerca.Ok -> risultati = esito.risultati
            is EsitoRicerca.Errore -> {
                errore = esito.messaggio
                risultati = null
            }
        }
        inCaricamento = false
    }

    val voce = scelto

    // Il tocco sul pulsante in basso: controlla peso e orario, poi salva l'alimento
    // oppure lo restituisce al risultato della foto
    fun conferma(voce: VoceBancaDati, g: Double) {
        if (inSalvataggio) return
        if (g <= 0.0 || g > 5000.0) {
            erroreGrammi = "Inserisci un peso tra 1 e 5000 grammi."
            return
        }
        // da una a tre cifre vuol dire che l'orario è scritto a metà.
        // Se il campo è vuoto va bene: resta l'orario mostrato
        if (chiediOrario && cifreOrario.length in 1..3) {
            erroreOrario = "Completa l'orario, per esempio 13:15."
            return
        }
        if (onScelto != null) {
            onScelto(voce, g)
            return
        }
        inSalvataggio = true
        // i valori sono riferiti a 100 g: li moltiplico per grammi / 100.
        // "?: 0.0" vuol dire che un valore mancante viene salvato come 0
        val v = voce.per_100g
        val f = g / 100.0
        val ora = if (chiediOrario) orario else oraAdesso()
        // se sto usando il diario di oggi, la cena dopo mezzanotte va nel giorno prima
        val data = if (giorno == LocalDate.now().toString()) giornoDelPasto(tipoPasto, ora)
        else giorno
        val nuova = VoceDiario(
            data = data,
            ora = ora,
            tipoPasto = tipoPasto,
            nome = voce.nome,
            grammi = g,
            fonte = voce.fonte,
            codice = voce.codice,
            kcal = (v.kcal ?: 0.0) * f,
            proteine = (v.proteine ?: 0.0) * f,
            carboidrati = (v.carboidrati ?: 0.0) * f,
            grassi = (v.grassi ?: 0.0) * f,
            fibre = (v.fibre ?: 0.0) * f,
            zuccheri = (v.zuccheri ?: 0.0) * f,
            sodioMg = (v.sodio_mg ?: 0.0) * f
        )
        scope.launch {
            dao.inserisci(listOf(nuova))
            if (data != giorno) avvisaCenaDiIeri(context)
            onSalvato()
        }
    }

    // il peso scritto, trasformato in numero (0 se non è un numero)
    val g = grammiTesto.replace(',', '.').toDoubleOrNull() ?: 0.0

    Column(modifier = modifier.fillMaxSize().imePadding()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Intestazione(
                if (onScelto != null) "Aggiungi al pasto"
                else "Aggiungi a $tipoPasto",
                onIndietro = { if (voce != null) scelto = null else onIndietro() }
            )

            if (voce == null) {
                // ----- Vista 1: la ricerca -----
                OutlinedTextField(
                    value = testo,
                    onValueChange = { testo = it },
                    label = { Text("Cerca un alimento") },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_cerca), contentDescription = null) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                )

                if (inCaricamento) {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                }
                errore?.let { Text(it, color = MaterialTheme.colorScheme.error) }

                val lista = risultati
                if (lista != null && !inCaricamento) {
                    if (lista.isEmpty()) {
                        TestoSecondario("Nessun alimento trovato. Prova con altre parole, anche in inglese.")
                    } else {
                        lista.forEach { opzione ->
                            RiquadroTrovato(opzione) {
                                scelto = opzione
                                grammiTesto = "100"
                                erroreGrammi = null
                            }
                        }
                    }
                } else if (lista == null && !inCaricamento && errore == null) {
                    TestoSecondario("Scrivi almeno 2 lettere per cercare.")
                }
            } else {
                // ----- Vista 2: il dettaglio, con grammi e orario -----
                val f = g / 100.0
                val v = voce.per_100g

                Riquadro {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(voce.nome, style = MaterialTheme.typography.titleMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = grammiTesto,
                                onValueChange = {
                                    grammiTesto = it
                                    erroreGrammi = null
                                },
                                label = { Text("Peso") },
                                suffix = { Text("g") },
                                isError = erroreGrammi != null,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.width(136.dp)
                            )
                            Text(
                                testoValore(v.kcal, f, 0, "kcal"),
                                style = MaterialTheme.typography.titleLarge,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        ValoriAffiancati(
                            "Proteine" to testoValore(v.proteine, f, 1, "g"),
                            "Carboidrati" to testoValore(v.carboidrati, f, 1, "g"),
                            "Grassi" to testoValore(v.grassi, f, 1, "g")
                        )
                        if (listOf(v.kcal, v.proteine, v.carboidrati, v.grassi).any { it == null }) {
                            TestoSecondario(NOTA_ND)
                        }
                    }
                }

                // il riquadro dell'orario compare solo quando serve
                if (chiediOrario) {
                    Riquadro {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_orologio),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                "A che ora l'hai mangiato?",
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(12.dp))
                            CampoOrario(
                                cifre = cifreOrario,
                                orario = orario,
                                errore = erroreOrario != null,
                                onCifre = {
                                    cifreOrario = it
                                    erroreOrario = null
                                    // con quattro cifre l'orario è completo: "1315" diventa "13:15"
                                    if (it.length == 4) orario = it.take(2) + ":" + it.drop(2)
                                }
                            )
                        }
                    }
                }
                AvvisoMedico()
            }
        }

        // il pulsante resta sempre visibile in basso
        if (voce != null) {
            BarraInBasso {
                (erroreGrammi ?: erroreOrario)?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(8.dp))
                }
                PulsantePrincipale(
                    if (onScelto != null) "Aggiungi al pasto" else "Aggiungi al diario",
                    onClick = { conferma(voce, g) },
                    enabled = !inSalvataggio
                )
            }
        }
    }
}

// Un risultato della ricerca: si tocca per sceglierlo
@Composable
private fun RiquadroTrovato(opzione: VoceBancaDati, onClick: () -> Unit) {
    Riquadro(modifier = Modifier.clip(MaterialTheme.shapes.medium).clickable(onClick = onClick)) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(opzione.nome, style = MaterialTheme.typography.titleSmall)
            TestoSecondario(
                if (opzione.per_100g.kcal == null) "Calorie non disponibili"
                else "${testoValore(opzione.per_100g.kcal, 1.0, 0, "kcal")} ogni 100 g"
            )
        }
    }
}

// Controlla ogni cifra scritta e accetta solo orari possibili:
// ore fino a 23 e minuti fino a 59. Se la cifra non va bene, restano quelle di prima.
// Se la prima cifra è da 3 a 9 aggiunge lo zero davanti: "815" diventa 08:15
private fun cifreValide(nuove: String, vecchie: String): String {
    var cifre = nuove.filter { it in '0'..'9' }
    if (cifre.length == 1 && cifre[0] > '2') cifre = "0$cifre"
    val possibile = cifre.length <= 4 &&
            (cifre.length < 2 || cifre.take(2).toInt() <= 23) &&
            (cifre.length < 3 || cifre[2] <= '5')
    return if (possibile) cifre else vecchie
}

// Mostra i due punti tra ore e minuti, senza doverli scrivere.
// Le due funzioni all'interno servono a tenere il cursore al posto giusto,
// perché sullo schermo c'è un carattere in più rispetto alle cifre scritte
private object DuePunti : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        if (text.length < 2) return TransformedText(text, OffsetMapping.Identity)
        val mostrato = text.text.take(2) + ":" + text.text.drop(2)
        return TransformedText(AnnotatedString(mostrato), object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = if (offset < 2) offset else offset + 1
            override fun transformedToOriginal(offset: Int) = if (offset <= 2) offset else offset - 1
        })
    }
}

// Il campo dell'orario, con il tastierino numerico. Al tocco si svuota, così si scrive subito;
// se non si scrive niente resta l'orario di prima. Alla quarta cifra la tastiera si chiude
@Composable
private fun CampoOrario(
    cifre: String,
    orario: String,
    errore: Boolean,
    onCifre: (String) -> Unit
) {
    val tastiera = LocalFocusManager.current
    var attivo by remember { mutableStateOf(false) }
    val stile = MaterialTheme.typography.titleLarge.copy(textAlign = TextAlign.Center)
    OutlinedTextField(
        // il cursore sta sempre in fondo
        value = TextFieldValue(cifre, TextRange(cifre.length)),
        onValueChange = {
            val nuove = cifreValide(it.text, cifre)
            if (nuove != cifre) {
                onCifre(nuove)
                if (nuove.length == 4) {
                    attivo = false   // orario completo: non va ripristinato quello di prima
                    tastiera.clearFocus()
                }
            }
        },
        placeholder = { Text(orario, style = stile, modifier = Modifier.fillMaxWidth()) },
        textStyle = stile,
        visualTransformation = DuePunti,
        isError = errore,
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { tastiera.clearFocus() }),
        modifier = Modifier
            .width(116.dp)
            .semantics { contentDescription = "Orario" }
            // "isFocused" è true mentre si sta scrivendo nel campo:
            // all'inizio lo svuoto, alla fine rimetto l'orario se non è stato scritto niente
            .onFocusChanged {
                if (it.isFocused && !attivo) onCifre("")
                if (!it.isFocused && attivo && cifre.isEmpty()) onCifre(orario.replace(":", ""))
                attivo = it.isFocused
            }
    )
}
