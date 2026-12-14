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

// Le chiamate che l'app può fare al server
interface ServerApi {
    @Multipart
    @POST("analizza")
    suspend fun analizza(@Part foto: MultipartBody.Part): RisultatoRiconoscimento

    @GET("alimenti/cerca")
    suspend fun cerca(@Query("q") q: String, @Query("n") n: Int): RisultatoRicerca

    @POST("chat")
    suspend fun apriChat(@Body richiesta: AperturaChatRichiesta): AperturaChatRisposta

    @Streaming
    @POST("chat/{id}/messaggi")
    suspend fun domanda(
        @Path("id") id: String,
        @Query("stream") stream: Int,
        @Body corpo: DomandaChat
    ): ResponseBody

    @DELETE("chat/{id}")
    suspend fun chiudiChat(@Path("id") id: String): ResponseBody
}

// Il risultato di un'analisi: o va bene, o abbiamo un messaggio da mostrare all'utente
sealed class EsitoAnalisi {
    data class Ok(val risultato: RisultatoRiconoscimento) : EsitoAnalisi()
    data class Errore(val messaggio: String) : EsitoAnalisi()
}

// Il risultato di una ricerca manuale
sealed class EsitoRicerca {
    data class Ok(val risultati: List<VoceBancaDati>) : EsitoRicerca()
    data class Errore(val messaggio: String) : EsitoRicerca()
}

// Il risultato dell'apertura della chat
sealed class EsitoApertura {
    data class Ok(val idChat: String, val messaggioIniziale: String?) : EsitoApertura()
    data class Errore(val messaggio: String) : EsitoApertura()
}

// Ciò che esce dal "tubo" mentre il server scrive la risposta
sealed class EventoChat {
    data class Testo(val pezzo: String) : EventoChat()
    object Fine : EventoChat()
    data class Errore(val messaggio: String) : EventoChat()
    object Scaduta : EventoChat()   // la chat è stata chiusa dal server per inattività
}

object Server {
    private const val TAG = "DietPalServer"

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

    private val api: ServerApi by lazy {
        Retrofit.Builder()
            .baseUrl(BuildConfig.SERVER_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ServerApi::class.java)
    }

    // Per le operazioni "lancia e dimentica" (chiudere la chat), che non devono
    // essere interrotte quando l'utente lascia la schermata
    private val scopeInterno = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Messaggi pensati per l'utente: semplici, senza dettagli tecnici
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

    private const val MSG_RETE = "Connessione assente o servizio non raggiungibile. Controlla internet e riprova."
    private const val MSG_RISPOSTA = "Qualcosa è andato storto. Riprova più tardi."
    private const val MSG_INTERROTTA = "Risposta interrotta, riprova."

    // Manda la foto (già in formato JPEG) e restituisce l'esito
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

    // Cerca alimenti per nome (almeno 2 caratteri). Restituisce fino a 10 risultati.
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

    // Apre la chat mandando profilo e diario. Con saluto = true il server scrive
    // subito un commento sulla settimana (richiede circa 25-30 secondi).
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

    // Manda una domanda e restituisce un "tubo" da cui escono i pezzi della risposta.
    // Va letto con collect { } dentro una coroutine.
    fun domandaChat(idChat: String, testo: String): Flow<EventoChat> = flow {
        try {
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
            if (!concluso) emit(EventoChat.Errore(MSG_INTERROTTA))
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            Log.e(TAG, "domandaChat: errore HTTP ${e.code()}")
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

    // Chiude la chat sul server (che così dimentica tutto). Non aspetta la risposta
    // e non mostra errori: se fallisce, il server la chiude comunque dopo 20 minuti.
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