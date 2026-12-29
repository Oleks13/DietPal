/*
   COSA FA QUESTO FILE
   È l'unico punto in cui l'app parla con il server di Sascia, attraverso internet.
   Fa quattro cose: manda la foto, cerca un alimento, apre la chat, manda le domande.

   COME FUNZIONA UNA CHIAMATA
      1. l'app manda una richiesta a un indirizzo
      2. il server risponde con dei dati, oppure con un codice di errore
      3. questo file trasforma il risultato in "Ok" oppure in "Errore" con una frase semplice

   PAROLE NUOVE
      Retrofit, OkHttp   librerie (codice già pronto) che fanno le chiamate via internet
      @GET, @POST...     il tipo di richiesta: GET chiede, POST manda, DELETE cancella
      try / catch        "prova a fare questo; se va storto, fai quest'altro"
      Log.e(...)         scrive l'errore nel registro di Android Studio, l'utente non lo vede
      codice 404, 503... il numero con cui un server dice che cosa non ha funzionato

   L'indirizzo e la chiave del server non sono scritti qui: stanno in local.properties,
   un file che non va mai condiviso.
   Le altre parole di Kotlin sono spiegate all'inizio di MainActivity.kt.
*/
package com.example.dietpalmichele.dati

import android.util.Log
import com.example.dietpalmichele.BuildConfig
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming
import java.io.IOException
import java.util.concurrent.TimeUnit

// L'elenco delle chiamate possibili. Qui si scrive solo l'indirizzo e che cosa si manda:
// il codice che le esegue lo crea Retrofit.
interface ServerApi {
    // Manda la foto e riceve gli alimenti riconosciuti
    @Multipart
    @POST("analizza")
    suspend fun analizza(@Part foto: MultipartBody.Part): RisultatoRiconoscimento

    // Cerca un alimento per nome: "q" è il testo, "n" quanti risultati vogliamo
    @GET("alimenti/cerca")
    suspend fun cerca(@Query("q") q: String, @Query("n") n: Int): RisultatoRicerca

    // Apre una nuova conversazione
    @POST("chat")
    suspend fun apriChat(@Body richiesta: AperturaChatRichiesta): AperturaChatRisposta

    // Manda una domanda. La risposta arriva un pezzo alla volta, mentre l'AI la scrive
    @Streaming
    @POST("chat/{id}/messaggi")
    suspend fun domanda(
        @Path("id") id: String,
        @Query("stream") stream: Int,
        @Body corpo: DomandaChat
    ): ResponseBody

    // Chiude la conversazione
    @DELETE("chat/{id}")
    suspend fun chiudiChat(@Path("id") id: String): ResponseBody
}

// Com'è andata l'analisi di una foto. "sealed class" vuol dire che i casi possibili
// sono solo quelli elencati: o Ok con il risultato, o Errore con una frase per l'utente
sealed class EsitoAnalisi {
    data class Ok(val risultato: RisultatoRiconoscimento) : EsitoAnalisi()
    data class Errore(val messaggio: String) : EsitoAnalisi()
}

// Com'è andata la ricerca a mano di un alimento
sealed class EsitoRicerca {
    data class Ok(val risultati: List<VoceBancaDati>) : EsitoRicerca()
    data class Errore(val messaggio: String) : EsitoRicerca()
}

// Com'è andata l'apertura della chat
sealed class EsitoApertura {
    data class Ok(val idChat: String, val messaggioIniziale: String?) : EsitoApertura()
    data class Errore(val messaggio: String) : EsitoApertura()
}

// Che cosa può arrivare mentre il server scrive la risposta della chat:
// un pezzo di testo, la fine, un errore, oppure "chat scaduta"
// (il server chiude le chat lasciate ferme troppo a lungo)
sealed class EventoChat {
    data class Testo(val pezzo: String) : EventoChat()
    object Fine : EventoChat()
    data class Errore(val messaggio: String) : EventoChat()
    object Scaduta : EventoChat()   // la chat è stata chiusa dal server per inattività
}

// "object" vuol dire che ne esiste uno solo in tutta l'app.
// Le altre schermate lo usano scrivendo, per esempio, Server.analizzaFoto(...)
object Server {
    // l'etichetta con cui trovare i nostri messaggi nel registro di Android Studio
    private const val TAG = "DietPalServer"

    // Le regole delle chiamate: quanti secondi aspettare al massimo per collegarsi (15),
    // per mandare i dati (60) e per ricevere la risposta (150: l'AI può essere lenta).
    // A ogni chiamata viene aggiunta la chiave, che dice al server che siamo noi
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .readTimeout(150, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val richiesta = chain.request().newBuilder()
                .header("X-API-Key", BuildConfig.SERVER_KEY)
                .header("ngrok-skip-browser-warning", "1")
                .build()
            chain.proceed(richiesta)
        }
        .build()

    // Mette insieme indirizzo, regole e lettura delle risposte.
    // "by lazy" vuol dire che viene preparato solo la prima volta che serve
    private val api: ServerApi by lazy {
        Retrofit.Builder()
            .baseUrl(BuildConfig.SERVER_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ServerApi::class.java)
    }

    // Serve per le azioni di cui non aspettiamo la risposta (chiudere la chat):
    // continuano anche se l'utente cambia schermata
    private val scopeInterno = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Trasforma il codice di errore del server in una frase semplice per l'utente
    private fun messaggioUtente(codice: Int): String = when (codice) {
        400, 415 -> "Non sono riuscito a usare la foto: riprova a scattare."
        413 -> "La richiesta è troppo grande: riprova."
        422 -> "Scrivi almeno 2 lettere per cercare."
        429 -> "Troppe richieste: aspetta un momento e riprova."
        502, 503 -> "Il servizio è occupato: riprova tra poco."
        // 401 (chiave errata) e 404 (server spento o indirizzo cambiato) sono problemi
        // nostri: all'utente diciamo solo che il servizio non è disponibile
        401, 404 -> "Servizio momentaneamente non disponibile. Riprova più tardi."
        else -> "Qualcosa è andato storto. Riprova più tardi."
    }

    // Le altre frasi di errore, usate in più punti
    private const val MSG_RETE = "Connessione assente o servizio non raggiungibile. Controlla internet e riprova."
    private const val MSG_RISPOSTA = "Qualcosa è andato storto. Riprova più tardi."
    private const val MSG_INTERROTTA = "Risposta interrotta, riprova."

    // Manda la foto e restituisce com'è andata.
    // I "catch" sono i possibili problemi, dal più preciso al più generico:
    //    CancellationException   l'operazione è stata annullata: non è un errore da mostrare
    //    HttpException           il server ha risposto con un codice di errore
    //    IOException             internet assente o server non raggiungibile
    //    Exception               qualsiasi altro problema
    // Le funzioni qui sotto seguono tutte lo stesso schema
    suspend fun analizzaFoto(jpeg: ByteArray): EsitoAnalisi {
        return try {
            val corpo = jpeg.toRequestBody("image/jpeg".toMediaType())
            val parte = MultipartBody.Part.createFormData("foto", "pasto.jpg", corpo)
            EsitoAnalisi.Ok(api.analizza(parte))
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            Log.e(TAG, "analizza: errore HTTP ${e.code()}")
            EsitoAnalisi.Errore(messaggioUtente(e.code()))
        } catch (e: IOException) {
            Log.e(TAG, "analizza: server non raggiungibile", e)
            EsitoAnalisi.Errore(MSG_RETE)
        } catch (e: Exception) {
            Log.e(TAG, "analizza: risposta non valida", e)
            EsitoAnalisi.Errore(MSG_RISPOSTA)
        }
    }

    // Cerca un alimento per nome (almeno 2 lettere) e restituisce fino a 10 risultati
    suspend fun cercaAlimenti(testo: String): EsitoRicerca {
        return try {
            EsitoRicerca.Ok(api.cerca(testo.trim(), 10).risultati)
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            Log.e(TAG, "cerca: errore HTTP ${e.code()}")
            EsitoRicerca.Errore(messaggioUtente(e.code()))
        } catch (e: IOException) {
            Log.e(TAG, "cerca: server non raggiungibile", e)
            EsitoRicerca.Errore(MSG_RETE)
        } catch (e: Exception) {
            Log.e(TAG, "cerca: risposta non valida", e)
            EsitoRicerca.Errore(MSG_RISPOSTA)
        }
    }

    // Apre la chat mandando profilo e diario. Se è richiesto il saluto, il server scrive
    // subito un commento sulla settimana: può metterci circa 25-30 secondi
    suspend fun apriChat(richiesta: AperturaChatRichiesta): EsitoApertura {
        return try {
            val risposta = api.apriChat(richiesta)
            EsitoApertura.Ok(risposta.id_chat, risposta.messaggio_iniziale)
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            Log.e(TAG, "apriChat: errore HTTP ${e.code()}")
            EsitoApertura.Errore(messaggioUtente(e.code()))
        } catch (e: IOException) {
            Log.e(TAG, "apriChat: server non raggiungibile", e)
            EsitoApertura.Errore(MSG_RETE)
        } catch (e: Exception) {
            Log.e(TAG, "apriChat: risposta non valida", e)
            EsitoApertura.Errore(MSG_RISPOSTA)
        }
    }

    // Manda una domanda. Invece di aspettare la risposta intera, restituisce un Flow:
    // è come un tubo da cui i pezzi di risposta escono uno alla volta, man mano che arrivano.
    // "emit" mette un pezzo nel tubo; la schermata della chat lo prende e lo mostra
    fun domandaChat(idChat: String, testo: String): Flow<EventoChat> = flow {
        try {
            // Il server manda una riga per volta. Ogni riga dice di che tipo è:
            // "testo" (un pezzo di risposta), "fine" oppure "errore"
            val corpo = api.domanda(idChat, 1, DomandaChat(testo))
            var concluso = false
            corpo.use { body ->
                val lettore = body.source()
                while (!lettore.exhausted()) {
                    val riga = lettore.readUtf8Line() ?: break
                    if (riga.isBlank()) continue
                    val oggetto = JsonParser.parseString(riga).asJsonObject
                    when (oggetto.get("tipo")?.asString) {
                        "testo" -> emit(EventoChat.Testo(oggetto.get("testo").asString))
                        "fine" -> {
                            concluso = true
                            emit(EventoChat.Fine)
                        }
                        "errore" -> {
                            Log.e(TAG, "domandaChat: ${oggetto.get("dettaglio")?.asString}")
                            concluso = true
                            emit(EventoChat.Errore(MSG_INTERROTTA))
                        }
                    }
                }
            }
            // se il server smette senza dire "fine", la risposta è incompleta: avviso l'utente
            if (!concluso) emit(EventoChat.Errore(MSG_INTERROTTA))
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            Log.e(TAG, "domandaChat: errore HTTP ${e.code()}")
            // qui 404 vuol dire che il server non ricorda più questa chat
            if (e.code() == 404) emit(EventoChat.Scaduta)
            else emit(EventoChat.Errore(messaggioUtente(e.code())))
        } catch (e: IOException) {
            Log.e(TAG, "domandaChat: connessione interrotta", e)
            emit(EventoChat.Errore(MSG_RETE))
        } catch (e: Exception) {
            Log.e(TAG, "domandaChat: risposta non valida", e)
            emit(EventoChat.Errore(MSG_RISPOSTA))
        }
    }.flowOn(Dispatchers.IO)

    // Chiude la chat sul server, che così dimentica i dati ricevuti.
    // Non aspetta risposta e non mostra errori: se non riesce, il server la chiude da solo dopo 20 minuti
    fun chiudiChat(idChat: String) {
        scopeInterno.launch {
            try {
                api.chiudiChat(idChat).close()
            } catch (e: Exception) {
                Log.w(TAG, "chiudiChat: non riuscita", e)
            }
        }
    }
}