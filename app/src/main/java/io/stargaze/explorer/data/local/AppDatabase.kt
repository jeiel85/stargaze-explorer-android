package io.stargaze.explorer.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import io.stargaze.explorer.data.model.CommunityPost
import io.stargaze.explorer.data.model.ObservationLog
import io.stargaze.explorer.data.model.PlaceReview
import io.stargaze.explorer.data.model.StargazingPlace

@Database(
    entities = [
        ObservationLog::class,
        StargazingPlace::class,
        PlaceReview::class,
        CommunityPost::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun observationLogDao(): ObservationLogDao
    abstract fun stargazingPlaceDao(): StargazingPlaceDao
    abstract fun placeReviewDao(): PlaceReviewDao
    abstract fun communityPostDao(): CommunityPostDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        const val NAME = "star_guide_database"

        /** 2.0 remembers where an entry was made, so its sky can be shown again. Nothing else changes. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE observation_logs ADD COLUMN latitude REAL")
                db.execSQL("ALTER TABLE observation_logs ADD COLUMN longitude REAL")
            }
        }

        fun getDatabase(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) { INSTANCE ?: open(context).also { INSTANCE = it } }

        /**
         * There is no destructive fallback on purpose: a schema change without a migration must fail
         * loudly in tests instead of silently deleting the journal.
         */
        internal fun open(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME)
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
