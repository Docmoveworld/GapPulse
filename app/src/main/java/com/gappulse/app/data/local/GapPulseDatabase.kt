package com.gappulse.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/** Single source of truth. The UI only ever reads from here; network writes into it. */
@Database(
    entities = [SignalEntity::class, GapEntity::class, PredictionEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class GapPulseDatabase : RoomDatabase() {
    abstract fun signalDao(): SignalDao
    abstract fun gapDao(): GapDao
    abstract fun predictionDao(): PredictionDao

    companion object {
        fun build(context: Context): GapPulseDatabase =
            Room.databaseBuilder(context, GapPulseDatabase::class.java, "gappulse.db")
                .build()
    }
}
