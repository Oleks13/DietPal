/*
   COSA FA QUESTO FILE
   Manda una notifica se a una certa ora un pasto non è ancora stato registrato.
   Si accende e si spegne dal Profilo.

   COME FUNZIONA
   Android non tiene sempre accesa l'app. Per questo "prenotiamo" un lavoro con WorkManager,
   uno strumento di Android che lo esegue all'ora giusta anche con l'app chiusa.
   Quando il lavoro parte: guarda il diario, avvisa se serve, e prenota il giorno dopo.
   Android può ritardare un po' l'avviso per risparmiare batteria.
   Le parole di Kotlin sono spiegate all'inizio di MainActivity.kt.
*/
package com.example.dietpalmichele.dati

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.dietpalmichele.MainActivity
import com.google.firebase.auth.FirebaseAuth
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

// Il nome interno del gruppo di notifiche (Android lo chiama "canale")
private const val CANALE = "promemoria_pasti"

// La scheda di un promemoria: quale pasto, a che ora e con quale frase
private data class Promemoria(val pasto: String, val orario: LocalTime, val testo: String)

// I quattro promemoria. LocalTime.of(10, 0) vuol dire ore 10:00.
// Se si cambia un orario, va corretta anche la frase in ProfiloScreen.kt
private val promemoria = listOf(
    Promemoria("colazione", LocalTime.of(10, 0), "Non hai ancora registrato la colazione."),
    Promemoria("pranzo", LocalTime.of(15, 0), "Non hai ancora registrato il pranzo."),
    Promemoria("spuntino", LocalTime.of(18, 0), "Non hai ancora registrato lo spuntino."),
    Promemoria("cena", LocalTime.of(22, 0), "Non hai ancora registrato la cena.")
)

// Il piccolo archivio in cui ricordiamo se i promemoria sono accesi
private fun preferenze(context: Context) =
    context.getSharedPreferences("promemoria", Context.MODE_PRIVATE)

// Dice se i promemoria sono accesi (false se non sono mai stati toccati)
fun promemoriaAttivi(context: Context): Boolean =
    preferenze(context).getBoolean("attivi", false)

// Accende i promemoria. forEach ripete l'azione per ognuno dei quattro
fun attivaPromemoria(context: Context) {
    preferenze(context).edit().putBoolean("attivi", true).apply()
    promemoria.forEach { programma(context, it, ExistingWorkPolicy.REPLACE) }
}

// Spegne i promemoria e cancella gli avvisi già prenotati
fun disattivaPromemoria(context: Context) {
    preferenze(context).edit().putBoolean("attivi", false).apply()
    promemoria.forEach {
        WorkManager.getInstance(context).cancelUniqueWork("promemoria_${it.pasto}")
    }
}

// Prenota il prossimo avviso: oggi se quell'ora deve ancora arrivare, altrimenti domani
private fun programma(context: Context, p: Promemoria, regola: ExistingWorkPolicy) {
    val adesso = LocalDateTime.now()
    var prossimo = LocalDate.now().atTime(p.orario)
    if (!prossimo.isAfter(adesso)) prossimo = prossimo.plusDays(1)

    val richiesta = OneTimeWorkRequestBuilder<PromemoriaWorker>()
        .setInitialDelay(Duration.between(adesso, prossimo).toMillis(), TimeUnit.MILLISECONDS)
        .setInputData(workDataOf("pasto" to p.pasto))
        .build()

    WorkManager.getInstance(context)
        .enqueueUniqueWork("promemoria_${p.pasto}", regola, richiesta)
}

// Il lavoro che Android esegue all'ora prenotata: il compito è scritto in doWork()
class PromemoriaWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        // capisco di quale pasto si tratta; se non lo trovo, finisco qui
        val p = promemoria.find { it.pasto == inputData.getString("pasto") }
            ?: return Result.success()

        // Android può essere in ritardo: se l'ora di adesso è prima di quella prevista,
        // vuol dire che siamo già al giorno dopo
        val arrivaIlGiornoDopo = LocalTime.now().isBefore(p.orario)
        val giorno = if (arrivaIlGiornoDopo) LocalDate.now().minusDays(1) else LocalDate.now()

        // controllo il diario solo se l'utente ha fatto l'accesso
        if (FirebaseAuth.getInstance().currentUser != null) {
            val giornoTesto = giorno.toString()
            val registrato = DietPalDatabase.ottieni(applicationContext)
                .diarioDao()
                .vociDa(giornoTesto)
                .any { it.data == giornoTesto && it.tipoPasto == p.pasto }
            // il punto esclamativo vuol dire "non": avviso solo se il pasto NON è registrato
            if (!registrato) {
                val testo = if (arrivaIlGiornoDopo) p.testo.dropLast(1) + " di ieri." else p.testo
                mostraNotifica(applicationContext, p.copy(testo = testo))
            }
        }

        // prenoto l'avviso del giorno dopo
        programma(applicationContext, p, ExistingWorkPolicy.APPEND_OR_REPLACE)
        return Result.success()
    }
}

// Costruisce la notifica e la mostra
private fun mostraNotifica(context: Context, p: Promemoria) {
    // Da Android 13 (numero interno 33) serve il permesso dell'utente:
    // se non c'è, esco senza mostrare niente
    if (Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
        != PackageManager.PERMISSION_GRANTED
    ) return

    val gestore = NotificationManagerCompat.from(context)
    gestore.createNotificationChannel(
        NotificationChannelCompat.Builder(CANALE, NotificationManagerCompat.IMPORTANCE_DEFAULT)
            .setName("Promemoria pasti")
            .build()
    )

    // cosa succede se si tocca la notifica: si apre l'app
    val apriApp = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE
    )

    val notifica = NotificationCompat.Builder(context, CANALE)
        .setSmallIcon(android.R.drawable.ic_popup_reminder)
        .setContentTitle("DietPal")
        .setContentText(p.testo)
        .setContentIntent(apriApp)
        .setAutoCancel(true)
        .build()

    gestore.notify(p.pasto.hashCode(), notifica)
}

