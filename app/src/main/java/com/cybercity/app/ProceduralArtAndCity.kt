package com.cybercity.app

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class Tex2D(val w: Int, val h: Int, val pixels: IntArray)

// ==================== 80x80 OPEN-WORLD CYBERPUNK CITY MAP ====================

class CyberCityMap {
    val mapW = 80
    val mapH = 80
    val worldMap = IntArray(mapW * mapH) // 0 = walkable/drivable, 1..8 = building textures
    val floorMap = IntArray(mapW * mapH) // 0 = road, 1 = crosswalk, 2 = sidewalk, 3 = plaza

    // Major 4-lane boulevard centers (4 tiles wide: center-1 .. center+2)
    val roadCenters = intArrayOf(6, 22, 39, 56, 72)

    init {
        buildCity()
    }

    fun districtAt(x: Float, y: Float): DistrictId {
        if (x in 31f..48f && y in 31f..48f) return DistrictId.NEON_DOWNTOWN
        return when {
            x < 40f && y < 40f -> DistrictId.WATSON_ALLEYS
            x >= 40f && y < 40f -> DistrictId.NET_HARBOR
            x < 40f && y >= 40f -> DistrictId.CHROME_INDUSTRIAL
            else -> DistrictId.NEON_DOWNTOWN
        }
    }

    fun isRoadTile(mx: Int, my: Int): Boolean {
        if (mx !in 1 until mapW - 1 || my !in 1 until mapH - 1) return false
        return worldMap[my * mapW + mx] == 0 && (floorMap[my * mapW + mx] == 0 || floorMap[my * mapW + mx] == 1)
    }

    private fun isBoulevardCoord(c: Int): Boolean {
        for (rc in roadCenters) {
            if (c in (rc - 1)..(rc + 2)) return true
        }
        return false
    }

    private fun isSidewalkCoord(c: Int): Boolean {
        for (rc in roadCenters) {
            if (c == rc - 2 || c == rc + 3) return true
        }
        return false
    }

    private fun buildCity() {
        // Fill base with sidewalk
        floorMap.fill(2)

        for (y in 0 until mapH) {
            for (x in 0 until mapW) {
                val idx = y * mapW + x
                if (x == 0 || y == 0 || x == mapW - 1 || y == mapH - 1) {
                    worldMap[idx] = if ((x + y) % 5 == 0) 3 else 1
                    continue
                }

                val onRoadX = isBoulevardCoord(x)
                val onRoadY = isBoulevardCoord(y)
                val onSideX = isSidewalkCoord(x)
                val onSideY = isSidewalkCoord(y)

                // Central Corp Plaza (34..45)
                if (x in 34..45 && y in 34..45) {
                    floorMap[idx] = if (onRoadX || onRoadY) 0 else 3
                    worldMap[idx] = 0
                    continue
                }

                if (onRoadX || onRoadY) {
                    worldMap[idx] = 0
                    // Crosswalk near intersections
                    val nearInter = (onRoadX && onSideY) || (onRoadY && onSideX)
                    floorMap[idx] = if (nearInter) 1 else 0
                } else if (onSideX || onSideY) {
                    worldMap[idx] = 0
                    floorMap[idx] = 2
                } else {
                    // Building block! Determine district & architectural variation
                    val d = districtAt(x.toFloat(), y.toFloat())
                    val bx = x / 4
                    val by = y / 4
                    val h = ((bx * 73856093) xor (by * 19349663)) and 0x7FFF

                    // Carve narrow cyber-alleys through the middle of blocks for on-foot escapes!
                    val alleyX = (x == 14 || x == 30 || x == 48 || x == 64)
                    val alleyY = (y == 14 || y == 30 || y == 48 || y == 64)
                    if ((alleyX && (y % 16 in 3..13)) || (alleyY && (x % 16 in 3..13))) {
                        worldMap[idx] = 0
                        floorMap[idx] = 2
                        continue
                    }

                    worldMap[idx] = when (d) {
                        DistrictId.NEON_DOWNTOWN -> when (h % 5) {
                            0 -> 3 // Neon ad billboard
                            1 -> 1 // Corp glass megatower
                            2 -> 8 // NCPD / Corp armored
                            else -> 1
                        }
                        DistrictId.WATSON_ALLEYS -> when (h % 5) {
                            0 -> 3 // Giant neon ad
                            1 -> 2 // Gritty concrete graffiti
                            2 -> 6 // Storefront
                            else -> 2
                        }
                        DistrictId.CHROME_INDUSTRIAL -> when (h % 4) {
                            0 -> 7 // Industrial riveted steel
                            1 -> 2 // Concrete hazard
                            else -> 7
                        }
                        DistrictId.NET_HARBOR -> when (h % 4) {
                            0 -> 4 // Server circuit tower
                            1 -> 3 // Holographic billboard
                            else -> 4
                        }
                    }
                }
            }
        }

        // Decorate key station building facades so Ripperdocs & Shops look unmistakable!
        markFacade(33, 35, 5) // Downtown Ripperdoc facade
        markFacade(33, 36, 5)
        markFacade(46, 35, 6) // Downtown Black Market facade
        markFacade(46, 36, 6)
        markFacade(19, 17, 5) // Watson Ripperdoc facade
        markFacade(53, 17, 4) // Net Harbor Server facade
        markFacade(19, 53, 6) // Industrial Arms facade
        markFacade(46, 44, 8) // NCPD Precinct facade

        // Central Plaza iconic neon obelisk pillar (40, 40) - keep clear of roads
        worldMap[35 * mapW + 35] = 3
        worldMap[35 * mapW + 44] = 3
        worldMap[44 * mapW + 35] = 3
        worldMap[44 * mapW + 44] = 3
    }

    private fun markFacade(x: Int, y: Int, texId: Int) {
        if (x in 1 until mapW - 1 && y in 1 until mapH - 1 && worldMap[y * mapW + x] > 0) {
            worldMap[y * mapW + x] = texId
        }
    }
}

// ==================== HIGH-RES PROCEDURAL ART GENERATOR ====================

class ProceduralArt {
    // 128x128 High-Res Walls (1..8) and Ground Tiles (0..3)
    val texSize = 128
    val wallTextures = Array(9) { IntArray(texSize * texSize) }
    val floorTextures = Array(4) { IntArray(texSize * texSize) }

    // 1024x120 Panoramic Open-World Cyberpunk Skyline Skybox
    val skyW = 1024
    val skyH = 120
    val skyboxNight = IntArray(skyW * skyH)
    val skyboxDay = IntArray(skyW * skyH)

    // 64x80 High-Detail Characters (Role x Frame 0..3)
    val enemySprites = HashMap<Pair<EnemyRole, Int>, Tex2D>()

    // 64x64 Stations & 40x40 Pickups
    val stationSprites = HashMap<StationType, Tex2D>()
    val pickupSprites = HashMap<PickupType, Tex2D>()

    // 128x80 High-Res Multi-Angle Vehicles (5 models x 3 angles + flashing siren phase!)
    val vehicleTextures = HashMap<Triple<VehicleModel, VehicleView, Int>, Tex2D>()

    // 128x96 High-Res First-Person Weapons (8 weapons!)
    val wpW = 128
    val wpH = 96
    val weaponSprites = HashMap<WeaponType, IntArray>()
    val muzzleFlashSprite = IntArray(48 * 48)

    init {
        buildSkyboxes()
        buildWallTextures()
        buildFloorTextures()
        buildHighResCharacterSprites()
        buildStationAndPickupSprites()
        buildHighResVehicleTextures()
        buildHighResWeaponSprites()
    }

    private fun hash(x: Int, y: Int, seed: Int): Int {
        var h = x * 374761393 + y * 668265263 + seed * 1442695041
        h = (h xor (h ushr 13)) * 1274126177
        return h xor (h ushr 16)
    }

    private fun rgb(r: Int, g: Int, b: Int, a: Int = 255): Int =
        (a.coerceIn(0, 255) shl 24) or
            (r.coerceIn(0, 255) shl 16) or
            (g.coerceIn(0, 255) shl 8) or
            b.coerceIn(0, 255)

    private fun shadeRgb(r: Int, g: Int, b: Int, mult: Float): Int =
        rgb((r * mult).toInt(), (g * mult).toInt(), (b * mult).toInt())

    private fun setPx(buf: IntArray, w: Int, h: Int, x: Int, y: Int, col: Int) {
        if (x in 0 until w && y in 0 until h) buf[y * w + x] = col
    }

    private fun blendPx(buf: IntArray, w: Int, h: Int, x: Int, y: Int, col: Int, alpha: Float) {
        if (x !in 0 until w || y !in 0 until h) return
        val dst = buf[y * w + x]
        if ((dst ushr 24) == 0) {
            buf[y * w + x] = col
            return
        }
        val inv = 1f - alpha
        val r = (((dst ushr 16) and 0xFF) * inv + ((col ushr 16) and 0xFF) * alpha).toInt()
        val g = (((dst ushr 8) and 0xFF) * inv + ((col ushr 8) and 0xFF) * alpha).toInt()
        val b = ((dst and 0xFF) * inv + (col and 0xFF) * alpha).toInt()
        buf[y * w + x] = rgb(r, g, b)
    }

    private fun fillRect(buf: IntArray, w: Int, h: Int, x0: Int, y0: Int, rw: Int, rh: Int, col: Int) {
        for (y in y0 until y0 + rh) {
            for (x in x0 until x0 + rw) setPx(buf, w, h, x, y, col)
        }
    }

    private fun fillGradientRect(
        buf: IntArray, w: Int, h: Int,
        x0: Int, y0: Int, rw: Int, rh: Int,
        r0: Int, g0: Int, b0: Int,
        r1: Int, g1: Int, b1: Int,
        specularRow: Float = 0.28f
    ) {
        val denom = max(1, rh - 1).toFloat()
        for (dy in 0 until rh) {
            val t = dy / denom
            val spec = max(0f, 1f - abs(t - specularRow) * 7.5f) * 52f
            val r = (r0 + (r1 - r0) * t + spec).toInt()
            val g = (g0 + (g1 - g0) * t + spec).toInt()
            val b = (b0 + (b1 - b0) * t + spec).toInt()
            val col = rgb(r, g, b)
            for (dx in 0 until rw) {
                val edge = if (dx < 2 || dx >= rw - 2) 0.72f else 1f
                setPx(buf, w, h, x0 + dx, y0 + dy, if (edge < 1f) shadeRgb(r, g, b, edge) else col)
            }
        }
    }

    private fun fillTrapezoid(
        buf: IntArray, w: Int, h: Int,
        yTop: Int, yBot: Int,
        xTopL: Float, xTopR: Float,
        xBotL: Float, xBotR: Float,
        r0: Int, g0: Int, b0: Int,
        r1: Int, g1: Int, b1: Int,
        glassSheen: Boolean = false
    ) {
        val denom = max(1, yBot - yTop).toFloat()
        for (y in yTop..yBot) {
            val t = (y - yTop) / denom
            val xl = (xTopL + (xBotL - xTopL) * t).toInt()
            val xr = (xTopR + (xBotR - xTopR) * t).toInt()
            for (x in xl..xr) {
                var r = (r0 + (r1 - r0) * t).toInt()
                var g = (g0 + (g1 - g0) * t).toInt()
                var b = (b0 + (b1 - b0) * t).toInt()
                if (glassSheen) {
                    val diag = (x + y * 2) % 24
                    if (diag in 0..3) {
                        r += 48; g += 78; b += 98
                    }
                }
                if (x == xl || x == xr || y == yTop) {
                    r = (r * 0.58f).toInt(); g = (g * 0.58f).toInt(); b = (b * 0.58f).toInt()
                }
                setPx(buf, w, h, x, y, rgb(r, g, b))
            }
        }
    }

    private fun drawGlowLight(buf: IntArray, w: Int, h: Int, cx: Int, cy: Int, rx: Int, ry: Int, coreCol: Int, glowCol: Int) {
        for (y in (cy - ry - 4)..(cy + ry + 4)) {
            for (x in (cx - rx - 5)..(cx + rx + 5)) {
                val nx = (x - cx).toFloat() / max(1, rx)
                val ny = (y - cy).toFloat() / max(1, ry)
                val d = hypot(nx, ny)
                when {
                    d <= 0.72f -> setPx(buf, w, h, x, y, coreCol)
                    d <= 1.15f -> setPx(buf, w, h, x, y, glowCol)
                    d <= 1.85f -> blendPx(buf, w, h, x, y, glowCol, (1f - (d - 1.15f) / 0.70f) * 0.48f)
                }
            }
        }
    }

    private fun drawCircle(buf: IntArray, w: Int, h: Int, cx: Int, cy: Int, rad: Int, col: Int) {
        for (y in (cy - rad)..(cy + rad)) {
            for (x in (cx - rad)..(cx + rad)) {
                if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= rad * rad) setPx(buf, w, h, x, y, col)
            }
        }
    }

    // ==================== 1. OPEN-WORLD CYBERPUNK SKYLINE SKYBOX ====================

    private fun buildSkyboxes() {
        for (y in 0 until skyH) {
            val t = y.toFloat() / (skyH - 1)
            // Night sky gradient: deep space indigo -> cyberpunk magenta/cyan city glow at horizon
            val nr = (8 + t * t * 34).toInt()
            val ng = (10 + t * t * 22).toInt()
            val nb = (26 + t * 52).toInt()
            val nCol = rgb(nr, ng, nb)

            // Cyberpunk dusk/day haze gradient: dusty teal -> warm amber horizon
            val dr = (32 + t * 145).toInt()
            val dg = (54 + t * 88).toInt()
            val db = (96 + (1f - t) * 58).toInt()
            val dCol = rgb(dr, dg, db)

            val off = y * skyW
            for (x in 0 until skyW) {
                skyboxNight[off + x] = nCol
                skyboxDay[off + x] = dCol
            }
        }

        // Stars in night sky
        for (i in 0 until 260) {
            val sx = (hash(i, 1, 7) and 1023)
            val sy = (hash(i, 2, 7) and 63) + 2
            val br = 140 + (hash(i, 3, 7) and 115)
            setPx(skyboxNight, skyW, skyH, sx, sy, rgb(br, br, min(255, br + 35)))
        }

        // Glowing Cyberpunk Moon (Night) & Sun (Day)
        drawGlowLight(skyboxNight, skyW, skyH, 220, 26, 11, 11, rgb(245, 250, 255), rgb(0, 200, 255))
        drawGlowLight(skyboxDay, skyW, skyH, 740, 34, 14, 14, rgb(255, 250, 210), rgb(255, 130, 45))

        // Distant Megastructure Skyscraper Silhouettes wrapping full 360 degrees
        var bx = 0
        var bIdx = 0
        while (bx < skyW) {
            bIdx++
            val bw = 18 + (hash(bIdx, 1, 33) and 31)
            val bh = 22 + (hash(bIdx, 2, 33) and 63)
            val topY = (skyH - bh).coerceIn(18, skyH - 12)
            val hasSpire = (hash(bIdx, 3, 33) and 3) == 0
            val accent = when (bIdx % 4) {
                0 -> rgb(0, 235, 255)
                1 -> rgb(255, 40, 145)
                2 -> rgb(255, 200, 45)
                else -> rgb(0, 255, 165)
            }

            for (y in topY until skyH) {
                for (x in bx until min(skyW, bx + bw)) {
                    val isEdge = x == bx || x == bx + bw - 1
                    val colN = if (isEdge && y < topY + 26) accent else rgb(12, 15, 28)
                    val colD = rgb(36, 42, 62)
                    setPx(skyboxNight, skyW, skyH, x, y, colN)
                    setPx(skyboxDay, skyW, skyH, x, y, colD)

                    // Tiny glowing distant skyscraper windows
                    if (!isEdge && (x - bx) % 4 in 1..2 && (y - topY) % 5 in 1..2) {
                        val lit = (hash(x / 4, y / 5, bIdx) and 7)
                        if (lit == 0) {
                            setPx(skyboxNight, skyW, skyH, x, y, accent)
                            setPx(skyboxDay, skyW, skyH, x, y, rgb(255, 225, 140))
                        } else if (lit == 1) {
                            setPx(skyboxNight, skyW, skyH, x, y, rgb(255, 220, 110))
                        }
                    }
                }
            }
            if (hasSpire) {
                val cx = (bx + bw / 2).coerceIn(0, skyW - 1)
                for (sy in max(6, topY - 16) until topY) {
                    setPx(skyboxNight, skyW, skyH, cx, sy, rgb(28, 34, 52))
                    setPx(skyboxDay, skyW, skyH, cx, sy, rgb(42, 48, 68))
                }
                setPx(skyboxNight, skyW, skyH, cx, max(6, topY - 16), rgb(255, 30, 60))
            }
            bx += bw - 3
        }
    }

    // ==================== 2. 128x128 HIGH-RES BUILDING & WALL TEXTURES ====================

    private fun buildWallTextures() {
        val s = texSize // 128

        // 1: Corporate Glass & Neon Megatower
        val w1 = wallTextures[1]
        for (y in 0 until s) {
            for (x in 0 until s) {
                val n = (hash(x, y, 1) and 11) - 5
                var c = rgb(20 + n, 24 + n, 38 + n)
                if (x % 32 in 0..2 || y % 24 in 0..2) c = rgb(12, 14, 22)
                val wx = x % 32
                val wy = y % 24
                if (wx in 4..28 && wy in 4..20 && y < 104) {
                    val cell = (x / 32) * 11 + (y / 24) * 17
                    val diag = (wx + wy) % 14 in 0..2
                    c = when (cell % 6) {
                        0 -> if (diag) rgb(110, 248, 255) else rgb(0, 205, 245)
                        1 -> if (diag) rgb(255, 130, 205) else rgb(235, 35, 135)
                        2 -> if (diag) rgb(255, 235, 130) else rgb(245, 185, 45)
                        3 -> rgb(18, 38, 60)
                        else -> if (diag) rgb(28, 42, 64) else rgb(14, 22, 36)
                    }
                    if (wy == 4 || wx == 4) c = rgb(44, 56, 82)
                }
                // Vertical neon architectural light strip
                if (x in 62..65) c = rgb(0, 240, 255)
                // Ground floor chrome lobby trim
                if (y in 104..127) {
                    c = when {
                        y in 104..107 -> rgb(0, 225, 255)
                        x % 16 == 0 -> rgb(14, 18, 26)
                        else -> rgb(30 + n, 34 + n, 46 + n)
                    }
                }
                w1[y * s + x] = c
            }
        }

        // 2: Gritty Cyberpunk Concrete + Pipes + Neon Graffiti + Hazard Base
        val w2 = wallTextures[2]
        for (y in 0 until s) {
            for (x in 0 until s) {
                val n = (hash(x, y, 2) and 23) - 11
                var c = rgb(58 + n, 60 + n, 68 + n)
                if (y % 32 == 0 || x % 64 == 0) c = rgb(30, 32, 38)
                // Deep cracks
                if (abs((x - 36) - (y / 2)) <= 1 && y in 12..82) c = rgb(20, 20, 24)
                if (abs((x - 95) + (y / 3)) <= 1 && y in 26..96) c = rgb(20, 20, 24)
                // Industrial pipes along left edge
                if (x in 8..16) {
                    val shade = 1f - abs(x - 12) * 0.14f
                    c = shadeRgb(95, 105, 120, shade)
                }
                // Hazard warning stripes at bottom
                if (y in 110..124) {
                    c = if (((x + y) / 9) % 2 == 0) rgb(238, 196, 24) else rgb(22, 22, 26)
                }
                w2[y * s + x] = c
            }
        }
        // Stylized Neon Graffiti Tag
        fillRect(w2, s, s, 30, 44, 68, 5, rgb(255, 30, 145))
        fillRect(w2, s, s, 38, 52, 52, 4, rgb(0, 245, 255))
        fillRect(w2, s, s, 44, 60, 40, 4, rgb(255, 225, 40))

        // 3: Giant Holographic Cyber Ad Billboard
        val w3 = wallTextures[3]
        for (y in 0 until s) {
            for (x in 0 until s) {
                val n = (hash(x, y, 3) and 11) - 5
                var c = rgb(16 + n, 14 + n, 28 + n)
                if (x in 6..121 && y in 10..104) {
                    c = when {
                        x in 6..8 || x in 119..121 || y in 10..12 || y in 102..104 -> rgb(255, 35, 155)
                        x in 11..12 || x in 115..116 || y in 15..16 || y in 98..99 -> rgb(0, 240, 255)
                        y % 3 == 0 -> rgb(28, 14, 52)
                        else -> rgb(18, 10, 36)
                    }
                }
                w3[y * s + x] = c
            }
        }
        // Stylized glowing drink/cyber emblem inside billboard
        drawGlowLight(w3, s, s, 64, 48, 22, 18, rgb(255, 240, 140), rgb(255, 40, 155))
        fillRect(w3, s, s, 22, 72, 84, 8, rgb(0, 245, 255))
        fillRect(w3, s, s, 28, 84, 42, 6, rgb(255, 215, 40))
        fillRect(w3, s, s, 76, 84, 28, 6, rgb(0, 255, 165))

        // 4: Netrunner Server Megablock
        val w4 = wallTextures[4]
        for (y in 0 until s) {
            for (x in 0 until s) {
                val n = (hash(x, y, 4) and 9)
                var c = rgb(16 + n, 24 + n, 32 + n)
                if (x % 32 in 0..2 || y % 16 in 0..1) c = rgb(8, 12, 18)
                if (x % 32 in 5..27 && y % 16 in 4..12) {
                    val led = hash(x / 6, y / 16, 99) and 7
                    c = when (led) {
                        0 -> rgb(0, 255, 170)
                        1 -> rgb(0, 225, 255)
                        2 -> rgb(255, 55, 95)
                        else -> rgb(12, 20, 28)
                    }
                }
                // Glowing vertical fiber conduits
                if (x == 16 || x == 48 || x == 80 || x == 112) c = rgb(0, 180, 220)
                w4[y * s + x] = c
            }
        }

        // 5: Ripperdoc Cyber Clinic Facade
        val w5 = wallTextures[5]
        for (y in 0 until s) {
            for (x in 0 until s) {
                val n = (hash(x, y, 5) and 9)
                var c = rgb(18 + n, 42 + n, 52 + n)
                if (x % 32 == 0 || y % 32 == 0) c = rgb(10, 24, 32)
                if (y in 8..13 || y in 114..119) c = rgb(0, 240, 255)
                w5[y * s + x] = c
            }
        }
        drawGlowLight(w5, s, s, 64, 62, 10, 32, rgb(225, 255, 255), rgb(0, 240, 255))
        drawGlowLight(w5, s, s, 64, 62, 32, 10, rgb(225, 255, 255), rgb(0, 240, 255))

        // 6: Black Market / Weapon Shop Facade
        val w6 = wallTextures[6]
        for (y in 0 until s) {
            for (x in 0 until s) {
                val n = (hash(x, y, 6) and 11)
                var c = rgb(36 + n, 26 + n, 22 + n)
                if (y in 44..120 && y % 8 in 0..2) c = rgb(20, 16, 16) // rolling steel shutter
                if (y in 8..38 && x in 10..117) {
                    c = if (x in 10..12 || x in 115..117 || y in 8..10 || y in 36..38) rgb(255, 195, 25) else rgb(22, 14, 10)
                }
                w6[y * s + x] = c
            }
        }
        fillRect(w6, s, s, 26, 18, 76, 6, rgb(255, 200, 35))
        fillRect(w6, s, s, 38, 27, 52, 4, rgb(255, 95, 25))

        // 7: Chrome Industrial Megafactory
        val w7 = wallTextures[7]
        for (y in 0 until s) {
            for (x in 0 until s) {
                val n = (hash(x, y, 7) and 15) - 7
                var c = rgb(48 + n, 52 + n, 58 + n)
                if (x % 32 == 0 || y % 32 == 0) c = rgb(22, 24, 28)
                // Steel rivets
                if ((x % 32 == 4 || x % 32 == 28) && (y % 32 == 4 || y % 32 == 28)) c = rgb(110, 118, 130)
                // Industrial amber work lights
                if (y in 18..24 && x in 42..86) c = rgb(255, 155, 25)
                if (y in 106..122) c = if (((x + y) / 8) % 2 == 0) rgb(245, 175, 20) else rgb(20, 22, 26)
                w7[y * s + x] = c
            }
        }

        // 8: NCPD Precinct / Security Armor Wall
        val w8 = wallTextures[8]
        for (y in 0 until s) {
            for (x in 0 until s) {
                val n = (hash(x, y, 8) and 11) - 5
                var c = rgb(22 + n, 30 + n, 48 + n)
                if (x % 32 == 0 || y % 32 == 0) c = rgb(12, 16, 28)
                if (y in 52..58) c = rgb(40, 145, 255)
                if (y in 60..63) c = rgb(255, 35, 65)
                if (y in 65..70) c = rgb(230, 238, 248)
                w8[y * s + x] = c
            }
        }
        wallTextures[0] = wallTextures[2]
    }

    // ==================== 3. 128x128 HIGH-RES ROAD & SIDEWALK TEXTURES ====================

    private fun buildFloorTextures() {
        val s = texSize // 128

        // 0: Wet Cyberpunk Asphalt Road with double yellow dashes & wet neon sheen
        val f0 = floorTextures[0]
        for (y in 0 until s) {
            for (x in 0 until s) {
                val n = (hash(x, y, 40) and 15) - 7
                var c = rgb(24 + n, 26 + n, 32 + n)
                // Subtle wet neon puddle reflections
                val puddle = hash(x / 8, y / 8, 41) and 31
                if (puddle == 0) c = rgb(20, 44, 58)
                if (puddle == 1) c = rgb(46, 22, 46)
                // Dashed lane markings
                if (x in 62..65 && (y % 32 < 18)) c = rgb(225, 185, 35)
                if (y in 62..65 && (x % 32 < 18)) c = rgb(185, 155, 35)
                // Subtle glowing road edge line
                if (x in 2..3 || x in 124..125) c = rgb(0, 115, 145)
                f0[y * s + x] = c
            }
        }

        // 1: Intersection Crosswalk (Zebra Stripes)
        val f1 = floorTextures[1]
        for (y in 0 until s) {
            for (x in 0 until s) {
                val n = (hash(x, y, 42) and 13) - 6
                var c = rgb(25 + n, 27 + n, 33 + n)
                if (x % 24 in 5..16 && y in 14..113) {
                    c = rgb(205 + n / 2, 212 + n / 2, 220 + n / 2)
                }
                if (y in 6..9 || y in 118..121) c = rgb(0, 195, 225)
                f1[y * s + x] = c
            }
        }

        // 2: Cyberpunk Sidewalk Concrete Slabs + Glowing Cyan Curb
        val f2 = floorTextures[2]
        for (y in 0 until s) {
            for (x in 0 until s) {
                val n = (hash(x, y, 43) and 15) - 7
                var c = rgb(44 + n, 48 + n, 56 + n)
                if (x % 32 == 0 || y % 32 == 0) c = rgb(24, 28, 36)
                if (x in 0..2 || y in 0..2) c = rgb(0, 165, 200)
                f2[y * s + x] = c
            }
        }

        // 3: Corp Plaza Sleek Neon Tile Grid
        val f3 = floorTextures[3]
        for (y in 0 until s) {
            for (x in 0 until s) {
                val n = (hash(x, y, 44) and 9) - 4
                var c = rgb(20 + n, 26 + n, 38 + n)
                if (x % 32 in 0..1 || y % 32 in 0..1) c = rgb(0, 185, 220)
                if (x in 60..67 && y in 60..67) c = rgb(255, 200, 45)
                f3[y * s + x] = c
            }
        }
    }

    // ==================== 4. 64x80 HIGH-DETAIL CHARACTER SPRITES ====================

    private fun buildHighResCharacterSprites() {
        val w = 64
        val h = 80
        for (role in EnemyRole.values()) {
            for (frame in 0..3) {
                val sp = IntArray(w * h)
                val (pr, pg, pb) = when (role) {
                    EnemyRole.RANGED_PUNK -> Triple(245, 35, 135)
                    EnemyRole.MELEE_RUSHER -> Triple(255, 70, 30)
                    EnemyRole.GANG_BOSS -> Triple(255, 195, 25)
                    EnemyRole.CYBERPSYCHO -> Triple(220, 35, 255)
                    EnemyRole.NCPD_OFFICER -> Triple(40, 130, 255)
                    EnemyRole.MAXTAC_ELITE -> Triple(0, 245, 255)
                    EnemyRole.CIVILIAN -> Triple(65, 205, 165)
                }
                val (ar, ag, ab) = when (role) {
                    EnemyRole.GANG_BOSS -> Triple(54, 24, 82)
                    EnemyRole.CYBERPSYCHO -> Triple(34, 18, 48)
                    EnemyRole.MAXTAC_ELITE -> Triple(22, 34, 58)
                    EnemyRole.NCPD_OFFICER -> Triple(22, 36, 70)
                    EnemyRole.MELEE_RUSHER -> Triple(50, 24, 28)
                    EnemyRole.CIVILIAN -> Triple(48, 60, 74)
                    EnemyRole.RANGED_PUNK -> Triple(36, 28, 48)
                }
                val primary = rgb(pr, pg, pb)
                val skin = rgb(222, 182, 155)
                val skinShade = rgb(178, 138, 115)

                if (frame == 3) {
                    // Collapsed defeated character on wet street
                    fillRect(sp, w, h, 8, 66, 48, 10, rgb(12, 10, 18))
                    fillGradientRect(sp, w, h, 10, 58, 42, 14, ar, ag, ab, ar / 2, ag / 2, ab / 2)
                    fillRect(sp, w, h, 18, 60, 24, 4, primary)
                    drawCircle(sp, w, h, 50, 64, 6, skin)
                    fillRect(sp, w, h, 16, 72, 28, 3, rgb(165, 15, 30))
                } else {
                    val stride = if (frame == 0) -3 else if (frame == 1) 3 else 0
                    val isHeavy = role == EnemyRole.GANG_BOSS || role == EnemyRole.MAXTAC_ELITE || role == EnemyRole.CYBERPSYCHO
                    val torsoW = if (isHeavy) 28 else 22
                    val tx = 32 - torsoW / 2

                    // Ground shadow ellipse
                    fillRect(sp, w, h, 14, 74, 36, 4, rgb(10, 12, 18))

                    // Head, Cyber Hair/Helmet & Glowing Cyber Visor
                    drawCircle(sp, w, h, 32, 13, 8, skin)
                    fillRect(sp, w, h, 26, 17, 12, 3, skinShade) // jaw shading
                    if (role == EnemyRole.MAXTAC_ELITE || role == EnemyRole.NCPD_OFFICER || role == EnemyRole.CYBERPSYCHO) {
                        // Full tactical cyber helmet
                        fillTrapezoid(sp, w, h, 4, 13, 25f, 39f, 22f, 42f, ar + 15, ag + 15, ab + 15, ar, ag, ab)
                        drawGlowLight(sp, w, h, 32, 13, 8, 2, rgb(235, 255, 255), primary)
                    } else {
                        // Neon punk hair / visor
                        fillTrapezoid(sp, w, h, 3, 10, 26f, 38f, 23f, 41f, pr, pg, pb, pr / 2, pg / 2, pb / 2)
                        if (role != EnemyRole.CIVILIAN) {
                            drawGlowLight(sp, w, h, 32, 13, 7, 2, rgb(225, 255, 255), rgb(0, 245, 255))
                        } else {
                            fillRect(sp, w, h, 27, 12, 3, 2, rgb(25, 25, 32))
                            fillRect(sp, w, h, 34, 12, 3, 2, rgb(25, 25, 32))
                        }
                    }

                    // Neck + High Glowing Cyber Jacket Collar
                    fillRect(sp, w, h, 28, 20, 8, 4, skinShade)
                    fillRect(sp, w, h, tx - 1, 21, torsoW + 2, 4, primary)

                    // Sculpted Armor / Trenchcoat Torso with Specular Shading
                    fillGradientRect(sp, w, h, tx, 24, torsoW, 24, ar + 18, ag + 18, ab + 18, ar / 2, ag / 2, ab / 2, 0.25f)
                    // Shoulder pads
                    fillGradientRect(sp, w, h, tx - 4, 24, 7, 9, pr, pg, pb, ar, ag, ab, 0.2f)
                    fillGradientRect(sp, w, h, tx + torsoW - 3, 24, 7, 9, pr, pg, pb, ar, ag, ab, 0.2f)
                    // Tactical chest harness & glowing core/badge
                    fillRect(sp, w, h, 28, 28, 8, 12, rgb(18, 22, 32))
                    drawGlowLight(sp, w, h, 32, 33, 3, 3, rgb(255, 255, 255), primary)
                    // Belt with metallic buckle
                    fillRect(sp, w, h, tx, 45, torsoW, 4, rgb(22, 24, 30))
                    fillRect(sp, w, h, 29, 45, 6, 4, rgb(195, 205, 220))

                    // Shaded Legs & Heavy Cyber Boots (Animated Stride)
                    val leftLegY = 49 + max(0, stride)
                    val rightLegY = 49 + max(0, -stride)
                    fillGradientRect(sp, w, h, 22, leftLegY, 8, 22, 34, 38, 52, 18, 20, 28, 0.3f)
                    fillGradientRect(sp, w, h, 34, rightLegY, 8, 22, 34, 38, 52, 18, 20, 28, 0.3f)
                    // Knee armor pads
                    fillRect(sp, w, h, 23, leftLegY + 8, 6, 4, primary)
                    fillRect(sp, w, h, 35, rightLegY + 8, 6, 4, primary)
                    // Boots
                    fillRect(sp, w, h, 20, min(71, leftLegY + 19), 10, 5, rgb(16, 18, 24))
                    fillRect(sp, w, h, 34, min(71, rightLegY + 19), 10, 5, rgb(16, 18, 24))
                    fillRect(sp, w, h, 20, min(74, leftLegY + 22), 10, 2, primary)
                    fillRect(sp, w, h, 34, min(74, rightLegY + 22), 10, 2, primary)

                    // Arms & Detailed Weapons
                    if (role == EnemyRole.MELEE_RUSHER || role == EnemyRole.CYBERPSYCHO) {
                        val slashY = if (frame == 2) 16 else 28
                        fillGradientRect(sp, w, h, tx - 8, slashY, 6, 18, ar + 20, ag + 20, ab + 20, ar / 2, ag / 2, ab / 2)
                        fillGradientRect(sp, w, h, tx + torsoW + 2, slashY, 6, 18, ar + 20, ag + 20, ab + 20, ar / 2, ag / 2, ab / 2)
                        // Glowing Mantis Thermal Blades!
                        drawGlowLight(sp, w, h, tx - 10, slashY + 14, 3, 12, rgb(255, 240, 160), rgb(255, 50, 25))
                        drawGlowLight(sp, w, h, tx + torsoW + 10, slashY + 14, 3, 12, rgb(255, 240, 160), rgb(255, 50, 25))
                    } else if (role != EnemyRole.CIVILIAN) {
                        fillGradientRect(sp, w, h, tx - 6, 28, 6, 18, ar + 15, ag + 15, ab + 15, ar / 2, ag / 2, ab / 2)
                        fillGradientRect(sp, w, h, tx + torsoW, 27, 10, 7, ar + 15, ag + 15, ab + 15, ar / 2, ag / 2, ab / 2)
                        // High-detail gun silhouette
                        fillGradientRect(sp, w, h, tx + torsoW + 4, 26, 14, 6, 175, 190, 210, 65, 72, 88)
                        fillRect(sp, w, h, tx + torsoW + 6, 28, 8, 2, primary)
                        if (frame == 2) {
                            drawGlowLight(sp, w, h, tx + torsoW + 18, 28, 6, 6, rgb(255, 255, 255), rgb(255, 185, 35))
                        }
                    } else {
                        fillGradientRect(sp, w, h, tx - 6, 27 + stride / 2, 6, 19, ar + 12, ag + 12, ab + 12, ar / 2, ag / 2, ab / 2)
                        fillGradientRect(sp, w, h, tx + torsoW, 27 - stride / 2, 6, 19, ar + 12, ag + 12, ab + 12, ar / 2, ag / 2, ab / 2)
                    }
                }
                enemySprites[role to frame] = Tex2D(w, h, sp)
            }
        }
    }

    // ==================== 5. 64x64 STATIONS & 40x40 PICKUPS ====================

    private fun buildStationAndPickupSprites() {
        val ss = 64
        // Ripperdoc Holographic Clinic Pod
        run {
            val b = IntArray(ss * ss)
            fillGradientRect(b, ss, ss, 10, 8, 44, 52, 28, 62, 78, 12, 26, 36, 0.25f)
            fillRect(b, ss, ss, 14, 12, 36, 26, rgb(8, 22, 34))
            drawGlowLight(b, ss, ss, 32, 25, 4, 11, rgb(235, 255, 255), rgb(0, 245, 255))
            drawGlowLight(b, ss, ss, 32, 25, 11, 4, rgb(235, 255, 255), rgb(0, 245, 255))
            fillRect(b, ss, ss, 14, 42, 36, 4, rgb(0, 235, 255))
            stationSprites[StationType.RIPPERDOC] = Tex2D(ss, ss, b)
        }
        // Black Market Arms Kiosk
        run {
            val b = IntArray(ss * ss)
            fillGradientRect(b, ss, ss, 8, 10, 48, 50, 62, 40, 22, 26, 16, 12, 0.25f)
            fillRect(b, ss, ss, 12, 14, 40, 22, rgb(20, 12, 8))
            drawGlowLight(b, ss, ss, 32, 25, 14, 4, rgb(255, 245, 170), rgb(255, 175, 20))
            fillRect(b, ss, ss, 12, 40, 40, 4, rgb(255, 115, 25))
            stationSprites[StationType.SHOP] = Tex2D(ss, ss, b)
        }
        // Garage Terminal
        run {
            val b = IntArray(ss * ss)
            fillGradientRect(b, ss, ss, 8, 10, 48, 50, 24, 52, 42, 12, 24, 20, 0.25f)
            fillRect(b, ss, ss, 12, 14, 40, 22, rgb(8, 22, 16))
            drawGlowLight(b, ss, ss, 32, 25, 14, 5, rgb(225, 255, 235), rgb(0, 255, 145))
            fillRect(b, ss, ss, 12, 40, 40, 4, rgb(0, 255, 160))
            stationSprites[StationType.GARAGE] = Tex2D(ss, ss, b)
        }
        // Hackable Security Terminal
        run {
            val b = IntArray(ss * ss)
            fillGradientRect(b, ss, ss, 16, 10, 32, 50, 26, 40, 34, 12, 18, 16, 0.2f)
            fillRect(b, ss, ss, 20, 14, 24, 22, rgb(6, 26, 16))
            fillRect(b, ss, ss, 22, 18, 18, 3, rgb(0, 255, 140))
            fillRect(b, ss, ss, 22, 24, 14, 3, rgb(0, 255, 140))
            fillRect(b, ss, ss, 22, 30, 19, 2, rgb(0, 225, 255))
            drawGlowLight(b, ss, ss, 32, 6, 4, 4, rgb(220, 255, 230), rgb(0, 255, 155))
            stationSprites[StationType.TERMINAL] = Tex2D(ss, ss, b)
        }

        val ps = 40
        run {
            val c = IntArray(ps * ps)
            fillGradientRect(c, ps, ps, 8, 14, 24, 16, 255, 225, 60, 180, 130, 10)
            fillRect(c, ps, ps, 12, 18, 16, 8, rgb(36, 28, 10))
            drawGlowLight(c, ps, ps, 20, 22, 5, 3, rgb(255, 255, 210), rgb(255, 205, 25))
            pickupSprites[PickupType.CREDITS] = Tex2D(ps, ps, c)
        }
        run {
            val a = IntArray(ps * ps)
            fillGradientRect(a, ps, ps, 8, 14, 24, 18, 42, 118, 64, 18, 52, 28)
            fillRect(a, ps, ps, 10, 17, 20, 3, rgb(0, 255, 145))
            fillRect(a, ps, ps, 13, 23, 4, 6, rgb(245, 205, 65))
            fillRect(a, ps, ps, 21, 23, 4, 6, rgb(245, 205, 65))
            pickupSprites[PickupType.AMMO] = Tex2D(ps, ps, a)
        }
        run {
            val m = IntArray(ps * ps)
            fillGradientRect(m, ps, ps, 8, 14, 24, 18, 242, 246, 252, 185, 194, 208)
            fillRect(m, ps, ps, 17, 17, 6, 12, rgb(255, 30, 65))
            fillRect(m, ps, ps, 14, 20, 12, 6, rgb(255, 30, 65))
            pickupSprites[PickupType.MEDKIT] = Tex2D(ps, ps, m)
        }
        run {
            val sc = IntArray(ps * ps)
            fillGradientRect(sc, ps, ps, 10, 14, 20, 16, 185, 70, 255, 92, 24, 145)
            drawGlowLight(sc, ps, ps, 20, 22, 5, 4, rgb(225, 255, 255), rgb(0, 240, 255))
            pickupSprites[PickupType.SCRAP] = Tex2D(ps, ps, sc)
        }
    }

    // ==================== 6. 128x80 MULTI-ANGLE HD VEHICLE TEXTURES (WITH FLASHING SIRENS!) ====================

    private fun drawDetailedWheel(buf: IntArray, w: Int, h: Int, cx: Int, cy: Int, radius: Int, rimR: Int, rimG: Int, rimB: Int) {
        for (y in (cy - radius)..(cy + radius)) {
            for (x in (cx - radius)..(cx + radius)) {
                val dx = x - cx
                val dy = y - cy
                val d = hypot(dx.toFloat(), dy.toFloat())
                if (d > radius) continue
                val col = when {
                    d > radius * 0.72f -> {
                        val tread = if (((x + y) and 3) == 0) 6 else 0
                        rgb(18 + tread, 20 + tread, 26 + tread)
                    }
                    d > radius * 0.62f -> rgb(rimR, rimG, rimB)
                    d > radius * 0.24f -> {
                        val ang = atan2(dy.toFloat(), dx.toFloat())
                        val spoke = abs(sin(ang * 2.5f))
                        if (spoke > 0.72f) rgb(172, 184, 202)
                        else if (dx > 0 && d < radius * 0.50f) rgb(235, 45, 55)
                        else rgb(32, 36, 46)
                    }
                    else -> rgb(215, 225, 240)
                }
                setPx(buf, w, h, x, y, col)
            }
        }
    }

    private fun buildHighResVehicleTextures() {
        val w = 128
        val h = 80

        for (model in VehicleModel.values()) {
            val br = model.bodyR
            val bg = model.bodyG
            val bb = model.bodyB
            val ar = model.accentR
            val ag = model.accentG
            val ab = model.accentB
            val accentCol = rgb(ar, ag, ab)
            val isPolice = model.isPolice
            val sirenPhases = if (isPolice) listOf(0, 1) else listOf(0)

            for (sPhase in sirenPhases) {
                val leftBeaconCol = if (sPhase == 0) rgb(255, 25, 55) else rgb(30, 145, 255)
                val rightBeaconCol = if (sPhase == 0) rgb(30, 145, 255) else rgb(255, 25, 55)

                // FRONT
                run {
                    val buf = IntArray(w * h)
                    fillRect(buf, w, h, 14, 70, 100, 7, rgb(8, 10, 16))
                    for (x in 20..108) {
                        val edge = 1f - abs(x - 64f) / 48f
                        setPx(buf, w, h, x, 73, shadeRgb(ar, ag, ab, 0.35f + edge * 0.65f))
                        setPx(buf, w, h, x, 74, shadeRgb(ar, ag, ab, 0.25f + edge * 0.45f))
                    }
                    if (model.isBike) {
                        fillGradientRect(buf, w, h, 52, 46, 24, 27, 22, 24, 30, 12, 14, 18, 0.2f)
                        fillGradientRect(buf, w, h, 47, 26, 5, 36, 175, 185, 200, 90, 96, 110, 0.3f)
                        fillGradientRect(buf, w, h, 76, 26, 5, 36, 175, 185, 200, 90, 96, 110, 0.3f)
                        fillTrapezoid(buf, w, h, 12, 30, 52f, 76f, 38f, 90f, 22, 48, 72, 10, 22, 38, glassSheen = true)
                        fillTrapezoid(buf, w, h, 28, 52, 36f, 92f, 44f, 84f, br, bg, bb, (br * 0.55f).toInt(), (bg * 0.55f).toInt(), (bb * 0.55f).toInt())
                        fillRect(buf, w, h, 24, 24, 80, 4, rgb(42, 46, 56))
                        fillRect(buf, w, h, 22, 23, 10, 6, accentCol)
                        fillRect(buf, w, h, 96, 23, 10, 6, accentCol)
                        drawGlowLight(buf, w, h, 51, 38, 8, 4, rgb(255, 255, 255), accentCol)
                        drawGlowLight(buf, w, h, 77, 38, 8, 4, rgb(255, 255, 255), accentCol)
                    } else {
                        fillGradientRect(buf, w, h, 14, 52, 18, 21, 22, 24, 30, 12, 13, 18, 0.15f)
                        fillGradientRect(buf, w, h, 96, 52, 18, 21, 22, 24, 30, 12, 13, 18, 0.15f)
                        fillRect(buf, w, h, 18, 30, 11, 5, shadeRgb(br, bg, bb, 0.85f))
                        fillRect(buf, w, h, 99, 30, 11, 5, shadeRgb(br, bg, bb, 0.85f))

                        if (isPolice) {
                            fillRect(buf, w, h, 42, 10, 44, 6, rgb(30, 34, 42))
                            drawGlowLight(buf, w, h, 50, 13, 10, 4, rgb(255, 245, 245), leftBeaconCol)
                            drawGlowLight(buf, w, h, 78, 13, 10, 4, rgb(240, 250, 255), rightBeaconCol)
                        }

                        fillTrapezoid(buf, w, h, 16, 22, 36f, 92f, 30f, 98f, br, bg, bb, (br * 0.85f).toInt(), (bg * 0.85f).toInt(), (bb * 0.85f).toInt())
                        fillTrapezoid(buf, w, h, 21, 37, 32f, 96f, 22f, 106f, 24, 56, 86, 10, 20, 36, glassSheen = true)
                        fillTrapezoid(buf, w, h, 37, 49, 18f, 110f, 11f, 117f, min(255, br + 24), min(255, bg + 24), min(255, bb + 24), (br * 0.72f).toInt(), (bg * 0.72f).toInt(), (bb * 0.72f).toInt())
                        fillGradientRect(buf, w, h, 10, 48, 108, 17, br, bg, bb, (br * 0.5f).toInt(), (bg * 0.5f).toInt(), (bb * 0.5f).toInt(), 0.25f)
                        if (isPolice) {
                            fillRect(buf, w, h, 42, 38, 44, 10, rgb(225, 232, 242))
                            fillRect(buf, w, h, 38, 47, 4, 21, rgb(100, 112, 128))
                            fillRect(buf, w, h, 86, 47, 4, 21, rgb(100, 112, 128))
                            fillRect(buf, w, h, 38, 53, 52, 3, rgb(120, 132, 148))
                        }
                        fillRect(buf, w, h, 36, 54, 56, 10, rgb(12, 14, 20))
                        for (gx in 38..90 step 4) fillRect(buf, w, h, gx, 55, 1, 8, rgb(28, 34, 46))
                        fillRect(buf, w, h, 16, 66, 96, 1, accentCol)
                        drawGlowLight(buf, w, h, 24, 52, 11, 3, rgb(255, 255, 255), accentCol)
                        drawGlowLight(buf, w, h, 104, 52, 11, 3, rgb(255, 255, 255), accentCol)
                    }
                    vehicleTextures[Triple(model, VehicleView.FRONT, sPhase)] = Tex2D(w, h, buf)
                }

                // SIDE
                run {
                    val buf = IntArray(w * h)
                    fillRect(buf, w, h, 10, 69, 108, 7, rgb(8, 10, 16))
                    for (x in 18..110) {
                        setPx(buf, w, h, x, 72, shadeRgb(ar, ag, ab, 0.85f))
                        setPx(buf, w, h, x, 73, shadeRgb(ar, ag, ab, 0.42f))
                    }
                    if (model.isBike) {
                        drawDetailedWheel(buf, w, h, 26, 58, 15, ar, ag, ab)
                        drawDetailedWheel(buf, w, h, 102, 58, 15, ar, ag, ab)
                        fillGradientRect(buf, w, h, 32, 46, 62, 16, 48, 52, 64, 24, 26, 34, 0.3f)
                        fillTrapezoid(buf, w, h, 24, 48, 76f, 102f, 44f, 114f, br, bg, bb, (br * 0.65f).toInt(), (bg * 0.65f).toInt(), (bb * 0.65f).toInt())
                        fillTrapezoid(buf, w, h, 30, 44, 18f, 52f, 26f, 66f, br, bg, bb, (br * 0.7f).toInt(), (bg * 0.7f).toInt(), (bb * 0.7f).toInt())
                        fillTrapezoid(buf, w, h, 16, 28, 76f, 88f, 84f, 104f, 24, 62, 92, 12, 24, 40, glassSheen = true)
                        fillRect(buf, w, h, 30, 43, 74, 2, accentCol)
                        drawGlowLight(buf, w, h, 112, 38, 6, 3, rgb(255, 255, 255), accentCol)
                        drawGlowLight(buf, w, h, 18, 34, 5, 3, rgb(255, 180, 180), rgb(255, 25, 45))
                    } else {
                        fillRect(buf, w, h, 7, 29, 16, 4, shadeRgb(br, bg, bb, 0.75f))
                        fillRect(buf, w, h, 12, 33, 4, 7, rgb(24, 26, 34))
                        if (isPolice) {
                            fillRect(buf, w, h, 50, 12, 22, 6, rgb(32, 36, 46))
                            drawGlowLight(buf, w, h, 56, 15, 6, 4, rgb(255, 235, 235), leftBeaconCol)
                            drawGlowLight(buf, w, h, 66, 15, 6, 4, rgb(235, 248, 255), rightBeaconCol)
                        }
                        fillTrapezoid(buf, w, h, 18, 38, 36f, 76f, 20f, 96f, br, bg, bb, (br * 0.8f).toInt(), (bg * 0.8f).toInt(), (bb * 0.8f).toInt())
                        fillTrapezoid(buf, w, h, 21, 37, 40f, 74f, 29f, 91f, 26, 58, 88, 10, 20, 36, glassSheen = true)
                        fillRect(buf, w, h, 59, 21, 3, 16, rgb(22, 26, 34))
                        fillTrapezoid(buf, w, h, 37, 50, 10f, 115f, 8f, 121f, min(255, br + 22), min(255, bg + 22), min(255, bb + 22), (br * 0.75f).toInt(), (bg * 0.75f).toInt(), (bb * 0.75f).toInt())
                        fillGradientRect(buf, w, h, 8, 49, 113, 14, br, bg, bb, (br * 0.45f).toInt(), (bg * 0.45f).toInt(), (bb * 0.45f).toInt(), 0.22f)
                        if (isPolice) {
                            fillGradientRect(buf, w, h, 42, 39, 38, 22, 232, 238, 245, 180, 190, 205, 0.25f)
                            fillRect(buf, w, h, 48, 47, 26, 4, accentCol)
                        }
                        fillRect(buf, w, h, 10, 52, 108, 2, accentCol)
                        fillRect(buf, w, h, 16, 47, 28, 18, rgb(10, 12, 18))
                        fillRect(buf, w, h, 84, 47, 28, 18, rgb(10, 12, 18))
                        drawDetailedWheel(buf, w, h, 30, 59, 13, ar, ag, ab)
                        drawDetailedWheel(buf, w, h, 98, 59, 13, ar, ag, ab)
                        drawGlowLight(buf, w, h, 118, 47, 5, 3, rgb(255, 255, 255), accentCol)
                        drawGlowLight(buf, w, h, 10, 45, 5, 3, rgb(255, 190, 190), rgb(255, 25, 55))
                    }
                    vehicleTextures[Triple(model, VehicleView.SIDE, sPhase)] = Tex2D(w, h, buf)
                }

                // REAR
                run {
                    val buf = IntArray(w * h)
                    fillRect(buf, w, h, 14, 70, 100, 7, rgb(8, 10, 16))
                    for (x in 20..108) {
                        val edge = 1f - abs(x - 64f) / 48f
                        setPx(buf, w, h, x, 73, shadeRgb(255, 30, 60, 0.35f + edge * 0.65f))
                    }
                    if (model.isBike) {
                        fillGradientRect(buf, w, h, 48, 44, 32, 29, 20, 22, 28, 10, 12, 16, 0.2f)
                        fillTrapezoid(buf, w, h, 24, 46, 44f, 84f, 36f, 92f, br, bg, bb, (br * 0.55f).toInt(), (bg * 0.55f).toInt(), (bb * 0.55f).toInt())
                        drawGlowLight(buf, w, h, 64, 33, 18, 3, rgb(255, 210, 210), rgb(255, 25, 55))
                    } else {
                        fillGradientRect(buf, w, h, 12, 52, 20, 21, 20, 22, 28, 10, 12, 16, 0.15f)
                        fillGradientRect(buf, w, h, 96, 52, 20, 21, 20, 22, 28, 10, 12, 16, 0.15f)
                        if (isPolice) {
                            fillRect(buf, w, h, 42, 10, 44, 6, rgb(30, 34, 42))
                            drawGlowLight(buf, w, h, 50, 13, 10, 4, rgb(255, 245, 245), leftBeaconCol)
                            drawGlowLight(buf, w, h, 78, 13, 10, 4, rgb(240, 250, 255), rightBeaconCol)
                        }
                        fillTrapezoid(buf, w, h, 16, 36, 34f, 94f, 20f, 108f, br, bg, bb, (br * 0.7f).toInt(), (bg * 0.7f).toInt(), (bb * 0.7f).toInt())
                        fillTrapezoid(buf, w, h, 20, 35, 38f, 90f, 28f, 100f, 16, 22, 32, 8, 10, 16)
                        fillRect(buf, w, h, 14, 34, 100, 4, shadeRgb(br, bg, bb, 0.88f))
                        fillRect(buf, w, h, 16, 34, 96, 1, accentCol)
                        fillGradientRect(buf, w, h, 10, 38, 108, 28, br, bg, bb, (br * 0.45f).toInt(), (bg * 0.45f).toInt(), (bb * 0.45f).toInt(), 0.25f)
                        fillRect(buf, w, h, 14, 42, 100, 7, rgb(18, 10, 16))
                        drawGlowLight(buf, w, h, 32, 45, 16, 3, rgb(255, 220, 220), rgb(255, 20, 55))
                        drawGlowLight(buf, w, h, 64, 45, 20, 2, rgb(255, 120, 140), rgb(255, 20, 55))
                        drawGlowLight(buf, w, h, 96, 45, 16, 3, rgb(255, 220, 220), rgb(255, 20, 55))
                        drawGlowLight(buf, w, h, 28, 62, 4, 3, rgb(180, 240, 255), accentCol)
                        drawGlowLight(buf, w, h, 100, 62, 4, 3, rgb(180, 240, 255), accentCol)
                    }
                    vehicleTextures[Triple(model, VehicleView.REAR, sPhase)] = Tex2D(w, h, buf)
                }
            }
        }
    }

    // ==================== 7. 128x96 HIGH-RES FIRST-PERSON WEAPON MODELS (8 WEAPONS!) ====================

    private fun drawCyberHands(buf: IntArray, w: Int, h: Int, leftX: Int, rightX: Int, yTop: Int, accentCol: Int) {
        fillGradientRect(buf, w, h, leftX, yTop, 22, h - yTop, 46, 44, 58, 22, 22, 30, 0.22f)
        fillGradientRect(buf, w, h, rightX, yTop, 22, h - yTop, 46, 44, 58, 22, 22, 30, 0.22f)
        fillRect(buf, w, h, leftX + 4, yTop + 6, 14, 3, accentCol)
        fillRect(buf, w, h, rightX + 4, yTop + 6, 14, 3, accentCol)
    }

    private fun buildHighResWeaponSprites() {
        val w = wpW // 128
        val h = wpH // 96

        // 1. Unity M-10 Cyber Pistol
        run {
            val b = IntArray(w * h)
            fillGradientRect(b, w, h, 48, 20, 32, 44, 58, 66, 84, 24, 28, 38, 0.22f)
            fillGradientRect(b, w, h, 52, 16, 24, 36, 98, 112, 134, 42, 48, 62, 0.18f)
            fillRect(b, w, h, 57, 14, 14, 6, rgb(14, 16, 22)) // bore
            drawGlowLight(b, w, h, 51, 26, 2, 4, rgb(230, 255, 255), rgb(0, 245, 255))
            drawGlowLight(b, w, h, 77, 26, 2, 4, rgb(230, 255, 255), rgb(0, 245, 255))
            fillRect(b, w, h, 62, 20, 4, 5, rgb(255, 90, 25)) // holo front sight
            fillRect(b, w, h, 48, 42, 32, 3, rgb(0, 235, 255))
            drawCyberHands(b, w, h, 42, 64, 58, rgb(0, 235, 255))
            weaponSprites[WeaponType.UNITY_M10] = b
        }

        // 2. Lexington M-10AF Full-Auto SMG
        run {
            val b = IntArray(w * h)
            fillGradientRect(b, w, h, 44, 16, 40, 48, 48, 52, 68, 22, 24, 34, 0.25f)
            fillRect(b, w, h, 56, 8, 16, 12, rgb(28, 32, 42)) // suppressor tip
            fillRect(b, w, h, 50, 22, 28, 12, rgb(18, 26, 38)) // holo reflex frame
            drawGlowLight(b, w, h, 64, 27, 4, 2, rgb(255, 255, 255), rgb(255, 45, 145))
            fillRect(b, w, h, 44, 40, 40, 3, rgb(255, 45, 145))
            fillRect(b, w, h, 54, 48, 20, 6, rgb(0, 255, 175)) // digital ammo counter
            drawCyberHands(b, w, h, 38, 68, 60, rgb(255, 45, 145))
            weaponSprites[WeaponType.LEXINGTON_SMG] = b
        }

        // 3. Crusher Heavy Combat Shotgun
        run {
            val b = IntArray(w * h)
            fillGradientRect(b, w, h, 38, 12, 20, 52, 68, 76, 90, 28, 32, 40, 0.2f)
            fillGradientRect(b, w, h, 70, 12, 20, 52, 68, 76, 90, 28, 32, 40, 0.2f)
            fillGradientRect(b, w, h, 34, 42, 60, 24, 88, 54, 28, 42, 24, 14, 0.3f)
            fillRect(b, w, h, 40, 48, 48, 4, rgb(255, 175, 25))
            drawGlowLight(b, w, h, 64, 34, 6, 3, rgb(255, 245, 190), rgb(255, 145, 25))
            drawCyberHands(b, w, h, 34, 72, 62, rgb(255, 175, 25))
            weaponSprites[WeaponType.SHOTGUN] = b
        }

        // 4. M-179 Achilles Tech Pulse Rifle
        run {
            val b = IntArray(w * h)
            fillGradientRect(b, w, h, 40, 10, 48, 54, 32, 48, 68, 16, 24, 36, 0.24f)
            fillRect(b, w, h, 44, 12, 8, 44, rgb(0, 235, 255))
            fillRect(b, w, h, 76, 12, 8, 44, rgb(0, 235, 255))
            fillGradientRect(b, w, h, 54, 14, 20, 38, 110, 140, 170, 48, 64, 84, 0.25f)
            drawGlowLight(b, w, h, 64, 26, 8, 4, rgb(240, 255, 255), rgb(0, 245, 255))
            drawCyberHands(b, w, h, 36, 70, 62, rgb(0, 245, 255))
            weaponSprites[WeaponType.TECH_RIFLE] = b
        }

        // 5. Malorian Arms 3516 (Legendary Silverhand Hand Cannon — Chrome & Fire Gold!)
        run {
            val b = IntArray(w * h)
            fillGradientRect(b, w, h, 44, 12, 40, 50, 210, 218, 232, 92, 98, 114, 0.20f)
            fillGradientRect(b, w, h, 52, 8, 24, 42, 238, 242, 250, 120, 128, 144, 0.16f)
            fillRect(b, w, h, 56, 6, 16, 6, rgb(16, 16, 22))
            // Glowing magma-gold barrel vents
            drawGlowLight(b, w, h, 48, 24, 3, 8, rgb(255, 245, 180), rgb(255, 95, 20))
            drawGlowLight(b, w, h, 80, 24, 3, 8, rgb(255, 245, 180), rgb(255, 95, 20))
            fillRect(b, w, h, 54, 38, 20, 4, rgb(255, 205, 40))
            drawCyberHands(b, w, h, 40, 66, 58, rgb(255, 200, 40))
            weaponSprites[WeaponType.MALORIAN_3516] = b
        }

        // 6. Nekomata Tech Rail-Sniper
        run {
            val b = IntArray(w * h)
            fillGradientRect(b, w, h, 48, 4, 32, 60, 42, 48, 66, 18, 22, 32, 0.25f)
            // Twin electromagnetic rails
            fillRect(b, w, h, 50, 4, 5, 42, rgb(180, 195, 215))
            fillRect(b, w, h, 73, 4, 5, 42, rgb(180, 195, 215))
            drawGlowLight(b, w, h, 64, 22, 4, 16, rgb(235, 255, 255), rgb(185, 65, 255))
            // Large sniper holographic scope
            fillRect(b, w, h, 52, 34, 24, 16, rgb(16, 20, 30))
            drawGlowLight(b, w, h, 64, 42, 7, 5, rgb(235, 255, 255), rgb(0, 255, 175))
            drawCyberHands(b, w, h, 40, 66, 62, rgb(185, 65, 255))
            weaponSprites[WeaponType.NEKOMATA_SNIPER] = b
        }

        // 7. Smart-Link Heavy LMG
        run {
            val b = IntArray(w * h)
            fillGradientRect(b, w, h, 30, 18, 68, 46, 52, 58, 72, 22, 26, 34, 0.22f)
            // Triple rotary barrels
            fillGradientRect(b, w, h, 42, 6, 10, 26, 145, 155, 170, 58, 64, 76)
            fillGradientRect(b, w, h, 59, 4, 10, 28, 165, 175, 190, 68, 74, 86)
            fillGradientRect(b, w, h, 76, 6, 10, 26, 145, 155, 170, 58, 64, 76)
            // Glowing green smart-target display
            fillRect(b, w, h, 46, 32, 36, 14, rgb(10, 28, 18))
            drawGlowLight(b, w, h, 64, 39, 12, 4, rgb(230, 255, 235), rgb(0, 255, 130))
            drawCyberHands(b, w, h, 26, 80, 60, rgb(0, 255, 130))
            weaponSprites[WeaponType.SMART_LMG] = b
        }

        // 8. Mantis Thermal Blades (Dual Glowing Crimson Cyber-Blades)
        run {
            val b = IntArray(w * h)
            for (i in 0 until 54) {
                val lx = 10 + i / 2
                val rx = 110 - i / 2
                val yy = 68 - i
                fillRect(b, w, h, lx, yy, 8, 8, rgb(255, 55, 25))
                fillRect(b, w, h, lx + 2, yy, 3, 6, rgb(255, 235, 140))
                fillRect(b, w, h, rx, yy, 8, 8, rgb(255, 55, 25))
                fillRect(b, w, h, rx + 2, yy, 3, 6, rgb(255, 235, 140))
            }
            drawCyberHands(b, w, h, 6, 100, 64, rgb(255, 65, 30))
            weaponSprites[WeaponType.MANTIS_BLADES] = b
        }

        // 48x48 Starburst Muzzle Flash
        for (y in 0 until 48) {
            for (x in 0 until 48) {
                val dx = x - 24f
                val dy = y - 24f
                val d = hypot(dx, dy)
                val ang = atan2(dy, dx)
                val spike = 13f + 9f * abs(sin(ang * 4f))
                if (d < spike) {
                    muzzleFlashSprite[y * 48 + x] = when {
                        d < 6.5f -> rgb(255, 255, 255)
                        d < 14f -> rgb(255, 235, 95)
                        else -> rgb(255, 105, 20)
                    }
                }
            }
        }
    }
}
