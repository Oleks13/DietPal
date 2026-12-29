// Il profilo dell'utente e il calcolo delle calorie giornaliere
package com.example.dietpalmichele.dati

import android.content.Context
import com.google.firebase.auth.FirebaseAuth

// I dati dell'utente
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

// Le calorie che il corpo consuma a riposo in un giorno
fun metabolismoBasale(p: ProfiloUtente): Double {
    val s = if (p.sesso == "M") 5.0 else -161.0
    return 10.0 * p.pesoKg + 6.25 * p.altezzaCm - 5.0 * p.eta + s
}

// Quanto aumentare le calorie in base all'attività fisica
fun fattoreAttivita(attivita: String): Double = when (attivita) {
    "sedentaria" -> 1.2
    "leggera" -> 1.375
    "moderata" -> 1.55
    else -> 1.725
}

// Le calorie consigliate al giorno, in base ad attività e obiettivo
fun fabbisognoGiornaliero(p: ProfiloUtente): Double {
    val mantenimento = metabolismoBasale(p) * fattoreAttivita(p.attivita)
    val corretto = when (p.obiettivo) {
        "ridurre" -> mantenimento * 0.90
        "aumentare" -> mantenimento * 1.10
        else -> mantenimento
    }
    // mai sotto il metabolismo basale: niente obiettivi estremi
    return maxOf(corretto, metabolismoBasale(p))
}

// Il nome dell'archivio: uno diverso per ogni utente
private fun nomeFile(): String =
    "profilo_" + (FirebaseAuth.getInstance().currentUser?.uid ?: "anonimo")

// Salva il profilo nel telefono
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

// Legge il profilo salvato (null se non è mai stato compilato)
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

