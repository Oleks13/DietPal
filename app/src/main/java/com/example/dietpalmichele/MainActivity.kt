package com.example.dietpalmichele

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.example.dietpalmichele.dati.DietPalDatabase
import com.example.dietpalmichele.dati.RisultatoRiconoscimento
import com.example.dietpalmichele.dati.pastoFinto
import com.example.dietpalmichele.schermate.AiChatScreen
import com.example.dietpalmichele.schermate.AccessoScreen
import com.google.firebase.auth.FirebaseAuth
import com.example.dietpalmichele.schermate.DiarioScreen
import com.example.dietpalmichele.schermate.ProfiloScreen
import com.example.dietpalmichele.schermate.RisultatoScreen
import com.example.dietpalmichele.schermate.ScannerScreen
import com.example.dietpalmichele.schermate.StatisticheScreen
import com.example.dietpalmichele.ui.theme.DietPalMicheleTheme
import kotlinx.coroutines.launch

data class Sezione(val titolo: String, val icona: ImageVector)

val sezioni = listOf(
    Sezione("Diario", Icons.Filled.Home),
    Sezione("Scanner", Icons.Filled.Add),
    Sezione("AI Chat", Icons.Filled.Face),
    Sezione("Statistiche", Icons.Filled.DateRange),
    Sezione("Profilo", Icons.Filled.Person)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DietPalMicheleTheme {
                var utenteEntrato by remember {
                    mutableStateOf(FirebaseAuth.getInstance().currentUser != null)
                }
                if (utenteEntrato) {
                    DietPalApp(onEsci = { utenteEntrato = false })
                } else {
                    AccessoScreen(onAccessoRiuscito = { utenteEntrato = true })
                }
            }
        }
    }
}

@Composable
fun DietPalApp(onEsci: () -> Unit) {
    var selezionata by remember { mutableIntStateOf(0) }
    var risultato by remember { mutableStateOf<RisultatoRiconoscimento?>(null) }

    val context = LocalContext.current
    val database = remember { DietPalDatabase.ottieni(context) }
    val scope = rememberCoroutineScope()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar {
                sezioni.forEachIndexed { indice, sezione ->
                    NavigationBarItem(
                        selected = selezionata == indice,
                        onClick = {
                            selezionata = indice
                            risultato = null
                        },
                        icon = { Icon(sezione.icona, contentDescription = sezione.titolo) },
                        label = { Text(sezione.titolo) }
                    )
                }
            }
        }
    ) { innerPadding ->
        val modifier = Modifier.padding(innerPadding)
        val risultatoCorrente = risultato

        if (risultatoCorrente != null) {
            RisultatoScreen(
                risultato = risultatoCorrente,
                modifier = modifier,
                onConferma = { voci ->
                    scope.launch { database.diarioDao().inserisci(voci) }
                    risultato = null
                    selezionata = 0
                }
            )
        } else {
            when (selezionata) {
                0 -> DiarioScreen(modifier)
                1 -> ScannerScreen(
                    modifier = modifier,
                    onFotoScattata = { risultato = pastoFinto }
                )
                2 -> AiChatScreen(modifier)
                3 -> StatisticheScreen(modifier)
                else -> ProfiloScreen(modifier, onEsci)
            }
        }
    }
}