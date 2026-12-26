package com.example.dietpalmichele.dati

import android.content.Context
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

// Un alimento salvato nel diario (una riga della tabella)
@Entity(tableName = "voci_diario")
data class VoceDiario(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val data: String,        // es. "2026-12-07"
    val ora: String,         // es. "13:15"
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

// I comandi per scrivere e leggere
// Le calorie totali di un giorno
data class TotaleGiorno(val data: String, val kcal: Double)
@Dao
interface DiarioDao {

    @Insert
    suspend fun inserisci(voci: List<VoceDiario>)

    @Query("SELECT * FROM voci_diario WHERE data = :data ORDER BY ora")
    fun vociDelGiorno(data: String): Flow<List<VoceDiario>>

    @Delete
    suspend fun elimina(voce: VoceDiario)

    @Query("SELECT * FROM voci_diario WHERE data >= :da ORDER BY data, ora")
    suspend fun vociDa(da: String): List<VoceDiario>

    @Query("SELECT DISTINCT data FROM voci_diario")
    fun giorniConVoci(): Flow<List<String>>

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
