package com.example.game.render

import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.game.model.CarBodyStyle
import com.example.game.model.CarSpec
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class GarageCarPreviewRenderer : GLSurfaceView.Renderer {

    @Volatile
    var carSpec: CarSpec? = null

    @Volatile
    var liveryIndex: Int = 0

    private var program = 0
    private var uMvpLoc = -1
    private var uModelLoc = -1
    private var uUseTintLoc = -1
    private var uBodyColorLoc = -1
    private var uAccentColorLoc = -1
    private var uNeonColorLoc = -1
    private var uEyePosLoc = -1
    private var aPosLoc = -1
    private var aNormalLoc = -1
    private var aColorLoc = -1

    private val carMeshes = HashMap<CarBodyStyle, MeshBuilder.MeshData>()
    private val carVbos = HashMap<CarBodyStyle, Int>()
    private var wheelMesh: MeshBuilder.MeshData? = null
    private var wheelVbo = 0
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val wheelX = floatArrayOf(
        -CarMeshBuilder.WHEEL_FRONT_X,
        CarMeshBuilder.WHEEL_FRONT_X,
        -CarMeshBuilder.WHEEL_REAR_X,
        CarMeshBuilder.WHEEL_REAR_X
    )
    private val wheelZ = floatArrayOf(
        CarMeshBuilder.WHEEL_FRONT_Z,
        CarMeshBuilder.WHEEL_FRONT_Z,
        CarMeshBuilder.WHEEL_REAR_Z,
        CarMeshBuilder.WHEEL_REAR_Z
    )

    private var angleDeg = 28f
    private var lastNs = System.nanoTime()

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_BLEND)
        // Match ObsidianSurface (#111625) so SurfaceView stays opaque without BLAST translucent layer resync errors
        GLES30.glClearColor(0.067f, 0.086f, 0.145f, 1f)
        program = createProgram(VS, FS)

        uMvpLoc = GLES30.glGetUniformLocation(program, "uMvp")
        uModelLoc = GLES30.glGetUniformLocation(program, "uModel")
        uUseTintLoc = GLES30.glGetUniformLocation(program, "uUseTint")
        uBodyColorLoc = GLES30.glGetUniformLocation(program, "uBodyColor")
        uAccentColorLoc = GLES30.glGetUniformLocation(program, "uAccentColor")
        uNeonColorLoc = GLES30.glGetUniformLocation(program, "uNeonColor")
        uEyePosLoc = GLES30.glGetUniformLocation(program, "uEyePos")
        aPosLoc = GLES30.glGetAttribLocation(program, "aPos")
        aNormalLoc = GLES30.glGetAttribLocation(program, "aNormal")
        aColorLoc = GLES30.glGetAttribLocation(program, "aColor")

        CarBodyStyle.entries.forEach { style ->
            val mesh = MeshBuilder.buildCarBodyMesh(style)
            carMeshes[style] = mesh
            carVbos[style] = uploadVbo(mesh)
        }
        val wm = MeshBuilder.buildWheelMesh()
        wheelMesh = wm
        wheelVbo = uploadVbo(wm)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, w, h)
        val proj = FloatArray(16)
        val view = FloatArray(16)
        Matrix.perspectiveM(proj, 0, 38f, w.toFloat() / h.toFloat(), 0.5f, 50f)
        Matrix.setLookAtM(view, 0, 4.2f, 2.0f, 4.9f, 0f, 0.58f, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, proj, 0, view, 0)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastNs = now
        angleDeg = (angleDeg + dt * 32f) % 360f

        GLES30.glClearColor(0.067f, 0.086f, 0.145f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        val car = carSpec ?: return
        val mesh = carMeshes[car.bodyStyle] ?: return
        val vbo = carVbos[car.bodyStyle] ?: return
        val livery = car.liveries.getOrElse(liveryIndex) { car.primaryColor to car.secondaryColor }

        GLES30.glUseProgram(program)
        GLES30.glUniform3f(uEyePosLoc, 4.2f, 2.0f, 4.9f)
        setColor(uBodyColorLoc, livery.first)
        setColor(uAccentColorLoc, livery.second)
        setColor(uNeonColorLoc, car.neonColor)

        if (aPosLoc >= 0) GLES30.glEnableVertexAttribArray(aPosLoc)
        if (aNormalLoc >= 0) GLES30.glEnableVertexAttribArray(aNormalLoc)
        if (aColorLoc >= 0) GLES30.glEnableVertexAttribArray(aColorLoc)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.rotateM(modelMatrix, 0, angleDeg, 0f, 1f, 0f)
        drawPart(vbo, mesh.vertexCount, 1f)

        wheelMesh?.let { wm ->
            for (i in 0 until 4) {
                val isLeft = (i and 1) == 0
                val isRear = i >= 2
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.rotateM(modelMatrix, 0, angleDeg, 0f, 1f, 0f)
                Matrix.translateM(modelMatrix, 0, wheelX[i], CarMeshBuilder.WHEEL_Y, wheelZ[i])
                if (isLeft) {
                    Matrix.rotateM(modelMatrix, 0, 180f, 0f, 1f, 0f)
                }
                if (isRear) {
                    Matrix.scaleM(modelMatrix, 0, 1.12f, 1.03f, 1.03f)
                }
                drawPart(wheelVbo, wm.vertexCount, 1f)
            }
        }

        if (aPosLoc >= 0) GLES30.glDisableVertexAttribArray(aPosLoc)
        if (aNormalLoc >= 0) GLES30.glDisableVertexAttribArray(aNormalLoc)
        if (aColorLoc >= 0) GLES30.glDisableVertexAttribArray(aColorLoc)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    private fun drawPart(vbo: Int, vertexCount: Int, useTint: Float) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(uMvpLoc, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(uModelLoc, 1, false, modelMatrix, 0)
        GLES30.glUniform1f(uUseTintLoc, useTint)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        val stride = MeshBuilder.FLOATS_PER_VERTEX * 4
        if (aPosLoc >= 0) GLES30.glVertexAttribPointer(aPosLoc, 3, GLES30.GL_FLOAT, false, stride, 0)
        if (aNormalLoc >= 0) GLES30.glVertexAttribPointer(aNormalLoc, 3, GLES30.GL_FLOAT, false, stride, 12)
        if (aColorLoc >= 0) GLES30.glVertexAttribPointer(aColorLoc, 3, GLES30.GL_FLOAT, false, stride, 24)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, vertexCount)
    }

    private fun uploadVbo(mesh: MeshBuilder.MeshData): Int {
        val ids = IntArray(1)
        GLES30.glGenBuffers(1, ids, 0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, ids[0])
        mesh.buffer.position(0)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, mesh.vertices.size * 4, mesh.buffer, GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        return ids[0]
    }

    private fun setColor(location: Int, argb: Int) {
        GLES30.glUniform3f(
            location,
            ((argb ushr 16) and 0xFF) / 255f,
            ((argb ushr 8) and 0xFF) / 255f,
            (argb and 0xFF) / 255f
        )
    }

    private fun createProgram(vsSrc: String, fsSrc: String): Int {
        val vs = GLES30.glCreateShader(GLES30.GL_VERTEX_SHADER).also {
            GLES30.glShaderSource(it, vsSrc)
            GLES30.glCompileShader(it)
        }
        val fs = GLES30.glCreateShader(GLES30.GL_FRAGMENT_SHADER).also {
            GLES30.glShaderSource(it, fsSrc)
            GLES30.glCompileShader(it)
        }
        return GLES30.glCreateProgram().also {
            GLES30.glAttachShader(it, vs)
            GLES30.glAttachShader(it, fs)
            GLES30.glLinkProgram(it)
        }
    }

    companion object {
        private val VS = """
            #version 300 es
            in vec3 aPos;
            in vec3 aNormal;
            in vec3 aColor;
            uniform mat4 uMvp;
            uniform mat4 uModel;
            out vec3 vNormal;
            out vec3 vColor;
            out vec3 vWorldPos;
            void main() {
                vec4 wp = uModel * vec4(aPos, 1.0);
                gl_Position = uMvp * vec4(aPos, 1.0);
                vNormal = mat3(uModel) * aNormal;
                vColor = aColor;
                vWorldPos = wp.xyz;
            }
        """.trimIndent()

        private val FS = """
            #version 300 es
            precision mediump float;
            in vec3 vNormal;
            in vec3 vColor;
            in vec3 vWorldPos;
            uniform float uUseTint;
            uniform vec3 uBodyColor;
            uniform vec3 uAccentColor;
            uniform vec3 uNeonColor;
            uniform vec3 uEyePos;
            out vec4 fragColor;
            const vec3 SUN_DIR = vec3(0.469, 0.797, 0.375);
            void main() {
                vec3 n = normalize(vNormal);
                float diff = max(dot(n, SUN_DIR), 0.0);
                vec3 col;
                if (uUseTint > 0.5) {
                    vec3 baseCol = vColor;
                    float emissive = 0.0;
                    float specPower = 60.0;
                    float specStrength = 0.88;
                    if (vColor.r > 0.9 && vColor.g < 0.1 && vColor.b < 0.1) {
                        baseCol = uBodyColor;
                        specPower = 64.0;
                        specStrength = 0.96;
                    } else if (vColor.g > 0.9 && vColor.r < 0.1 && vColor.b < 0.1) {
                        baseCol = uAccentColor;
                        specPower = 42.0;
                        specStrength = 0.66;
                    } else if (vColor.b > 0.9 && vColor.r < 0.1 && vColor.g < 0.1) {
                        baseCol = uNeonColor;
                        emissive = 0.92;
                    } else if (vColor.r > 0.90 && vColor.g > 0.90 && vColor.b > 0.78) {
                        emissive = 0.88;
                        specPower = 80.0;
                        specStrength = 1.0;
                    } else if (vColor.b > 0.20 && vColor.r < 0.08 && vColor.g < 0.13) {
                        specPower = 110.0;
                        specStrength = 1.45;
                    } else if (vColor.r < 0.18 && vColor.g < 0.18 && vColor.b < 0.18) {
                        specPower = 14.0;
                        specStrength = 0.18;
                    } else {
                        specPower = 72.0;
                        specStrength = 0.95;
                    }
                    vec3 viewDir = normalize(uEyePos - vWorldPos);
                    vec3 halfDir = normalize(SUN_DIR + viewDir);
                    float spec = pow(max(dot(n, halfDir), 0.001), specPower) * specStrength;
                    float rimBase = 1.0 - max(dot(n, viewDir), 0.0);
                    float rim = rimBase * rimBase * rimBase * 0.28;
                    col = baseCol * (0.44 + 0.64 * diff + emissive) + vec3(spec) + uNeonColor * rim * 0.30;
                } else {
                    col = vColor * (0.45 + 0.65 * diff);
                }
                fragColor = vec4(col, 1.0);
            }
        """.trimIndent()
    }
}

@Composable
fun GarageCarPreviewGLView(
    carSpec: CarSpec,
    liveryIndex: Int,
    modifier: Modifier = Modifier
) {
    val context: Context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val renderer = remember { GarageCarPreviewRenderer() }
    renderer.carSpec = carSpec
    renderer.liveryIndex = liveryIndex

    var isLaidOut by remember { mutableStateOf(false) }

    val glView = remember {
        GLSurfaceView(context).apply {
            setEGLContextClientVersion(3)
            setEGLConfigChooser(8, 8, 8, 8, 16, 0)
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
            addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
                if ((right - left) > 0 && (bottom - top) > 0) {
                    isLaidOut = true
                }
            }
        }
    }

    DisposableEffect(glView, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glView.onResume()
                Lifecycle.Event.ON_PAUSE -> glView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        glView.onResume()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glView.onPause()
        }
    }

    LaunchedEffect(glView, isLaidOut) {
        if (!isLaidOut) return@LaunchedEffect
        delay(80L)
        glView.requestRender()
        while (isActive) {
            delay(33L)
            glView.requestRender()
        }
    }

    AndroidView(
        factory = { glView },
        update = {
            renderer.carSpec = carSpec
            renderer.liveryIndex = liveryIndex
            if (isLaidOut) glView.requestRender()
        },
        modifier = modifier
    )
}
