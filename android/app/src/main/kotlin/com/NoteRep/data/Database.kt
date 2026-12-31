package com.NoteRep.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "glyph_sets")
data class GlyphSetEntity(@PrimaryKey val childId: String, val json: String)

/** Raw strokes saved as soon as the child presses Done, even if the work is never finished. */
@Entity(tableName = "ink_sessions")
data class InkSessionEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val createdAt: Long, val strokesJson: String)

enum class SyncState { PENDING, SYNCED, FAILED }

@Entity(tableName = "works")
data class WorkEntity(
    @PrimaryKey val workId: String,
    val childName: String,
    val dateIso: String,
    val createdAt: Long,
    val title: String,
    val correctionJson: String,
    val strokesJson: String,
    val summaryJson: String,
    val cleanPath: String,
    val childTranscriptPath: String,
    val adultTranscriptPath: String,
    val syncState: SyncState = SyncState.PENDING,
    val remoteId: String? = null,
)

@Dao
interface NoteRepDao {
    @Query("SELECT json FROM glyph_sets WHERE childId = :childId")
    suspend fun glyphJson(childId: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveGlyphs(entity: GlyphSetEntity)

    @Query("DELETE FROM glyph_sets WHERE childId = :childId")
    suspend fun deleteGlyphs(childId: String)

    @Insert
    suspend fun saveInkSession(session: InkSessionEntity): Long

    @Query("SELECT * FROM works ORDER BY createdAt DESC")
    fun works(): Flow<List<WorkEntity>>

    @Query("SELECT * FROM works WHERE workId = :workId")
    suspend fun work(workId: String): WorkEntity?

    @Query("SELECT * FROM works WHERE syncState != 'SYNCED' ORDER BY createdAt")
    suspend fun unsyncedWorks(): List<WorkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveWork(work: WorkEntity)

    @Query("UPDATE works SET syncState = :state, remoteId = :remoteId WHERE workId = :workId")
    suspend fun setSync(workId: String, state: SyncState, remoteId: String?)
}

@Database(entities = [GlyphSetEntity::class, InkSessionEntity::class, WorkEntity::class], version = 1, exportSchema = false)
abstract class NoteRepDatabase : RoomDatabase() {
    abstract fun dao(): NoteRepDao

    companion object {
        fun create(context: Context): NoteRepDatabase =
            Room.databaseBuilder(context, NoteRepDatabase::class.java, "noterep.db").build()
    }
}
