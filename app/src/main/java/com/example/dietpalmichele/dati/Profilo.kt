/*
   COSA FA QUESTO FILE
   Salva e rilegge il profilo dell'utente e calcola quante calorie gli servono al giorno.
   Il profilo resta nel telefono, in un piccolo archivio chiamato SharedPreferences:
   funziona come un elenco di etichette ("eta", "peso"...) con accanto un valore.

   La schermata del profilo è in schermate/ProfiloScreen.kt: qui ci sono solo i calcoli.
   Le parole di Kotlin sono spiegate all'inizio di MainActivity.kt.
*/
package com.example.dietpalmichele.dati

import android.content.Context
import com.google.firebase.auth.FirebaseAuth

// La scheda con i dati dell'utente.
data class ProfiloUtente(
    val eta: Int,
    val sesso: String,       // "M" oppure "F"
    val pesoKg: Double,
    val altezzaCm: Double,
    val attivita: String,    // sedentaria, leggera, moderata, intensa
    val obiettivo: String,   // mantenere, ridurre, aumentare
    val allergie: String = "",
    val preferenze: String = ""
)

// Le calorie che il corpo consuma stando fermo tutto il giorno.
// È una formula che usa peso, altezza, età e sesso ("s" è la parte che cambia col sesso).
fun metabolismoBasale(p: ProfiloUtente): Double {
    val s = if (p.sesso == "M") 5.0 else -161.0
    return 10.0 * p.pesoKg + 6.25 * p.altezzaCm - 5.0 * p.eta + s
}

// Più ci si muove, più calorie servono: questo numero moltiplica il metabolismo basale.
// "else" è il caso che resta, cioè l'attività "intensa".
fun fattoreAttivita(attivita: String): Double = when (attivita) {
    "sedentaria" -> 1.2
    "leggera" -> 1.375
    "moderata" -> 1.55
    else -> 1.725
}

// Le calorie consigliate al giorno: metabolismo basale x attività,
// poi il 10% in meno o in più a seconda dell'obiettivo.
fun fabbisognoGiornaliero(p: ProfiloUtente): Double {
    val mantenimento = metabolismoBasale(p) * fattoreAttivita(p.attivita)
    val corretto = when (p.obiettivo) {
        "ridurre" -> mantenimento * 0.90
        "aumentare" -> mantenimento * 1.10
        else -> mantenimento
    }
    // maxOf prende il numero più grande: il risultato non scende mai sotto
    // il metabolismo basale, per evitare obiettivi troppo bassi
    return maxOf(corretto, metabolismoBasale(p))
}

// Ogni utente ha il suo profilo: il nome del file contiene il suo codice.
// "?:" vuol dire "se manca, usa questo": senza utente il nome è "anonimo".
private fun nomeFile(): String =
    "profilo_" + (FirebaseAuth.getInstance().currentUser?.uid ?: "anonimo")

// Scrive il profilo nel telefono, un'etichetta alla volta. apply() conferma il salvataggio.
fun salvaProfilo(context: Context, p: ProfiloUtente) {
    context.getSharedPreferences(nomeFile(), Context.MODE_PRIVATE).edit()
        .putInt("eta", p.eta)
        .putString("sesso", p.sesso)
        .putFloat("peso", p.pesoKg.toFloat())
        .putFloat("altezza", p.altezzaCm.toFloat())
        .putString("attivita", p.attivita)
        .putString("obiettivo", p.obiettivo)
        .putString("allergie", p.allergie)
        .putString("preferenze", p.preferenze)
        .apply()
}

// Rilegge il profilo. Restituisce null (niente) se l'utente non l'ha mai compilato.
fun leggiProfilo(context: Context): ProfiloUtente? {
    val pref = context.getSharedPreferences(nomeFile(), Context.MODE_PRIVATE)
    if (!pref.contains("eta")) return null
    return ProfiloUtente(
        eta = pref.getInt("eta", 0),
        sesso = pref.getString("sesso", "M") ?: "M",
        pesoKg = pref.getFloat("peso", 0f).toDouble(),
        altezzaCm = pref.getFloat("altezza", 0f).toDouble(),
        attivita = pref.getString("attivita", "moderata") ?: "moderata",
        obiettivo = pref.getString("obiettivo", "mantenere") ?: "mantenere",
        allergie = pref.getString("allergie", "") ?: "",
        preferenze = pref.getString("preferenze", "") ?: ""
    )
}

