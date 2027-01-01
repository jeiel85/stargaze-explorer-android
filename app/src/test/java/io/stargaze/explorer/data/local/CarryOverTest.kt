package io.stargaze.explorer.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import io.stargaze.explorer.data.model.PlaceCatalog
import io.stargaze.explorer.data.repository.StargazingRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Opens databases as the released versions 1.1 and 1.3 left them. Both use schema 1; they differ in
 * what they wrote (1.1 stored keys of stock pictures and its own seed rows, 1.3 stores photo files).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CarryOverTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private var db: AppDatabase? = null

    @After fun close() { db?.close(); context.deleteDatabase(AppDatabase.NAME) }

    private fun schemaOne(fill: SQLiteDatabase.() -> Unit) {
        val file = context.getDatabasePath(AppDatabase.NAME).apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { d ->
            SCHEMA_1.forEach(d::execSQL); d.fill(); d.version = 1
        }
    }

    private fun repository() = AppDatabase.open(context).also { db = it }.let { StargazingRepository(it.observationLogDao(), it.stargazingPlaceDao(), it.placeReviewDao(), it.communityPostDao()) }

    @Test
    fun `entries of 1_3 survive with every field`() = runBlocking {
        schemaOne {
            execSQL("INSERT INTO observation_logs VALUES (7,'오리온자리','2026-12-20','22:31','강릉 안반데기','삼태성이 또렷했다',4.0,'맑음','0f0e-11.jpg',0,'별지기',1797773460000)")
            execSQL("INSERT INTO stargazing_places VALUES (1,'강릉 안반데기','옛 주소','옛 설명','매우 낮음 (보틀 클래스 2)','해발 1,100m','옛 도움말',37.6256,128.9881,4.0,1)")
            execSQL("INSERT INTO place_reviews VALUES (3,1,'별지기','바람이 셌어요',4.0,1797773460001)")
            execSQL("INSERT INTO community_posts VALUES (5,'별지기','nebula',NULL,'내가 쓴 글',NULL,1797773460002,NULL,0,0)")
        }
        val r = repository(); r.runFakeSeedCleanupOnce(context); r.checkAndSeedDatabase()
        val log = r.allLogs.first().single()
        assertEquals(7, log.id); assertEquals("오리온자리", log.constellationName); assertEquals("2026-12-20", log.date); assertEquals("22:31", log.time)
        assertEquals("삼태성이 또렷했다", log.notes); assertEquals(4f, log.rating); assertEquals("맑음", log.weather); assertEquals("0f0e-11.jpg", log.photoUri)
        assertEquals("별지기", log.observerName); assertEquals(1797773460000L, log.timestamp); assertNull(log.latitude); assertNull(log.longitude)
        assertEquals("바람이 셌어요", r.allReviews.first().single().content)
        val posts = db!!.openHelper.readableDatabase.query("SELECT content FROM community_posts").use { c -> c.moveToFirst(); c.getString(0) }
        assertEquals("내가 쓴 글", posts)
    }

    @Test
    fun `places get their corrected coordinates and keep the user's rating`() = runBlocking {
        schemaOne {
            execSQL("INSERT INTO stargazing_places VALUES (1,'강릉 안반데기','옛 주소','옛 설명','매우 낮음 (보틀 클래스 2)','해발 1,100m','옛 도움말',37.6256,128.9881,4.0,1)")
            execSQL("INSERT INTO place_reviews VALUES (3,1,'나','좋아요',4.0,1)")
        }
        val r = repository(); r.runFakeSeedCleanupOnce(context); r.checkAndSeedDatabase()
        val places = r.allPlaces.first()
        assertEquals(PlaceCatalog.ALL.map { it.id }, places.map { it.id })
        assertEquals(128.7393, places.first().longitude, 1e-6); assertEquals(1, places.first().ratingCount); assertEquals("", places.first().lightPollution)
    }

    @Test
    fun `entries of 1_1 survive while its made-up rows go`() = runBlocking {
        schemaOne {
            execSQL("INSERT INTO observation_logs VALUES (1,'카시오페아자리','2026-07-01','23:10','집 앞','W가 보였다',3.5,'구름조금','sim_nebula',1,'Stargazer',1782915000000)")
            execSQL("INSERT INTO place_reviews VALUES (1,1,'은하수홀릭','지어낸 후기',5.0,1)")
            execSQL("INSERT INTO place_reviews VALUES (2,1,'나','진짜 후기',3.0,2)")
            execSQL("INSERT INTO community_posts VALUES (1,'은하수냥','comet',NULL,'지어낸 글',NULL,1,NULL,10,2)")
        }
        val r = repository(); r.runFakeSeedCleanupOnce(context); r.checkAndSeedDatabase()
        val log = r.allLogs.first().single()
        assertEquals("카시오페아자리", log.constellationName); assertEquals("sim_nebula", log.photoUri); assertTrue(log.isSynced)
        assertEquals(listOf("진짜 후기"), r.allReviews.first().map { it.content })
    }

    private companion object {
        // What Room 2.7 writes for the entities of 1.1 and 1.3.
        val SCHEMA_1 = listOf(
            "CREATE TABLE IF NOT EXISTS `observation_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `constellationName` TEXT NOT NULL, `date` TEXT NOT NULL, `time` TEXT NOT NULL, `location` TEXT NOT NULL, `notes` TEXT NOT NULL, `rating` REAL NOT NULL, `weather` TEXT NOT NULL, `photoUri` TEXT, `isSynced` INTEGER NOT NULL, `observerName` TEXT NOT NULL, `timestamp` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `stargazing_places` (`id` INTEGER NOT NULL, `name` TEXT NOT NULL, `address` TEXT NOT NULL, `description` TEXT NOT NULL, `lightPollution` TEXT NOT NULL, `altitude` TEXT NOT NULL, `tip` TEXT NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL, `ratingSum` REAL NOT NULL, `ratingCount` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE TABLE IF NOT EXISTS `place_reviews` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `placeId` INTEGER NOT NULL, `authorName` TEXT NOT NULL, `content` TEXT NOT NULL, `rating` REAL NOT NULL, `timestamp` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `community_posts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `authorName` TEXT NOT NULL, `authorAvatar` TEXT NOT NULL, `constellationName` TEXT, `content` TEXT NOT NULL, `photoUri` TEXT, `timestamp` INTEGER NOT NULL, `location` TEXT, `likesCount` INTEGER NOT NULL, `commentsCount` INTEGER NOT NULL)",
        )
    }
}
