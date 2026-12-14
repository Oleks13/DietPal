package com.example.dietpalmichele.dati

import kotlin.math.max

// ATTENZIONE: valori SEGNAPOSTO, da sostituire con quelli di una fonte
// (per esempio le tabelle LARN) e da citare nel documento di progetto.

// Grammi di proteine per ogni kg di peso, in base ad attività e obiettivo
private fun proteineGrPerKg(attivita: String, obiettivo: String): Double {
    val base = when (attivita) {
        "sedentaria" -> 1.0
        "leggera" -> 1.2
        "moderata" -> 1.4
        else -> 1.7
    }
    val extra = when (obiettivo) {
        "ridurre" -> 0.2
        "aumentare" -> 0.1
        else -> 0.0
    }
    return (base + extra).coerceAtMost(2.0)   // tetto: niente obiettivi estremi
}

// Quota delle calorie che va ai grassi
private const val QUOTA_GRASSI = 0.27

data class ObiettivoMacro(
    val proteineG: Double,
    val carboidratiG: Double,
    val grassiG: Double
)

fun obiettivoMacro(p: ProfiloUtente): ObiettivoMacro {
    val kcal = fabbisognoGiornaliero(p)
    val proteine = proteineGrPerKg(p.attivita, p.obiettivo) * p.pesoKg
    val grassi = QUOTA_GRASSI * kcal / 9.0
    // i carboidrati sono le calorie che restano (1 g di proteine o carboidrati = 4 kcal, 1 g di grassi = 9 kcal)
    val carboidrati = max(0.0, (kcal - 4.0 * proteine - 9.0 * grassi) / 4.0)
    return ObiettivoMacro(proteine, carboidrati, grassi)
}

