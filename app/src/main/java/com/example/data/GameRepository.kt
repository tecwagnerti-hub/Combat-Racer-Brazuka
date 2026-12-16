package com.example.data

import com.example.data.db.CarProgressEntity
import com.example.data.db.EventProgressEntity
import com.example.data.db.GameDao
import com.example.data.db.PlayerProfileEntity
import com.example.game.model.ControlScheme
import com.example.game.model.GameCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class GameRepository(private val dao: GameDao) {

    val profileFlow: Flow<PlayerProfileEntity> = dao.observeProfile().map { prof ->
        val base = prof ?: PlayerProfileEntity()
        val validCar = GameCatalog.carById(base.selectedCarId).id
        if (validCar != base.selectedCarId) base.copy(selectedCarId = validCar) else base
    }

    val eventProgressFlow: Flow<Map<String, EventProgressEntity>> =
        dao.observeAllEventProgress().map { list -> list.associateBy { it.eventId } }

    suspend fun ensureInitialized() {
        val current = dao.getProfileOnce()
        if (current == null) {
            dao.upsertProfile(PlayerProfileEntity(selectedCarId = GameCatalog.cars.first().id))
        } else if (GameCatalog.cars.none { it.id == current.selectedCarId }) {
            dao.upsertProfile(current.copy(selectedCarId = GameCatalog.cars.first().id, selectedLiveryIndex = 0))
        }
    }

    suspend fun selectCar(carId: String, liveryIndex: Int) {
        val current = dao.getProfileOnce() ?: PlayerProfileEntity()
        dao.upsertProfile(current.copy(selectedCarId = carId, selectedLiveryIndex = liveryIndex))
        val carProg = dao.getCarProgressOnce(carId) ?: CarProgressEntity(carId = carId)
        dao.upsertCarProgress(carProg.copy(liveryIndex = liveryIndex))
    }

    suspend fun setControlScheme(scheme: ControlScheme) {
        val current = dao.getProfileOnce() ?: PlayerProfileEntity()
        dao.upsertProfile(current.copy(controlScheme = scheme.name))
    }

    suspend fun setGyroSensitivity(sensitivity: Float) {
        val current = dao.getProfileOnce() ?: PlayerProfileEntity()
        dao.upsertProfile(current.copy(gyroSensitivity = sensitivity.coerceIn(0.6f, 2.2f)))
    }

    suspend fun setAudioVibration(soundEnabled: Boolean, vibrationEnabled: Boolean) {
        val current = dao.getProfileOnce() ?: PlayerProfileEntity()
        dao.upsertProfile(
            current.copy(
                soundEnabled = soundEnabled,
                vibrationEnabled = vibrationEnabled
            )
        )
    }

    suspend fun setAutoAccelerate(enabled: Boolean) {
        val current = dao.getProfileOnce() ?: PlayerProfileEntity()
        dao.upsertProfile(current.copy(autoAccelerate = enabled))
    }

    suspend fun recordRaceResult(
        eventKey: String,
        carId: String,
        rank: Int,
        bestLapMs: Long,
        fansEarned: Int,
        wrecksScored: Int
    ) {
        val profile = dao.getProfileOnce() ?: PlayerProfileEntity()
        val podiumBonus = when (rank) {
            1 -> 900
            2 -> 600
            3 -> 400
            else -> 150
        }
        val earnedTotalFans = fansEarned + podiumBonus
        val lightsForRace = when (rank) {
            1 -> 5
            2 -> 4
            3 -> 3
            in 4..6 -> 2
            else -> 1
        }

        val existingEvent = dao.getEventProgressOnce(eventKey)
        val prevLights = existingEvent?.lightsEarned ?: 0
        val newLights = maxOf(prevLights, lightsForRace)
        val lightDelta = (newLights - prevLights).coerceAtLeast(0)

        val prevBestRank = existingEvent?.bestRank ?: 12
        val newBestRank = minOf(prevBestRank, rank)
        val prevBestLap = existingEvent?.bestLapMs ?: 0L
        val newBestLap = when {
            bestLapMs <= 0L -> prevBestLap
            prevBestLap <= 0L -> bestLapMs
            else -> minOf(prevBestLap, bestLapMs)
        }

        dao.upsertEventProgress(
            EventProgressEntity(
                eventId = eventKey,
                bestRank = newBestRank,
                bestLapMs = newBestLap,
                lightsEarned = newLights,
                completed = rank <= 3 || (existingEvent?.completed == true)
            )
        )

        val carProg = dao.getCarProgressOnce(carId) ?: CarProgressEntity(carId = carId)
        dao.upsertCarProgress(
            carProg.copy(
                racesRun = carProg.racesRun + 1,
                wins = carProg.wins + if (rank == 1) 1 else 0,
                wrecksScored = carProg.wrecksScored + wrecksScored,
                fansEarned = carProg.fansEarned + earnedTotalFans
            )
        )

        dao.upsertProfile(
            profile.copy(
                totalFans = profile.totalFans + earnedTotalFans,
                totalLights = profile.totalLights + lightDelta
            )
        )
    }
}
