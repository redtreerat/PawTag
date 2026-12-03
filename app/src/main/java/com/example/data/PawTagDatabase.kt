package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [MyFursonaEntity::class, TaggedFursonaEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class PawTagDatabase : RoomDatabase() {
    abstract fun pawTagDao(): PawTagDao

    companion object {
        @Volatile
        private var INSTANCE: PawTagDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE my_fursonas ADD COLUMN avatarUrl TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE my_fursonas ADD COLUMN refImageUrlsJson TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE tagged_fursonas ADD COLUMN avatarUrl TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tagged_fursonas ADD COLUMN refImageUrlsJson TEXT NOT NULL DEFAULT '[]'")
            }
        }

        fun getInstance(context: Context): PawTagDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PawTagDatabase::class.java,
                    "pawtag_local.db",
                ).addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
