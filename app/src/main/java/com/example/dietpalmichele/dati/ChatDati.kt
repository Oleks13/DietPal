// Prepara i dati da mandare alla chat. Età, sesso, peso e altezza non vengono mandati
package com.example.dietpalmichele.dati

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

// Arrotonda a un decimale
private fun uno(x: Double): Double = Math.round(x * 10.0) / 10.0

// L'obiettivo del profilo scritto come frase per l'AI
private fun obiettivoPerChat(obiettivo: String): String = when (obiettivo) {
    "ridurre" -> "ridurre leggermente il peso"
    "aumentare" -> "aumentare leggermente il peso"
    else -> "mantenere il peso"
}

// Divide un testo come "latte, arachidi" in un elenco (massimo 20 voci da 60 lettere)
private fun elenco(testo: String): List<String> =
    testo.split(",", ";", "\n")
        .map { it.trim().take(60) }
        .filter { it.isNotEmpty() }
        .take(20)
// Il profilo da mandare: obiettivo, calorie e macro consigliati, allergie e preferenze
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

// Raggruppa gli alimenti in pasti.
// Gli spuntini in ore diverse restano separati
fun diarioPerChat(voci: List<VoceDiario>): List<PastoChat> =
    voci.groupBy { Triple(it.data, it.tipoPasto, if (it.tipoPasto == "spuntino") it.ora.take(2) else "") }
        .map { (chiave, gruppo) ->
            // l'orario del pasto è il primo; le ore dopo mezzanotte vengono dopo le 23
            val ora = gruppo.map { it.ora }
                .minBy { if (cenaDopoMezzanotte(chiave.second, it)) "24$it" else it }
            PastoChat(
                data = chiave.first,
                ora = ora,
                // lo scrivo nel tipo, altrimenti sembrerebbe un pasto fatto prima della colazione
                tipo = if (cenaDopoMezzanotte(chiave.second, ora)) "cena (dopo mezzanotte)" else chiave.second,
                voci = gruppo.map {
                    VoceChat(
                        nome = it.nome.take(120),   // il server rifiuta i nomi più lunghi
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

// Legge profilo e diario degli ultimi 7 giorni
suspend fun caricaDatiChat(context: Context): Pair<ProfiloChat?, List<PastoChat>> {
    val dao = DietPalDatabase.ottieni(context).diarioDao()
    val giorno = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -6) }
    val da = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(giorno.time)
    val profilo = leggiProfilo(context)?.let { profiloPerChat(it) }
    return profilo to diarioPerChat(dao.vociDa(da))
}

