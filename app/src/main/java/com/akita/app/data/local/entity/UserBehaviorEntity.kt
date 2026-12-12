package com.akita.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "user_behavior")
data class UserBehaviorEntity(
    @PrimaryKey val songId: String,
    val playCount: Int = 0,
)
