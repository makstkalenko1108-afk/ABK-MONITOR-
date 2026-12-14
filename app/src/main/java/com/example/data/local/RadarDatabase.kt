package com.example.data.local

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
import androidx.room.Transaction
import com.example.data.model.ChannelCategory
import com.example.data.model.ChannelSyncStatus
import com.example.data.model.TelegramChannelInfo
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "telegram_channels")
data class TelegramChannelEntity(
    @PrimaryKey val username: String,
    val title: String,
    val category: String,
    val regionHint: String?,
    val reliabilityWeight: Float,
    val isEnabled: Boolean,
    val isBuiltIn: Boolean,
    val syncStatus: String,
    val lastSyncMillis: Long,
    val lastPostMillis: Long,
    val parsedMessagesCount: Int,
    val latencyMs: Long
) {
    fun toDomain(): TelegramChannelInfo = TelegramChannelInfo(
        username = username,
        title = title,
        category = runCatching { ChannelCategory.valueOf(category) }.getOrDefault(ChannelCategory.CUSTOM),
        regionHint = regionHint,
        reliabilityWeight = reliabilityWeight,
        isEnabled = isEnabled,
        isBuiltIn = isBuiltIn,
        syncStatus = runCatching { ChannelSyncStatus.valueOf(syncStatus) }.getOrDefault(ChannelSyncStatus.IDLE),
        lastSyncMillis = lastSyncMillis,
        lastPostMillis = lastPostMillis,
        parsedMessagesCount = parsedMessagesCount,
        latencyMs = latencyMs
    )
}

@Entity(tableName = "watchlist_locations")
data class WatchlistEntity(
    @PrimaryKey val key: String, // e.g., "oblast:kyiv_oblast" or "city:odesa"
    val kind: String, // "oblast" or "city"
    val refId: String,
    val displayName: String,
    val addedAtMillis: Long
)

@Entity(tableName = "cached_telegram_posts")
data class CachedPostEntity(
    @PrimaryKey val id: String,
    val channelUsername: String,
    val channelTitle: String,
    val rawText: String,
    val timestampMillis: Long,
    val replyToPostId: String? = null
)

@Entity(tableName = "persisted_region_alerts")
data class PersistedAlertEntity(
    @PrimaryKey val key: String, // "raion:<id>" or "oblast:<id>"
    val raionId: String?,
    val oblastId: String?,
    val regionName: String,
    val threatType: String,
    val isActive: Boolean,
    val startedAtMillis: Long,
    val lastEventMillis: Long
)

@Dao
interface ChannelDao {
    @Query("SELECT * FROM telegram_channels ORDER BY isBuiltIn ASC, reliabilityWeight DESC, title ASC")
    fun observeAll(): Flow<List<TelegramChannelEntity>>

    @Query("SELECT * FROM telegram_channels WHERE isEnabled = 1")
    suspend fun getEnabledChannels(): List<TelegramChannelEntity>

    @Query("SELECT * FROM telegram_channels")
    suspend fun getAllOnce(): List<TelegramChannelEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(channels: List<TelegramChannelEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(channel: TelegramChannelEntity)

    @Query("UPDATE telegram_channels SET isEnabled = :enabled WHERE username = :username")
    suspend fun setEnabled(username: String, enabled: Boolean)

    @Query("UPDATE telegram_channels SET syncStatus = :status, lastSyncMillis = :syncMillis, lastPostMillis = :postMillis, parsedMessagesCount = :count, latencyMs = :latency WHERE username = :username")
    suspend fun updateSyncStats(
        username: String,
        status: String,
        syncMillis: Long,
        postMillis: Long,
        count: Int,
        latency: Long
    )

    @Transaction
    suspend fun updateSyncStatsBatch(updates: List<ChannelSyncStatUpdate>) {
        for (u in updates) {
            updateSyncStats(
                username = u.username,
                status = u.status,
                syncMillis = u.syncMillis,
                postMillis = u.postMillis,
                count = u.count,
                latency = u.latency
            )
        }
    }

    @Query("DELETE FROM telegram_channels WHERE username = :username AND isBuiltIn = 0")
    suspend fun deleteCustom(username: String)
}

data class ChannelSyncStatUpdate(
    val username: String,
    val status: String,
    val syncMillis: Long,
    val postMillis: Long,
    val count: Int,
    val latency: Long
)

@Dao
interface WatchlistDao {
    @Query("SELECT * FROM watchlist_locations ORDER BY addedAtMillis DESC")
    fun observeAll(): Flow<List<WatchlistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: WatchlistEntity)

    @Query("DELETE FROM watchlist_locations WHERE `key` = :key")
    suspend fun deleteByKey(key: String)
}

@Dao
interface CachedPostDao {
    @Query("SELECT * FROM cached_telegram_posts ORDER BY timestampMillis DESC LIMIT 600")
    fun observeRecent(): Flow<List<CachedPostEntity>>

    @Query("SELECT * FROM cached_telegram_posts WHERE LOWER(channelUsername) = LOWER(:username) ORDER BY timestampMillis ASC")
    suspend fun getByChannelChronological(username: String): List<CachedPostEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(posts: List<CachedPostEntity>)

    @Query("DELETE FROM cached_telegram_posts WHERE timestampMillis < :cutoffMillis")
    suspend fun pruneOlderThan(cutoffMillis: Long)
}

@Dao
interface PersistedAlertDao {
    @Query("SELECT * FROM persisted_region_alerts WHERE isActive = 1")
    fun observeActive(): Flow<List<PersistedAlertEntity>>

    @Query("SELECT * FROM persisted_region_alerts WHERE isActive = 1")
    suspend fun getActiveOnce(): List<PersistedAlertEntity>

    @Query("SELECT * FROM persisted_region_alerts")
    suspend fun getAllOnce(): List<PersistedAlertEntity>

    @Query("SELECT COUNT(*) FROM persisted_region_alerts")
    suspend fun countAll(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(alerts: List<PersistedAlertEntity>)

    @Query("DELETE FROM persisted_region_alerts WHERE lastEventMillis < :cutoffMillis")
    suspend fun pruneOlderThan(cutoffMillis: Long)

    @Query("DELETE FROM persisted_region_alerts")
    suspend fun clearAll()
}

@Database(
    entities = [
        TelegramChannelEntity::class,
        WatchlistEntity::class,
        CachedPostEntity::class,
        PersistedAlertEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class RadarDatabase : RoomDatabase() {
    abstract fun channelDao(): ChannelDao
    abstract fun watchlistDao(): WatchlistDao
    abstract fun cachedPostDao(): CachedPostDao
    abstract fun persistedAlertDao(): PersistedAlertDao

    companion object {
        @Volatile
        private var INSTANCE: RadarDatabase? = null

        private val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `persisted_region_alerts` (
                        `key` TEXT NOT NULL PRIMARY KEY,
                        `raionId` TEXT,
                        `oblastId` TEXT,
                        `regionName` TEXT NOT NULL,
                        `threatType` TEXT NOT NULL,
                        `isActive` INTEGER NOT NULL,
                        `startedAtMillis` INTEGER NOT NULL,
                        `lastEventMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `cached_telegram_posts` ADD COLUMN `replyToPostId` TEXT")
            }
        }

        fun getInstance(context: Context): RadarDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RadarDatabase::class.java,
                    "skyradar_local.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
