package com.eternal.studystreak

import kotlin.math.abs
import kotlin.math.sqrt

/** One model standing on a tile. Offsets are relative to the tile's top centre. */
class Prop(val model: String, val scale: Float, val dx: Float = 0f, val dz: Float = 0f, val turn: Float = 0f)

/** A hex of the island: where it is, how dry it is, and what stands on it. */
class Tile(val x: Float, val z: Float, val health: Float, val props: List<Prop>, val land: Land? = null, val centre: Boolean = false) {
    fun top(h: Float) = if (centre) 0.62f else -0.36f + h * 0.82f
}

class Scene(val tiles: List<Tile>, val radius: Float)

object IslandScene {
    // axial hex directions, walked ring by ring
    private val DIRS = listOf(1 to 0, 1 to -1, 0 to -1, -1 to 0, -1 to 1, 0 to 1)

    private fun ring(n: Int): List<Pair<Int, Int>> {
        var q = DIRS[4].first * n
        var r = DIRS[4].second * n
        val out = ArrayList<Pair<Int, Int>>()
        for (side in 0 until 6) for (step in 0 until n) {
            out.add(q to r)
            q += DIRS[side].first
            r += DIRS[side].second
        }
        // fill opposite sides alternately so a small island stays balanced
        val stride = if (n == 1) listOf(0, 3, 1, 4, 2, 5) else out.indices.sortedBy { (it * 7) % out.size }
        return stride.map { out[it] }
    }

    private fun centreProps(streak: Int): List<Prop> = listOf(
        when {
            streak <= 0 -> Prop("stage_B", 1.35f)
            streak < 3 -> Prop("tower_base", 1.15f)
            streak < 7 -> Prop("tower_A", 1.05f)
            streak < 14 -> Prop("tower_B", 1.05f)
            else -> Prop("castle", 0.66f)
        },
        Prop("tree_single_A", 1.1f, -0.7f, 0.3f),
        Prop("tree_single_A", 0.85f, 0.68f, -0.4f, 80f),
        Prop("rock_single_A", 1.3f, 0.6f, 0.5f)
    )

    private fun forSubject(subject: String, seed: Int): List<Prop> {
        val main = when {
            subject.contains("Phys", true) -> Prop("windmill", 1.15f)
            subject.contains("Chem", true) -> Prop("tavern", 0.95f)
            subject.contains("Bio", true) -> Prop("trees_A_large", 0.9f)
            subject.contains("Math", true) -> Prop("blacksmith", 1.0f)
            subject.contains("Sci", true) -> Prop("watermill", 1.0f)
            subject.contains("Hist", true) || subject.contains("Polit", true) || subject.contains("Civ", true) -> Prop("church", 0.95f)
            subject.contains("Geo", true) -> Prop("mountain_A_grass_trees", 0.85f)
            subject.contains("Econ", true) || subject.contains("Account", true) -> Prop("market", 0.85f)
            subject.contains("Engl", true) -> Prop("home_A", 1.2f)
            subject.contains("Hind", true) || subject.contains("Sans", true) -> Prop("home_B", 1.1f)
            else -> Prop("lumbermill", 0.95f)
        }
        val extra = listOf(
            Prop("tree_single_A", 0.9f, -0.66f, 0.42f),
            Prop("rock_single_D", 1.6f, 0.62f, 0.48f),
            Prop("waterplant_A", 1.6f, 0.7f, -0.3f),
            Prop("flag_blue", 1.7f, -0.55f, -0.5f, 30f)
        )
        val turn = (seed % 6) * 60f
        return listOf(Prop(main.model, main.scale, turn = if (main.model == "windmill") 0f else turn), extra[seed % extra.size])
    }

    private val scenery = listOf(
        listOf(Prop("trees_B_small", 0.95f)),
        listOf(Prop("hills_A_trees", 0.95f)),
        listOf(Prop("rock_single_A", 2.2f, 0.2f, 0.1f), Prop("tree_single_A", 1.0f, -0.3f, -0.2f)),
        listOf(Prop("trees_A_small", 0.95f)),
        listOf(Prop("trees_B_medium", 0.8f)),
        listOf(Prop("tree_single_A", 1.2f, 0.25f, 0.2f), Prop("rock_single_D", 2f, -0.4f, -0.1f))
    )

    fun build(lands: List<Land>, streak: Int): Scene {
        val tiles = ArrayList<Tile>()
        tiles.add(Tile(0f, 0f, 1f, centreProps(streak), centre = true))
        val slots = ring(1) + ring(2) + ring(3)
        val count = maxOf(lands.size, 6).coerceAtMost(slots.size)
        var far = 0f
        for (i in 0 until count) {
            val (q, r) = slots[i]
            val x = 2f * q + r
            val z = 1.7320508f * r
            far = maxOf(far, sqrt(x * x + z * z))
            val land = lands.getOrNull(i)
            val props = if (land == null) scenery[i % scenery.size]
            else forSubject(land.subject, abs(land.chapter.hashCode() / 7))
            tiles.add(Tile(x, z, land?.health ?: 0.86f, props, land))
        }
        return Scene(tiles, far + 1.9f)
    }
}
