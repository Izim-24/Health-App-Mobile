package com.healthapp.data.repository

import com.healthapp.data.local.dao.UserProfileDao
import com.healthapp.data.local.entity.UserProfileEntity
import com.healthapp.domain.model.ActivityLevel
import com.healthapp.domain.model.Gender
import com.healthapp.domain.model.HealthProfile
import com.healthapp.domain.repository.ProfileRepository
import java.time.LocalDateTime
import java.util.UUID
import javax.inject.Inject

class ProfileRepositoryImpl @Inject constructor(
    private val dao: UserProfileDao
) : ProfileRepository, com.healthapp.domain.repository.EmergencyRepository {

    override suspend fun getProfile(accountId: String): HealthProfile? = dao.getProfileByAccountId(accountId)?.let { e ->
        HealthProfile(
            fullName = e.fullName,
            dateOfBirth = e.dateOfBirth,
            gender = runCatching { Gender.valueOf(e.gender) }.getOrNull(),
            heightCm = e.height,
            weightKg = e.weight,
            activityLevel = runCatching { ActivityLevel.valueOf(e.activityLevel) }.getOrNull(),
            targetCalories = e.targetCalories,
            targetProtein = e.targetProtein,
            targetCarbs = e.targetCarbs,
            targetFat = e.targetFat
        )
    }

    /** Upsert that keeps the row id and creation time of an existing profile. */
    override suspend fun saveProfile(accountId: String, profile: HealthProfile) {
        val existing = dao.getProfileByAccountId(accountId)
        val now = LocalDateTime.now()
        dao.insertProfile(
            UserProfileEntity(
                id = existing?.id ?: UUID.randomUUID().toString(),
                accountId = accountId,
                fullName = profile.fullName,
                dateOfBirth = profile.dateOfBirth,
                gender = profile.gender?.name.orEmpty(),
                height = profile.heightCm,
                weight = profile.weightKg,
                activityLevel = profile.activityLevel?.name.orEmpty(),
                targetCalories = profile.targetCalories,
                targetProtein = profile.targetProtein,
                targetCarbs = profile.targetCarbs,
                targetFat = profile.targetFat,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
                // The profile form doesn't edit the emergency card; keep it.
                bloodType = existing?.bloodType, allergies = existing?.allergies, conditions = existing?.conditions,
                emergencyName = existing?.emergencyName, emergencyPhone = existing?.emergencyPhone
            )
        )
    }

    override suspend fun getEmergency(accountId: String): com.healthapp.domain.model.EmergencyInfo =
        dao.getProfileByAccountId(accountId)?.let { e ->
            com.healthapp.domain.model.EmergencyInfo(
                e.bloodType.orEmpty(), e.allergies.orEmpty(), e.conditions.orEmpty(), e.emergencyName.orEmpty(), e.emergencyPhone.orEmpty()
            )
        } ?: com.healthapp.domain.model.EmergencyInfo()

    /** Saved on the profile row; a blank row is created when the user has no profile yet. */
    override suspend fun saveEmergency(accountId: String, info: com.healthapp.domain.model.EmergencyInfo) {
        val now = LocalDateTime.now()
        val base = dao.getProfileByAccountId(accountId) ?: UserProfileEntity(
            id = UUID.randomUUID().toString(), accountId = accountId, fullName = "", dateOfBirth = "", gender = "", height = 0,
            weight = 0.0, activityLevel = "", targetCalories = 0, targetProtein = 0.0, targetCarbs = 0.0, targetFat = 0.0,
            createdAt = now, updatedAt = now
        )
        fun clean(s: String) = s.trim().take(200).ifBlank { null }
        dao.insertProfile(base.copy(
            bloodType = clean(info.bloodType), allergies = clean(info.allergies), conditions = clean(info.conditions),
            emergencyName = clean(info.contactName), emergencyPhone = clean(info.contactPhone), updatedAt = now
        ))
    }
}
