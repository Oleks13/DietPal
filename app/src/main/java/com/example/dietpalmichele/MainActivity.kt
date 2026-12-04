package com.example.dietpalmichele

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.dietpalmichele.ui.theme.DietPalMicheleTheme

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
                DietPalApp()
            }
        }
    }
}

@Composable
fun DietPalApp() {
    var selezionata by remember { mutableIntStateOf(0) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar {
                sezioni.forEachIndexed { indice, sezione ->
                    NavigationBarItem(
                        selected = selezionata == indice,
                        onClick = { selezionata = indice },
                        icon = { Icon(sezione.icona, contentDescription = sezione.titolo) },
                        label = { Text(sezione.titolo) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.Center
        ) {
            Text(text = "Schermata: ${sezioni[selezionata].titolo}")
        }
    }
}