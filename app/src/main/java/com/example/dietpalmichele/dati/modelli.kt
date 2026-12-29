/*
   COSA FA QUESTO FILE
   Descrive la "forma" dei dati che l'app e il server si scambiano.
   Qui non succede niente: sono solo moduli vuoti, che altri file riempiono.

   COME LEGGERLO
   "data class" è come una scheda da compilare: un nome e un elenco di caselle.
      val nome: String    una casella "nome" che contiene un testo
      String              testo
      Double              numero con la virgola
      Int                 numero intero
      Boolean             vero (true) o falso (false)
      List<Voce>          un elenco di schede "Voce"
      Double?             il punto interrogativo vuol dire "può mancare" (null = vuoto)
      = null              il valore usato se nessuno riempie la casella

   ATTENZIONE: i nomi delle caselle (es. sodio_mg) devono essere uguali a quelli
   usati dal server. Se se ne cambia uno, quel dato non arriva più.
   Le altre parole di Kotlin sono spiegate all'inizio di MainActivity.kt.
*/
package com.example.dietpalmichele.dati

// I 7 valori nutrizionali di un alimento, di solito riferiti a 100 grammi.
// Ognuno può mancare (null), perché non tutte le fonti li riportano tutti.
data class Valori(
    val kcal: Double?,
    val proteine: Double?,
    val carboidrati: Double?,
    val grassi: Double?,
    val fibre: Double?,
    val zuccheri: Double?,
    val sodio_mg: Double?
)

// Un alimento della banca dati del server.
// "fonte" e "codice" dicono da dove arriva (USDA o CREA): si salvano ma non si mostrano.
// "somiglianza" dice quanto il nome trovato assomiglia a quello cercato.
// "per_100g" contiene i valori nutrizionali di 100 grammi.
data class VoceBancaDati(
    val fonte: String,
    val codice: String,
    val nome: String,
    val nome_en: String?,
    val categoria: String?,
    val somiglianza: Double,
    val per_100g: Valori
)

// Un alimento che l'AI ha riconosciuto nella foto.
// "confidenza" è quanto l'AI si sente sicura, da 0 a 1 (0.9 = 90%).
// "alimento" è la voce principale della banca dati, "alternative" sono al massimo altre 2.
data class Voce(
    val nome: String,
    val nome_en: String,
    val grammi: Double,
    val confidenza: Double?,
    val alimento: VoceBancaDati,
    val alternative: List<VoceBancaDati>
)

// Tutto quello che il server risponde dopo una foto: il nome del piatto,
// gli alimenti riconosciuti e gli eventuali avvisi da mostrare.
data class RisultatoRiconoscimento(
    val piatto: String,
    val alimenti: List<Voce>,
    val avvisi: List<String> = emptyList()
)

// La risposta alla ricerca a mano: "q" è la parola cercata, "risultati" gli alimenti trovati.
data class RisultatoRicerca(
    val q: String,
    val risultati: List<VoceBancaDati>
)

// ---------- Da qui in giù: i dati della chat ----------
// Le informazioni sull'utente mandate alla chat. Ogni casella può mancare.
// Età, sesso, peso e altezza ci sono, ma l'app li lascia vuoti per privacy: vedi ChatDati.kt.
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

// Un alimento del diario come lo riceve la chat.
// I valori sono già calcolati sulla porzione mangiata, non su 100 grammi.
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

// Un pasto: il giorno, l'ora, il tipo (es. "pranzo") e gli alimenti mangiati.
data class PastoChat(
    val data: String,
    val ora: String,
    val tipo: String,
    val voci: List<VoceChat>
)

// Quello che l'app manda per aprire la chat.
// "saluto" vale true se vogliamo che l'AI scriva subito un primo messaggio.
data class AperturaChatRichiesta(
    val profilo: ProfiloChat?,
    val diario: List<PastoChat>,
    val saluto: Boolean
)

// Quello che il server risponde: "id_chat" è il codice di questa conversazione e va
// ripetuto a ogni domanda. Il server manda anche altri dati, che qui non usiamo.
data class AperturaChatRisposta(
    val id_chat: String,
    val messaggio_iniziale: String? = null
)

// Una domanda scritta dall'utente nella chat.
data class DomandaChat(val testo: String)