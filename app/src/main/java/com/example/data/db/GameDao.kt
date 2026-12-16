package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface GameDao {
    @Query("SELECT * FROM player_profile WHERE id = 1")
    fun observeProfile(): Flow<PlayerProfileEntity?>

    @Query("SELECT * FROM player_profile WHERE id = 1")
    suspend fun getProfileOnce(): PlayerProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: PlayerProfileEntity)

    @Query("SELECT * FROM car_progress")
    fun observeAllCarProgress(): Flow<List<CarProgressEntity>>

    @Query("SELECT * FROM car_progress WHERE carId = :carId")
    suspend fun getCarProgressOnce(carId: String): CarProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCarProgress(progress: CarProgressEntity)

    @Query("SELECT * FROM event_progress")
    fun observeAllEventProgress(): Flow<List<EventProgressEntity>>

    @Query("SELECT * FROM event_progress WHERE eventId = :eventId")
    suspend fun getEventProgressOnce(eventId: String): EventProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEventProgress(progress: EventProgressEntity)
}
