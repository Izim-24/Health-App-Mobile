package com.healthapp.presentation.viewmodel

import com.healthapp.domain.model.Food
import com.healthapp.domain.model.Meal
import com.healthapp.domain.model.NutritionSummary
import com.healthapp.domain.model.RecentFood
import com.healthapp.domain.repository.AccountSession
import com.healthapp.domain.repository.NutritionRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Copy is slow to show up (Room re-query), so a second tap must not start a second copy. */
private class SlowCopyRepo : NutritionRepository {
    var copies = 0
    val release = CompletableDeferred<Unit>()
    override suspend fun copyMeals(userId: String, from: String, to: String): Result<Int> { copies++; release.await(); return Result.success(2) }
    override suspend fun mealCount(userId: String, date: String) = 2
    override suspend fun recentFoods(userId: String, limit: Int) = emptyList<RecentFood>()
    override fun observeMealsByDate(userId: String, date: String): Flow<List<Meal>> = flowOf(emptyList())
    override suspend fun getNutritionSummary(userId: String, date: String) = Result.success(NutritionSummary(date))
    override suspend fun searchFoods(query: String, online: Boolean) = Result.success(emptyList<Food>())
    override suspend fun addMeal(userId: String, meal: Meal) = Result.success(meal)
    override suspend fun updateMeal(userId: String, meal: Meal) = Result.success(Unit)
    override suspend fun deleteMeal(mealId: String) = Result.success(Unit)
    override suspend fun getMeal(mealId: String): Result<Meal> = Result.failure(NoSuchElementException())
    override suspend fun addCustomFood(food: Food) = Result.success(food)
    override suspend fun seedDefaultFoods() = Result.success(Unit)
}

class NutritionCopyTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun doubleTap_copiesOnce_andShowsProgress() {
        val repo = SlowCopyRepo()
        val vm = NutritionViewModel(repo, object : AccountSession { override suspend fun getCurrentAccountId() = "acc" })
        vm.copyYesterday()
        vm.copyYesterday()
        assertEquals(1, repo.copies)
        assertTrue(vm.uiState.value.copying)
        repo.release.complete(Unit)
        assertFalse(vm.uiState.value.copying)
    }
}
