package com.gappulse.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Single source of truth. The UI only ever reads from here; network writes into it. */
@Database(
    entities = [SignalEntity::class, GapEntity::class, PredictionEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class GapPulseDatabase : RoomDatabase() {
    abstract fun signalDao(): SignalDao
    abstract fun gapDao(): GapDao
    abstract fun predictionDao(): PredictionDao

    companion object {
        /** v2: Inshorts-style cards need a summary, the longer body and a header image. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE signals ADD COLUMN summary TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE signals ADD COLUMN body TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE signals ADD COLUMN imageUrl TEXT")
            }
        }

        fun build(context: Context): GapPulseDatabase =
            Room.databaseBuilder(context, GapPulseDatabase::class.java, "gappulse.db")
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
