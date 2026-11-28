package com.healthapp.domain.usecase

import com.healthapp.domain.model.RecentFood

object RecentFoods {
    const val LIMIT = 8

    /** [eaten] newest first; each food once (its newest portion), at most [limit]. */
    fun pick(eaten: List<RecentFood>, limit: Int = LIMIT): List<RecentFood> =
        eaten.filter { it.portionGrams > 0 }.distinctBy { it.food.id }.take(limit)
}
