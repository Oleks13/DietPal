package com.example.dietpalmichele.schermate

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

@Composable
fun SchermataSegnaposto(titolo: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Text(text = "Schermata: $titolo")
    }
}

@Composable
fun DiarioScreen(modifier: Modifier = Modifier) {
    SchermataSegnaposto("Diario", modifier)
}

@Composable
fun ScannerScreen(modifier: Modifier = Modifier) {
    SchermataSegnaposto("Scanner", modifier)
}

@Composable
fun AiChatScreen(modifier: Modifier = Modifier) {
    SchermataSegnaposto("AI Chat", modifier)
}

@Composable
fun StatisticheScreen(modifier: Modifier = Modifier) {
    SchermataSegnaposto("Statistiche", modifier)
}

@Composable
fun ProfiloScreen(modifier: Modifier = Modifier) {
    SchermataSegnaposto("Profilo", modifier)
}

