/*
   COSA FA QUESTO FILE
   Prepara i dati da mandare alla chat: obiettivo, allergie, preferenze e
   diario degli ultimi 7 giorni.

   PRIVACY: età, sesso, peso e altezza NON vengono mandati. Al loro posto mandiamo
   solo il risultato del calcolo, cioè calorie e macronutrienti consigliati.

   La schermata della chat è in schermate/AiChatScreen.kt.
   Le parole di Kotlin sono spiegate all'inizio di MainActivity.kt.
*/
package com.example.dietpalmichele.dati

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

// Arrotonda a un numero dopo la virgola: 12.3456 diventa 12.3
private fun uno(x: Double): Double = Math.round(x * 10.0) / 10.0

// Trasforma l'obiettivo del profilo in una frase che l'AI capisce meglio
private fun obiettivoPerChat(obiettivo: String): String = when (obiettivo) {
    "ridurre" -> "ridurre leggermente il peso"
    "aumentare" -> "aumentare leggermente il peso"
    else -> "mantenere il peso"
}

// Trasforma il testo "latte, arachidi" in un elenco: [latte] [arachidi].
// Passaggi: divide il testo a ogni virgola, toglie gli spazi in più,
// scarta le voci vuote e ne tiene al massimo 20, da 60 lettere ciascuna
private fun elenco(testo: String): List<String> =
    testo.split(",", ";", "\n")
        .map { it.trim().take(60) }
        .filter { it.isNotEmpty() }
        .take(20)

// Prepara la parte sul profilo. "note" è una frase con i grammi consigliati:
// dentro un testo, ${...} viene sostituito dal suo valore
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

// Trasforma l'elenco degli alimenti in un elenco di pasti.
// groupBy mette insieme gli alimenti dello stesso giorno e dello stesso pasto.
// Gli spuntini in ore diverse (es. alle 10 e alle 17) restano separati, ognuno con la sua ora.
fun diarioPerChat(voci: List<VoceDiario>): List<PastoChat> =
    voci.groupBy { Triple(it.data, it.tipoPasto, if (it.tipoPasto == "spuntino") it.ora.take(2) else "") }
        .map { (chiave, gruppo) ->
            // L'ora del pasto è quella del primo alimento. Le ore dopo mezzanotte contano come
            // le ultime della giornata: per questo davanti viene aggiunto "24"
            val ora = gruppo.map { it.ora }
                .minBy { if (cenaDopoMezzanotte(chiave.second, it)) "24$it" else it }
            PastoChat(
                data = chiave.first,
                ora = ora,
                // lo diciamo chiaramente, altrimenti all'AI sembrerebbe un pasto prima della colazione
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

// Legge profilo e diario degli ultimi 7 giorni (oggi e i 6 precedenti).
// Restituisce due cose insieme (Pair): il profilo, che può mancare, e l'elenco dei pasti
suspend fun caricaDatiChat(context: Context): Pair<ProfiloChat?, List<PastoChat>> {
    val dao = DietPalDatabase.ottieni(context).diarioDao()
    val giorno = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -6) }
    val da = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(giorno.time)
    val profilo = leggiProfilo(context)?.let { profiloPerChat(it) }
    return profilo to diarioPerChat(dao.vociDa(da))
}

