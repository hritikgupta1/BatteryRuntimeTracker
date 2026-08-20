package com.hritik.batteryruntimetracker

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "battery_sessions")
data class BatterySession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startTime: Long,
    val endTime: Long?,
    val startBattery: Int,
    val endBattery: Int?,
    val completed: Boolean
)

@Dao
interface BatterySessionDao {
    @Query("SELECT * FROM battery_sessions ORDER BY startTime DESC")
    fun observeAll(): Flow<List<BatterySession>>
    @Query("SELECT * FROM battery_sessions WHERE completed = 0 ORDER BY startTime DESC LIMIT 1")
    suspend fun getActive(): BatterySession?
    @Insert suspend fun insert(session: BatterySession): Long
    @Update suspend fun update(session: BatterySession)
    @Query("DELETE FROM battery_sessions") suspend fun deleteAll()
}

@Database(entities = [BatterySession::class], version = 1, exportSchema = false)
abstract class BatteryDatabase : RoomDatabase() {
    abstract fun sessionDao(): BatterySessionDao
    companion object {
        @Volatile private var INSTANCE: BatteryDatabase? = null
        fun get(context: Context): BatteryDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(context.applicationContext, BatteryDatabase::class.java, "battery_runtime.db").build().also { INSTANCE = it }
        }
    }
}
