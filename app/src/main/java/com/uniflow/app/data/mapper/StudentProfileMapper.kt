package com.uniflow.app.data.mapper

import com.uniflow.app.data.local.profile.StudentProfileEntity
import com.uniflow.app.domain.model.StudentProfile
import java.time.Instant

internal fun StudentProfileEntity.toDomain(): StudentProfile = StudentProfile(
    id = id,
    displayName = displayName,
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
)

internal fun StudentProfile.toEntity(): StudentProfileEntity = StudentProfileEntity(
    id = id,
    displayName = displayName,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
)
