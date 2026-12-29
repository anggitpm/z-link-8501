package com.myair.manager.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [SignalHistoryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class MyAirDatabase : RoomDatabase() {

    abstract fun signalHistoryDao(): SignalHistoryDao

    companion object {
        @Volatile
        private var instance: MyAirDatabase? = null

        fun getInstance(context: Context): MyAirDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    MyAirDatabase::class.java,
                    "myair_manager.db"
                ).build().also { instance = it }
            }
    }
}
