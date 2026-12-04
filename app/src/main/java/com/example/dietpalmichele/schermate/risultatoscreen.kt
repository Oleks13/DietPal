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
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.dietpalmichele.dati.RisultatoRiconoscimento

@Composable
fun RisultatoScreen(
    risultato: RisultatoRiconoscimento,
    modifier: Modifier = Modifier,
    onConferma: () -> Unit = {}
) {
    var scelta by remember { mutableIntStateOf(0) }
    var testoGrammi by remember {
        mutableStateOf(risultato.grammiStimati.toInt().toString())
    }

    val grammi = testoGrammi.toDoubleOrNull() ?: 0.0
    val voce = risultato.opzioni[scelta].voceDatabase
    val fattore = grammi / 100.0

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("Risultato del riconoscimento", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(12.dp))

        if (risultato.daConfermare) {
            Text("Abbinamento incerto: controlla che il piatto sia giusto.")
            Spacer(Modifier.height(12.dp))
        }

        Text("Scegli il piatto:", fontWeight = FontWeight.Bold)
        risultato.opzioni.forEachIndexed { indice, opzione ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { scelta = indice },
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = scelta == indice, onClick = { scelta = indice })
                Text("${opzione.nome} (${(opzione.confidenza * 100).toInt()}%)")
            }
        }

        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = testoGrammi,
            onValueChange = { testoGrammi = it },
            label = { Text("Peso in grammi") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true
        )

        Spacer(Modifier.height(16.dp))
        Text("Valori per ${grammi.toInt()} g (stima indicativa)", fontWeight = FontWeight.Bold)
        Text("Calorie: ${(voce.kcalPer100g * fattore).toInt()} kcal")
        Text("Proteine: ${"%.1f".format(voce.proteinePer100g * fattore)} g")
        Text("Carboidrati: ${"%.1f".format(voce.carboidratiPer100g * fattore)} g")
        Text("Grassi: ${"%.1f".format(voce.grassiPer100g * fattore)} g")
        Text("Fonte: ${voce.fonte}")

        Spacer(Modifier.height(16.dp))
        Button(onClick = onConferma) {
            Text("Conferma")
        }

        Spacer(Modifier.height(16.dp))
        Text("DietPal è uno strumento educativo e non sostituisce un medico.")
    }
}

