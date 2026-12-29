// Le notifiche che ricordano di registrare i pasti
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

private const val CANALE = "promemoria_pasti"

// Un promemoria: pasto, orario e frase da mostrare
private data class Promemoria(val pasto: String, val orario: LocalTime, val testo: String)

// Gli orari si cambiano qui (e nella frase in ProfiloScreen.kt)
private val promemoria = listOf(
    Promemoria("colazione", LocalTime.of(10, 0), "Non hai ancora registrato la colazione."),
    Promemoria("pranzo", LocalTime.of(15, 0), "Non hai ancora registrato il pranzo."),
    Promemoria("spuntino", LocalTime.of(18, 0), "Non hai ancora registrato lo spuntino."),
    Promemoria("cena", LocalTime.of(22, 0), "Non hai ancora registrato la cena.")
)

private fun preferenze(context: Context) =
    context.getSharedPreferences("promemoria", Context.MODE_PRIVATE)

// Dice se i promemoria sono accesi
fun promemoriaAttivi(context: Context): Boolean =
    preferenze(context).getBoolean("attivi", false)

// Accende i promemoria
fun attivaPromemoria(context: Context) {
    preferenze(context).edit().putBoolean("attivi", true).apply()
    promemoria.forEach { programma(context, it, ExistingWorkPolicy.REPLACE) }
}

// Spegne i promemoria e cancella quelli prenotati
fun disattivaPromemoria(context: Context) {
    preferenze(context).edit().putBoolean("attivi", false).apply()
    promemoria.forEach {
        WorkManager.getInstance(context).cancelUniqueWork("promemoria_${it.pasto}")
    }
}

// Prenota il prossimo avviso: oggi se l'orario deve ancora arrivare, altrimenti domani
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

// All'orario previsto controlla il diario e avvisa se il pasto non è registrato
class PromemoriaWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val p = promemoria.find { it.pasto == inputData.getString("pasto") }
            ?: return Result.success()

        // se adesso è prima dell'orario del promemoria, è arrivato il giorno dopo
        val arrivaIlGiornoDopo = LocalTime.now().isBefore(p.orario)
        val giorno = if (arrivaIlGiornoDopo) LocalDate.now().minusDays(1) else LocalDate.now()

        if (FirebaseAuth.getInstance().currentUser != null) {
            val giornoTesto = giorno.toString()
            val registrato = DietPalDatabase.ottieni(applicationContext)
                .diarioDao()
                .vociDa(giornoTesto)
                .any { it.data == giornoTesto && it.tipoPasto == p.pasto }
            if (!registrato) {
                val testo = if (arrivaIlGiornoDopo) p.testo.dropLast(1) + " di ieri." else p.testo
                mostraNotifica(applicationContext, p.copy(testo = testo))
            }
        }

        // prenota il prossimo avviso
        programma(applicationContext, p, ExistingWorkPolicy.APPEND_OR_REPLACE)
        return Result.success()
    }
}

// Mostra la notifica
private fun mostraNotifica(context: Context, p: Promemoria) {
    // da Android 13 serve il permesso dell'utente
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

