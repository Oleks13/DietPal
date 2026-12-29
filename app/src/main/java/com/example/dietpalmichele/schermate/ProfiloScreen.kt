/*
   COSA FA QUESTO FILE
   Disegna il Profilo: i dati dell'utente, l'obiettivo, le allergie, i promemoria e l'uscita.
   I calcoli delle calorie NON sono qui: sono in dati/Profilo.kt.
   Le parole di Kotlin sono spiegate all'inizio di MainActivity.kt.
*/
package com.example.dietpalmichele.schermate

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.dietpalmichele.dati.ProfiloUtente
import com.example.dietpalmichele.dati.attivaPromemoria
import com.example.dietpalmichele.dati.disattivaPromemoria
import com.example.dietpalmichele.dati.fabbisognoGiornaliero
import com.example.dietpalmichele.dati.leggiProfilo
import com.example.dietpalmichele.dati.promemoriaAttivi
import com.example.dietpalmichele.dati.salvaProfilo
import com.google.firebase.auth.FirebaseAuth

// Una risposta possibile: il valore salvato, il nome breve che si vede e la spiegazione
private data class Opzione(val valore: String, val nome: String, val spiegazione: String = "")

// Le risposte tra cui scegliere. I nomi e le spiegazioni si possono cambiare; la prima
// parola (es. "sedentaria") no, perché la usano i calcoli e i profili già salvati.
private val opzioniSesso = listOf(
    Opzione("M", "Maschio"),
    Opzione("F", "Femmina")
)

private val opzioniAttivita = listOf(
    Opzione("sedentaria", "Poco", "Lavoro da seduto, quasi nessuno sport"),
    Opzione("leggera", "Un po'", "Sport 1-3 volte a settimana"),
    Opzione("moderata", "Spesso", "Sport 3-5 volte a settimana"),
    Opzione("intensa", "Molto", "Sport quasi ogni giorno")
)

private val opzioniObiettivo = listOf(
    Opzione("ridurre", "Ridurre", "Ridurre leggermente il peso"),
    Opzione("mantenere", "Mantenere", "Mantenere il peso"),
    Opzione("aumentare", "Aumentare", "Aumentare leggermente il peso")
)

// Scrive un numero all'italiana: "70" invece di "70.0", "70,5" con la virgola
private fun testoNumero(valore: Double): String =
    (Math.round(valore * 100) / 100.0).toString().removeSuffix(".0").replace('.', ',')

@Composable
fun ProfiloScreen(modifier: Modifier = Modifier, onEsci: () -> Unit = {}) {
    val context = LocalContext.current
    val tastiera = LocalFocusManager.current
    // il profilo già salvato; null se non è mai stato compilato
    val salvato = remember { leggiProfilo(context) }

    // quello che è scritto nei campi. Si parte dal profilo salvato; se manca,
    // da un campo vuoto o da una scelta già pronta
    var eta by remember { mutableStateOf(salvato?.eta?.toString() ?: "") }
    var sesso by remember { mutableStateOf(salvato?.sesso ?: "M") }
    var peso by remember { mutableStateOf(salvato?.let { testoNumero(it.pesoKg) } ?: "") }
    var altezza by remember { mutableStateOf(salvato?.let { testoNumero(it.altezzaCm) } ?: "") }
    var attivita by remember { mutableStateOf(salvato?.attivita ?: "moderata") }
    var obiettivo by remember { mutableStateOf(salvato?.obiettivo ?: "mantenere") }
    var allergie by remember { mutableStateOf(salvato?.allergie ?: "") }
    var preferenze by remember { mutableStateOf(salvato?.preferenze ?: "") }
    var errore by remember { mutableStateOf<String?>(null) }
    var fabbisogno by remember {
        mutableStateOf(salvato?.let { fabbisognoGiornaliero(it) })
    }

    // confronto quello che c'è scritto ora con l'ultimo salvataggio:
    // il pulsante "Salva" compare solo se c'è qualcosa da salvare
    val attuali = listOf(eta, sesso, peso, altezza, attivita, obiettivo, allergie, preferenze)
    var salvati by remember { mutableStateOf(if (salvato == null) null else attuali) }

    // Controlla i dati e, se vanno bene, li salva.
    // toIntOrNull trasforma il testo in numero, oppure in null se non è un numero.
    fun salva() {
        val e = eta.trim().toIntOrNull()
        val p = peso.trim().replace(',', '.').toDoubleOrNull()
        val a = altezza.trim().replace(',', '.').toDoubleOrNull()
        if (e == null || e !in 18..100) {
            errore = "Inserisci un'età tra 18 e 100 anni."
        } else if (p == null || p !in 30.0..300.0) {
            errore = "Inserisci un peso tra 30 e 300 kg."
        } else if (a == null || a !in 100.0..250.0) {
            errore = "Inserisci un'altezza tra 100 e 250 cm."
        } else if ((allergie + "," + preferenze).split(",", ";", "\n").any { it.trim().length > 60 }) {
            errore = "Separa le voci con una virgola (massimo 60 lettere ciascuna)."
        } else {
            val profilo = ProfiloUtente(e, sesso, p, a, attivita, obiettivo, allergie.trim(), preferenze.trim())
            salvaProfilo(context, profilo)
            fabbisogno = fabbisognoGiornaliero(profilo)
            salvati = attuali
            errore = null
            tastiera.clearFocus()
            Toast.makeText(context, "Profilo salvato", Toast.LENGTH_SHORT).show()
        }
    }

    Column(modifier = modifier.fillMaxSize().imePadding()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Intestazione("Profilo")

            // il risultato sta in alto, perché è il motivo per cui si compila il profilo
            Riquadro {
                Column(modifier = Modifier.padding(16.dp)) {
                    val kcal = fabbisogno
                    if (kcal != null) {
                        NumeroGrande(intero(kcal), "kcal al giorno")
                        TestoSecondario("Il tuo fabbisogno stimato, calcolato dai dati qui sotto")
                    } else {
                        Text("Completa il profilo", style = MaterialTheme.typography.titleMedium)
                        TestoSecondario("Inserisci i tuoi dati e salva per vedere quante kcal ti servono al giorno.")
                    }
                }
            }

            RiquadroConTitolo("I tuoi dati") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CampoNumero("Età (anni)", eta, KeyboardType.Number, Modifier.weight(1f)) { eta = it }
                    CampoNumero("Peso (kg)", peso, KeyboardType.Decimal, Modifier.weight(1f)) { peso = it }
                    CampoNumero("Altezza (cm)", altezza, KeyboardType.Decimal, Modifier.weight(1f)) { altezza = it }
                }
                Spacer(Modifier.height(12.dp))
                Scelta(opzioniSesso, sesso) { sesso = it }
                Spacer(Modifier.height(4.dp))
                TestoSecondario("Il sesso serve per la formula di calcolo.")
            }

            RiquadroConTitolo("Quanto ti muovi?") {
                Scelta(opzioniAttivita, attivita) { attivita = it }
            }

            RiquadroConTitolo("Il tuo obiettivo") {
                Scelta(opzioniObiettivo, obiettivo) { obiettivo = it }
            }

            RiquadroConTitolo("Allergie e preferenze") {
                OutlinedTextField(
                    value = allergie,
                    onValueChange = { allergie = it },
                    label = { Text("Allergie e intolleranze") },
                    placeholder = { Text("es. arachidi, lattosio") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = preferenze,
                    onValueChange = { preferenze = it },
                    label = { Text("Preferenze") },
                    placeholder = { Text("es. vegetariano") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                TestoSecondario("Separa le voci con una virgola. Servono per i consigli della chat.")
            }

            // da qui in giù non serve "Salva": le scelte valgono subito
            Text(
                "Impostazioni",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 12.dp)
            )
            Riquadro {
                Column(modifier = Modifier.padding(16.dp)) {
                    InterruttorePromemoria()
                }
            }
            Riquadro {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Account", style = MaterialTheme.typography.titleMedium)
                        TestoSecondario(FirebaseAuth.getInstance().currentUser?.email ?: "")
                    }
                    Spacer(Modifier.width(12.dp))
                    OutlinedButton(onClick = {
                        FirebaseAuth.getInstance().signOut()
                        onEsci()
                    }) {
                        Text("Esci")
                    }
                }
            }
        }

        // la barra "Salva" compare solo se è cambiato qualcosa
        AnimatedVisibility(visible = attuali != salvati) {
            BarraInBasso {
                errore?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(8.dp))
                }
                PulsantePrincipale(
                    if (salvati == null) "Salva il profilo" else "Salva le modifiche",
                    onClick = { salva() }
                )
            }
        }
    }
}

// Un riquadro con il suo titolo
@Composable
private fun RiquadroConTitolo(titolo: String, contenuto: @Composable ColumnScope.() -> Unit) {
    Riquadro {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(titolo, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            contenuto()
        }
    }
}

// Un campo stretto per un numero, con il nome sopra
@Composable
private fun CampoNumero(
    nome: String,
    valore: String,
    tipoTastiera: KeyboardType,
    modifier: Modifier = Modifier,
    onCambia: (String) -> Unit
) {
    Column(modifier = modifier) {
        Text(
            nome,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Spacer(Modifier.height(4.dp))
        OutlinedTextField(
            value = valore,
            onValueChange = onCambia,
            keyboardOptions = KeyboardOptions(keyboardType = tipoTastiera),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = nome }
        )
    }
}

// Poche risposte affiancate: se ne sceglie una, e sotto compare la sua spiegazione
@Composable
private fun Scelta(opzioni: List<Opzione>, selezionato: String, onScelta: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(4.dp)
            .selectableGroup()
    ) {
        opzioni.forEach { opzione ->
            val scelta = opzione.valore == selezionato
            val sfondo by animateColorAsState(
                if (scelta) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceContainerHighest,
                label = "sfondo"
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(sfondo)
                    .selectable(
                        selected = scelta,
                        role = Role.RadioButton,
                        onClick = { onScelta(opzione.valore) }
                    )
                    .padding(horizontal = 2.dp)
            ) {
                Text(
                    opzione.nome,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (scelta) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
    val spiegazione = opzioni.firstOrNull { it.valore == selezionato }?.spiegazione ?: ""
    if (spiegazione.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        TestoSecondario(spiegazione)
    }
}

// L'interruttore dei promemoria. Gli orari veri sono in dati/Promemoria.kt:
// se si cambiano lì, va corretta anche la frase qui sotto.
@Composable
private fun InterruttorePromemoria() {
    val context = LocalContext.current
    var attivi by remember { mutableStateOf(promemoriaAttivi(context)) }
    // true se l'utente non ha dato il permesso per le notifiche
    var negato by remember { mutableStateOf(false) }

    fun accendi() {
        attivaPromemoria(context)
        attivi = true
        negato = false
    }

    val chiediPermesso = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { concesso ->
        if (concesso) accendi() else negato = true
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("Promemoria pasti", style = MaterialTheme.typography.titleMedium)
            TestoSecondario("Colazione 10:00, pranzo 15:00, spuntino 18:00, cena 22:00")
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = attivi,
            onCheckedChange = { acceso ->
                // Tre casi: 1) si spegne, 2) si accende ma manca il permesso (richiesto da Android 13,
                // numero interno 33), 3) si accende e basta
                if (!acceso) {
                    disattivaPromemoria(context)
                    attivi = false
                    negato = false
                } else if (Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    chiediPermesso.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    accendi()
                }
            }
        )
    }
    if (negato) {
        Spacer(Modifier.height(8.dp))
        Text(
            "Per i promemoria consenti le notifiche nelle impostazioni del telefono.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
        )
    }
}
