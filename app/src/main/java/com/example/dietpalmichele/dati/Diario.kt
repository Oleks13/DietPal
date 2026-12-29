/*
   COSA FA QUESTO FILE
   Gestisce il diario alimentare, che è salvato nel telefono (non su internet).
   Contiene tre cose:
      1. la scheda di un alimento mangiato (VoceDiario)
      2. le regole sugli orari dei pasti
      3. i comandi per salvare, leggere ed eliminare (DiarioDao) e il database

   PAROLE NUOVE
      Database   un archivio ordinato in tabelle, come un foglio di calcolo
      Room       lo strumento di Android che gestisce il database al posto nostro
      Query      una domanda fatta al database, scritta in un linguaggio chiamato SQL
      Flow       un dato che si aggiorna da solo: se il diario cambia, lo schermo cambia
   Le altre parole di Kotlin sono spiegate all'inizio di MainActivity.kt.
*/
package com.example.dietpalmichele.dati

import android.content.Context
import android.widget.Toast
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow
import com.google.firebase.auth.FirebaseAuth
import java.time.LocalDate
import java.time.LocalTime

// Un alimento salvato nel diario: è una riga della tabella "voci_diario".
// @PrimaryKey è il numero che distingue una riga dall'altra: lo assegna il database.
// ATTENZIONE: aggiungere o togliere caselle qui richiede un aggiornamento del database,
// altrimenti l'app si chiude con un errore nei telefoni che hanno già dei pasti salvati.
@Entity(tableName = "voci_diario")
data class VoceDiario(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val data: String,        // es. "2026-12-07"
    val ora: String,         // quando è stato mangiato, es. "13:15"
    val tipoPasto: String,   // colazione, pranzo, cena o spuntino
    val nome: String,
    val grammi: Double,
    val fonte: String,
    val codice: String,
    // da qui in giù: i valori della porzione mangiata.
    // Se il server non conosce un valore (null), qui viene salvato 0
    val kcal: Double,
    val proteine: Double,
    val carboidrati: Double,
    val grassi: Double,
    val fibre: Double,
    val zuccheri: Double,
    val sodioMg: Double
)

// Dice che pasto si fa di solito a una certa ora (da 0 a 23).
// "when" sceglie il primo caso giusto: "in 5..11" vuol dire "se è tra 5 e 11".
// Per cambiare le fasce orarie basta cambiare questi numeri.
fun pastoDelleOre(ora: Int): String = when (ora) {
    in 5..11 -> "colazione"   // 5:00 - 11:59
    in 12..15 -> "pranzo"     // 12:00 - 15:59
    in 16..18 -> "spuntino"   // 16:00 - 18:59
    4 -> "spuntino"           // 4:00 - 4:59, fuori dalle altre fasce
    else -> "cena"            // 19:00 - 3:59
}

// L'orario già scritto quando si aggiunge un pasto fuori dalla sua fascia.
// L'utente può cambiarlo.
fun orarioPredefinito(tipoPasto: String): String = when (tipoPasto) {
    "colazione" -> "08:00"
    "pranzo" -> "13:00"
    "spuntino" -> "17:00"
    else -> "20:00"
}

// L'ora di adesso, es. "13:15". take(5) tiene i primi 5 caratteri e toglie i secondi.
fun oraAdesso(): String = LocalTime.now().toString().take(5)

// Risponde true (vero) se è una cena fatta tra mezzanotte e le 4.
// "&&" vuol dire "e": devono essere vere tutte e due le condizioni.
fun cenaDopoMezzanotte(tipoPasto: String, ora: String): Boolean =
    tipoPasto == "cena" && ora < "04:00"

// Il giorno in cui salvare un pasto registrato oggi.
// Di solito è oggi, ma una cena all'una di notte appartiene al giorno prima.
fun giornoDelPasto(tipoPasto: String, ora: String): String {
    val oggi = LocalDate.now()
    return (if (cenaDopoMezzanotte(tipoPasto, ora)) oggi.minusDays(1) else oggi).toString()
}

// Mostra un breve messaggio in fondo allo schermo (si chiama "Toast"),
// altrimenti la cena salvata nel giorno prima sembrerebbe sparita.
fun avvisaCenaDiIeri(context: Context) {
    Toast.makeText(context, "Cena dopo mezzanotte: salvata nel diario di ieri", Toast.LENGTH_LONG).show()
}

// Le calorie totali di un giorno: serve al grafico del Calendario.
data class TotaleGiorno(val data: String, val kcal: Double)

// I comandi per usare il diario. Noi scriviamo solo cosa vogliamo: il codice
// che lo fa davvero lo crea Room.
// "suspend" vuol dire che il comando può richiedere un attimo, senza bloccare lo schermo.
@Dao
interface DiarioDao {

    // Salva uno o più alimenti.
    @Insert
    suspend fun inserisci(voci: List<VoceDiario>)

    // Gli alimenti di un giorno, in ordine di ora. La schermata Diario usa questo comando.
    @Query("SELECT * FROM voci_diario WHERE data = :data ORDER BY ora")
    fun vociDelGiorno(data: String): Flow<List<VoceDiario>>

    // Elimina un alimento.
    @Delete
    suspend fun elimina(voce: VoceDiario)

    // Tutti gli alimenti da un certo giorno in poi. Serve alla chat e ai promemoria.
    @Query("SELECT * FROM voci_diario WHERE data >= :da ORDER BY data, ora")
    suspend fun vociDa(da: String): List<VoceDiario>

    // I giorni che hanno almeno un alimento: il Calendario li colora.
    @Query("SELECT DISTINCT data FROM voci_diario")
    fun giorniConVoci(): Flow<List<String>>

    // Per ogni giorno tra "da" e "a", la somma (SUM) delle calorie.
    @Query("SELECT data, SUM(kcal) AS kcal FROM voci_diario WHERE data BETWEEN :da AND :a GROUP BY data")
    fun totaliPerGiorno(da: String, a: String): Flow<List<TotaleGiorno>>
}

// Il database vero e proprio. "version" va aumentata se cambia la scheda VoceDiario.
@Database(entities = [VoceDiario::class], version = 1, exportSchema = false)
abstract class DietPalDatabase : RoomDatabase() {
    abstract fun diarioDao(): DiarioDao

    companion object {
        // Ogni utente ha il suo archivio, così due persone sullo stesso telefono
        // non vedono i pasti dell'altra. "uid" è il codice dell'utente dato da Firebase.
        private val istanze = mutableMapOf<String, DietPalDatabase>()

        // Restituisce il database dell'utente, creandolo solo la prima volta.
        fun ottieni(context: Context): DietPalDatabase {
            val uid = FirebaseAuth.getInstance().currentUser?.uid ?: "anonimo"
            return synchronized(istanze) {
                istanze.getOrPut(uid) {
                    Room.databaseBuilder(
                        context.applicationContext,
                        DietPalDatabase::class.java,
                        "dietpal_$uid.db"
                    ).build()
                }
            }
        }
    }
}
