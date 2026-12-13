package com.example.dietpalmichele.dati

import com.example.dietpalmichele.BuildConfig
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import java.io.IOException
import java.util.concurrent.TimeUnit

// Le chiamate che l'app può fare al server
interface ServerApi {
    @Multipart
    @POST("analizza")
    suspend fun analizza(@Part foto: MultipartBody.Part): RisultatoRiconoscimento
}

// Il risultato di un tentativo: o va bene, o abbiamo un messaggio da mostrare
sealed class EsitoAnalisi {
    data class Ok(val risultato: RisultatoRiconoscimento) : EsitoAnalisi()
    data class Errore(val messaggio: String) : EsitoAnalisi()
}

object Server {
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

    // Manda la foto (già in formato JPEG) e restituisce l'esito
    suspend fun analizzaFoto(jpeg: ByteArray): EsitoAnalisi {
        return try {
            val corpo = jpeg.toRequestBody("image/jpeg".toMediaType())
            val parte = MultipartBody.Part.createFormData("foto", "pasto.jpg", corpo)
            EsitoAnalisi.Ok(api.analizza(parte))
        } catch (e: HttpException) {
            EsitoAnalisi.Errore(
                when (e.code()) {
                    400 -> "Foto mancante: riprova a scattare."
                    401 -> "Configurazione errata: chiave del server non valida."
                    413 -> "Foto troppo grande."
                    415 -> "Foto non valida: riprova."
                    429 -> "Troppe richieste, aspetta un momento."
                    502, 503 -> "Server occupato, riprova tra poco."
                    else -> "Errore del server (codice ${e.code()})."
                }
            )
        } catch (e: IOException) {
            EsitoAnalisi.Errore("Server non raggiungibile. Controlla la connessione.")
        } catch (e: Exception) {
            EsitoAnalisi.Errore("Risposta del server non valida: riprova.")
        }
    }
}

