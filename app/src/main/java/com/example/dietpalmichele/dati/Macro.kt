/*
   COSA FA QUESTO FILE
   Calcola quanti grammi di proteine, carboidrati e grassi (i "macronutrienti")
   servono al giorno. Il Diario li usa per le barre verdi.

   ESEMPIO: una persona di 70 kg con attività moderata ha 1,4 x 70 = 98 g di proteine.
   Le parole di Kotlin sono spiegate all'inizio di MainActivity.kt.
*/
package com.example.dietpalmichele.dati

import kotlin.math.max

// Fonti dei valori (da citare anche nel documento di progetto):
// - LARN, SINU (tabelle riassuntive): proteine 0,9 g/kg dai 18 ai 64 anni, 1,1 g/kg dai 65;
//   grassi 20-35% delle calorie (di norma entro il 30%); carboidrati 45-60%
// - ISSN, Jäger et al. 2017: 1,4-2,0 g/kg di proteine per chi si allena
// Il valore 1,2 per l'attività leggera è una nostra scelta intermedia.

// Grammi di proteine per ogni kg di peso, in base ad attività ed età
private fun proteineGrPerKg(attivita: String, eta: Int): Double {
    val base = when (attivita) {
        "sedentaria" -> 0.9
        "leggera" -> 1.2
        "moderata" -> 1.4
        else -> 1.7
    }
    // coerceAtLeast(1.1) vuol dire "almeno 1,1": vale solo dai 65 anni in su
    return if (eta >= 65) base.coerceAtLeast(1.1) else base
}

// La parte di calorie che viene dai grassi: 0.30 = 30%.
// "const val" è un valore fisso, che non cambia mai mentre l'app funziona.
private const val QUOTA_GRASSI = 0.30

// Il risultato del calcolo: i tre obiettivi, in grammi al giorno.
data class ObiettivoMacro(
    val proteineG: Double,
    val carboidratiG: Double,
    val grassiG: Double
)

// Fa il calcolo a partire dal profilo "p".
fun obiettivoMacro(p: ProfiloUtente): ObiettivoMacro {
    val kcal = fabbisognoGiornaliero(p)
    val proteine = proteineGrPerKg(p.attivita, p.eta) * p.pesoKg
    val grassi = QUOTA_GRASSI * kcal / 9.0
    // Un grammo di proteine o carboidrati dà 4 kcal, un grammo di grassi ne dà 9.
    // I carboidrati sono le calorie che restano; max(0.0, ...) evita un numero negativo
    val carboidrati = max(0.0, (kcal - 4.0 * proteine - 9.0 * grassi) / 4.0)
    return ObiettivoMacro(proteine, carboidrati, grassi)
}