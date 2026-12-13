package com.example.dietpalmichele.dati

// I 7 valori nutrizionali. Ognuno può essere null (la fonte non lo riporta)
data class Valori(
    val kcal: Double?,
    val proteine: Double?,
    val carboidrati: Double?,
    val grassi: Double?,
    val fibre: Double?,
    val zuccheri: Double?,
    val sodio_mg: Double?
)

// Una voce del database alimentare (USDA oppure CREA)
data class VoceBancaDati(
    val fonte: String,
    val codice: String,
    val nome: String,
    val nome_en: String?,
    val categoria: String?,
    val somiglianza: Double,
    val per_100g: Valori
)

// Un alimento riconosciuto nel piatto: voce principale + fino a 2 alternative
data class Voce(
    val nome: String,
    val nome_en: String,
    val grammi: Double,
    val confidenza: Double?,
    val alimento: VoceBancaDati,
    val alternative: List<VoceBancaDati>
)

// La risposta del server per una foto
data class RisultatoRiconoscimento(
    val piatto: String,
    val alimenti: List<Voce>,
    val avvisi: List<String> = emptyList()
)

// La risposta del server alla ricerca manuale di un alimento
data class RisultatoRicerca(
    val q: String,
    val risultati: List<VoceBancaDati>
)