package dev.eightball.physics

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(val x: Double, val y: Double, val z: Double) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Double) = Vec3(x * s, y * s, z * s)
    operator fun div(s: Double) = Vec3(x / s, y / s, z / s)
    operator fun unaryMinus() = Vec3(-x, -y, -z)

    infix fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
    infix fun cross(o: Vec3) = Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)

    val lengthSquared: Double get() = this dot this
    val length: Double get() = sqrt(lengthSquared)

    fun normalized(): Vec3 {
        val l = length
        return if (l > 1e-12) this / l else Zero
    }

    /** Scales the vector down so it is no longer than [max]. */
    fun clampLength(max: Double): Vec3 {
        val l = length
        return if (l > max) this * (max / l) else this
    }

    fun isFinite() = x.isFinite() && y.isFinite() && z.isFinite()

    companion object {
        val Zero = Vec3(0.0, 0.0, 0.0)
        val X = Vec3(1.0, 0.0, 0.0)
        val Y = Vec3(0.0, 1.0, 0.0)
        val Z = Vec3(0.0, 0.0, 1.0)
    }
}

/** Unit quaternion rotation. [rotate] maps vectors from the local frame into the parent frame. */
data class Quat(val w: Double, val x: Double, val y: Double, val z: Double) {
    operator fun times(q: Quat) = Quat(
        w * q.w - x * q.x - y * q.y - z * q.z,
        w * q.x + x * q.w + y * q.z - z * q.y,
        w * q.y - x * q.z + y * q.w + z * q.x,
        w * q.z + x * q.y - y * q.x + z * q.w,
    )

    fun conjugate() = Quat(w, -x, -y, -z)

    fun normalized(): Quat {
        val l = sqrt(w * w + x * x + y * y + z * z)
        return Quat(w / l, x / l, y / l, z / l)
    }

    fun rotate(v: Vec3): Vec3 {
        // v + 2w(q × v) + 2q × (q × v), with q the vector part.
        val q = Vec3(x, y, z)
        val t = (q cross v) * 2.0
        return v + t * w + (q cross t)
    }

    fun inverseRotate(v: Vec3): Vec3 = conjugate().rotate(v)

    /** Rotation vector (axis × angle) of the shortest rotation equivalent to this one. */
    fun toRotationVector(): Vec3 {
        val q = if (w < 0) Quat(-w, -x, -y, -z) else this
        val s = sqrt(q.x * q.x + q.y * q.y + q.z * q.z)
        if (s < 1e-9) return Vec3(q.x, q.y, q.z) * 2.0
        val angle = 2.0 * acos(q.w.coerceIn(-1.0, 1.0))
        return Vec3(q.x, q.y, q.z) * (angle / s)
    }

    /** Advances the orientation by angular velocity [omega] (parent frame, rad/s) over [dt]. */
    fun integrate(omega: Vec3, dt: Double): Quat = (fromRotationVector(omega * dt) * this).normalized()

    /** Column-major 3×3 matrix for GLSL `mat3` uniforms. */
    fun toMat3(out: FloatArray, offset: Int = 0) {
        val xx = x * x; val yy = y * y; val zz = z * z
        val xy = x * y; val xz = x * z; val yz = y * z
        val wx = w * x; val wy = w * y; val wz = w * z
        out[offset + 0] = (1 - 2 * (yy + zz)).toFloat()
        out[offset + 1] = (2 * (xy + wz)).toFloat()
        out[offset + 2] = (2 * (xz - wy)).toFloat()
        out[offset + 3] = (2 * (xy - wz)).toFloat()
        out[offset + 4] = (1 - 2 * (xx + zz)).toFloat()
        out[offset + 5] = (2 * (yz + wx)).toFloat()
        out[offset + 6] = (2 * (xz + wy)).toFloat()
        out[offset + 7] = (2 * (yz - wx)).toFloat()
        out[offset + 8] = (1 - 2 * (xx + yy)).toFloat()
    }

    companion object {
        val Identity = Quat(1.0, 0.0, 0.0, 0.0)

        fun fromAxisAngle(axis: Vec3, angle: Double): Quat {
            val a = axis.normalized()
            val s = sin(angle / 2)
            return Quat(cos(angle / 2), a.x * s, a.y * s, a.z * s)
        }

        fun fromRotationVector(v: Vec3): Quat {
            val angle = v.length
            if (angle < 1e-12) return Identity
            return fromAxisAngle(v, angle)
        }

        /** Shortest rotation taking unit vector [from] onto unit vector [to]. */
        fun fromTo(from: Vec3, to: Vec3): Quat {
            val d = from dot to
            if (d < -0.999999) {
                val axis = if (abs(from.x) < 0.9) from cross Vec3.X else from cross Vec3.Y
                return fromAxisAngle(axis, Math.PI)
            }
            val c = from cross to
            return Quat(1 + d, c.x, c.y, c.z).normalized()
        }
    }
}
