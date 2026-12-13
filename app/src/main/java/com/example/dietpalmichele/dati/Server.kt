package com.example.dietpalmichele.dati

import android.util.Log
import com.example.dietpalmichele.BuildConfig
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Query
import java.io.IOException
import java.util.concurrent.TimeUnit

// Le chiamate che l'app può fare al server
interface ServerApi {
    @Multipart
    @POST("analizza")
    suspend fun analizza(@Part foto: MultipartBody.Part): RisultatoRiconoscimento

    @GET("alimenti/cerca")
    suspend fun cerca(@Query("q") q: String, @Query("n") n: Int): RisultatoRicerca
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

object Server {
    private const val TAG = "DietPalServer"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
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

    // Messaggi per l'utente
    private fun messaggioUtente(codice: Int): String = when (codice) {
        400, 415 -> "Non sono riuscito a usare la foto: riprova a scattare."
        413 -> "La foto è troppo grande: riprova."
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

    // Manda la foto (già in formato JPEG) e restituisce l'esito
    suspend fun analizzaFoto(jpeg: ByteArray): EsitoAnalisi {
        return try {
            val corpo = jpeg.toRequestBody("image/jpeg".toMediaType())
            val parte = MultipartBody.Part.createFormData("foto", "pasto.jpg", corpo)
            EsitoAnalisi.Ok(api.analizza(parte))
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
}