// Il calcolo dei grammi di proteine, carboidrati e grassi consigliati al giorno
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
    // dai 65 anni non meno di 1,1
    return if (eta >= 65) base.coerceAtLeast(1.1) else base
}

// Quota delle calorie che va ai grassi
private const val QUOTA_GRASSI = 0.30

// I grammi consigliati al giorno
data class ObiettivoMacro(
    val proteineG: Double,
    val carboidratiG: Double,
    val grassiG: Double
)

// Calcola i grammi consigliati a partire dal profilo
fun obiettivoMacro(p: ProfiloUtente): ObiettivoMacro {
    val kcal = fabbisognoGiornaliero(p)
    val proteine = proteineGrPerKg(p.attivita, p.eta) * p.pesoKg
    val grassi = QUOTA_GRASSI * kcal / 9.0
    // i carboidrati sono le calorie che restano (1 g di proteine o carboidrati = 4 kcal, 1 g di grassi = 9 kcal)
    val carboidrati = max(0.0, (kcal - 4.0 * proteine - 9.0 * grassi) / 4.0)
    return ObiettivoMacro(proteine, carboidrati, grassi)
}