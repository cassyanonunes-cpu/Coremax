package com.coremax.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ChangeRecordEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class CoreMaxDatabase : RoomDatabase() {

    abstract fun changeRecordDao(): ChangeRecordDao

    companion object {
        private const val DATABASE_NAME = "coremax.db"

        fun build(context: Context): CoreMaxDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                CoreMaxDatabase::class.java,
                DATABASE_NAME,
            ).build()
    }
}
