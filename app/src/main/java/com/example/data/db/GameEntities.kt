package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.game.model.ControlScheme
import com.example.game.model.SplitLayout

@Entity(tableName = "player_profile")
data class PlayerProfileEntity(
    @PrimaryKey val id: Int = 1,
    val driverName: String = "PILOTO PRO",
    val totalFans: Int = 0,
    val totalLights: Int = 0,
    val selectedCarId: String = "d_kuro_drift",
    val selectedLiveryIndex: Int = 0,
    val controlScheme: String = ControlScheme.BUTTONS.name,
    val gyroSensitivity: Float = 1.25f,
    val splitLayout: String = SplitLayout.SIDE_BY_SIDE.name,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val autoAccelerate: Boolean = true
)

@Entity(tableName = "car_progress")
data class CarProgressEntity(
    @PrimaryKey val carId: String,
    val liveryIndex: Int = 0,
    val racesRun: Int = 0,
    val wins: Int = 0,
    val wrecksScored: Int = 0,
    val fansEarned: Int = 0
)

@Entity(tableName = "event_progress")
data class EventProgressEntity(
    @PrimaryKey val eventId: String,
    val bestRank: Int = 12,
    val bestLapMs: Long = 0L,
    val lightsEarned: Int = 0,
    val completed: Boolean = false
)
