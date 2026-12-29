/*
   COSA FA QUESTO FILE
   Contiene la tavolozza dei colori. Dove si usa ogni colore è deciso in Theme.kt.

   COME SI LEGGE UN COLORE
   Color(0xFF4B3FBF): dopo "0xFF" ci sono sei cifre, a coppie:
   quanto rosso (4B), quanto verde (3F), quanto blu (BF).
   Android Studio mostra un quadratino del colore accanto alla riga.
*/
package com.example.dietpalmichele.ui.theme

import androidx.compose.ui.graphics.Color

// I colori di DietPal sono tonalità dell'indaco (un blu-viola) dell'icona.
// "Chiaro" e "Scuro" indicano la modalità del telefono in cui si usano.

// Indaco: pulsanti e parti principali
val IndacoChiaro = Color(0xFF4B3FBF)
val IndacoSfondoChiaro = Color(0xFFE4DFFF)
val IndacoTestoChiaro = Color(0xFF150067)
val IndacoScuro = Color(0xFFC5BFFF)
val IndacoSfondoScuro = Color(0xFF3A2DA8)
val IndacoTestoScuro = Color(0xFF22128A)

// Lavanda, un indaco più tenue: riquadri informativi, voce scelta nel menu, giorni con pasti
val LavandaChiaro = Color(0xFF5C5891)
val LavandaSfondoChiaro = Color(0xFFE6E3F9)
val LavandaTestoChiaro = Color(0xFF191546)
val LavandaScuro = Color(0xFFC7C3EA)
val LavandaSfondoScuro = Color(0xFF454170)
val LavandaTestoScuro = Color(0xFF2F2B57)

// Verde: solo per le barre delle calorie e dei macronutrienti
val VerdeChiaro = Color(0xFF1B7A43)
val VerdeSfondoChiaro = Color(0xFFCDEFD8)
val VerdeTestoChiaro = Color(0xFF00210F)
val VerdeScuro = Color(0xFF8FD8A8)
val VerdeSfondoScuro = Color(0xFF00522B)
val VerdeTestoScuro = Color(0xFF00391C)
