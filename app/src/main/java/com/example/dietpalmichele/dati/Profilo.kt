package com.example.dietpalmichele.dati

import android.content.Context
import com.google.firebase.auth.FirebaseAuth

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

fun metabolismoBasale(p: ProfiloUtente): Double {
    val s = if (p.sesso == "M") 5.0 else -161.0
    return 10.0 * p.pesoKg + 6.25 * p.altezzaCm - 5.0 * p.eta + s
}

fun fattoreAttivita(attivita: String): Double = when (attivita) {
    "sedentaria" -> 1.2
    "leggera" -> 1.375
    "moderata" -> 1.55
    else -> 1.725
}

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

private fun nomeFile(): String =
    "profilo_" + (FirebaseAuth.getInstance().currentUser?.uid ?: "anonimo")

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

