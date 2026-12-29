/*
   COSA FA QUESTO FILE
   Assegna un ruolo a ogni colore, sia per la modalità chiara sia per quella scura.
   Le schermate non dicono "usa l'indaco" ma "usa primary": così, cambiando
   un colore qui, cambia in tutta l'app.

   I RUOLI PRINCIPALI
      primary            il colore principale (pulsanti)
      onPrimary          il testo sopra il colore principale
      primaryContainer   uno sfondo più tenue dello stesso colore
      secondary          il colore di accompagnamento
      tertiary           il verde delle barre
      surface            gli sfondi
      outline            i bordi e le linee
   "on..." indica sempre il testo o l'icona che sta sopra quel colore.
*/
package com.example.dietpalmichele.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// I colori quando il telefono è in modalità chiara
private val ColoriChiari = lightColorScheme(
    primary = IndacoChiaro,
    onPrimary = Color.White,
    primaryContainer = IndacoSfondoChiaro,
    onPrimaryContainer = IndacoTestoChiaro,
    secondary = LavandaChiaro,
    onSecondary = Color.White,
    secondaryContainer = LavandaSfondoChiaro,
    onSecondaryContainer = LavandaTestoChiaro,
    // il verde delle barre
    tertiary = VerdeChiaro,
    onTertiary = Color.White,
    tertiaryContainer = VerdeSfondoChiaro,
    onTertiaryContainer = VerdeTestoChiaro,
    // sfondi e testi
    background = Color(0xFFFBFAFF),
    onBackground = Color(0xFF1B1B21),
    surface = Color(0xFFFBFAFF),
    onSurface = Color(0xFF1B1B21),
    surfaceVariant = Color(0xFFE5E1EC),
    onSurfaceVariant = Color(0xFF47464F),
    surfaceTint = IndacoChiaro,
    outline = Color(0xFF787680),
    outlineVariant = Color(0xFFC9C5D0),
    // riquadri, dal più chiaro al più scuro
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF5F3FB),
    surfaceContainer = Color(0xFFF0EEF7),
    surfaceContainerHigh = Color(0xFFEAE8F2),
    surfaceContainerHighest = Color(0xFFE5E2EC)
)

// I colori quando il telefono è in modalità scura
private val ColoriScuri = darkColorScheme(
    primary = IndacoScuro,
    onPrimary = IndacoTestoScuro,
    primaryContainer = IndacoSfondoScuro,
    onPrimaryContainer = IndacoSfondoChiaro,
    secondary = LavandaScuro,
    onSecondary = LavandaTestoScuro,
    secondaryContainer = LavandaSfondoScuro,
    onSecondaryContainer = LavandaSfondoChiaro,
    // il verde delle barre
    tertiary = VerdeScuro,
    onTertiary = VerdeTestoScuro,
    tertiaryContainer = VerdeSfondoScuro,
    onTertiaryContainer = VerdeSfondoChiaro,
    // sfondi e testi
    background = Color(0xFF131318),
    onBackground = Color(0xFFE5E1E9),
    surface = Color(0xFF131318),
    onSurface = Color(0xFFE5E1E9),
    surfaceVariant = Color(0xFF47464F),
    onSurfaceVariant = Color(0xFFC9C5D0),
    surfaceTint = IndacoScuro,
    outline = Color(0xFF928F9A),
    outlineVariant = Color(0xFF47464F),
    // riquadri, dal più scuro al più chiaro
    surfaceContainerLowest = Color(0xFF0E0E13),
    surfaceContainerLow = Color(0xFF1B1B21),
    surfaceContainer = Color(0xFF1F1F25),
    surfaceContainerHigh = Color(0xFF2A292F),
    surfaceContainerHighest = Color(0xFF35343A)
)

// Quanto sono arrotondati gli angoli: "medium" è la misura dei riquadri
private val Forme = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp)
)

// Applica colori, angoli e caratteri a tutta l'app. I colori sono uguali su tutti
// i telefoni: non dipendono dallo sfondo scelto dall'utente
@Composable
fun DietPalMicheleTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) ColoriScuri else ColoriChiari,
        shapes = Forme,
        typography = Typography,
        content = content
    )
}
