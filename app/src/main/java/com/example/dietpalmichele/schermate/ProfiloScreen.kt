package com.example.dietpalmichele.schermate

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import com.google.firebase.auth.FirebaseAuth
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import com.example.dietpalmichele.dati.ProfiloUtente
import com.example.dietpalmichele.dati.fabbisognoGiornaliero
import com.example.dietpalmichele.dati.leggiProfilo
import com.example.dietpalmichele.dati.salvaProfilo
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Switch
import androidx.core.content.ContextCompat
import com.example.dietpalmichele.dati.attivaPromemoria
import com.example.dietpalmichele.dati.disattivaPromemoria
import com.example.dietpalmichele.dati.promemoriaAttivi

@Composable
private fun SceltaSingola(
    titolo: String,
    opzioni: List<Pair<String, String>>,  // (valore, etichetta)
    selezionato: String,
    onScelta: (String) -> Unit
) {
    Text(titolo, fontWeight = FontWeight.Bold)
    opzioni.forEach { (valore, etichetta) ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onScelta(valore) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = selezionato == valore, onClick = { onScelta(valore) })
            Text(etichetta)
        }
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
fun ProfiloScreen(modifier: Modifier = Modifier, onEsci: () -> Unit = {}) {
    val context = LocalContext.current
    val salvato = remember { leggiProfilo(context) }

    var eta by remember { mutableStateOf(salvato?.eta?.toString() ?: "") }
    var sesso by remember { mutableStateOf(salvato?.sesso ?: "M") }
    var peso by remember { mutableStateOf(salvato?.pesoKg?.toString() ?: "") }
    var altezza by remember { mutableStateOf(salvato?.altezzaCm?.toString() ?: "") }
    var attivita by remember { mutableStateOf(salvato?.attivita ?: "moderata") }
    var obiettivo by remember { mutableStateOf(salvato?.obiettivo ?: "mantenere") }
    var allergie by remember { mutableStateOf(salvato?.allergie ?: "") }
    var preferenze by remember { mutableStateOf(salvato?.preferenze ?: "") }
    var messaggio by remember { mutableStateOf<String?>(null) }
    var mostraInfo by remember { mutableStateOf(false) }
    var fabbisogno by remember {
        mutableStateOf(salvato?.let { fabbisognoGiornaliero(it) })
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("Il tuo profilo", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = eta,
            onValueChange = { eta = it },
            label = { Text("Età (anni)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true
        )
        OutlinedTextField(
            value = peso,
            onValueChange = { peso = it },
            label = { Text("Peso (kg)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true
        )
        OutlinedTextField(
            value = altezza,
            onValueChange = { altezza = it },
            label = { Text("Altezza (cm)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true
        )

        Spacer(Modifier.height(12.dp))

        SceltaSingola(
            "Sesso (serve per la formula di calcolo)",
            listOf("M" to "Maschio", "F" to "Femmina"),
            sesso
        ) { sesso = it }

        SceltaSingola(
            "Quanto ti muovi?",
            listOf(
                "sedentaria" to "Poco (lavoro da seduto, quasi nessuno sport)",
                "leggera" to "Leggermente (sport 1-3 volte a settimana)",
                "moderata" to "Moderatamente (sport 3-5 volte a settimana)",
                "intensa" to "Molto (sport quasi ogni giorno)"
            ),
            attivita
        ) { attivita = it }

        SceltaSingola(
            "Obiettivo",
            listOf(
                "mantenere" to "Mantenere il peso",
                "ridurre" to "Ridurre leggermente",
                "aumentare" to "Aumentare leggermente"
            ),
            obiettivo
        ) { obiettivo = it }
        Text("Allergie, intolleranze e preferenze", fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = allergie,
            onValueChange = { allergie = it },
            label = { Text("Allergie e intolleranze") },
            placeholder = { Text("es. arachidi, lattosio") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = preferenze,
            onValueChange = { preferenze = it },
            label = { Text("Preferenze") },
            placeholder = { Text("es. vegetariano") },
            modifier = Modifier.fillMaxWidth()
        )
        Text("Separa le voci con una virgola. Servono per i consigli della chat.")
        Spacer(Modifier.height(12.dp))

        Button(onClick = {
            val e = eta.toIntOrNull()
            val p = peso.replace(',', '.').toDoubleOrNull()
            val a = altezza.replace(',', '.').toDoubleOrNull()
            if (e == null || e !in 18..100) {
                messaggio = "Inserisci un'età tra 18 e 100 anni."
            } else if (p == null || p !in 30.0..300.0) {
                messaggio = "Inserisci un peso tra 30 e 300 kg."
            } else if (a == null || a !in 100.0..250.0) {
                messaggio = "Inserisci un'altezza tra 100 e 250 cm."
            } else if ((allergie + "," + preferenze).split(",", ";", "\n").any { it.trim().length > 60 }) {
                messaggio = "Separa le voci con una virgola (massimo 60 lettere ciascuna)."
            } else {
                val profilo = ProfiloUtente(e, sesso, p, a, attivita, obiettivo, allergie.trim(), preferenze.trim())
                salvaProfilo(context, profilo)
                fabbisogno = fabbisognoGiornaliero(profilo)
                messaggio = "Profilo salvato."
            }
        }) {
            Text("Salva")
        }

        messaggio?.let {
            Spacer(Modifier.height(8.dp))
            Text(it)
        }

        fabbisogno?.let {
            Spacer(Modifier.height(12.dp))
            Text(
                "Fabbisogno giornaliero stimato: ${"%.0f".format(it)} kcal",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }


        Spacer(Modifier.height(24.dp))
        InterruttorePromemoria()
        Spacer(Modifier.height(24.dp))
        Text("Account: ${FirebaseAuth.getInstance().currentUser?.email ?: ""}")
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = {
            FirebaseAuth.getInstance().signOut()
            onEsci()
        }) {
            Text("Esci")
        }
    }
}
@Composable
private fun InterruttorePromemoria() {
    val context = LocalContext.current
    var attivi by remember { mutableStateOf(promemoriaAttivi(context)) }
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
            Text("Promemoria pasti", fontWeight = FontWeight.Bold)
            Text("Colazione 10:00, pranzo 15:00, spuntino 18:00, cena 22:00")
        }
        Switch(
            checked = attivi,
            onCheckedChange = { acceso ->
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
        Text("Per i promemoria consenti le notifiche nelle impostazioni del telefono.")
    }
}
