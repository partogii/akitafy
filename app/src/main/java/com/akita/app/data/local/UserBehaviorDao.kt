package com.akita.app.data.local

import androidx.room.Dao
import androidx.room.Query
import com.akita.app.data.local.entity.UserBehaviorEntity

@Dao
interface UserBehaviorDao {
    @Query("SELECT * FROM user_behavior WHERE songId = :songId")
    suspend fun get(songId: String): UserBehaviorEntity?

    @Query("SELECT * FROM user_behavior")
    suspend fun all(): List<UserBehaviorEntity>
}
