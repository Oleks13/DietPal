package com.example.dietpalmichele.dati

// Una voce del database alimentare (USDA oppure CREA), con i valori per 100 g
data class VoceDatabase(
    val id: String,
    val nome: String,
    val fonte: String,
    val kcalPer100g: Double,
    val proteinePer100g: Double,
    val carboidratiPer100g: Double,
    val grassiPer100g: Double
)

// Una delle 3 opzioni di piatto proposte dall'AI, con la voce del database associata
data class OpzionePiatto(
    val nome: String,
    val confidenza: Double,
    val voceDatabase: VoceDatabase
)

// La risposta del server per una foto
data class RisultatoRiconoscimento(
    val opzioni: List<OpzionePiatto>,
    val grammiStimati: Double,
    val daConfermare: Boolean
)

