// I dati scambiati con il server: i nomi delle caselle devono essere uguali ai suoi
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

// ----- Chat AI -----
// Il profilo mandato alla chat
data class ProfiloChat(
    val eta: Int? = null,
    val sesso: String? = null,
    val peso_kg: Double? = null,
    val altezza_cm: Double? = null,
    val attivita: String? = null,
    val obiettivo: String? = null,
    val obiettivo_kcal: Double? = null,
    val allergie: List<String> = emptyList(),
    val preferenze: List<String> = emptyList(),
    val note: String? = null
)

// Un alimento del diario, con i valori della porzione
data class VoceChat(
    val nome: String,
    val grammi: Double,
    val kcal: Double? = null,
    val proteine: Double? = null,
    val carboidrati: Double? = null,
    val grassi: Double? = null,
    val fibre: Double? = null,
    val zuccheri: Double? = null,
    val sodio_mg: Double? = null
)

// Un pasto del diario
data class PastoChat(
    val data: String,
    val ora: String,
    val tipo: String,
    val voci: List<VoceChat>
)

// Ciò che l'app manda per aprire la chat
data class AperturaChatRichiesta(
    val profilo: ProfiloChat?,
    val diario: List<PastoChat>,
    val saluto: Boolean
)

// Ciò che il server risponde all'apertura (gli altri campi, come il riepilogo, li ignoriamo)
data class AperturaChatRisposta(
    val id_chat: String,
    val messaggio_iniziale: String? = null
)

// Una domanda dell'utente
data class DomandaChat(val testo: String)