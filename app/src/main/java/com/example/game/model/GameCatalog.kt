package com.example.game.model

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.example.R

enum class CarCategory(
    val code: String,
    val title: String,
    val subtitle: String,
    val accentColor: Color,
    val baseSpeedFactor: Float
) {
    B(
        code = "GT",
        title = "GT COMBATE",
        subtitle = "Equilíbrio entre força bruta e curva precisa",
        accentColor = Color(0xFF00F0FF),
        baseSpeedFactor = 1.00f
    ),
    A(
        code = "APEX",
        title = "HYPER APEX",
        subtitle = "Protótipo aerodinâmico de alta velocidade",
        accentColor = Color(0xFFFF2E93),
        baseSpeedFactor = 1.05f
    )
}

enum class CarBodyStyle {
    VIPER_GT,
    APEX_R8
}

data class CarSpec(
    val id: String,
    val name: String,
    val manufacturer: String,
    val category: CarCategory,
    val bodyStyle: CarBodyStyle,
    val speed: Int,
    val acceleration: Int,
    val handling: Int,
    val armor: Int,
    val primaryColor: Int,
    val secondaryColor: Int,
    val neonColor: Int,
    val liveries: List<Pair<Int, Int>>
)

enum class PowerUpType(
    val title: String,
    val shortCode: String,
    val description: String,
    val colorHex: Int,
    val composeColor: Color,
    val supportsReverse: Boolean
) {
    NITRO(
        title = "NITRO",
        shortCode = "NTR",
        description = "Impulso extremo com chamas duplas e túneis de plasma",
        colorHex = 0xFF00E5FF.toInt(),
        composeColor = Color(0xFF00E5FF),
        supportsReverse = false
    ),
    SHUNT(
        title = "MÍSSIL",
        shortCode = "MSL",
        description = "Míssil teleguiado que trava no rival à frente ou atrás",
        colorHex = 0xFFFF1744.toInt(),
        composeColor = Color(0xFFFF1744),
        supportsReverse = true
    ),
    BARGE(
        title = "EMPURRÃO",
        shortCode = "EMP",
        description = "Campo de força radial que afasta rivais, capota próximos e anula ataques",
        colorHex = 0xFFFF9100.toInt(),
        composeColor = Color(0xFFFF9100),
        supportsReverse = false
    ),
    BOLT(
        title = "BOLT",
        shortCode = "BLT",
        description = "3 cargas de raio de plasma com impacto cumulativo na velocidade e equilíbrio",
        colorHex = 0xFFD500F9.toInt(),
        composeColor = Color(0xFFD500F9),
        supportsReverse = true
    ),
    SNOWBALL(
        title = "BOLA DE NEVE",
        shortCode = "NEV",
        description = "Lança nevasca ao alto e cria 3 a 5 bolas de neve gigantes à frente do líder por 10s",
        colorHex = 0xFF7CE8FF.toInt(),
        composeColor = Color(0xFF7CE8FF),
        supportsReverse = false
    ),
    MINE(
        title = "MINA",
        shortCode = "MIN",
        description = "Mina explosiva lançada atrás ou arremessada à frente",
        colorHex = 0xFFFFEA00.toInt(),
        composeColor = Color(0xFFFFEA00),
        supportsReverse = true
    ),
    SHIELD(
        title = "ESCUDO",
        shortCode = "ESC",
        description = "Barreira energética que bloqueia qualquer ataque recebido",
        colorHex = 0xFF00E676.toInt(),
        composeColor = Color(0xFF00E676),
        supportsReverse = false
    ),
    REPAIR(
        title = "REPARO",
        shortCode = "REP",
        description = "Restaura o chassi imediatamente e remove atordoamento",
        colorHex = 0xFF1DE9B6.toInt(),
        composeColor = Color(0xFF1DE9B6),
        supportsReverse = false
    )
}

enum class TrackBiome {
    COAST,
    METRO
}

data class TrackPalette(
    val skyTop: FloatArray,
    val skyHorizon: FloatArray,
    val roadSurface: FloatArray,
    val roadShoulderA: FloatArray,
    val roadShoulderB: FloatArray,
    val groundBase: FloatArray,
    val groundGrid: FloatArray,
    val propPrimary: FloatArray,
    val propSecondary: FloatArray,
    val sunColor: FloatArray
)

data class TrackControlPoint(
    val x: Float,
    val y: Float,
    val z: Float,
    val bankDeg: Float = 0f
)

data class TrackSpec(
    val id: String,
    val name: String,
    val country: String,
    val biome: TrackBiome,
    @DrawableRes val bannerRes: Int,
    val laps: Int,
    val roadHalfWidth: Float,
    val difficultyLabel: String,
    val palette: TrackPalette,
    val controlPoints: List<TrackControlPoint>
)

object GameCatalog {

    val cars: List<CarSpec> = listOf(
        CarSpec(
            id = "viper_blur_gt",
            name = "Viper GTS-R Blur",
            manufacturer = "Vitality GT",
            category = CarCategory.B,
            bodyStyle = CarBodyStyle.VIPER_GT,
            speed = 91,
            acceleration = 88,
            handling = 89,
            armor = 86,
            primaryColor = 0xFF1565FF.toInt(),
            secondaryColor = 0xFFF4F7FF.toInt(),
            neonColor = 0xFFFF2E93.toInt(),
            liveries = listOf(
                0xFF1565FF.toInt() to 0xFFF4F7FF.toInt(),
                0xFFFF2E93.toInt() to 0xFF111626.toInt(),
                0xFFFFB800.toInt() to 0xFF10141F.toInt()
            )
        ),
        CarSpec(
            id = "apex_r8_lm",
            name = "Apex R8 LMS",
            manufacturer = "Horizon Proto",
            category = CarCategory.A,
            bodyStyle = CarBodyStyle.APEX_R8,
            speed = 96,
            acceleration = 92,
            handling = 93,
            armor = 78,
            primaryColor = 0xFFFF4D29.toInt(),
            secondaryColor = 0xFF141824.toInt(),
            neonColor = 0xFF00F0FF.toInt(),
            liveries = listOf(
                0xFFFF4D29.toInt() to 0xFF141824.toInt(),
                0xFF00E5FF.toInt() to 0xFF161C2E.toInt(),
                0xFFECEFF1.toInt() to 0xFFFF2E93.toInt()
            )
        )
    )

    val tracks: List<TrackSpec> = listOf(
        TrackSpec(
            id = "sunset_coast",
            name = "Costa do Pôr do Sol",
            country = "Califórnia",
            biome = TrackBiome.COAST,
            bannerRes = R.drawable.img_track_coast,
            laps = 3,
            roadHalfWidth = 15.0f,
            difficultyLabel = "Equilibrado",
            palette = TrackPalette(
                skyTop = floatArrayOf(0.14f, 0.08f, 0.36f),
                skyHorizon = floatArrayOf(1.00f, 0.45f, 0.24f),
                roadSurface = floatArrayOf(0.16f, 0.17f, 0.23f),
                roadShoulderA = floatArrayOf(1.00f, 0.22f, 0.34f),
                roadShoulderB = floatArrayOf(0.95f, 0.95f, 0.98f),
                groundBase = floatArrayOf(0.08f, 0.48f, 0.56f),
                groundGrid = floatArrayOf(0.88f, 0.62f, 0.32f),
                propPrimary = floatArrayOf(0.12f, 0.72f, 0.38f),
                propSecondary = floatArrayOf(0.42f, 0.24f, 0.14f),
                sunColor = floatArrayOf(1.00f, 0.86f, 0.36f)
            ),
            controlPoints = listOf(
                TrackControlPoint(0f, 0f, 0f, 0f),
                TrackControlPoint(0f, 1.5f, 260f, 0f),
                TrackControlPoint(110f, 5.0f, 480f, -4f),
                TrackControlPoint(320f, 8.0f, 580f, -6f),
                TrackControlPoint(520f, 5.0f, 430f, -4f),
                TrackControlPoint(560f, 1.0f, 160f, 3f),
                TrackControlPoint(440f, 0f, -110f, 5f),
                TrackControlPoint(260f, 2.5f, -270f, -4f),
                TrackControlPoint(80f, 1.0f, -260f, -2f),
                TrackControlPoint(0f, 0f, -140f, 0f)
            )
        ),
        TrackSpec(
            id = "neon_metro",
            name = "Via Expressa Neon",
            country = "Tóquio",
            biome = TrackBiome.METRO,
            bannerRes = R.drawable.img_track_metro,
            laps = 3,
            roadHalfWidth = 15.0f,
            difficultyLabel = "Alta Velocidade",
            palette = TrackPalette(
                skyTop = floatArrayOf(0.03f, 0.04f, 0.14f),
                skyHorizon = floatArrayOf(0.55f, 0.10f, 0.56f),
                roadSurface = floatArrayOf(0.11f, 0.12f, 0.19f),
                roadShoulderA = floatArrayOf(0.00f, 0.94f, 1.00f),
                roadShoulderB = floatArrayOf(1.00f, 0.18f, 0.58f),
                groundBase = floatArrayOf(0.06f, 0.08f, 0.16f),
                groundGrid = floatArrayOf(0.14f, 0.18f, 0.34f),
                propPrimary = floatArrayOf(0.14f, 0.16f, 0.32f),
                propSecondary = floatArrayOf(0.00f, 0.92f, 1.00f),
                sunColor = floatArrayOf(1.00f, 0.22f, 0.62f)
            ),
            controlPoints = listOf(
                TrackControlPoint(0f, 0f, 0f, 0f),
                TrackControlPoint(0f, 2.0f, 280f, 0f),
                TrackControlPoint(-150f, 7.0f, 500f, 5f),
                TrackControlPoint(-390f, 9.0f, 440f, 6f),
                TrackControlPoint(-460f, 4.0f, 160f, 4f),
                TrackControlPoint(-280f, 2.0f, -20f, -4f),
                TrackControlPoint(-310f, 0f, -240f, 5f),
                TrackControlPoint(-120f, 1.5f, -370f, 4f),
                TrackControlPoint(30f, 0.5f, -230f, -2f)
            )
        )
    )

    fun carById(id: String): CarSpec = cars.firstOrNull { it.id == id } ?: cars.first()
    fun trackById(id: String): TrackSpec = tracks.firstOrNull { it.id == id } ?: tracks.first()
}
