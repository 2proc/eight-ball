package dev.eightball.render

import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.util.Log
import dev.eightball.data.Billiards
import dev.eightball.physics.BallSimulation
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * How a ball looks: sRGB colors as ARGB ints, the answer printed on each of the 20 faces, and which
 * [Billiards] ball the shell is.
 */
data class BallStyle(
    val prismColor: Int,
    val liquidColor: Int,
    val textColor: Int,
    val faceTexts: List<String>,
    val billiard: Int = Billiards.EIGHT,
)

/** sRGB colors for the backdrop, from the app theme. */
data class Backdrop(val top: Int, val bottom: Int, val glow: Int)

/**
 * Steps [simulation] and draws it every frame on the GL thread. Callers on other threads must
 * synchronize on [simulation] when touching it.
 */
class BallRenderer(private val simulation: BallSimulation) : GLSurfaceView.Renderer {

    @Volatile var style: BallStyle? = null

    @Volatile var backdrop = Backdrop(top = 0xFF1B1B21.toInt(), bottom = 0xFF0E0E12.toInt(), glow = 0xFF5060A0.toInt())

    /** Called on the GL thread after each frame with whether the scene has come to rest. */
    var onFrameDrawn: ((resting: Boolean) -> Unit)? = null

    private var program = 0
    private var atlasTexture = 0
    private var decalTexture = 0
    private var uploadedStyle: BallStyle? = null
    private var width = 1
    private var height = 1
    private var lastFrameNanos = 0L
    private val uniforms = HashMap<String, Int>()
    private val mat = FloatArray(9)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        program = linkProgram(BallShader.vertex, BallShader.fragment)
        uniforms.clear()
        val textures = IntArray(2)
        GLES30.glGenTextures(2, textures, 0)
        atlasTexture = textures[0]
        decalTexture = textures[1]
        FaceAtlas.buildNumberDecal(Billiards.EIGHT).also { upload(decalTexture, it); it.recycle() }
        uploadedStyle = null
        lastFrameNanos = 0L

        // Face geometry never changes, so set it once.
        GLES30.glUseProgram(program)
        val die = simulation.die
        val normals = FloatArray(60)
        val ups = FloatArray(60)
        die.faces.forEachIndexed { i, face ->
            normals[i * 3] = face.normal.x.toFloat(); normals[i * 3 + 1] = face.normal.y.toFloat(); normals[i * 3 + 2] = face.normal.z.toFloat()
            ups[i * 3] = face.up.x.toFloat(); ups[i * 3 + 1] = face.up.y.toFloat(); ups[i * 3 + 2] = face.up.z.toFloat()
        }
        GLES30.glUniform3fv(location("uFaceNormal"), 20, normals, 0)
        GLES30.glUniform3fv(location("uFaceUp"), 20, ups, 0)
        GLES30.glUniform1f(location("uDieInradius"), die.inradius.toFloat())
        GLES30.glUniform1f(location("uTriangleRadius"), (die.edge / sqrt(3.0)).toFloat())
        GLES30.glUniform1f(location("uAtlasScale"), (FaceAtlas.SIDE_FRACTION / die.edge).toFloat())
        GLES30.glUniform1f(location("uCentroidV"), FaceAtlas.centroidV)
        GLES30.glUniform1i(location("uAtlas"), 0)
        GLES30.glUniform1i(location("uDecal"), 1)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        this.width = width
        this.height = height
        GLES30.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val elapsed = if (lastFrameNanos == 0L) 0.0 else (now - lastFrameNanos) / 1e9
        lastFrameNanos = now
        val (pose, resting) = synchronized(simulation) {
            simulation.advance(elapsed)
            simulation.pose to simulation.isResting
        }

        val style = style
        if (style != null && style != uploadedStyle) {
            val previous = uploadedStyle
            if (previous == null || style.faceTexts != previous.faceTexts) {
                FaceAtlas.build(style.faceTexts).also { upload(atlasTexture, it); it.recycle() }
            }
            if (previous == null || style.billiard != previous.billiard) {
                FaceAtlas.buildNumberDecal(style.billiard).also { upload(decalTexture, it); it.recycle() }
            }
            uploadedStyle = style
        }

        GLES30.glUseProgram(program)
        GLES30.glUniform2f(location("uResolution"), width.toFloat(), height.toFloat())

        // The ball is wider than the screen, sitting a little above centre in portrait.
        val focal = BALL_FRACTION * min(width, height) * CAMERA_DISTANCE
        val lift = if (height > width) 0.035 * height * CAMERA_DISTANCE / focal else 0.0
        GLES30.glUniform1f(location("uFocal"), focal.toFloat())
        val offset = pose.ballOffset
        GLES30.glUniform3f(
            location("uBallCenter"),
            offset.x.toFloat(), (offset.y + lift).toFloat(), (offset.z - CAMERA_DISTANCE).toFloat(),
        )
        pose.ballRotation.toMat3(mat)
        GLES30.glUniformMatrix3fv(location("uBallRot"), 1, false, mat, 0)
        pose.dieRotation.toMat3(mat)
        GLES30.glUniformMatrix3fv(location("uDieRot"), 1, false, mat, 0)
        pose.lightRotation.toMat3(mat)
        GLES30.glUniformMatrix3fv(location("uLightRot"), 1, false, mat, 0)
        val die = pose.diePosition
        GLES30.glUniform3f(location("uDiePos"), die.x.toFloat(), die.y.toFloat(), die.z.toFloat())

        if (style != null) {
            setColor("uPrism", style.prismColor, linear = true)
            setColor("uText", style.textColor, linear = true)
            setColor("uLiquid", style.liquidColor, linear = true)
            // Stripes are ivory with a band of the ball's color; solids and the cue ball are one color.
            val stripe = Billiards.isStripe(style.billiard)
            setColor("uShell", if (stripe) Billiards.IVORY else Billiards.color(style.billiard), linear = true)
            setColor("uStripe", Billiards.color(style.billiard), linear = true)
            GLES30.glUniform1f(location("uStriped"), if (stripe) 1f else 0f)
        }
        val backdrop = backdrop
        setColor("uBgTop", backdrop.top, linear = false)
        setColor("uBgBottom", backdrop.bottom, linear = false)
        setColor("uGlow", backdrop.glow, linear = false)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, atlasTexture)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, decalTexture)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)

        onFrameDrawn?.invoke(resting)
    }

    private fun setColor(name: String, argb: Int, linear: Boolean) {
        fun channel(shift: Int): Float {
            val c = ((argb shr shift) and 0xFF) / 255f
            return if (linear) c.toDouble().pow(2.2).toFloat() else c
        }
        GLES30.glUniform3f(location(name), channel(16), channel(8), channel(0))
    }

    private fun location(name: String): Int = uniforms.getOrPut(name) { GLES30.glGetUniformLocation(program, name) }

    private fun upload(texture: Int, bitmap: Bitmap) {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
    }

    private fun linkProgram(vertexSource: String, fragmentSource: String): Int {
        val vertex = compile(GLES30.GL_VERTEX_SHADER, vertexSource)
        val fragment = compile(GLES30.GL_FRAGMENT_SHADER, fragmentSource)
        val program = GLES30.glCreateProgram()
        GLES30.glAttachShader(program, vertex)
        GLES30.glAttachShader(program, fragment)
        GLES30.glLinkProgram(program)
        val status = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, status, 0)
        check(status[0] == GLES30.GL_TRUE) { "link failed: ${GLES30.glGetProgramInfoLog(program)}" }
        GLES30.glDeleteShader(vertex)
        GLES30.glDeleteShader(fragment)
        return program
    }

    private fun compile(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] != GLES30.GL_TRUE) {
            val log = GLES30.glGetShaderInfoLog(shader)
            Log.e(TAG, "shader compile failed: $log")
            error("shader compile failed: $log")
        }
        return shader
    }

    companion object {
        private const val TAG = "BallRenderer"
        private const val CAMERA_DISTANCE = 7.0

        /** Ball radius as a fraction of the screen's narrow side; the ball overflows it, like holding the real thing up close. */
        const val BALL_FRACTION = 0.66
    }
}
