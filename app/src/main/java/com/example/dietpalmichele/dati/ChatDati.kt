package com.example.dietpalmichele.dati

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

// Arrotonda a un decimale, per non mandare numeri lunghissimi
private fun uno(x: Double): Double = Math.round(x * 10.0) / 10.0

// Il nostro obiettivo (mantenere/ridurre/aumentare) scritto come frase per l'AI
private fun obiettivoPerChat(obiettivo: String): String = when (obiettivo) {
    "ridurre" -> "ridurre leggermente il peso"
    "aumentare" -> "aumentare leggermente il peso"
    else -> "mantenere il peso"
}

// "latte, arachidi" diventa un elenco: massimo 20 voci da 60 lettere
private fun elenco(testo: String): List<String> =
    testo.split(",", ";", "\n")
        .map { it.trim().take(60) }
        .filter { it.isNotEmpty() }
        .take(20)
fun profiloPerChat(p: ProfiloUtente): ProfiloChat {
    val m = obiettivoMacro(p)
    return ProfiloChat(
        obiettivo = obiettivoPerChat(p.obiettivo),
        obiettivo_kcal = Math.round(fabbisognoGiornaliero(p)).toDouble(),
        allergie = elenco(p.allergie),
        preferenze = elenco(p.preferenze),
        note = "Obiettivo giornaliero indicativo: " +
                "proteine ${Math.round(m.proteineG)} g, " +
                "carboidrati ${Math.round(m.carboidratiG)} g, " +
                "grassi ${Math.round(m.grassiG)} g."
    )
}

// Raggruppa le voci per giorno e tipo di pasto, come si aspetta il server
fun diarioPerChat(voci: List<VoceDiario>): List<PastoChat> =
    voci.groupBy { it.data to it.tipoPasto }
        .map { (chiave, gruppo) ->
            PastoChat(
                data = chiave.first,
                ora = gruppo.first().ora,
                tipo = chiave.second,
                voci = gruppo.map {
                    VoceChat(
                        nome = it.nome,
                        grammi = uno(it.grammi),
                        kcal = uno(it.kcal),
                        proteine = uno(it.proteine),
                        carboidrati = uno(it.carboidrati),
                        grassi = uno(it.grassi),
                        fibre = uno(it.fibre),
                        zuccheri = uno(it.zuccheri),
                        sodio_mg = uno(it.sodioMg)
                    )
                }
            )
        }
        .sortedWith(compareBy({ it.data }, { it.ora }))

// Legge profilo e diario degli ultimi 7 giorni (oggi + i 6 precedenti)
suspend fun caricaDatiChat(context: Context): Pair<ProfiloChat?, List<PastoChat>> {
    val dao = DietPalDatabase.ottieni(context).diarioDao()
    val giorno = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -6) }
    val da = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(giorno.time)
    val profilo = leggiProfilo(context)?.let { profiloPerChat(it) }
    return profilo to diarioPerChat(dao.vociDa(da))
}

