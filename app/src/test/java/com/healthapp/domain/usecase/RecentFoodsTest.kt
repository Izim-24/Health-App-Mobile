package com.healthapp.domain.usecase

import com.healthapp.domain.model.Food
import com.healthapp.domain.model.RecentFood
import org.junit.Assert.assertEquals
import org.junit.Test

class RecentFoodsTest {
    private fun food(id: String) = Food(id, "Món $id", 100, 1.0, 1.0, 1.0, 0.0, 0.0, 0)

    @Test fun newestFirst_duplicatesKeepTheNewestPortion() {
        val eaten = listOf(RecentFood(food("pho"), 500), RecentFood(food("com"), 200), RecentFood(food("pho"), 350))
        assertEquals(listOf("pho" to 500, "com" to 200), RecentFoods.pick(eaten, 8).map { it.food.id to it.portionGrams })
    }

    @Test fun limited() {
        val eaten = (1..12).map { RecentFood(food("f$it"), 100) }
        assertEquals((1..8).map { "f$it" }, RecentFoods.pick(eaten, 8).map { it.food.id })
    }

    @Test fun zeroGramPortions_skipped() {
        assertEquals(emptyList<RecentFood>(), RecentFoods.pick(listOf(RecentFood(food("x"), 0)), 8))
    }
}
