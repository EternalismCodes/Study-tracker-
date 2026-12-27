package com.eternal.studystreak

import android.content.res.AssetManager
import android.opengl.GLES30
import android.opengl.Matrix
import java.io.DataInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

private class Mesh(val vao: Int, val count: Int, val pivot: FloatArray, val spins: Boolean, val axis: Int)

/** Draws the island: real models, a sun with soft shadows, and water that moves. All calls on the GL thread. */
class IslandGl(private val assets: AssetManager) {
    @Volatile var scene: Scene = Scene(emptyList(), 4f)
    @Volatile var yaw = 0.5f
    @Volatile var dark = false

    private val models = HashMap<String, List<Mesh>>()
    private var main = 0
    private var depth = 0
    private var water = 0
    private var disc = 0
    private var discCount = 0
    private var shadowFbo = 0
    private var shadowTex = 0
    private var width = 1
    private var height = 1
    private val shown = HashMap<Int, Float>()
    private val vp = FloatArray(16)
    private val lightVp = FloatArray(16)
    private val eye = FloatArray(3)
    private val model = FloatArray(16)
    private val locations = HashMap<Long, Int>()

    private fun loc(program: Int, name: String): Int =
        locations.getOrPut(program.toLong() shl 32 or name.hashCode().toLong().and(0xffffffffL)) {
            GLES30.glGetUniformLocation(program, name)
        }

    fun create() {
        models.clear()
        locations.clear()
        shown.clear()
        main = program("main")
        depth = program("depth")
        water = program("water")
        loadModels()
        buildDisc()
        buildShadowMap()
    }

    fun resize(w: Int, h: Int) {
        width = w
        height = h
    }

    private fun text(name: String) = assets.open("island/$name").bufferedReader().use { it.readText() }

    private fun program(name: String): Int {
        fun compile(type: Int, src: String): Int {
            val s = GLES30.glCreateShader(type)
            GLES30.glShaderSource(s, src)
            GLES30.glCompileShader(s)
            val ok = IntArray(1)
            GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
            check(ok[0] != 0) { "$name: " + GLES30.glGetShaderInfoLog(s) }
            return s
        }
        val p = GLES30.glCreateProgram()
        GLES30.glAttachShader(p, compile(GLES30.GL_VERTEX_SHADER, text("$name.vert")))
        GLES30.glAttachShader(p, compile(GLES30.GL_FRAGMENT_SHADER, text("$name.frag")))
        GLES30.glLinkProgram(p)
        val ok = IntArray(1)
        GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { "$name: " + GLES30.glGetProgramInfoLog(p) }
        return p
    }

    private fun direct(bytes: ByteArray): ByteBuffer =
        ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).apply { put(bytes); position(0) }

    private fun vao(positions: ByteArray, normals: ByteArray?, colors: ByteArray?, indices: ByteArray): Int {
        val v = IntArray(1)
        GLES30.glGenVertexArrays(1, v, 0)
        GLES30.glBindVertexArray(v[0])
        fun buffer(target: Int, bytes: ByteArray) {
            val b = IntArray(1)
            GLES30.glGenBuffers(1, b, 0)
            GLES30.glBindBuffer(target, b[0])
            GLES30.glBufferData(target, bytes.size, direct(bytes), GLES30.GL_STATIC_DRAW)
        }
        buffer(GLES30.GL_ARRAY_BUFFER, positions)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 0, 0)
        if (normals != null) {
            buffer(GLES30.GL_ARRAY_BUFFER, normals)
            GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 0, 0)
        }
        if (colors != null) {
            buffer(GLES30.GL_ARRAY_BUFFER, colors)
            GLES30.glEnableVertexAttribArray(2)
            GLES30.glVertexAttribPointer(2, 4, GLES30.GL_UNSIGNED_BYTE, true, 0, 0)
        }
        buffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, indices)
        GLES30.glBindVertexArray(0)
        return v[0]
    }

    /** The models file is little-endian; see README in the assets folder for where the art comes from. */
    private fun loadModels() {
        DataInputStream(assets.open("island/models.bin").buffered()).use { s ->
            fun bytes(n: Int) = ByteArray(n).also { s.readFully(it) }
            fun int() = Integer.reverseBytes(s.readInt())
            fun string() = String(bytes(s.readUnsignedByte()))
            check(String(bytes(4)) == "ISLE")
            repeat(int()) {
                val name = string()
                models[name] = List(s.readUnsignedByte()) {
                    val part = string()
                    val pivot = FloatArray(3) { java.lang.Float.intBitsToFloat(int()) }
                    val nv = int()
                    val ni = int()
                    val positions = bytes(nv * 12)
                    val normals = bytes(nv * 12)
                    val colors = bytes(nv * 4)
                    val indices = bytes(ni * 2)
                    // a rotor is flat, so it turns around its thinnest direction
                    val f = ByteBuffer.wrap(positions).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
                    val lo = FloatArray(3) { 1e9f }
                    val hi = FloatArray(3) { -1e9f }
                    for (i in 0 until nv * 3) {
                        val v = f.get(i)
                        lo[i % 3] = minOf(lo[i % 3], v)
                        hi[i % 3] = maxOf(hi[i % 3], v)
                    }
                    val axis = (0..2).minByOrNull { hi[it] - lo[it] } ?: 2
                    Mesh(vao(positions, normals, colors, indices), ni, pivot, part == "spin", axis)
                }
            }
        }
    }

    private fun floats(a: FloatArray) = ByteBuffer.allocate(a.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        .also { b -> a.forEach { b.putFloat(it) } }.array()

    /** The water: rings of a disc, then the wall that makes it a solid block. */
    private fun buildDisc() {
        val around = 96
        val rings = 28
        val pos = ArrayList<Float>()
        val idx = ArrayList<Int>()
        fun point(r: Float, a: Int, y: Float) {
            val t = a * (2.0 * Math.PI / around)
            pos.add((cos(t) * r).toFloat()); pos.add(y); pos.add((sin(t) * r).toFloat())
        }
        for (r in 0..rings) for (a in 0 until around) point(r / rings.toFloat(), a, 0f)
        fun quad(a: Int, b: Int, c: Int, d: Int) {
            idx.add(a); idx.add(b); idx.add(c); idx.add(b); idx.add(d); idx.add(c)
        }
        for (r in 0 until rings) for (a in 0 until around) {
            val n = (a + 1) % around
            quad(r * around + a, r * around + n, (r + 1) * around + a, (r + 1) * around + n)
        }
        val wall = pos.size / 3
        for (y in floatArrayOf(-0.002f, -0.5f, -1.25f)) for (a in 0 until around) point(if (y < -1f) 0.93f else 1f, a, y)
        for (row in 0 until 2) for (a in 0 until around) {
            val n = (a + 1) % around
            quad(wall + row * around + a, wall + row * around + n, wall + (row + 1) * around + a, wall + (row + 1) * around + n)
        }
        val ib = ByteBuffer.allocate(idx.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        idx.forEach { ib.putShort(it.toShort()) }
        disc = vao(floats(pos.toFloatArray()), null, null, ib.array())
        discCount = idx.size
    }

    private fun buildShadowMap() {
        val t = IntArray(1)
        GLES30.glGenTextures(1, t, 0)
        shadowTex = t[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTex)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24, SHADOW, SHADOW, 0,
            GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_MODE, GLES30.GL_COMPARE_REF_TO_TEXTURE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_FUNC, GLES30.GL_LEQUAL)
        val f = IntArray(1)
        GLES30.glGenFramebuffers(1, f, 0)
        shadowFbo = f[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, shadowTex, 0)
        GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0)
        GLES30.glReadBuffer(GLES30.GL_NONE)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    private fun camera(radius: Float) {
        val aspect = width / height.toFloat()
        val fov = 28f
        val half = Math.toRadians(fov / 2.0)
        val halfWide = atan(tan(half) * aspect)
        val dist = (radius / tan(halfWide) * 1.04).toFloat()
        val pitch = 0.62f
        val target = 0.15f
        eye[0] = sin(yaw) * cos(pitch) * dist
        eye[1] = target + sin(pitch) * dist
        eye[2] = cos(yaw) * cos(pitch) * dist
        val view = FloatArray(16)
        val proj = FloatArray(16)
        Matrix.setLookAtM(view, 0, eye[0], eye[1], eye[2], 0f, target, 0f, 0f, 1f, 0f)
        Matrix.perspectiveM(proj, 0, fov, aspect, maxOf(0.5f, dist - radius * 2.5f), dist + radius * 2.5f)
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
    }

    private val sun = floatArrayOf(-0.45f, 0.78f, 0.43f)

    private fun light(radius: Float) {
        val view = FloatArray(16)
        val proj = FloatArray(16)
        val d = radius * 2.5f + 6f
        Matrix.setLookAtM(view, 0, sun[0] * d, sun[1] * d, sun[2] * d, 0f, 0f, 0f, 0f, 1f, 0f)
        val r = radius * 1.1f
        Matrix.orthoM(proj, 0, -r, r, -r, r, 1f, d * 2f)
        Matrix.multiplyMM(lightVp, 0, proj, 0, view, 0)
    }

    private fun place(x: Float, y: Float, z: Float, turn: Float, scale: Float, mesh: Mesh, time: Float) {
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, x, y, z)
        Matrix.rotateM(model, 0, turn, 0f, 1f, 0f)
        Matrix.scaleM(model, 0, scale, scale, scale)
        Matrix.translateM(model, 0, mesh.pivot[0], mesh.pivot[1], mesh.pivot[2])
        if (mesh.spins) {
            Matrix.rotateM(model, 0, time * 55f, if (mesh.axis == 0) 1f else 0f, 0f, if (mesh.axis == 2) 1f else 0f)
        }
    }

    private fun objects(program: Int, scene: Scene, time: Float) {
        val tired = loc(program, "uTired")
        val uModel = loc(program, "uModel")
        fun draw(name: String, x: Float, y: Float, z: Float, turn: Float, scale: Float) {
            val meshes = models[name] ?: return
            for (m in meshes) {
                place(x, y, z, turn, scale, m, time)
                GLES30.glUniformMatrix4fv(uModel, 1, false, model, 0)
                GLES30.glBindVertexArray(m.vao)
                GLES30.glDrawElements(GLES30.GL_TRIANGLES, m.count, GLES30.GL_UNSIGNED_SHORT, 0)
            }
        }
        scene.tiles.forEachIndexed { i, t ->
            val h = shown[i] ?: 0f
            val y = t.top(h) + sin(time * 1.1f + i * 1.7f) * 0.012f
            if (tired >= 0) GLES30.glUniform1f(tired, if (t.land == null) 0f else (1f - h).coerceIn(0f, 1f))
            draw("hex_grass", t.x, y, t.z, 0f, 0.985f)
            for (p in t.props) draw(p.model, t.x + p.dx, y, t.z + p.dz, p.turn, p.scale)
        }
        if (tired >= 0) GLES30.glUniform1f(tired, 0f)
        // drifting clouds, which also throw moving shadows
        for (c in 0 until 3) {
            val a = time * 0.07f + c * 2.2f
            val r = scene.radius * (0.88f + 0.08f * c)
            draw(if (c == 1) "cloud_big" else "cloud_small", cos(a) * r, 3.9f + c * 0.35f, sin(a) * r, c * 70f, 0.3f)
        }
        // lilies float where land has gone under
        scene.tiles.forEachIndexed { i, t ->
            if (t.land != null && (shown[i] ?: 0f) < 0.42f) {
                val bob = sin(time * 1.6f + i) * 0.02f + 0.04f
                draw("waterlily_A", t.x - 0.4f, bob, t.z + 0.3f, i * 40f, 3.4f)
                draw("waterlily_A", t.x + 0.45f, bob, t.z - 0.25f, i * 90f, 2.6f)
            }
        }
    }

    /** [time] in seconds since the view appeared. */
    fun draw(time: Float) {
        val scene = scene
        if (scene.tiles.isEmpty()) return
        // tiles rise one after another when first shown, and glide when their health changes
        scene.tiles.forEachIndexed { i, t ->
            val now = shown[i] ?: 0f
            if (time > i * 0.05f) shown[i] = now + (t.health - now) * 0.07f
        }
        camera(scene.radius)
        light(scene.radius)

        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
        GLES30.glViewport(0, 0, SHADOW, SHADOW)
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glUseProgram(depth)
        GLES30.glUniformMatrix4fv(loc(depth, "uLightVP"), 1, false, lightVp, 0)
        objects(depth, scene, time)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, width, height)
        GLES30.glClearColor(0f, 0f, 0f, 0f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTex)

        val night = dark
        val sunColor = if (night) floatArrayOf(0.44f, 0.50f, 0.74f) else floatArrayOf(0.66f, 0.60f, 0.50f)
        val sky = if (night) floatArrayOf(0.42f, 0.46f, 0.70f) else floatArrayOf(0.66f, 0.70f, 0.82f)
        val ground = if (night) floatArrayOf(0.20f, 0.18f, 0.32f) else floatArrayOf(0.46f, 0.40f, 0.38f)
        val deep = if (night) floatArrayOf(0.05f, 0.11f, 0.27f) else floatArrayOf(0.08f, 0.36f, 0.62f)
        val shallow = if (night) floatArrayOf(0.13f, 0.34f, 0.52f) else floatArrayOf(0.30f, 0.78f, 0.82f)
        fun vec(p: Int, name: String, v: FloatArray) = GLES30.glUniform3f(loc(p, name), v[0], v[1], v[2])

        GLES30.glUseProgram(main)
        GLES30.glUniformMatrix4fv(loc(main, "uVP"), 1, false, vp, 0)
        GLES30.glUniformMatrix4fv(loc(main, "uLightVP"), 1, false, lightVp, 0)
        GLES30.glUniform1i(loc(main, "uShadow"), 0)
        vec(main, "uSun", sun)
        vec(main, "uSunColor", sunColor)
        vec(main, "uSky", sky)
        vec(main, "uGround", ground)
        vec(main, "uDeep", deep)
        objects(main, scene, time)

        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glUseProgram(water)
        GLES30.glUniformMatrix4fv(loc(water, "uVP"), 1, false, vp, 0)
        GLES30.glUniformMatrix4fv(loc(water, "uLightVP"), 1, false, lightVp, 0)
        GLES30.glUniform1i(loc(water, "uShadow"), 0)
        GLES30.glUniform1f(loc(water, "uTime"), time)
        GLES30.glUniform1f(loc(water, "uRadius"), scene.radius)
        vec(water, "uSun", sun)
        vec(water, "uSunColor", sunColor)
        vec(water, "uEye", eye)
        vec(water, "uShallow", shallow)
        vec(water, "uDeep", deep)
        val n = minOf(scene.tiles.size, 40)
        val hexes = FloatArray(n * 4)
        for (i in 0 until n) {
            val t = scene.tiles[i]
            hexes[i * 4] = t.x
            hexes[i * 4 + 1] = t.z
            hexes[i * 4 + 2] = t.top(shown[i] ?: 0f)
        }
        GLES30.glUniform1i(loc(water, "uCount"), n)
        GLES30.glUniform4fv(loc(water, "uHex"), n, hexes, 0)
        GLES30.glBindVertexArray(disc)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, discCount, GLES30.GL_UNSIGNED_SHORT, 0)
        GLES30.glBindVertexArray(0)
    }

    /** The tile under a tap at [px], [py] in view pixels, or null. */
    fun pick(px: Float, py: Float): Tile? {
        val scene = scene
        var best: Tile? = null
        var bestD = 1f
        val out = FloatArray(4)
        scene.tiles.forEach { t ->
            Matrix.multiplyMV(out, 0, vp, 0, floatArrayOf(t.x, t.top(t.health) + 0.3f, t.z, 1f), 0)
            if (abs(out[3]) < 1e-4f) return@forEach
            val sx = (out[0] / out[3] * 0.5f + 0.5f) * width
            val sy = (0.5f - out[1] / out[3] * 0.5f) * height
            val reach = width / (scene.radius * 2.3f)
            val d = ((sx - px) * (sx - px) + (sy - py) * (sy - py)) / (reach * reach)
            if (d < bestD) {
                bestD = d
                best = t
            }
        }
        return best
    }

    companion object {
        private const val SHADOW = 1536
    }
}
