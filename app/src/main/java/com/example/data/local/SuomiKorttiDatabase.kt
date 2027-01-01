package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        DeckEntity::class,
        CardEntity::class,
        ReviewLogEntity::class,
        LookupCacheEntity::class,
        OfflineQueueEntity::class,
        ImportJobEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class SuomiKorttiDatabase : RoomDatabase() {
    abstract fun deckDao(): DeckDao
    abstract fun cardDao(): CardDao
    abstract fun reviewLogDao(): ReviewLogDao
    abstract fun lookupCacheDao(): LookupCacheDao
    abstract fun offlineQueueDao(): OfflineQueueDao
    abstract fun importJobDao(): ImportJobDao

    companion object {
        private const val DB_NAME = "suomikortti_vocab.db"

        @Volatile
        private var INSTANCE: SuomiKorttiDatabase? = null

        fun getInstance(context: Context): SuomiKorttiDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SuomiKorttiDatabase::class.java,
                    DB_NAME
                ).build().also { INSTANCE = it }
            }
        }
    }
}
