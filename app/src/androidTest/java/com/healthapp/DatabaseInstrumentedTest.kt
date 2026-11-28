package com.healthapp

import kotlinx.coroutines.async
import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.healthapp.data.local.HealthDatabase
import com.healthapp.data.remote.OpenFoodFactsApi
import com.healthapp.data.remote.OpenFoodFactsSearchResponse
import com.healthapp.data.repository.MoodRepositoryImpl
import com.healthapp.data.repository.NutritionRepositoryImpl
import com.healthapp.domain.model.Food
import com.healthapp.domain.model.Meal
import com.healthapp.domain.model.MealItem
import com.healthapp.domain.model.MealType
import com.healthapp.domain.repository.AccountSession
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalDateTime

/** Runs on a device/emulator against real SQLite. */
@RunWith(AndroidJUnit4::class)
class DatabaseInstrumentedTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dbName = "migration-test"

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), HealthDatabase::class.java, emptyList(), FrameworkSQLiteOpenHelperFactory())

    @After fun cleanup() { context.deleteDatabase(dbName) }

    /** v4 -> v5 keeps existing data, adds mood_entries, drops the unused ai_analyses table; schema must match 5.json. */
    @Test fun migrate4To5_keepsDataAndMatchesSchema() {
        helper.createDatabase(dbName, 4).apply {
            execSQL("INSERT INTO meals (id, accountId, mealType, mealDate, totalCalories, totalProtein, totalCarbs, totalFat, totalFiber, totalSugar, totalSodium, notes, imageUri, createdAt, updatedAt) VALUES ('m1','acc','LUNCH','2026-11-20',650,32,80,22,0,0,0,NULL,NULL,'2026-11-20T12:00','2026-11-20T12:00')")
            execSQL("INSERT INTO medications (id, accountId, name, dosage, instructions, times, daysOfWeek, startDate, endDate, isActive, createdAt) VALUES ('d1','acc','Vitamin D3','1000 IU',NULL,'08:00',NULL,'2026-11-01',NULL,1,'2026-11-01T08:00')")
            execSQL("INSERT INTO ai_analyses (id, accountId, analysisType, result, createdAt) VALUES ('a1','acc','NUTRITION','{}','2026-11-01T08:00')")
            close()
        }
        // validateDroppedTables = true: fails if any table not in 5.json (e.g. ai_analyses) is still there.
        val db = helper.runMigrationsAndValidate(dbName, 5, true, HealthDatabase.MIGRATION_4_5)
        db.query("SELECT totalCalories FROM meals WHERE id = 'm1'").use { c -> assertTrue(c.moveToFirst()); assertEquals(650, c.getInt(0)) }
        db.query("SELECT name FROM medications WHERE id = 'd1'").use { c -> assertTrue(c.moveToFirst()); assertEquals("Vitamin D3", c.getString(0)) }
        db.query("SELECT COUNT(*) FROM mood_entries").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
        db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='ai_analyses'").use { c -> assertFalse(c.moveToFirst()) }
    }

    @Test fun migrate5To6_addsSupplyColumns_existingMedsNotTracked() {
        helper.createDatabase(dbName, 5).apply {
            execSQL("INSERT INTO medications (id, accountId, name, dosage, instructions, times, daysOfWeek, startDate, endDate, isActive, createdAt) VALUES ('d1','acc','Vitamin D3','1000 IU',NULL,'08:00',NULL,'2026-11-01',NULL,1,'2026-11-01T08:00')")
            close()
        }
        val db = helper.runMigrationsAndValidate(dbName, 6, true, HealthDatabase.MIGRATION_5_6)
        db.query("SELECT pillsLeft, pillsPerDose FROM medications WHERE id = 'd1'").use { c ->
            assertTrue(c.moveToFirst()); assertTrue(c.isNull(0)); assertEquals(1, c.getInt(1))
        }
    }

    @Test fun migrate6To7_addsGlucoseContextAndEmergencyColumns_existingRowsNull() {
        helper.createDatabase(dbName, 6).apply {
            execSQL("INSERT INTO vital_logs (id, accountId, type, value, secondaryValue, unit, source, recordedAt) VALUES ('v1','acc','GLUCOSE',98.0,NULL,'mg/dL','MANUAL','2026-11-02T07:00')")
            execSQL("INSERT INTO user_profiles (id, accountId, fullName, dateOfBirth, gender, height, weight, activityLevel, targetCalories, targetProtein, targetCarbs, targetFat, createdAt, updatedAt) VALUES ('p1','acc','A','1990-01-01','MALE',170,65.0,'SEDENTARY',2000,100.0,250.0,60.0,'2026-11-01T08:00','2026-11-01T08:00')")
            close()
        }
        val db = helper.runMigrationsAndValidate(dbName, 7, true, HealthDatabase.MIGRATION_6_7)
        db.query("SELECT value, context FROM vital_logs WHERE id = 'v1'").use { c ->
            assertTrue(c.moveToFirst()); assertEquals(98.0, c.getDouble(0), 0.0); assertTrue(c.isNull(1))
        }
        db.query("SELECT fullName, bloodType, allergies, conditions, emergencyName, emergencyPhone FROM user_profiles WHERE id = 'p1'").use { c ->
            assertTrue(c.moveToFirst()); assertEquals("A", c.getString(0)); (1..5).forEach { assertTrue(c.isNull(it)) }
        }
    }

    /** The app opens an old v4 file through the full migration chain without falling back to destroying data. */
    @Test fun appDatabaseOpensFromV4WithAllMigrations() {
        helper.createDatabase(dbName, 4).close()
        val db = Room.databaseBuilder(context, HealthDatabase::class.java, dbName).addMigrations(*HealthDatabase.ALL_MIGRATIONS).build()
        db.openHelper.writableDatabase.query("PRAGMA user_version").use { c -> c.moveToFirst(); assertEquals(7, c.getInt(0)) }
        db.close()
    }

    /**
     * Regression test: the meal list observes only the meals table, so a meal must become visible
     * together with its items (the bug showed "Bữa ăn · 0 g" right after saving).
     */
    /** "Copy yesterday" copies meals with their items once; pressing it again does nothing. */
    @Test fun copyMeals_copiesItemsOnce_neverDuplicates() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, HealthDatabase::class.java).build()
        val noNetwork = object : OpenFoodFactsApi {
            override suspend fun searchProducts(query: String, simple: Int, action: String, json: Int, pageSize: Int, fields: String): OpenFoodFactsSearchResponse =
                throw java.io.IOException("offline")
        }
        val repo = NutritionRepositoryImpl(db.foodDao(), db.mealDao(), db.mealItemDao(), db.userProfileDao(), noNetwork, com.healthapp.data.food.VietnameseFoodLibrary(context))
        val t = java.time.LocalDateTime.of(2026, 11, 27, 7, 0)
        db.mealItemDao().insertMealItem(com.healthapp.data.local.entity.MealItemEntity("i1", "m1", "f1", 1.0, 500, 450, 20.0, 60.0, 10.0, 2.0, 3.0, 800))
        db.mealDao().insertMeal(com.healthapp.data.local.entity.MealEntity("m1", "acc", "BREAKFAST", "2026-11-27", 450, 20.0, 60.0, 10.0, 2.0, 3.0, 800, null, null, t, t))
        assertEquals(1, repo.copyMeals("acc", "2026-11-27", "2026-11-28").getOrThrow())
        assertEquals(0, repo.copyMeals("acc", "2026-11-27", "2026-11-28").getOrThrow())
        val today = db.mealDao().getMealsByDate("acc", "2026-11-28")
        assertEquals(1, today.size)
        assertEquals(450, today.single().totalCalories)
        assertEquals(500, db.mealItemDao().getMealItemsByMealId(today.single().id).single().portionGrams)
        db.close()
    }

    /** Two copies racing (double tap while another write runs): the transaction lets only one of them copy. */
    @Test fun copyMeals_concurrentCalls_copyOnce() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, HealthDatabase::class.java).build()
        val t = java.time.LocalDateTime.of(2026, 11, 27, 7, 0)
        (1..3).forEach { n ->
            db.mealItemDao().insertMealItem(com.healthapp.data.local.entity.MealItemEntity("i$n", "m$n", "f1", 1.0, 100, 100, 1.0, 1.0, 1.0, 0.0, 0.0, 0))
            db.mealDao().insertMeal(com.healthapp.data.local.entity.MealEntity("m$n", "acc", "LUNCH", "2026-11-27", 100, 1.0, 1.0, 1.0, 0.0, 0.0, 0, null, null, t, t))
        }
        val now = java.time.LocalDateTime.of(2026, 11, 28, 12, 0)
        val copied: List<Int> = kotlinx.coroutines.coroutineScope {
            (1..4).map { async(kotlinx.coroutines.Dispatchers.IO) { db.mealDao().copyDay("acc", "2026-11-27", "2026-11-28", now) } }
                .map { it.await() }
        }
        assertEquals(3, copied.sum())
        assertEquals(3, db.mealDao().getMealsByDate("acc", "2026-11-28").size)
        db.close()
    }

    /** "pho bo" (no accents, no network) finds the built-in "Phở bò", sized as one bowl. */
    @Test fun searchFoods_findsBuiltInVietnameseDish_withoutAccentsOffline() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, HealthDatabase::class.java).build()
        val noNetwork = object : OpenFoodFactsApi {
            override suspend fun searchProducts(query: String, simple: Int, action: String, json: Int, pageSize: Int, fields: String): OpenFoodFactsSearchResponse =
                throw java.io.IOException("offline")
        }
        val repo = NutritionRepositoryImpl(db.foodDao(), db.mealDao(), db.mealItemDao(), db.userProfileDao(), noNetwork, com.healthapp.data.food.VietnameseFoodLibrary(context))
        val found = repo.searchFoods("pho bo").getOrThrow()
        assertEquals("Phở bò", found.first().name)
        assertEquals(500, found.first().servingSize)
        assertEquals(450, found.first().calories) // 90 kcal/100 g × 500 g
        assertEquals("Phở bò", repo.searchFoods("PHỞ BÒ").getOrThrow().first().name)
        db.close()
    }

    @Test fun addMeal_firstEmissionAlreadyHasItems() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, HealthDatabase::class.java).build()
        val noNetwork = object : OpenFoodFactsApi {
            override suspend fun searchProducts(query: String, simple: Int, action: String, json: Int, pageSize: Int, fields: String): OpenFoodFactsSearchResponse =
                throw UnsupportedOperationException()
        }
        val repo = NutritionRepositoryImpl(db.foodDao(), db.mealDao(), db.mealItemDao(), db.userProfileDao(), noNetwork, com.healthapp.data.food.VietnameseFoodLibrary(context))
        val food = Food("f1", "Phở bò", 450, 28.0, 55.0, 12.0, 0.0, 0.0, 0, 500, "USER_CREATED")
        repo.addCustomFood(food)
        val item = MealItem("i1", food, 1.0, 500, 450, 28.0, 55.0, 12.0, 0.0, 0.0, 0)
        val today = LocalDate.now().toString()
        repo.addMeal("acc", Meal("m1", MealType.BREAKFAST, today, 450, 28.0, 55.0, 12.0, 0.0, 0.0, 0, listOf(item), createdAt = LocalDateTime.now()))
        val meals = repo.observeMealsByDate("acc", today).first { it.isNotEmpty() }
        assertEquals(listOf("Phở bò"), meals.single().items.map { it.food.name })
        db.close()
    }

    /** Check-ins saved by older versions in SharedPreferences are moved into Room once, then removed. */
    @Test fun moodRepository_importsLegacySharedPreferencesOnce() = runBlocking {
        val prefs = context.getSharedPreferences(MoodRepositoryImpl.LEGACY_PREFS, Context.MODE_PRIVATE)
        prefs.edit().putString("entries", """{"2026-11-19":{"mood":"Vui","stress":3,"note":"đi dạo"},"bad-date":{"mood":"x"}}""").commit()
        val db = Room.inMemoryDatabaseBuilder(context, HealthDatabase::class.java).build()
        val repo = MoodRepositoryImpl(context, db.moodDao(), object : AccountSession { override suspend fun getCurrentAccountId() = "acc" })
        val entries = repo.observeEntries().first()
        assertEquals(1, entries.size) // malformed date skipped
        assertEquals("Vui", entries.single().mood)
        assertEquals("đi dạo", entries.single().note)
        assertNull(prefs.getString("entries", null))
        db.close()
    }
}
