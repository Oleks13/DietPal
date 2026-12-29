/*
   COSA FA QUESTO FILE
   Sceglie il carattere dei testi (Manrope) e quanto sono spessi.
   Il file del carattere è res/font/manrope.ttf, la sua licenza è in assets/licenze.

   I NOMI DEI TESTI, dal più grande al più piccolo
      display    i numeri molto grandi (es. le calorie rimaste)
      headline   i titoli delle schermate
      title      i titoli dei riquadri
      body       i testi normali
      label      i testi di pulsanti ed etichette
*/
package com.example.dietpalmichele.ui.theme

import android.os.Build
import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.example.dietpalmichele.R

// Il file contiene tutti gli spessori, dal sottile al molto marcato: qui si sceglie quale usare
@OptIn(ExperimentalTextApi::class)
private fun manrope(peso: FontWeight) = Font(
    resId = R.font.manrope,
    weight = peso,
    variationSettings = FontVariation.Settings(FontVariation.weight(peso.weight))
)

// Android 7 non sa scegliere lo spessore e mostrerebbe lettere sottilissime:
// su quei telefoni resta il carattere del telefono
private val Manrope: FontFamily = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
    FontFamily(
        manrope(FontWeight.Normal),
        manrope(FontWeight.Medium),
        manrope(FontWeight.SemiBold),
        manrope(FontWeight.Bold)
    )
} else {
    FontFamily.Default
}

// Le misure già pronte di Material 3, lo stile grafico di Google
private val Base = Typography()

// Prende un testo già pronto e gli mette il carattere Manrope
private fun TextStyle.conManrope(peso: FontWeight? = fontWeight): TextStyle =
    copy(fontFamily = Manrope, fontWeight = peso)

// Le misure restano quelle di partenza: cambiano il carattere e lo spessore dei titoli
val Typography = Typography(
    displayLarge = Base.displayLarge.conManrope(),
    displayMedium = Base.displayMedium.conManrope(),
    displaySmall = Base.displaySmall.conManrope(FontWeight.Bold),
    headlineLarge = Base.headlineLarge.conManrope(FontWeight.Bold),
    headlineMedium = Base.headlineMedium.conManrope(FontWeight.Bold),
    headlineSmall = Base.headlineSmall.conManrope(FontWeight.Bold),
    titleLarge = Base.titleLarge.conManrope(FontWeight.Bold),
    titleMedium = Base.titleMedium.conManrope(FontWeight.SemiBold),
    titleSmall = Base.titleSmall.conManrope(FontWeight.SemiBold),
    bodyLarge = Base.bodyLarge.conManrope(),
    bodyMedium = Base.bodyMedium.conManrope(),
    bodySmall = Base.bodySmall.conManrope(),
    labelLarge = Base.labelLarge.conManrope(FontWeight.SemiBold),
    labelMedium = Base.labelMedium.conManrope(),
    labelSmall = Base.labelSmall.conManrope()
)
