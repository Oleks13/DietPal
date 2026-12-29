// Il diario alimentare, salvato nel telefono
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

// Un alimento salvato nel diario (una riga della tabella)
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
    // valori della porzione (i valori null del server diventano 0)
    val kcal: Double,
    val proteine: Double,
    val carboidrati: Double,
    val grassi: Double,
    val fibre: Double,
    val zuccheri: Double,
    val sodioMg: Double
)

// Il pasto che di solito si fa a quell'ora (da 0 a 23). Le fasce si cambiano qui
fun pastoDelleOre(ora: Int): String = when (ora) {
    in 5..11 -> "colazione"   // 5:00 - 11:59
    in 12..15 -> "pranzo"     // 12:00 - 15:59
    in 16..18 -> "spuntino"   // 16:00 - 18:59
    4 -> "spuntino"           // 4:00 - 4:59, fuori dalle altre fasce
    else -> "cena"            // 19:00 - 3:59
}

// L'orario proposto quando si registra un pasto in un altro momento
fun orarioPredefinito(tipoPasto: String): String = when (tipoPasto) {
    "colazione" -> "08:00"
    "pranzo" -> "13:00"
    "spuntino" -> "17:00"
    else -> "20:00"
}

// L'ora di adesso, es. "13:15"
fun oraAdesso(): String = LocalTime.now().toString().take(5)

// true per una cena fatta tra mezzanotte e le 4
fun cenaDopoMezzanotte(tipoPasto: String, ora: String): Boolean =
    tipoPasto == "cena" && ora < "04:00"

// Il giorno in cui salvare un pasto di oggi: la cena dopo mezzanotte va nel giorno prima
fun giornoDelPasto(tipoPasto: String, ora: String): String {
    val oggi = LocalDate.now()
    return (if (cenaDopoMezzanotte(tipoPasto, ora)) oggi.minusDays(1) else oggi).toString()
}

// Avvisa che la cena non è nel diario di oggi, altrimenti sembrerebbe sparita
fun avvisaCenaDiIeri(context: Context) {
    Toast.makeText(context, "Cena dopo mezzanotte: salvata nel diario di ieri", Toast.LENGTH_LONG).show()
}

// Le calorie totali di un giorno
data class TotaleGiorno(val data: String, val kcal: Double)
// I comandi per scrivere e leggere il diario
@Dao
interface DiarioDao {

    // Salva uno o più alimenti
    @Insert
    suspend fun inserisci(voci: List<VoceDiario>)

    // Gli alimenti di un giorno, in ordine di orario
    @Query("SELECT * FROM voci_diario WHERE data = :data ORDER BY ora")
    fun vociDelGiorno(data: String): Flow<List<VoceDiario>>

    // Elimina un alimento
    @Delete
    suspend fun elimina(voce: VoceDiario)

    // Gli alimenti da un certo giorno in poi
    @Query("SELECT * FROM voci_diario WHERE data >= :da ORDER BY data, ora")
    suspend fun vociDa(da: String): List<VoceDiario>

    // I giorni con almeno un alimento
    @Query("SELECT DISTINCT data FROM voci_diario")
    fun giorniConVoci(): Flow<List<String>>

    // Le calorie totali di ogni giorno tra due date
    @Query("SELECT data, SUM(kcal) AS kcal FROM voci_diario WHERE data BETWEEN :da AND :a GROUP BY data")
    fun totaliPerGiorno(da: String, a: String): Flow<List<TotaleGiorno>>
}

// Il database
@Database(entities = [VoceDiario::class], version = 1, exportSchema = false)
abstract class DietPalDatabase : RoomDatabase() {
    abstract fun diarioDao(): DiarioDao

    companion object {
        // un database separato per ogni utente (identificato dall'UID di Firebase)
        private val istanze = mutableMapOf<String, DietPalDatabase>()

        // Apre il database dell'utente (lo crea la prima volta)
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
