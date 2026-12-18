package com.cybercity.app

import android.content.Context
import android.graphics.Bitmap
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

class GameEngine(private val appContext: Context) {
    val rw = 480
    val rh = 240
    val pixels = IntArray(rw * rh)
    val frameBitmap: Bitmap = Bitmap.createBitmap(rw, rh, Bitmap.Config.ARGB_8888)
    private val zBuffer = FloatArray(rw)

    val city = CyberCityMap()
    val art = ProceduralArt()
    val audio = CyberAudioEngine()

    val mapW: Int get() = city.mapW
    val mapH: Int get() = city.mapH
    val worldMap: IntArray get() = city.worldMap
    val floorMap: IntArray get() = city.floorMap

    @Volatile var paused: Boolean = false

    // Player state (starts in Downtown Corp Plaza!)
    var playerX = 39.5f
    var playerY = 41.5f
    var playerAngle = -PI.toFloat() / 2f
    var baseMaxHp = 110
    var hp = 110
    var baseMaxRam = 9f
    var ram = 9f
    var credits = 650
    var streetCred = 1
    var scXp = 0
    var scrapCount = 0
    var medkits = 3
    var kills = 0
    var carsDestroyed = 0
    var playerDead = false
    private var spawnGraceTimer = 0f

    // Direct Ripperdoc & Garage upgrades
    var hpUpgradeLevel = 0
    var ramUpgradeLevel = 0
    var sandyUpgradeLevel = 0
    var vehicleArmorLevel = 0
    var cyberCapacityMax = 50

    // Movement & Action inputs
    var moveForwardInput = 0f
    var moveStrafeInput = 0f
    var fireHeld = false
    private var dashVx = 0f
    private var dashVy = 0f
    private var dashTimer = 0f
    var dashCooldown = 0f

    // Cyber abilities
    var sandyCharge = 1f
    var sandyActive = false
    var camoActive = false
    var camoTimer = 0f
    var camoCooldown = 0f
    var faceplateCooldown = 0f

    // Player Vehicle state
    var inVehicle = false
    var vehicleSpeed = 0f
    var activeVehicleModel = VehicleModel.QUADRA_VTECH
    var vehicleHp = VehicleModel.QUADRA_VTECH.maxHp
    val ownedVehicles = HashSet<VehicleModel>().apply { add(VehicleModel.QUADRA_VTECH) }
    var nitroTimer = 0f

    // Weapon state
    var weaponIndex = 0
    var fireCooldown = 0f
    var reloadTimer = 0f
    var weaponBobPhase = 0f
    var weaponBobAmount = 0f
    var recoilAmount = 0f
    var muzzleFlashTimer = 0f
    var hitMarkerTimer = 0f
    var hurtFlashTimer = 0f

    // Wanted System (1-5 stars + real police chases)
    var wantedHeat = 0f
    var wantedStars = 0
    var wantedPhase = WantedPhase.CLEAN
    private var wantedDecayTimer = 0f
    private var ncpdSpawnTimer = 0f
    private var sirenTimer = 0f

    // Open-World streaming timers
    private var ambientSpawnTimer = 0f
    private var trafficSpawnTimer = 0f

    // World Clock & Weather
    var worldMinutes = 22f * 60f + 30f
    var rainEnabled = true
    private var rainTick = 0f

    // Toast
    var toastText = "ברוך הבא לעיר CyberCity! הרכב שלך חונה לידך — צא לכביש!"
    var toastAccent = 0xFF00E5FF.toInt()
    var toastTimer = 5f

    // World Lists
    private var nextId = 1
    val entities = ArrayList<Entity>()
    val aiVehicles = ArrayList<AiVehicle>()
    val pickups = ArrayList<Pickup>()
    val sparks = ArrayList<Spark3D>()
    val stations = ArrayList<Station>()
    val weapons = ArrayList<WeaponDef>()
    val cyberware = ArrayList<CyberwareDef>()
    val gangs = ArrayList<GangState>()
    var activeGig: GigState = GigState(
        id = 1,
        title = "Gig: פשיטת פתיחה במרכז הניאון",
        desc = "חסל 2 לוחמי כנופיה בשדרה הראשית",
        type = GigType.CLEAR_SQUAD,
        targetX = 39.5f,
        targetY = 31.5f,
        rewardCredits = 300,
        rewardSc = 45,
        goal = 2
    )
    private var gigCycle = 0
    var snapshotRevision = 0

    init {
        initCatalogs()
        loadProgress()
        resetCitySession()
    }

    private fun initCatalogs() {
        weapons.clear()
        weapons.addAll(
            listOf(
                WeaponDef(WeaponType.UNITY_M10, "Unity M-10", "רגיל", 28, 0.24f, 12, 1.10f, 18f, 1, 0.014f, 0, false, owned = true, ammoInMag = 12, reserveAmmo = 72),
                WeaponDef(WeaponType.LEXINGTON_SMG, "Lexington M-10AF", "נפוץ+", 16, 0.095f, 28, 1.30f, 16f, 1, 0.036f, 260, false, owned = false, ammoInMag = 28, reserveAmmo = 140),
                WeaponDef(WeaponType.SHOTGUN, "Crusher שוטגאן", "נדיר", 20, 0.68f, 6, 1.50f, 11f, 6, 0.082f, 360, false, owned = false, ammoInMag = 6, reserveAmmo = 30),
                WeaponDef(WeaponType.TECH_RIFLE, "M-179 Achilles טק", "אפי", 30, 0.17f, 24, 1.35f, 22f, 1, 0.018f, 490, false, owned = false, ammoInMag = 24, reserveAmmo = 120),
                WeaponDef(WeaponType.MALORIAN_3516, "Malorian Arms 3516", "אגדי ★", 58, 0.34f, 8, 1.25f, 20f, 1, 0.010f, 680, false, owned = false, ammoInMag = 8, reserveAmmo = 48),
                WeaponDef(WeaponType.NEKOMATA_SNIPER, "Nekomata רייל-סנייפר", "אגדי ★", 115, 0.85f, 5, 1.75f, 28f, 1, 0.002f, 760, false, owned = false, ammoInMag = 5, reserveAmmo = 25),
                WeaponDef(WeaponType.SMART_LMG, "Smart-Link LMG", "אפי", 21, 0.085f, 45, 2.0f, 20f, 1, 0.042f, 620, false, owned = false, ammoInMag = 45, reserveAmmo = 180),
                WeaponDef(WeaponType.MANTIS_BLADES, "להבי Mantis תרמיים", "אגדי ★", 72, 0.28f, 999, 0.1f, 2.8f, 1, 0.0f, 420, true, owned = false, ammoInMag = 999, reserveAmmo = 999)
            )
        )

        cyberware.clear()
        cyberware.addAll(
            listOf(
                CyberwareDef("cw_ram", "EX-Disk RAM", CyberwareSlot.FRONTAL_CORTEX, 2, 6, 220, 1, "+4 RAM מקסימלי", bonusRam = 4),
                CyberwareDef("cw_sandy2", "Sandevistan Mk.2", CyberwareSlot.OPERATING_SYSTEM, 3, 10, 350, 1, "טעינת Sandevistan מהירה ב-35%", sandyCdMult = 0.65f, owned = true, equipped = true),
                CyberwareDef("cw_arms", "Gorilla / Mantis Link", CyberwareSlot.ARMS, 2, 7, 260, 1, "+16% סיכוי פגיעה קריטית", critBonus = 0.16f),
                CyberwareDef("cw_skel", "שלד טיטניום", CyberwareSlot.SKELETON, 2, 8, 240, 1, "+50 HP מקסימלי ו-+12 שריון", bonusHp = 50, bonusArmor = 12),
                CyberwareDef("cw_nerv", "Kerenzikov רפלקס", CyberwareSlot.NERVOUS_SYSTEM, 2, 5, 210, 1, "+22% מהירות תנועה", speedBonus = 0.22f),
                CyberwareDef("cw_camo", "Optical Camo", CyberwareSlot.INTEGUMENTARY, 3, 8, 300, 1, "הסוואה אופטית (שריון +14)", bonusArmor = 14, unlocksCamo = true),
                CyberwareDef("cw_bio", "Biomonitor", CyberwareSlot.CIRCULATORY, 2, 6, 230, 1, "ריפוי אוטומטי כש-HP נמוך מ-30%", autoHeal = true),
                CyberwareDef("cw_legs", "גידים מחוזקים", CyberwareSlot.LEGS, 2, 5, 190, 1, "+18% מהירות ו-Dash מהיר", speedBonus = 0.18f),
                CyberwareDef("cw_hands", "Smart Link", CyberwareSlot.HANDS, 2, 4, 180, 1, "+14% פגיעה קריטית", critBonus = 0.14f),
                CyberwareDef("cw_eyes", "Kiroshi Optics Mk.3", CyberwareSlot.EYES, 3, 5, 220, 1, "+16% קריטי וסורק משופר", critBonus = 0.16f),
                CyberwareDef("cw_face", "Faceplate (איפוס מבוקשות)", CyberwareSlot.FACEPLATE, 4, 7, 340, 2, "מאפס 5 כוכבי מבוקשות NCPD מיד!", unlocksFaceplate = true)
            )
        )

        gangs.clear()
        gangs.addAll(
            listOf(
                GangState(GangId.STREET_PUNKS, -15),
                GangState(GangId.CHROME_BRUISERS, -5),
                GangState(GangId.NET_SYNDICATE, 25),
                GangState(GangId.NCPD_CORP, 0)
            )
        )
    }

    fun resetCitySession() {
        playerX = 39.5f
        playerY = 41.5f
        playerAngle = -PI.toFloat() / 2f
        playerDead = false
        inVehicle = false
        vehicleSpeed = 0f
        nitroTimer = 0f
        fireHeld = false
        reloadTimer = 0f
        spawnGraceTimer = 2.0f
        hp = computedMaxHp()
        ram = computedMaxRam()
        vehicleHp = computedVehicleMaxHp()
        sandyCharge = 1f
        sandyActive = false
        audio.sandevistanActive = false
        audio.policeChaseActive = false
        audio.engineSpeedNorm = 0f
        wantedHeat = 0f
        wantedStars = 0
        wantedPhase = WantedPhase.CLEAN

        for (w in weapons) {
            if (w.owned && !w.isMelee) {
                w.ammoInMag = w.magSize
                if (w.reserveAmmo < w.magSize * 3) w.reserveAmmo = w.magSize * 5
            }
        }
        if (medkits < 3) medkits = 3

        entities.clear()
        aiVehicles.clear()
        pickups.clear()
        sparks.clear()
        stations.clear()

        // Place City-Wide Stations across all 4 Districts!
        // Downtown Corp Plaza
        stations.add(Station(StationType.RIPPERDOC, 34.4f, 35.5f, DistrictId.NEON_DOWNTOWN))
        stations.add(Station(StationType.SHOP, 45.2f, 35.5f, DistrictId.NEON_DOWNTOWN))
        stations.add(Station(StationType.GARAGE, 45.2f, 43.2f, DistrictId.NEON_DOWNTOWN))
        stations.add(Station(StationType.TERMINAL, 34.6f, 43.5f, DistrictId.NEON_DOWNTOWN))
        // Player's parked cyber car right beside them on the boulevard!
        stations.add(Station(StationType.VEHICLE, 42.4f, 39.8f, DistrictId.NEON_DOWNTOWN, facingAngle = -PI.toFloat() / 2f))

        // Watson District
        stations.add(Station(StationType.RIPPERDOC, 20.2f, 18.4f, DistrictId.WATSON_ALLEYS))
        stations.add(Station(StationType.TERMINAL, 19.6f, 25.2f, DistrictId.WATSON_ALLEYS))

        // Net Harbor District
        stations.add(Station(StationType.SHOP, 54.4f, 18.4f, DistrictId.NET_HARBOR))
        stations.add(Station(StationType.TERMINAL, 58.6f, 24.4f, DistrictId.NET_HARBOR))

        // Chrome Industrial District
        stations.add(Station(StationType.SHOP, 20.2f, 54.4f, DistrictId.CHROME_INDUSTRIAL))
        stations.add(Station(StationType.GARAGE, 24.5f, 59.0f, DistrictId.CHROME_INDUSTRIAL))
        stations.add(Station(StationType.TERMINAL, 24.8f, 54.2f, DistrictId.CHROME_INDUSTRIAL))

        // Spawn initial live traffic cars cruising on surrounding boulevards!
        spawnInitialTraffic()

        // Spawn opening Gig right up the central boulevard
        spawnEntity(EnemyRole.RANGED_PUNK, GangId.STREET_PUNKS, 38.8f, 32.0f, isGigTarget = true)
        spawnEntity(EnemyRole.MELEE_RUSHER, GangId.STREET_PUNKS, 40.8f, 31.2f, isGigTarget = true)
        spawnEntity(EnemyRole.CIVILIAN, GangId.NCPD_CORP, 35.5f, 39.0f)

        activeGig = GigState(
            id = 1,
            title = "Gig: פשיטה בשדרת הניאון",
            desc = "חסל 2 חברי כנופיה מצפון לכיכר הניאון",
            type = GigType.CLEAR_SQUAD,
            targetX = 39.5f,
            targetY = 31.5f,
            rewardCredits = 300,
            rewardSc = 45,
            progress = 0,
            goal = 2
        )
        showToast("עיר CyberCity פתוחה (4 רבעים) • הרכב שלך חונה מימין!", 0xFF00E5FF.toInt())
        snapshotRevision++
    }

    private fun spawnInitialTraffic() {
        val starts = listOf(
            Triple(39.5f, 22.5f, 0f),
            Triple(22.5f, 39.5f, PI.toFloat() / 2f),
            Triple(56.5f, 39.5f, -PI.toFloat() / 2f),
            Triple(39.5f, 56.5f, PI.toFloat()),
            Triple(22.5f, 22.5f, 0f),
            Triple(56.5f, 22.5f, PI.toFloat() / 2f)
        )
        val trafficModels = listOf(VehicleModel.QUADRA_VTECH, VehicleModel.RAYFIELD_CALIBURN, VehicleModel.YAIBA_KUSANAGI)
        for ((x, y, ang) in starts) {
            val m = trafficModels[Random.nextInt(trafficModels.size)]
            aiVehicles.add(
                AiVehicle(
                    id = nextId++,
                    x = x,
                    y = y,
                    angle = ang,
                    speed = 4.6f + Random.nextFloat() * 2.0f,
                    model = m,
                    role = AiCarRole.TRAFFIC,
                    hp = m.maxHp,
                    maxHp = m.maxHp,
                    targetAngle = ang
                )
            )
        }
    }

    // ==================== COMPUTED STATS ====================

    fun computedMaxHp(): Int =
        baseMaxHp + hpUpgradeLevel * 25 + cyberware.filter { it.equipped }.sumOf { it.bonusHp }

    fun computedMaxRam(): Float =
        baseMaxRam + ramUpgradeLevel * 2f + cyberware.filter { it.equipped }.sumOf { it.bonusRam }

    fun computedArmor(): Int =
        10 + cyberware.filter { it.equipped }.sumOf { it.bonusArmor }

    fun computedSpeedMult(): Float =
        1f + cyberware.filter { it.equipped }.map { it.speedBonus }.sum()

    fun computedCritChance(): Float =
        0.10f + cyberware.filter { it.equipped }.map { it.critBonus }.sum()

    fun computedVehicleMaxHp(): Int =
        activeVehicleModel.maxHp + vehicleArmorLevel * 75

    fun computedSandyRechargeRate(): Float {
        val cwMult = cyberware.filter { it.equipped }.fold(1f) { acc, c -> acc * c.sandyCdMult }
        val upgBonus = 1f + sandyUpgradeLevel * 0.35f
        return (0.14f * upgBonus) / cwMult
    }

    fun cyberCapacityUsed(): Int = cyberware.filter { it.equipped }.sumOf { it.capacityCost }
    fun hasOpticalCamo(): Boolean = cyberware.any { it.equipped && it.unlocksCamo }
    fun hasFaceplate(): Boolean = cyberware.any { it.equipped && it.unlocksFaceplate }
    fun hasBiomonitor(): Boolean = cyberware.any { it.equipped && it.autoHeal }
    fun currentWeapon(): WeaponDef = weapons[weaponIndex]

    fun vendorDiscount(): Float {
        val best = gangs.maxOfOrNull { it.discountPercent } ?: 0
        return 1f - best / 100f
    }

    fun showToast(msg: String, accent: Int = 0xFF00E5FF.toInt()) {
        toastText = msg
        toastAccent = accent
        toastTimer = 3.4f
        snapshotRevision++
    }

    // ==================== SPAWNING, REAL POLICE CHASES & GIGS ====================

    private data class Quad(val a: Int, val b: Float, val c: Int, val d: Float)

    fun spawnEntity(role: EnemyRole, gang: GangId, x: Float, y: Float, isGigTarget: Boolean = false): Entity {
        val (maxHp, spd, dmg, range) = when (role) {
            EnemyRole.RANGED_PUNK -> Quad(95, 2.0f, 8, 10.5f)
            EnemyRole.MELEE_RUSHER -> Quad(88, 3.55f, 14, 1.6f)
            EnemyRole.GANG_BOSS -> Quad(240, 2.2f, 14, 11.5f)
            EnemyRole.CYBERPSYCHO -> Quad(340, 3.85f, 20, 2.2f)
            EnemyRole.NCPD_OFFICER -> Quad(110, 2.35f, 9, 10.5f)
            EnemyRole.MAXTAC_ELITE -> Quad(260, 3.1f, 15, 11.5f)
            EnemyRole.CIVILIAN -> Quad(40, 1.15f, 0, 0f)
        }
        val e = Entity(
            id = nextId++,
            x = x,
            y = y,
            role = role,
            gang = gang,
            hp = maxHp,
            maxHp = maxHp,
            speed = spd,
            attackDamage = dmg,
            attackRange = range,
            fireCooldown = Random.nextFloat() * 0.7f + 0.9f,
            isGigTarget = isGigTarget
        )
        entities.add(e)
        return e
    }

    private fun findRoadSpawnNearPlayer(minDist: Float, maxDist: Float): Pair<Float, Float>? {
        for (attempt in 0 until 24) {
            val rcX = city.roadCenters[Random.nextInt(city.roadCenters.size)]
            val rcY = city.roadCenters[Random.nextInt(city.roadCenters.size)]
            val horizontal = Random.nextBoolean()
            val sx = if (horizontal) Random.nextInt(6, mapW - 6).toFloat() + 0.5f else rcX + 0.5f
            val sy = if (horizontal) rcY + 0.5f else Random.nextInt(6, mapH - 6).toFloat() + 0.5f
            val d = hypot(sx - playerX, sy - playerY)
            if (d in minDist..maxDist && !isWall(sx, sy, 0.6f)) {
                return sx to sy
            }
        }
        return null
    }

    fun triggerInstantCarChase() {
        addWantedHeat(52f) // Immediately jump to 3 stars if below!
        spawnPursuitCar(if (wantedStars >= 4) AiCarRole.MAXTAC_CHASE else AiCarRole.NCPD_CHASE)
        showToast("🚨 מרדף משטרתי פעיל! ניידות NCPD סוגרות עליך!", 0xFFFF1744.toInt())
    }

    private fun spawnPursuitCar(role: AiCarRole): AiVehicle? {
        val spot = findRoadSpawnNearPlayer(13f, 25f) ?: return null
        val model = when (role) {
            AiCarRole.MAXTAC_CHASE -> VehicleModel.MAXTAC_ARMORED
            AiCarRole.GANG_CONVOY -> VehicleModel.RAYFIELD_CALIBURN
            else -> VehicleModel.NCPD_INTERCEPTOR
        }
        val ang = atan2(playerY - spot.second, playerX - spot.first)
        val car = AiVehicle(
            id = nextId++,
            x = spot.first,
            y = spot.second,
            angle = ang,
            speed = 7.5f,
            model = model,
            role = role,
            hp = model.maxHp,
            maxHp = model.maxHp,
            targetAngle = ang
        )
        aiVehicles.add(car)
        return car
    }

    fun startNextGig() {
        gigCycle++
        val terms = stations.filter { it.type == StationType.TERMINAL }
        activeGig = when (gigCycle % 5) {
            0 -> {
                // High-Speed Car Chase Convoy!
                val convoy = spawnPursuitCar(AiCarRole.GANG_CONVOY)
                val cx = convoy?.x ?: 22.5f
                val cy = convoy?.y ?: 22.5f
                GigState(
                    id = gigCycle,
                    title = "Gig מרדף: השמדת שיירת כנופיה",
                    desc = "רדוף אחרי רכב השיירה בכבישים והשמד אותו (ירי/ניגוח/HACK)",
                    type = GigType.CAR_CHASE_CONVOY,
                    targetX = cx,
                    targetY = cy,
                    rewardCredits = 480,
                    rewardSc = 70,
                    goal = 1
                )
            }
            1 -> {
                val spot = findRoadSpawnNearPlayer(12f, 24f) ?: (22.5f to 22.5f)
                val dist = city.districtAt(spot.first, spot.second)
                spawnEntity(EnemyRole.GANG_BOSS, dist.gang, spot.first, spot.second, isGigTarget = true)
                spawnEntity(EnemyRole.MELEE_RUSHER, dist.gang, spot.first + 1.2f, spot.second)
                GigState(
                    id = gigCycle,
                    title = "Gig: חיסול מנהיג ב${dist.titleHe.substringBefore(" ")}",
                    desc = "עקוב אחרי הסמן הירוק וחסל את מנהיג הכנופיה",
                    type = GigType.KILL_BOSS,
                    targetX = spot.first,
                    targetY = spot.second,
                    rewardCredits = 400,
                    rewardSc = 60,
                    goal = 1
                )
            }
            2 -> {
                val term = terms[Random.nextInt(terms.size)]
                term.cooldown = 0f
                GigState(
                    id = gigCycle,
                    title = "Gig: פריצה לטרמינל אבטחה",
                    desc = "סע אל הטרמינל ב${term.district.titleHe.substringBefore(" ")} ופרוץ (3 RAM)",
                    type = GigType.HACK_TERMINAL,
                    targetX = term.x,
                    targetY = term.y,
                    rewardCredits = 320,
                    rewardSc = 50,
                    goal = 1
                )
            }
            3 -> {
                val spot = findRoadSpawnNearPlayer(13f, 24f) ?: (56.5f to 22.5f)
                spawnEntity(EnemyRole.CYBERPSYCHO, GangId.CHROME_BRUISERS, spot.first, spot.second, isGigTarget = true)
                GigState(
                    id = gigCycle,
                    title = "Gig עלית: ציד סייבר-פסיכו",
                    desc = "השתלט על הסייבר-פסיכו הקטלני בעיר (תגמול ענק!)",
                    type = GigType.CYBERPSYCHO_HUNT,
                    targetX = spot.first,
                    targetY = spot.second,
                    rewardCredits = 550,
                    rewardSc = 85,
                    goal = 1
                )
            }
            else -> {
                val spot = findRoadSpawnNearPlayer(11f, 22f) ?: (39.5f to 22.5f)
                val dist = city.districtAt(spot.first, spot.second)
                spawnEntity(EnemyRole.RANGED_PUNK, dist.gang, spot.first, spot.second, isGigTarget = true)
                spawnEntity(EnemyRole.MELEE_RUSHER, dist.gang, spot.first + 1.3f, spot.second + 0.5f, isGigTarget = true)
                spawnEntity(EnemyRole.RANGED_PUNK, dist.gang, spot.first - 1.3f, spot.second - 0.5f, isGigTarget = true)
                GigState(
                    id = gigCycle,
                    title = "Gig: ניקוי חוליית רחוב",
                    desc = "חסל 3 לוחמי כנופיה בנקודת המשימה",
                    type = GigType.CLEAR_SQUAD,
                    targetX = spot.first,
                    targetY = spot.second,
                    rewardCredits = 360,
                    rewardSc = 55,
                    goal = 3
                )
            }
        }
        showToast("משימה חדשה בעיר: ${activeGig.title}", 0xFF00FF9C.toInt())
    }

    private fun completeActiveGig() {
        if (activeGig.completed) return
        activeGig.completed = true
        credits += activeGig.rewardCredits
        addStreetCredXp(activeGig.rewardSc)
        audio.play(SfxType.INSTALL)
        showToast("משימה הושלמה! +${activeGig.rewardCredits} €$  +${activeGig.rewardSc} SC", 0xFF00FF9C.toInt())
        saveProgress()
    }

    private fun addStreetCredXp(xp: Int) {
        scXp += xp
        while (scXp >= streetCred * 100) {
            scXp -= streetCred * 100
            streetCred++
            cyberCapacityMax += 5
            showToast("עלית לרמת רחוב SC $streetCred! (+5 Capacity)", 0xFFFFD600.toInt())
        }
    }

    // ==================== PLAYER ACTIONS ====================

    fun rotatePlayer(deltaRad: Float) {
        playerAngle += deltaRad
    }

    fun triggerFire() {
        if (playerDead || fireCooldown > 0f || reloadTimer > 0f) return
        val w = currentWeapon()
        if (inVehicle && w.isMelee) return
        if (!w.isMelee && w.ammoInMag <= 0) {
            triggerReload()
            return
        }

        if (!w.isMelee) w.ammoInMag--
        fireCooldown = w.fireCooldown
        recoilAmount = 1f
        muzzleFlashTimer = if (w.isMelee) 0f else 0.085f

        audio.play(
            when (w.type) {
                WeaponType.UNITY_M10 -> SfxType.PISTOL
                WeaponType.LEXINGTON_SMG -> SfxType.SMG
                WeaponType.SHOTGUN -> SfxType.SHOTGUN
                WeaponType.TECH_RIFLE -> SfxType.TECH_RIFLE
                WeaponType.MALORIAN_3516 -> SfxType.CANNON
                WeaponType.NEKOMATA_SNIPER -> SfxType.SNIPER
                WeaponType.SMART_LMG -> SfxType.LMG
                WeaponType.MANTIS_BLADES -> SfxType.MELEE
            }
        )

        var anyHit = false
        for (p in 0 until w.pellets) {
            val spreadAngle = (Random.nextFloat() - 0.5f) * w.spread
            val rayAng = playerAngle + spreadAngle
            val rdx = cos(rayAng)
            val rdy = sin(rayAng)

            val wallHit = castHitRay(playerX, playerY, rdx, rdy, w.range)
            var bestEnemy: Entity? = null
            var bestCar: AiVehicle? = null
            var bestDist = wallHit.dist

            for (e in entities) {
                if (!e.alive) continue
                val ex = e.x - playerX
                val ey = e.y - playerY
                val proj = ex * rdx + ey * rdy
                if (proj <= 0.12f || proj >= bestDist) continue
                val perp = abs(ex * (-rdy) + ey * rdx)
                val hitRadius = if (w.isMelee) 0.85f else 0.56f
                if (perp < hitRadius) {
                    bestDist = proj
                    bestEnemy = e
                    bestCar = null
                }
            }

            // Also allow shooting live traffic / chasing police & convoy cars!
            for (c in aiVehicles) {
                if (!c.alive) continue
                val cx = c.x - playerX
                val cy = c.y - playerY
                val proj = cx * rdx + cy * rdy
                if (proj <= 0.2f || proj >= bestDist) continue
                val perp = abs(cx * (-rdy) + cy * rdx)
                if (perp < 0.95f) {
                    bestDist = proj
                    bestCar = c
                    bestEnemy = null
                }
            }

            if (bestEnemy != null) {
                anyHit = true
                val crit = Random.nextFloat() < computedCritChance()
                val dmg = if (crit) (w.damage * 1.65f).roundToInt() else w.damage
                damageEntity(bestEnemy, dmg, crit)
                spawnSparks(bestEnemy.x, bestEnemy.y, 0.52f, if (crit) 0xFFFFD600.toInt() else 0xFFFF3D00.toInt(), 9)
            } else if (bestCar != null) {
                anyHit = true
                val crit = Random.nextFloat() < computedCritChance()
                val dmg = if (crit) (w.damage * 1.5f).roundToInt() else w.damage
                damageAiVehicle(bestCar, dmg)
                spawnSparks(bestCar.x, bestCar.y, 0.45f, 0xFFFFB300.toInt(), 10)
            } else if (!w.isMelee && wallHit.hitWall) {
                spawnSparks(wallHit.hx, wallHit.hy, 0.5f, 0xFF00E5FF.toInt(), 6)
            }
        }

        if (anyHit) {
            hitMarkerTimer = 0.16f
            audio.play(SfxType.HIT)
        }
        snapshotRevision++
    }

    fun triggerReload() {
        if (playerDead || reloadTimer > 0f) return
        val w = currentWeapon()
        if (w.isMelee || w.ammoInMag >= w.magSize) return
        if (w.reserveAmmo <= 0) {
            showToast("נגמרה התחמושת! קנה בחנות או אסוף מאויבים", 0xFFFF5252.toInt())
            return
        }
        reloadTimer = w.reloadSec
        audio.play(SfxType.RELOAD)
        showToast("טוען מחסנית ${w.name}...", 0xFFFFC107.toInt())
    }

    fun switchWeapon() {
        val ownedIndices = weapons.indices.filter { weapons[it].owned }
        if (ownedIndices.size <= 1) {
            showToast("קנה נשקים נוספים בשוק השחור (יש 8 נשקים)!", 0xFFFF9800.toInt())
            return
        }
        val pos = ownedIndices.indexOf(weaponIndex)
        weaponIndex = ownedIndices[(pos + 1) % ownedIndices.size]
        reloadTimer = 0f
        audio.play(SfxType.RELOAD)
        showToast("נשק פעיל: ${currentWeapon().name}", 0xFF00E5FF.toInt())
    }

    fun triggerDash() {
        if (playerDead || dashCooldown > 0f) return
        if (inVehicle) {
            nitroTimer = 1.4f
            dashCooldown = 3.0f
            vehicleSpeed = max(vehicleSpeed, activeVehicleModel.maxSpeed * 1.32f)
            audio.play(SfxType.NITRO)
            showToast("🔥 NITRO BOOST! מהירות שיא!", 0xFF00E5FF.toInt())
            return
        }
        val fwd = if (abs(moveForwardInput) > 0.1f || abs(moveStrafeInput) > 0.1f) moveForwardInput else 1f
        val str = moveStrafeInput
        val dx = cos(playerAngle) * fwd - sin(playerAngle) * str
        val dy = sin(playerAngle) * fwd + cos(playerAngle) * str
        val len = hypot(dx, dy).coerceAtLeast(0.001f)
        dashVx = (dx / len) * 12.2f
        dashVy = (dy / len) * 12.2f
        dashTimer = 0.19f
        dashCooldown = if (cyberware.any { it.equipped && it.slot == CyberwareSlot.LEGS }) 1.1f else 1.7f
        audio.play(SfxType.DASH)
        snapshotRevision++
    }

    fun toggleSandevistan() {
        if (playerDead) return
        if (sandyActive) {
            sandyActive = false
            audio.sandevistanActive = false
            audio.play(SfxType.SANDEVISTAN_OFF)
        } else if (sandyCharge >= 0.30f) {
            sandyActive = true
            audio.sandevistanActive = true
            audio.play(SfxType.SANDEVISTAN_ON)
            showToast("SANDEVISTAN מופעל — האטת זמן!", 0xFF00FF9C.toInt())
        } else {
            showToast("Sandevistan בטעינה...", 0xFFFF9800.toInt())
        }
        snapshotRevision++
    }

    fun triggerCamoOrFaceplate() {
        if (playerDead) return
        if (wantedStars > 0 && hasFaceplate() && faceplateCooldown <= 0f) {
            wantedHeat = 0f
            wantedStars = 0
            wantedPhase = WantedPhase.CLEAN
            faceplateCooldown = 25f
            entities.removeAll { it.role == EnemyRole.NCPD_OFFICER || it.role == EnemyRole.MAXTAC_ELITE }
            aiVehicles.removeAll { it.role == AiCarRole.NCPD_CHASE || it.role == AiCarRole.MAXTAC_CHASE }
            audio.play(SfxType.HACK)
            showToast("Faceplate: זהות הוחלפה! כל כוחות NCPD בוטלו", 0xFF00E5FF.toInt())
            return
        }
        if (hasOpticalCamo() && camoCooldown <= 0f) {
            camoActive = true
            camoTimer = 6.5f
            camoCooldown = 14.0f
            audio.play(SfxType.HACK)
            showToast("Optical Camo פעיל (הסוואה ל-6.5 שנ')", 0xFF00E5FF.toInt())
        } else {
            showToast("התקן Optical Camo או Faceplate אצל ה-Ripperdoc", 0xFFFF9800.toInt())
        }
    }

    fun useMedkit() {
        if (playerDead) return
        val maxH = computedMaxHp()
        if (medkits <= 0) {
            showToast("אין ערכות ריפוי — קנה בחנות!", 0xFFFF5252.toInt())
            return
        }
        if (hp >= maxH) {
            showToast("HP מלא!", 0xFF00FF9C.toInt())
            return
        }
        medkits--
        hp = min(maxH, hp + (maxH * 0.52f).roundToInt())
        audio.play(SfxType.PICKUP)
        showToast("ריפוי הופעל! HP: $hp/$maxH", 0xFF00FF9C.toInt())
    }

    fun castQuickhack(type: QuickhackType) {
        if (playerDead) return
        if (ram < type.ramCost) {
            showToast("אין מספיק RAM (${ram.toInt()}/${type.ramCost})", 0xFFFF5252.toInt())
            return
        }

        if (type == QuickhackType.TERMINAL_BREACH) {
            val term = stations.filter { it.type == StationType.TERMINAL }
                .minByOrNull { hypot(it.x - playerX, it.y - playerY) }
            if (term == null || hypot(term.x - playerX, term.y - playerY) > 4.2f) {
                showToast("התקרב לטרמינל אבטחה כדי לפרוץ!", 0xFFFFC107.toInt())
                return
            }
            if (term.cooldown > 0f) {
                showToast("הטרמינל נפרץ כבר — המתן ${term.cooldown.toInt()} שנ'", 0xFFFFC107.toInt())
                return
            }
            ram -= type.ramCost
            term.cooldown = 12f
            credits += 180
            addStreetCredXp(28)
            audio.play(SfxType.HACK)
            spawnSparks(term.x, term.y, 0.55f, 0xFF00FF9C.toInt(), 14)
            showToast("פריצת טרמינל הצליחה! +180 €$  +28 SC", 0xFF00FF9C.toInt())
            if (activeGig.type == GigType.HACK_TERMINAL && !activeGig.completed) {
                activeGig.progress = activeGig.goal
                completeActiveGig()
            }
            saveProgress()
            return
        }

        if (type == QuickhackType.VEHICLE_BRAKE) {
            val targetCar = aiVehicles.filter { it.alive && it.role != AiCarRole.TRAFFIC }
                .minByOrNull { hypot(it.x - playerX, it.y - playerY) }
                ?: aiVehicles.filter { it.alive }.minByOrNull { hypot(it.x - playerX, it.y - playerY) }
            if (targetCar == null || hypot(targetCar.x - playerX, targetCar.y - playerY) > 20f) {
                showToast("אין רכב אויב בטווח פריצה (20מ')", 0xFFFFC107.toInt())
                return
            }
            ram -= type.ramCost
            targetCar.hackStunTimer = 5.0f
            targetCar.speed = 0f
            damageAiVehicle(targetCar, 90)
            audio.play(SfxType.HACK)
            spawnSparks(targetCar.x, targetCar.y, 0.5f, 0xFF00E5FF.toInt(), 16)
            showToast("Vehicle Hack: בלמי ${targetCar.model.titleHe} ננעלו ל-5 שנ'!", 0xFF00E5FF.toInt())
            return
        }

        val target = findTargetedEnemy()
        if (target == null) {
            showToast("כוון אל אויב כדי להפעיל ${type.labelHe}", 0xFFFFC107.toInt())
            return
        }

        ram -= type.ramCost
        audio.play(SfxType.HACK)
        when (type) {
            QuickhackType.SHORT_CIRCUIT -> {
                target.stunTimer = 2.6f
                damageEntity(target, 56, true)
                spawnSparks(target.x, target.y, 0.55f, 0xFF00E5FF.toInt(), 12)
                showToast("קצר חשמלי על ${target.role.labelHe}!", 0xFF00E5FF.toInt())
            }
            QuickhackType.OVERHEAT -> {
                target.burnTimer = 4.8f
                spawnSparks(target.x, target.y, 0.55f, 0xFFFF6D00.toInt(), 10)
                showToast("התחממות יתר הופעלה!", 0xFFFF6D00.toInt())
            }
            QuickhackType.REBOOT_OPTICS -> {
                target.blindTimer = 4.8f
                spawnSparks(target.x, target.y, 0.65f, 0xFFD500F9.toInt(), 10)
                showToast("אופטיקה אותחלה — האויב עיוור!", 0xFFD500F9.toInt())
            }
            else -> {}
        }
    }

    fun summonPersonalVehicleNearPlayer() {
        if (playerDead) return
        val car = stations.firstOrNull { it.type == StationType.VEHICLE } ?: return
        if (inVehicle) {
            vehicleHp = computedVehicleMaxHp()
            showToast("הרכב תוקן למצב 100%!", 0xFF00FF9C.toInt())
            return
        }
        val fx = playerX + cos(playerAngle) * 2.5f
        val fy = playerY + sin(playerAngle) * 2.5f
        if (!isWall(fx, fy, 0.55f)) {
            car.x = fx
            car.y = fy
        } else {
            car.x = playerX
            car.y = playerY
        }
        car.facingAngle = playerAngle
        vehicleHp = computedVehicleMaxHp()
        audio.play(SfxType.CAR_REV)
        showToast("זומן ${activeVehicleModel.titleHe} ממש לידך!", 0xFF00E5FF.toInt())
    }

    fun hijackNearestAiCar(): Boolean {
        if (playerDead || inVehicle) return false
        val near = aiVehicles.filter { it.alive }
            .minByOrNull { hypot(it.x - playerX, it.y - playerY) } ?: return false
        if (hypot(near.x - playerX, near.y - playerY) > 3.6f) return false

        activeVehicleModel = near.model
        vehicleHp = max(120, near.hp)
        inVehicle = true
        playerX = near.x
        playerY = near.y
        playerAngle = near.angle
        vehicleSpeed = 1.5f
        val parked = stations.firstOrNull { it.type == StationType.VEHICLE }
        if (parked != null) {
            parked.x = playerX
            parked.y = playerY
            parked.facingAngle = playerAngle
        }
        aiVehicles.remove(near)
        audio.play(SfxType.CAR_REV)
        addWantedHeat(if (near.model.isPolice) 30f else 15f)
        showToast("חטפת ${near.model.titleHe}! ברח מ-NCPD!", 0xFFFFD600.toInt())
        return true
    }

    fun toggleVehicle(): Boolean {
        if (playerDead) return false
        val car = stations.firstOrNull { it.type == StationType.VEHICLE } ?: return false
        if (inVehicle) {
            inVehicle = false
            car.x = playerX
            car.y = playerY
            car.facingAngle = playerAngle
            vehicleSpeed = 0f
            nitroTimer = 0f
            audio.engineSpeedNorm = 0f
            val offsets = listOf(
                -sin(playerAngle) to cos(playerAngle),
                sin(playerAngle) to -cos(playerAngle),
                -cos(playerAngle) to -sin(playerAngle),
                cos(playerAngle) to sin(playerAngle),
                1f to 0f, -1f to 0f, 0f to 1f, 0f to -1f
            )
            for ((ox, oy) in offsets) {
                val sx = playerX + ox * 1.25f
                val sy = playerY + oy * 1.25f
                if (!isWall(sx, sy, 0.35f)) {
                    playerX = sx
                    playerY = sy
                    break
                }
            }
            showToast("יצאת מ-${activeVehicleModel.titleHe}", 0xFF00E5FF.toInt())
            return true
        } else {
            if (hypot(car.x - playerX, car.y - playerY) <= 3.3f) {
                inVehicle = true
                playerX = car.x
                playerY = car.y
                playerAngle = car.facingAngle
                vehicleSpeed = 0f
                if (vehicleHp <= 30) vehicleHp = computedVehicleMaxHp()
                audio.play(SfxType.CAR_REV)
                showToast("נוהג ב-${activeVehicleModel.titleHe}! DASH = ניטרו • FIRE = ירי", 0xFFFFD600.toInt())
                return true
            }
            return hijackNearestAiCar()
        }
    }

    // ==================== GARAGE, RIPPERDOC, SHOP & UPGRADES ====================

    fun buyOrSelectVehicle(model: VehicleModel) {
        if (ownedVehicles.contains(model)) {
            activeVehicleModel = model
            vehicleHp = computedVehicleMaxHp()
            audio.play(SfxType.CAR_REV)
            showToast("רכב פעיל: ${model.titleHe}", 0xFF00E5FF.toInt())
            saveProgress()
            return
        }
        val cost = (model.price * vendorDiscount()).roundToInt()
        if (credits < cost) {
            showToast("חסרים €$ (נדרש $cost €$)", 0xFFFF5252.toInt())
            return
        }
        credits -= cost
        ownedVehicles.add(model)
        activeVehicleModel = model
        vehicleHp = computedVehicleMaxHp()
        audio.play(SfxType.CAR_REV)
        showToast("נקנה רכב חדש: ${model.titleHe}! (-$cost €$)", 0xFFFFD600.toInt())
        saveProgress()
    }

    fun repairAndUpgradeVehicleArmor(upgradeArmor: Boolean) {
        if (upgradeArmor) {
            val cost = ((180 + vehicleArmorLevel * 120) * vendorDiscount()).roundToInt()
            if (credits < cost) {
                showToast("חסרים €$ (נדרש $cost €$)", 0xFFFF5252.toInt())
                return
            }
            credits -= cost
            vehicleArmorLevel++
            vehicleHp = computedVehicleMaxHp()
            audio.play(SfxType.INSTALL)
            showToast("שריון רכב שודרג לרמה $vehicleArmorLevel (HP ${computedVehicleMaxHp()})!", 0xFF00FF9C.toInt())
            saveProgress()
        } else {
            val cost = (80 * vendorDiscount()).roundToInt()
            if (credits < cost) {
                showToast("חסרים €$ ($cost €$)", 0xFFFF5252.toInt())
                return
            }
            credits -= cost
            vehicleHp = computedVehicleMaxHp()
            audio.play(SfxType.INSTALL)
            showToast("הרכב תוקן למצב מלא (-$cost €$)", 0xFF00FF9C.toInt())
            saveProgress()
        }
    }

    fun upgradeWeapon(type: WeaponType) {
        val w = weapons.firstOrNull { it.type == type } ?: return
        if (!w.owned) return
        if (w.upgradeLevel >= 5) {
            showToast("${w.name} כבר בשדרוג מקסימלי (+5)!", 0xFFFFD600.toInt())
            return
        }
        val cost = (w.upgradeCost * vendorDiscount()).roundToInt()
        if (credits < cost) {
            showToast("חסרים €$ לשדרוג (נדרש $cost €$)", 0xFFFF5252.toInt())
            return
        }
        credits -= cost
        w.upgradeLevel++
        if (!w.isMelee) w.ammoInMag = w.magSize
        audio.play(SfxType.INSTALL)
        showToast("${w.name} שודרג ל-+${w.upgradeLevel}! (נזק ${w.damage})", 0xFFFFD600.toInt())
        saveProgress()
    }

    fun toggleMute() {
        audio.muted = !audio.muted
        snapshotRevision++
    }

    fun toggleRain() {
        rainEnabled = !rainEnabled
        snapshotRevision++
    }

    fun upgradeHpAtRipperdoc() {
        val cost = ((140 + hpUpgradeLevel * 90) * vendorDiscount()).roundToInt()
        if (credits < cost) {
            showToast("חסרים €$ (נדרש $cost €$)", 0xFFFF5252.toInt())
            return
        }
        credits -= cost
        hpUpgradeLevel++
        hp = computedMaxHp()
        audio.play(SfxType.INSTALL)
        showToast("HP מקסימלי שודרג ל-${computedMaxHp()}! (-$cost €$)", 0xFF00FF9C.toInt())
        saveProgress()
    }

    fun upgradeRamAtRipperdoc() {
        val cost = ((130 + ramUpgradeLevel * 85) * vendorDiscount()).roundToInt()
        if (credits < cost) {
            showToast("חסרים €$ (נדרש $cost €$)", 0xFFFF5252.toInt())
            return
        }
        credits -= cost
        ramUpgradeLevel++
        ram = computedMaxRam()
        audio.play(SfxType.INSTALL)
        showToast("RAM מקסימלי שודרג ל-${computedMaxRam().toInt()}! (-$cost €$)", 0xFF00E5FF.toInt())
        saveProgress()
    }

    fun upgradeSandyAtRipperdoc() {
        val cost = ((160 + sandyUpgradeLevel * 100) * vendorDiscount()).roundToInt()
        if (credits < cost) {
            showToast("חסרים €$ (נדרש $cost €$)", 0xFFFF5252.toInt())
            return
        }
        credits -= cost
        sandyUpgradeLevel++
        sandyCharge = 1f
        audio.play(SfxType.INSTALL)
        showToast("טעינת Sandevistan שודרגה לרמה ${sandyUpgradeLevel + 1}!", 0xFF00FF9C.toInt())
        saveProgress()
    }

    fun buyOrToggleCyberware(id: String) {
        val cw = cyberware.firstOrNull { it.id == id } ?: return
        if (cw.owned) {
            if (cw.equipped) {
                cw.equipped = false
                showToast("הוסר שתל: ${cw.name}", 0xFFFFC107.toInt())
            } else {
                val otherSameSlot = cyberware.firstOrNull { it.slot == cw.slot && it.equipped }
                val freed = otherSameSlot?.capacityCost ?: 0
                if (cyberCapacityUsed() - freed + cw.capacityCost > cyberCapacityMax) {
                    showToast("חריגה מ-Cyberware Capacity!", 0xFFFF5252.toInt())
                    return
                }
                otherSameSlot?.equipped = false
                cw.equipped = true
                audio.play(SfxType.INSTALL)
                showToast("הותקן שתל: ${cw.name}", 0xFF00FF9C.toInt())
            }
            hp = min(hp, computedMaxHp())
            saveProgress()
            return
        }

        if (streetCred < cw.scRequired) {
            showToast("נדרש Street Cred ${cw.scRequired} לשתל זה!", 0xFFFF5252.toInt())
            return
        }
        val finalPrice = (cw.price * vendorDiscount()).roundToInt()
        if (credits < finalPrice) {
            showToast("חסרים €$ (נדרש $finalPrice €$)", 0xFFFF5252.toInt())
            return
        }
        val otherSameSlot = cyberware.firstOrNull { it.slot == cw.slot && it.equipped }
        val freed = otherSameSlot?.capacityCost ?: 0
        if (cyberCapacityUsed() - freed + cw.capacityCost > cyberCapacityMax) {
            showToast("אין מספיק Capacity (${cyberCapacityUsed()}/$cyberCapacityMax)", 0xFFFF5252.toInt())
            return
        }

        credits -= finalPrice
        otherSameSlot?.equipped = false
        cw.owned = true
        cw.equipped = true
        hp = computedMaxHp()
        ram = computedMaxRam()
        audio.play(SfxType.INSTALL)
        showToast("נקנה והותקן: ${cw.name} (-$finalPrice €$)", 0xFF00FF9C.toInt())
        saveProgress()
    }

    fun buyWeaponOrEquip(type: WeaponType) {
        val idx = weapons.indexOfFirst { it.type == type }
        if (idx < 0) return
        val w = weapons[idx]
        if (w.owned) {
            weaponIndex = idx
            reloadTimer = 0f
            audio.play(SfxType.RELOAD)
            showToast("צויד נשק: ${w.name}", 0xFF00E5FF.toInt())
            return
        }
        val cost = (w.price * vendorDiscount()).roundToInt()
        if (credits < cost) {
            showToast("חסרים €$ (נדרש $cost €$)", 0xFFFF5252.toInt())
            return
        }
        credits -= cost
        w.owned = true
        w.ammoInMag = w.magSize
        w.reserveAmmo = w.magSize * 5
        weaponIndex = idx
        audio.play(SfxType.INSTALL)
        showToast("נקנה נשק: ${w.name} (-$cost €$)", 0xFFFFD600.toInt())
        saveProgress()
    }

    fun buyAmmoPack() {
        val cost = (60 * vendorDiscount()).roundToInt()
        if (credits < cost) {
            showToast("חסרים €$ ($cost €$)", 0xFFFF5252.toInt())
            return
        }
        credits -= cost
        for (w in weapons) {
            if (!w.isMelee) w.reserveAmmo += w.magSize * 3
        }
        audio.play(SfxType.PICKUP)
        showToast("נקנתה תחמושת לכל הנשקים (-$cost €$)", 0xFF00FF9C.toInt())
        saveProgress()
    }

    fun buyMedkit() {
        val cost = (75 * vendorDiscount()).roundToInt()
        if (credits < cost) {
            showToast("חסרים €$ ($cost €$)", 0xFFFF5252.toInt())
            return
        }
        credits -= cost
        medkits++
        audio.play(SfxType.PICKUP)
        showToast("נקנתה ערכת ריפוי (-$cost €$)", 0xFF00FF9C.toInt())
        saveProgress()
    }

    fun sellAllScrap() {
        if (scrapCount <= 0) {
            showToast("אין שלל למכירה כרגע", 0xFFFFC107.toInt())
            return
        }
        val earned = scrapCount * 75
        credits += earned
        scrapCount = 0
        audio.play(SfxType.PICKUP)
        showToast("נמכר כל השלל! +$earned €$", 0xFFFFD600.toInt())
        saveProgress()
    }

    fun bribeWantedClear() {
        if (wantedStars <= 0) {
            showToast("אין עליך מבוקשות כרגע", 0xFF00E5FF.toInt())
            return
        }
        val cost = wantedStars * 110
        if (credits < cost) {
            showToast("נדרשים $cost €$ לניקוי מבוקשות", 0xFFFF5252.toInt())
            return
        }
        credits -= cost
        wantedHeat = 0f
        wantedStars = 0
        wantedPhase = WantedPhase.CLEAN
        entities.removeAll { it.role == EnemyRole.NCPD_OFFICER || it.role == EnemyRole.MAXTAC_ELITE }
        aiVehicles.removeAll { it.role == AiCarRole.NCPD_CHASE || it.role == AiCarRole.MAXTAC_CHASE }
        audio.play(SfxType.HACK)
        showToast("מבוקשות נוקתה דרך הפיקסר (-$cost €$)", 0xFF00FF9C.toInt())
        saveProgress()
    }

    // ==================== DAMAGE, CAR EXPLOSIONS, WANTED & MAIN UPDATE ====================

    private fun computeStarsFromHeat(heat: Float): Int = when {
        heat >= 90f -> 5
        heat >= 70f -> 4
        heat >= 48f -> 3
        heat >= 28f -> 2
        heat >= 12f -> 1
        else -> 0
    }

    private fun damageAiVehicle(c: AiVehicle, dmg: Int) {
        if (!c.alive) return
        c.hp -= dmg
        c.hitFlash = 0.16f

        if (c.role == AiCarRole.NCPD_CHASE || c.role == AiCarRole.MAXTAC_CHASE || c.role == AiCarRole.TRAFFIC) {
            addWantedHeat(if (c.role == AiCarRole.TRAFFIC) 16f else 14f)
        }

        if (c.hp <= 0) {
            c.alive = false
            c.wreckTimer = 5.0f
            carsDestroyed++
            audio.play(SfxType.EXPLOSION)
            // Fiery explosion spark burst!
            spawnSparks(c.x, c.y, 0.45f, 0xFFFF6D00.toInt(), 22)
            spawnSparks(c.x, c.y, 0.65f, 0xFFFFD600.toInt(), 16)

            val reward = when (c.role) {
                AiCarRole.GANG_CONVOY -> 260
                AiCarRole.MAXTAC_CHASE -> 240
                AiCarRole.NCPD_CHASE -> 150
                AiCarRole.TRAFFIC -> 65
            }
            pickups.add(Pickup(nextId++, c.x + 0.3f, c.y, PickupType.CREDITS, reward))
            pickups.add(Pickup(nextId++, c.x - 0.3f, c.y, PickupType.SCRAP, 2))
            addStreetCredXp(25)
            showToast("💥 פוצצת ${c.model.titleHe}! +$reward €$", 0xFFFF6D00.toInt())

            if (c.role == AiCarRole.GANG_CONVOY && activeGig.type == GigType.CAR_CHASE_CONVOY && !activeGig.completed) {
                activeGig.progress = activeGig.goal
                completeActiveGig()
            }
            saveProgress()
        }
    }

    private fun damageEntity(e: Entity, dmg: Int, crit: Boolean) {
        if (!e.alive) return
        e.hp -= dmg
        e.hitFlash = 0.16f

        if (e.role == EnemyRole.CIVILIAN || e.role == EnemyRole.NCPD_OFFICER || e.role == EnemyRole.MAXTAC_ELITE) {
            addWantedHeat(if (e.role == EnemyRole.CIVILIAN) 24f else 18f)
        }

        if (e.hp <= 0) {
            e.alive = false
            e.deathTimer = 7.0f
            audio.play(SfxType.KILL)

            if (e.role != EnemyRole.CIVILIAN) {
                kills++
                val credDrop = when (e.role) {
                    EnemyRole.CYBERPSYCHO -> 280
                    EnemyRole.GANG_BOSS -> 180
                    EnemyRole.MAXTAC_ELITE -> 240
                    else -> Random.nextInt(50, 105)
                }
                pickups.add(Pickup(nextId++, e.x + 0.25f, e.y, PickupType.CREDITS, credDrop))
                pickups.add(Pickup(nextId++, e.x - 0.25f, e.y + 0.2f, PickupType.AMMO, 16))
                if (Random.nextFloat() < 0.72f) pickups.add(Pickup(nextId++, e.x, e.y - 0.25f, PickupType.SCRAP, 1))
                if (Random.nextFloat() < 0.40f) pickups.add(Pickup(nextId++, e.x + 0.15f, e.y + 0.3f, PickupType.MEDKIT, 1))

                gangs.firstOrNull { it.id == e.gang }?.let { it.rep = (it.rep - 8).coerceIn(-100, 100) }
                gangs.firstOrNull { it.id == GangId.NET_SYNDICATE && e.gang != GangId.NET_SYNDICATE }?.let {
                    it.rep = (it.rep + 4).coerceIn(-100, 100)
                }

                addStreetCredXp(if (e.role == EnemyRole.CYBERPSYCHO || e.role == EnemyRole.GANG_BOSS) 35 else 15)
                showToast("חוסל ${e.role.labelHe}! אסוף €$ ותחמושת", if (crit) 0xFFFFD600.toInt() else 0xFFFF2A85.toInt())

                if (!activeGig.completed) {
                    val counts = when (activeGig.type) {
                        GigType.KILL_BOSS -> e.role == EnemyRole.GANG_BOSS || e.isGigTarget
                        GigType.CYBERPSYCHO_HUNT -> e.role == EnemyRole.CYBERPSYCHO || e.isGigTarget
                        GigType.CLEAR_SQUAD -> true
                        else -> false
                    }
                    if (counts) {
                        activeGig.progress++
                        if (activeGig.progress >= activeGig.goal) completeActiveGig()
                    }
                }
                saveProgress()
            } else {
                addWantedHeat(28f)
                showToast("פגעת באזרח! ניידות NCPD הוזעקו ★", 0xFFFF1744.toInt())
            }
        }
    }

    private fun addWantedHeat(amount: Float) {
        wantedHeat = (wantedHeat + amount).coerceIn(0f, 100f)
        val newStars = computeStarsFromHeat(wantedHeat)
        if (newStars > wantedStars) {
            showToast(
                if (newStars == 5) "★★★★★ התראה: רכבי MaxTac במרדף אחריך!" else "מבוקשות עלתה ל-${"★".repeat(newStars)} — מרדף משטרתי!",
                0xFFFF1744.toInt()
            )
        }
        wantedStars = newStars
        if (wantedStars > 0) {
            wantedPhase = WantedPhase.COMBAT_PURSUIT
            wantedDecayTimer = 7.0f
        }
    }

    private fun damagePlayer(rawDmg: Int, fromCarCrash: Boolean = false) {
        if (playerDead || spawnGraceTimer > 0f) return
        if (inVehicle) {
            vehicleHp = max(0, vehicleHp - rawDmg)
            hurtFlashTimer = 0.22f
            audio.play(if (fromCarCrash) SfxType.CRASH else SfxType.HURT)
            if (vehicleHp <= 0) {
                audio.play(SfxType.EXPLOSION)
                spawnSparks(playerX, playerY, 0.5f, 0xFFFF6D00.toInt(), 20)
                toggleVehicle()
                hp = max(12, hp - 25)
                showToast("💥 הרכב התפוצץ! קפצת החוצה ברגע האחרון!", 0xFFFF1744.toInt())
                return
            }
            // Small spillover damage to driver
            val spill = max(1, (rawDmg * 0.25f * (100f / (100f + computedArmor()))).roundToInt())
            hp = max(0, hp - spill)
        } else {
            val mitigated = max(2, (rawDmg * (100f / (100f + computedArmor()))).roundToInt())
            hp = max(0, hp - mitigated)
            hurtFlashTimer = 0.25f
            audio.play(SfxType.HURT)
        }

        if (hp > 0 && hp < computedMaxHp() * 0.30f && hasBiomonitor() && medkits > 0) {
            useMedkit()
            showToast("Biomonitor: ריפוי חירום אוטומטי!", 0xFF00FF9C.toInt())
        }

        if (hp <= 0) {
            playerDead = true
            fireHeld = false
            sandyActive = false
            audio.sandevistanActive = false
            audio.policeChaseActive = false
            audio.engineSpeedNorm = 0f
            showToast("חוסלת! לחץ להתחדשות בכיכר הניאון", 0xFFFF1744.toInt())
        }
    }

    private fun spawnSparks(x: Float, y: Float, z: Float, color: Int, count: Int) {
        for (i in 0 until count) {
            if (sparks.size > 140) break
            val ang = Random.nextFloat() * 2f * PI.toFloat()
            val spd = 1.4f + Random.nextFloat() * 3.0f
            sparks.add(
                Spark3D(
                    x = x, y = y, z = z,
                    vx = cos(ang) * spd, vy = sin(ang) * spd,
                    vz = (Random.nextFloat() - 0.1f) * 2.6f,
                    color = color, life = 0.34f, maxLife = 0.34f
                )
            )
        }
    }

    fun update(rawDt: Float) {
        if (paused) return
        val dt = rawDt.coerceIn(0.001f, 0.05f)

        worldMinutes = (worldMinutes + dt * 1.6f) % (24f * 60f)
        rainTick += dt
        sirenTimer += dt

        if (spawnGraceTimer > 0f) spawnGraceTimer -= dt
        if (toastTimer > 0f) toastTimer -= dt
        if (fireCooldown > 0f) fireCooldown -= dt
        if (dashCooldown > 0f) dashCooldown -= dt
        if (nitroTimer > 0f) nitroTimer -= dt
        if (muzzleFlashTimer > 0f) muzzleFlashTimer -= dt
        if (hitMarkerTimer > 0f) hitMarkerTimer -= dt
        if (hurtFlashTimer > 0f) hurtFlashTimer -= dt
        if (faceplateCooldown > 0f) faceplateCooldown -= dt
        if (camoCooldown > 0f) camoCooldown -= dt
        if (camoActive) {
            camoTimer -= dt
            if (camoTimer <= 0f) camoActive = false
        }
        recoilAmount = max(0f, recoilAmount - dt * 6.5f)

        if (reloadTimer > 0f) {
            reloadTimer -= dt
            if (reloadTimer <= 0f) {
                val w = currentWeapon()
                val needed = w.magSize - w.ammoInMag
                val take = min(needed, w.reserveAmmo)
                w.ammoInMag += take
                w.reserveAmmo -= take
                showToast("מחסנית מלאה (${w.ammoInMag}/${w.reserveAmmo})", 0xFF00FF9C.toInt())
            }
        }

        if (sandyActive) {
            sandyCharge -= dt * 0.22f
            if (sandyCharge <= 0f) {
                sandyCharge = 0f
                sandyActive = false
                audio.sandevistanActive = false
                audio.play(SfxType.SANDEVISTAN_OFF)
            }
        } else {
            sandyCharge = min(1f, sandyCharge + dt * computedSandyRechargeRate())
        }

        val worldScale = if (sandyActive) 0.28f else 1f
        val worldDt = dt * worldScale
        ram = min(computedMaxRam(), ram + dt * (0.72f + ramUpgradeLevel * 0.14f))

        if (playerDead) return
        if (fireHeld) triggerFire()

        // 1. Player Movement (On Foot vs High-Speed Cyber Vehicle!)
        val dirX = cos(playerAngle)
        val dirY = sin(playerAngle)
        var movedDist = 0f

        if (inVehicle) {
            val topSpd = activeVehicleModel.maxSpeed * (if (nitroTimer > 0f) 1.35f else 1f)
            val accel = moveForwardInput * activeVehicleModel.accel
            vehicleSpeed = (vehicleSpeed + accel * dt).coerceIn(-5.5f, topSpd)
            if (abs(moveForwardInput) < 0.06f && nitroTimer <= 0f) {
                vehicleSpeed *= max(0f, 1f - dt * 2.6f)
            }
            if (abs(moveStrafeInput) > 0.04f) {
                val steerSign = if (vehicleSpeed < -0.2f) -1f else 1f
                val speedFactor = (0.45f + abs(vehicleSpeed) * 0.16f).coerceIn(0.45f, 1.35f)
                val bikeBonus = if (activeVehicleModel.isBike) 1.25f else 1f
                playerAngle += moveStrafeInput * dt * 2.15f * speedFactor * bikeBonus * steerSign
            }

            val nx = playerX + cos(playerAngle) * vehicleSpeed * dt
            val ny = playerY + sin(playerAngle) * vehicleSpeed * dt
            if (!isWall(nx, playerY, 0.48f)) playerX = nx else {
                if (abs(vehicleSpeed) > 6.5f) audio.play(SfxType.CRASH)
                vehicleSpeed *= -0.28f
            }
            if (!isWall(playerX, ny, 0.48f)) playerY = ny else {
                if (abs(vehicleSpeed) > 6.5f) audio.play(SfxType.CRASH)
                vehicleSpeed *= -0.28f
            }

            val car = stations.firstOrNull { it.type == StationType.VEHICLE }
            if (car != null) {
                car.x = playerX
                car.y = playerY
                car.facingAngle = playerAngle
            }
            movedDist = abs(vehicleSpeed) * dt
            audio.engineSpeedNorm = (abs(vehicleSpeed) / activeVehicleModel.maxSpeed).coerceIn(0.05f, 1.3f)

            // Ramming enemies on foot!
            if (abs(vehicleSpeed) > 2.2f) {
                val ramDmg = activeVehicleModel.ramPower
                for (e in entities) {
                    if (e.alive && e.ramCooldown <= 0f && hypot(e.x - playerX, e.y - playerY) < 1.15f) {
                        e.ramCooldown = 0.55f
                        damageEntity(e, ramDmg, true)
                        spawnSparks(e.x, e.y, 0.4f, 0xFFFFD600.toInt(), 12)
                        val kx = e.x + cos(playerAngle) * 1.2f
                        val ky = e.y + sin(playerAngle) * 1.2f
                        if (!isWall(kx, e.y, 0.35f)) e.x = kx
                        if (!isWall(e.x, ky, 0.35f)) e.y = ky
                    }
                }
            }
        } else {
            audio.engineSpeedNorm = 0f
            val moveSpd = 4.6f * computedSpeedMult()
            var vx = (dirX * moveForwardInput - dirY * moveStrafeInput) * moveSpd
            var vy = (dirY * moveForwardInput + dirX * moveStrafeInput) * moveSpd
            if (dashTimer > 0f) {
                dashTimer -= dt
                vx = dashVx
                vy = dashVy
            }
            val nx = playerX + vx * dt
            val ny = playerY + vy * dt
            if (!isWall(nx, playerY, 0.28f)) playerX = nx
            if (!isWall(playerX, ny, 0.28f)) playerY = ny
            movedDist = hypot(vx, vy) * dt
        }

        if (movedDist > 0.002f) {
            weaponBobPhase += dt * (if (inVehicle) 20f else 9.5f)
            weaponBobAmount = min(1f, weaponBobAmount + dt * 6f)
        } else {
            weaponBobAmount = max(0f, weaponBobAmount - dt * 5f)
        }

        for (st in stations) {
            if (st.cooldown > 0f) st.cooldown = max(0f, st.cooldown - dt)
        }

        // 2. Open-World Ambient City Streaming (keeps city alive around the player!)
        ambientSpawnTimer -= dt
        if (ambientSpawnTimer <= 0f) {
            ambientSpawnTimer = 2.4f
            // Despawn far non-gig entities
            entities.removeAll { !it.isGigTarget && hypot(it.x - playerX, it.y - playerY) > 36f }
            if (entities.size < 10) {
                val spot = findRoadSpawnNearPlayer(14f, 26f)
                if (spot != null) {
                    val d = city.districtAt(spot.first, spot.second)
                    if (Random.nextFloat() < 0.42f) {
                        spawnEntity(EnemyRole.CIVILIAN, GangId.NCPD_CORP, spot.first, spot.second)
                    } else {
                        val role = if (Random.nextBoolean()) EnemyRole.RANGED_PUNK else EnemyRole.MELEE_RUSHER
                        spawnEntity(role, d.gang, spot.first, spot.second)
                    }
                }
            }
        }

        trafficSpawnTimer -= dt
        if (trafficSpawnTimer <= 0f) {
            trafficSpawnTimer = 2.8f
            aiVehicles.removeAll { it.role == AiCarRole.TRAFFIC && hypot(it.x - playerX, it.y - playerY) > 42f }
            val trafficCount = aiVehicles.count { it.alive && it.role == AiCarRole.TRAFFIC }
            if (trafficCount < 7) {
                val spot = findRoadSpawnNearPlayer(16f, 32f)
                if (spot != null) {
                    val models = listOf(VehicleModel.QUADRA_VTECH, VehicleModel.RAYFIELD_CALIBURN, VehicleModel.YAIBA_KUSANAGI)
                    val m = models[Random.nextInt(models.size)]
                    val cardinal = (Random.nextInt(4) * (PI / 2.0)).toFloat()
                    aiVehicles.add(
                        AiVehicle(
                            id = nextId++, x = spot.first, y = spot.second,
                            angle = cardinal, speed = 5.0f + Random.nextFloat() * 2.2f,
                            model = m, role = AiCarRole.TRAFFIC, hp = m.maxHp, maxHp = m.maxHp,
                            targetAngle = cardinal
                        )
                    )
                }
            }
        }

        // 3. Update ALL AI Vehicles (Live Traffic + Real NCPD/MaxTac Police Chases + Gang Convoy!)
        updateAiVehicles(dt, worldDt)

        // 4. Update Pickups & 3D Sparks
        var pi = pickups.size - 1
        while (pi >= 0) {
            val pk = pickups[pi]
            pk.phase += dt * 4.5f
            if (hypot(pk.x - playerX, pk.y - playerY) < (if (inVehicle) 2.1f else 1.35f)) {
                when (pk.type) {
                    PickupType.CREDITS -> {
                        credits += pk.amount
                        showToast("+${pk.amount} €$", 0xFFFFD600.toInt())
                    }
                    PickupType.AMMO -> {
                        val w = currentWeapon()
                        if (!w.isMelee) w.reserveAmmo += pk.amount
                        else weapons[0].reserveAmmo += pk.amount
                        showToast("+${pk.amount} תחמושת", 0xFF00FF9C.toInt())
                    }
                    PickupType.MEDKIT -> {
                        medkits += pk.amount
                        showToast("+1 ערכת ריפוי", 0xFFFF5252.toInt())
                    }
                    PickupType.SCRAP -> {
                        scrapCount += pk.amount
                        showToast("+${pk.amount} שלל סייבר (מכור בחנות!)", 0xFFD500F9.toInt())
                    }
                }
                audio.play(SfxType.PICKUP)
                pickups.removeAt(pi)
            }
            pi--
        }

        var si = sparks.size - 1
        while (si >= 0) {
            val s = sparks[si]
            s.x += s.vx * worldDt
            s.y += s.vy * worldDt
            s.z += s.vz * worldDt
            s.vz -= 6.5f * worldDt
            s.life -= worldDt
            if (s.life <= 0f || s.z < 0.05f) sparks.removeAt(si)
            si--
        }

        // 5. Wanted System & Real Police Chase Spawning (1–5 Stars!)
        val activePoliceCars = aiVehicles.count { it.alive && (it.role == AiCarRole.NCPD_CHASE || it.role == AiCarRole.MAXTAC_CHASE) }
        audio.policeChaseActive = (wantedStars > 0 && activePoliceCars > 0)

        if (wantedStars > 0) {
            val copsOnFoot = entities.count { it.alive && (it.role == EnemyRole.NCPD_OFFICER || it.role == EnemyRole.MAXTAC_ELITE) }
            val anySeesPlayer = !camoActive && (
                entities.any { it.alive && (it.role == EnemyRole.NCPD_OFFICER || it.role == EnemyRole.MAXTAC_ELITE) && hypot(it.x - playerX, it.y - playerY) < 18f && hasLineOfSight(it.x, it.y, playerX, playerY) } ||
                    aiVehicles.any { it.alive && (it.role == AiCarRole.NCPD_CHASE || it.role == AiCarRole.MAXTAC_CHASE) && hypot(it.x - playerX, it.y - playerY) < 22f && hasLineOfSight(it.x, it.y, playerX, playerY) }
                )

            if (anySeesPlayer) {
                wantedPhase = WantedPhase.COMBAT_PURSUIT
                wantedDecayTimer = 7.0f
            } else {
                wantedPhase = WantedPhase.SEARCHING
                wantedDecayTimer -= dt
                if (wantedDecayTimer <= 0f) {
                    wantedPhase = WantedPhase.COOLDOWN_CLEAR
                    wantedHeat = max(0f, wantedHeat - dt * 15f)
                    val decayed = computeStarsFromHeat(wantedHeat)
                    if (decayed != wantedStars) {
                        wantedStars = decayed
                        snapshotRevision++
                    }
                    if (wantedStars == 0) {
                        wantedHeat = 0f
                        wantedPhase = WantedPhase.CLEAN
                        aiVehicles.removeAll { it.role == AiCarRole.NCPD_CHASE || it.role == AiCarRole.MAXTAC_CHASE }
                        showToast("התחמקת מהמשטרה — מרדף NCPD הסתיים!", 0xFF00FF9C.toInt())
                    }
                }
            }

            ncpdSpawnTimer -= worldDt
            val targetPoliceCars = min(4, wantedStars)
            if (ncpdSpawnTimer <= 0f) {
                ncpdSpawnTimer = if (wantedStars >= 4) 4.5f else 6.0f
                if (activePoliceCars < targetPoliceCars) {
                    val chaseRole = if (wantedStars >= 4) AiCarRole.MAXTAC_CHASE else AiCarRole.NCPD_CHASE
                    spawnPursuitCar(chaseRole)
                }
                if (!inVehicle && copsOnFoot < min(3, wantedStars)) {
                    val spot = findRoadSpawnNearPlayer(11f, 20f)
                    if (spot != null) {
                        val role = if (wantedStars >= 5) EnemyRole.MAXTAC_ELITE else EnemyRole.NCPD_OFFICER
                        spawnEntity(role, GangId.NCPD_CORP, spot.first, spot.second)
                    }
                }
            }
        }

        // 6. Update Foot Enemies & Civilians
        updateEntities(dt, worldDt)
    }

    private fun updateAiVehicles(dt: Float, worldDt: Float) {
        var vi = aiVehicles.size - 1
        while (vi >= 0) {
            val c = aiVehicles[vi]
            if (c.hitFlash > 0f) c.hitFlash -= dt
            if (c.ramCooldown > 0f) c.ramCooldown -= dt
            if (c.turnCooldown > 0f) c.turnCooldown -= worldDt

            if (!c.alive) {
                c.wreckTimer -= dt
                if (c.wreckTimer <= 0f) aiVehicles.removeAt(vi)
                vi--
                continue
            }

            if (c.hackStunTimer > 0f) {
                c.hackStunTimer -= worldDt
                c.speed *= max(0f, 1f - dt * 5f)
                if (Random.nextFloat() < worldDt * 4f) spawnSparks(c.x, c.y, 0.5f, 0xFF00E5FF.toInt(), 2)
                vi--
                continue
            }

            val dxP = playerX - c.x
            val dyP = playerY - c.y
            val distP = hypot(dxP, dyP).coerceAtLeast(0.01f)

            // Keep active convoy Gig waypoint locked onto moving convoy car!
            if (c.role == AiCarRole.GANG_CONVOY && activeGig.type == GigType.CAR_CHASE_CONVOY && !activeGig.completed) {
                activeGig.targetX = c.x
                activeGig.targetY = c.y
            }

            if (c.role == AiCarRole.NCPD_CHASE || c.role == AiCarRole.MAXTAC_CHASE) {
                // REAL POLICE PURSUIT AI: steer toward player with obstacle-avoiding wall feelers!
                if (distP > 44f) {
                    // Respawn closer ahead/behind on a boulevard so chase stays intense!
                    val spot = findRoadSpawnNearPlayer(14f, 24f)
                    if (spot != null) {
                        c.x = spot.first
                        c.y = spot.second
                    }
                }

                val desiredSpd = when {
                    c.role == AiCarRole.MAXTAC_CHASE -> 11.4f
                    wantedStars >= 3 -> 10.6f
                    else -> 8.8f
                }
                c.speed += (desiredSpd - c.speed) * min(1f, worldDt * 2.5f)

                var desiredAng = atan2(dyP, dxP)
                // Wall-avoidance feelers so police cars smoothly corner around skyscrapers!
                val probeDist = 2.1f
                val frontBlocked = isWall(c.x + cos(c.angle) * probeDist, c.y + sin(c.angle) * probeDist, 0.52f)
                if (frontBlocked) {
                    val leftFree = !isWall(c.x + cos(c.angle - 0.9f) * probeDist, c.y + sin(c.angle - 0.9f) * probeDist, 0.5f)
                    val rightFree = !isWall(c.x + cos(c.angle + 0.9f) * probeDist, c.y + sin(c.angle + 0.9f) * probeDist, 0.5f)
                    desiredAng = when {
                        leftFree && !rightFree -> c.angle - 1.35f
                        rightFree && !leftFree -> c.angle + 1.35f
                        else -> c.angle + 1.45f
                    }
                }
                val diff = normalizeAngle(desiredAng - c.angle)
                c.angle = normalizeAngle(c.angle + diff.coerceIn(-2.8f * worldDt, 2.8f * worldDt))

                // Police Drive-By shooting when chasing within 13 tiles!
                c.shootCooldown -= worldDt
                if (!camoActive && distP < 13.5f && c.shootCooldown <= 0f && hasLineOfSight(c.x, c.y, playerX, playerY)) {
                    c.shootCooldown = if (c.role == AiCarRole.MAXTAC_CHASE) 0.95f else 1.45f
                    audio.play(SfxType.PISTOL)
                    spawnSparks(c.x, c.y, 0.6f, 0xFFFFEA00.toInt(), 4)
                    val acc = (0.58f - distP * 0.025f).coerceIn(0.18f, 0.58f)
                    if (Random.nextFloat() < acc) {
                        damagePlayer(if (c.role == AiCarRole.MAXTAC_CHASE) 16 else 10)
                    }
                }
            } else {
                // TRAFFIC & GANG CONVOY road cruising AI (follows city boulevards & turns at intersections!)
                val cruiseSpd = if (c.role == AiCarRole.GANG_CONVOY) 8.4f else 5.2f
                c.speed += (cruiseSpd - c.speed) * min(1f, worldDt * 2f)

                val aheadX = c.x + cos(c.angle) * 2.4f
                val aheadY = c.y + sin(c.angle) * 2.4f
                val mx = floor(c.x).toInt()
                val my = floor(c.y).toInt()
                val atIntersection = city.roadCenters.any { abs(mx - it) <= 1 } && city.roadCenters.any { abs(my - it) <= 1 }

                if (isWall(aheadX, aheadY, 0.55f) || (atIntersection && c.turnCooldown <= 0f && Random.nextFloat() < 0.35f)) {
                    c.turnCooldown = 2.6f
                    val turn = if (Random.nextBoolean()) (PI / 2.0).toFloat() else (-PI / 2.0).toFloat()
                    val cand = normalizeAngle(c.angle + turn)
                    if (!isWall(c.x + cos(cand) * 2.2f, c.y + sin(cand) * 2.2f, 0.55f)) {
                        c.targetAngle = cand
                    } else {
                        c.targetAngle = normalizeAngle(c.angle + PI.toFloat())
                    }
                }
                val diff = normalizeAngle(c.targetAngle - c.angle)
                c.angle = normalizeAngle(c.angle + diff.coerceIn(-3.2f * worldDt, 3.2f * worldDt))

                // Gang convoy shoots back if player gets close!
                if (c.role == AiCarRole.GANG_CONVOY) {
                    c.shootCooldown -= worldDt
                    if (distP < 12f && c.shootCooldown <= 0f && hasLineOfSight(c.x, c.y, playerX, playerY)) {
                        c.shootCooldown = 1.35f
                        audio.play(SfxType.SMG)
                        if (Random.nextFloat() < 0.42f) damagePlayer(10)
                    }
                }
            }

            // Integrate vehicle position with wall sliding
            val nx = c.x + cos(c.angle) * c.speed * worldDt
            val ny = c.y + sin(c.angle) * c.speed * worldDt
            if (!isWall(nx, c.y, 0.50f)) c.x = nx else c.angle = normalizeAngle(c.angle + 1.1f)
            if (!isWall(c.x, ny, 0.50f)) c.y = ny else c.angle = normalizeAngle(c.angle - 1.1f)

            // Car-to-Player & Car-to-Car RAMMING collisions!
            val newDist = hypot(playerX - c.x, playerY - c.y)
            if (newDist < 1.35f && c.ramCooldown <= 0f) {
                c.ramCooldown = 0.65f
                audio.play(SfxType.CRASH)
                spawnSparks((playerX + c.x) * 0.5f, (playerY + c.y) * 0.5f, 0.45f, 0xFFFFD600.toInt(), 14)

                if (inVehicle) {
                    // High-speed car clash! Faster/heavier car deals massive damage!
                    val myImpact = (activeVehicleModel.ramPower * (0.6f + abs(vehicleSpeed) / 10f)).roundToInt()
                    damageAiVehicle(c, myImpact)
                    val theirImpact = if (c.role == AiCarRole.NCPD_CHASE || c.role == AiCarRole.MAXTAC_CHASE) 24 else 12
                    damagePlayer(theirImpact, fromCarCrash = true)
                    // Bounce apart
                    val pushAng = atan2(c.y - playerY, c.x - playerX)
                    val px = c.x + cos(pushAng) * 1.1f
                    val py = c.y + sin(pushAng) * 1.1f
                    if (!isWall(px, c.y, 0.5f)) c.x = px
                    if (!isWall(c.x, py, 0.5f)) c.y = py
                } else {
                    // Hit while on foot!
                    if (c.speed > 2.5f) {
                        damagePlayer(if (c.role == AiCarRole.TRAFFIC) 14 else 22, fromCarCrash = true)
                    }
                }
            }

            vi--
        }
    }

    private fun updateEntities(dt: Float, worldDt: Float) {
        var ei = entities.size - 1
        while (ei >= 0) {
            val e = entities[ei]
            if (e.hitFlash > 0f) e.hitFlash -= dt
            if (e.attackFlash > 0f) e.attackFlash -= dt
            if (e.ramCooldown > 0f) e.ramCooldown -= dt

            if (!e.alive) {
                e.deathTimer -= dt
                if (e.deathTimer <= 0f) entities.removeAt(ei)
                ei--
                continue
            }

            if (e.burnTimer > 0f) {
                e.burnTimer -= worldDt
                if (Random.nextFloat() < worldDt * 3.5f) {
                    damageEntity(e, 9, false)
                    spawnSparks(e.x, e.y, 0.55f, 0xFFFF6D00.toInt(), 2)
                }
            }
            if (e.stunTimer > 0f) {
                e.stunTimer -= worldDt
                ei--
                continue
            }
            if (e.blindTimer > 0f) e.blindTimer -= worldDt

            val dx = playerX - e.x
            val dy = playerY - e.y
            val dist = hypot(dx, dy).coerceAtLeast(0.001f)
            if (dist > 34f && !e.isGigTarget) {
                ei--
                continue
            }

            val canSee = !camoActive && e.blindTimer <= 0f && dist < 18f && hasLineOfSight(e.x, e.y, playerX, playerY)

            if (e.role == EnemyRole.CIVILIAN) {
                e.strafeTimer -= worldDt
                if (e.strafeTimer <= 0f) {
                    e.strafeTimer = 2.5f + Random.nextFloat() * 2.5f
                    val ang = Random.nextFloat() * 2f * PI.toFloat()
                    e.vx = cos(ang) * e.speed
                    e.vy = sin(ang) * e.speed
                }
                val nx = e.x + e.vx * worldDt
                val ny = e.y + e.vy * worldDt
                if (!isWall(nx, e.y, 0.3f)) e.x = nx else e.vx = -e.vx
                if (!isWall(e.x, ny, 0.3f)) e.y = ny else e.vy = -e.vy
                e.animTime += worldDt * 3.5f
            } else {
                var mx = 0f
                var my = 0f
                val nxDir = dx / dist
                val nyDir = dy / dist

                if (e.role == EnemyRole.MELEE_RUSHER || e.role == EnemyRole.CYBERPSYCHO) {
                    if (dist > 1.25f && dist < 24f) {
                        mx = nxDir * e.speed
                        my = nyDir * e.speed
                    }
                } else {
                    e.strafeTimer -= worldDt
                    if (e.strafeTimer <= 0f) {
                        e.strafeTimer = 1.4f + Random.nextFloat() * 1.4f
                        e.strafeDir = -e.strafeDir
                    }
                    if (dist < 24f) {
                        if (!canSee || dist > 7.5f) {
                            mx = nxDir * e.speed
                            my = nyDir * e.speed
                        } else if (dist < 3.4f) {
                            mx = -nxDir * e.speed * 0.65f + (-nyDir) * e.strafeDir * e.speed * 0.6f
                            my = -nyDir * e.speed * 0.65f + nxDir * e.strafeDir * e.speed * 0.6f
                        } else {
                            mx = (-nyDir) * e.strafeDir * e.speed * 0.72f
                            my = nxDir * e.strafeDir * e.speed * 0.72f
                        }
                    }
                }

                val nex = e.x + mx * worldDt
                val ney = e.y + my * worldDt
                if (!isWall(nex, e.y, 0.32f)) e.x = nex
                if (!isWall(e.x, ney, 0.32f)) e.y = ney
                e.animTime += worldDt * (if (e.role == EnemyRole.MELEE_RUSHER || e.role == EnemyRole.CYBERPSYCHO) 8f else 5f)

                e.fireCooldown -= worldDt
                if (canSee && dist <= e.attackRange && e.fireCooldown <= 0f) {
                    e.fireCooldown = when (e.role) {
                        EnemyRole.MELEE_RUSHER, EnemyRole.CYBERPSYCHO -> 0.85f
                        EnemyRole.GANG_BOSS -> 0.95f
                        EnemyRole.MAXTAC_ELITE -> 0.85f
                        else -> 1.35f
                    }
                    e.attackFlash = 0.22f
                    if (e.role == EnemyRole.MELEE_RUSHER || e.role == EnemyRole.CYBERPSYCHO) {
                        audio.play(SfxType.MELEE)
                        damagePlayer(e.attackDamage)
                    } else {
                        audio.play(SfxType.PISTOL)
                        val accuracy = (0.62f - dist * 0.035f).coerceIn(0.20f, 0.65f)
                        if (Random.nextFloat() < accuracy) damagePlayer(e.attackDamage)
                    }
                }
            }
            ei--
        }
    }

    // ==================== RAYCASTING & TARGETING HELPERS ====================

    private fun isWall(x: Float, y: Float, margin: Float = 0.1f): Boolean {
        val checks = arrayOf(
            x - margin to y - margin,
            x + margin to y - margin,
            x - margin to y + margin,
            x + margin to y + margin
        )
        for ((cx, cy) in checks) {
            val mx = floor(cx).toInt()
            val my = floor(cy).toInt()
            if (mx < 0 || my < 0 || mx >= mapW || my >= mapH) return true
            if (worldMap[my * mapW + mx] > 0) return true
        }
        return false
    }

    private data class DrawSprite(
        val x: Float,
        val y: Float,
        val distSq: Float,
        val tex: Tex2D,
        val scaleW: Float,
        val scaleH: Float,
        val vOffsetPx: Int,
        val flipX: Boolean,
        val tintOverlay: Int,
        val hpRatio: Float
    )

    private data class RayHit(val dist: Float, val hitWall: Boolean, val hx: Float, val hy: Float)

    private fun castHitRay(ox: Float, oy: Float, dx: Float, dy: Float, maxDist: Float): RayHit {
        var dist = 0.05f
        val step = 0.10f
        while (dist < maxDist) {
            val px = ox + dx * dist
            val py = oy + dy * dist
            val mx = floor(px).toInt()
            val my = floor(py).toInt()
            if (mx < 0 || my < 0 || mx >= mapW || my >= mapH || worldMap[my * mapW + mx] > 0) {
                return RayHit(dist, true, px - dx * step, py - dy * step)
            }
            dist += step
        }
        return RayHit(maxDist, false, ox + dx * maxDist, oy + dy * maxDist)
    }

    private fun hasLineOfSight(x0: Float, y0: Float, x1: Float, y1: Float): Boolean {
        val dx = x1 - x0
        val dy = y1 - y0
        val d = hypot(dx, dy)
        if (d < 0.2f) return true
        val hit = castHitRay(x0, y0, dx / d, dy / d, d)
        return !hit.hitWall || hit.dist >= d - 0.25f
    }

    fun findTargetedEnemy(): Entity? {
        val dirX = cos(playerAngle)
        val dirY = sin(playerAngle)
        var best: Entity? = null
        var bestD = 18f
        for (e in entities) {
            if (!e.alive || e.role == EnemyRole.CIVILIAN) continue
            val ex = e.x - playerX
            val ey = e.y - playerY
            val proj = ex * dirX + ey * dirY
            if (proj <= 0.2f || proj >= bestD) continue
            val perp = abs(ex * (-dirY) + ey * dirX)
            if (perp < 0.95f && hasLineOfSight(playerX, playerY, e.x, e.y)) {
                bestD = proj
                best = e
            }
        }
        return best
    }

    fun nearestStation(): StationType? {
        var best: StationType? = null
        var bestD = 3.3f
        for (st in stations) {
            if (st.type == StationType.VEHICLE && inVehicle) continue
            val d = hypot(st.x - playerX, st.y - playerY)
            if (d < bestD) {
                bestD = d
                best = st.type
            }
        }
        return best
    }

    fun nearestAiCarLabel(): String? {
        if (inVehicle) return null
        val c = aiVehicles.filter { it.alive }.minByOrNull { hypot(it.x - playerX, it.y - playerY) } ?: return null
        return if (hypot(c.x - playerX, c.y - playerY) <= 3.6f) c.model.titleHe else null
    }

    // ==================== OPEN-WORLD 480x240 RENDERER (SKYLINE + 128x128 TEXTURES + HD SPRITES) ====================

    private fun shadeAndFog(argb: Int, factor: Float, fogAmt: Float, fogR: Int, fogG: Int, fogB: Int, rTint: Float, gTint: Float, bTint: Float): Int {
        val invFog = 1f - fogAmt
        val r = ((((argb ushr 16) and 0xFF) * factor * rTint) * invFog + fogR * fogAmt).toInt().coerceIn(0, 255)
        val g = ((((argb ushr 8) and 0xFF) * factor * gTint) * invFog + fogG * fogAmt).toInt().coerceIn(0, 255)
        val b = (((argb and 0xFF) * factor * bTint) * invFog + fogB * fogAmt).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun normalizeAngle(a: Float): Float {
        var r = a
        val twoPi = (2.0 * PI).toFloat()
        while (r > PI.toFloat()) r -= twoPi
        while (r < -PI.toFloat()) r += twoPi
        return r
    }

    fun renderFrame() {
        val dirX = cos(playerAngle)
        val dirY = sin(playerAngle)
        val fov = 0.94f
        val focal = (rw / 2f) / fov
        val planeX = -dirY * fov
        val planeY = dirX * fov

        val hour = worldMinutes / 60f
        val isNight = hour < 6f || hour >= 19f
        var rTint = if (isNight) 0.95f else 1.10f
        var gTint = if (isNight) 0.97f else 1.06f
        var bTint = if (isNight) 1.12f else 0.96f
        if (sandyActive) {
            rTint *= 0.72f; gTint *= 1.24f; bTint *= 1.14f
        } else if (camoActive) {
            rTint *= 0.75f; gTint *= 1.10f; bTint *= 1.30f
        }

        val fogR = if (isNight) 22 else 118
        val fogG = if (isNight) 24 else 98
        val fogB = if (isNight) 46 else 124

        val halfH = rh / 2
        val rayDirX0 = dirX - planeX
        val rayDirY0 = dirY - planeY
        val rayDirX1 = dirX + planeX
        val rayDirY1 = dirY + planeY

        // 1. Open-World 360-degree Panoramic Cyberpunk Skyline Skybox (Top Half 0..119)
        val skySrc = if (isNight) art.skyboxNight else art.skyboxDay
        val skyShift = (((playerAngle / (2.0 * PI)) * art.skyW).toInt() and (art.skyW - 1))
        for (y in 0 until halfH) {
            val srcRow = y * art.skyW
            val dstRow = y * rw
            for (x in 0 until rw) {
                val sx = (skyShift + (x * 460 / rw)) and (art.skyW - 1)
                pixels[dstRow + x] = skySrc[srcRow + sx]
            }
        }
        val horOff = halfH * rw
        val horCol = (0xFF shl 24) or (fogR shl 16) or (fogG shl 8) or fogB
        for (x in 0 until rw) pixels[horOff + x] = horCol

        // 2. Road-Aware 128x128 Floor Casting (Asphalt Roads, Crosswalks, Sidewalks, Plazas!)
        for (y in halfH + 1 until rh) {
            val p = y - halfH
            val rowDist = (0.5f * focal) / p
            val floorStepX = rowDist * (rayDirX1 - rayDirX0) / rw
            val floorStepY = rowDist * (rayDirY1 - rayDirY0) / rw
            var fx = playerX + rowDist * rayDirX0
            var fy = playerY + rowDist * rayDirY0
            val shade = (1f / (1f + rowDist * 0.08f)).coerceIn(0.28f, 1f)
            val fog = ((rowDist - 8f) / 17f).coerceIn(0f, 0.92f)
            val rowOff = y * rw

            for (x in 0 until rw) {
                val mx = fx.toInt().coerceIn(0, mapW - 1)
                val my = fy.toInt().coerceIn(0, mapH - 1)
                val fType = floorMap[my * mapW + mx]
                val tx = ((fx * 128f).toInt()) and 127
                val ty = ((fy * 128f).toInt()) and 127
                val col = art.floorTextures[fType][(ty shl 7) + tx]
                pixels[rowOff + x] = shadeAndFog(col, shade, fog, fogR, fogG, fogB, rTint, gTint, bTint)
                fx += floorStepX
                fy += floorStepY
            }
        }

        // 3. 128x128 Tall Cyberpunk Skyscraper Wall Raycaster with Atmospheric Fog
        for (x in 0 until rw) {
            val cameraX = 2f * x / rw - 1f
            val rayDirX = dirX + planeX * cameraX
            val rayDirY = dirY + planeY * cameraX

            var mapX = floor(playerX).toInt()
            var mapY = floor(playerY).toInt()

            val deltaDistX = if (rayDirX == 0f) 1e30f else abs(1f / rayDirX)
            val deltaDistY = if (rayDirY == 0f) 1e30f else abs(1f / rayDirY)

            var stepX: Int
            var sideDistX: Float
            if (rayDirX < 0f) {
                stepX = -1
                sideDistX = (playerX - mapX) * deltaDistX
            } else {
                stepX = 1
                sideDistX = (mapX + 1f - playerX) * deltaDistX
            }

            var stepY: Int
            var sideDistY: Float
            if (rayDirY < 0f) {
                stepY = -1
                sideDistY = (playerY - mapY) * deltaDistY
            } else {
                stepY = 1
                sideDistY = (mapY + 1f - playerY) * deltaDistY
            }

            var hit = 0
            var side = 0
            var guard = 0
            while (hit == 0 && guard < 28) {
                guard++
                if (sideDistX < sideDistY) {
                    sideDistX += deltaDistX
                    mapX += stepX
                    side = 0
                } else {
                    sideDistY += deltaDistY
                    mapY += stepY
                    side = 1
                }
                if (mapX < 0 || mapY < 0 || mapX >= mapW || mapY >= mapH) {
                    hit = 1
                } else if (worldMap[mapY * mapW + mapX] > 0) {
                    hit = worldMap[mapY * mapW + mapX]
                }
            }

            if (hit == 0) {
                zBuffer[x] = 28f
                continue
            }

            val perpWallDist = (if (side == 0) sideDistX - deltaDistX else sideDistY - deltaDistY).coerceAtLeast(0.05f)
            zBuffer[x] = perpWallDist

            // Make buildings feel taller than indoor rooms (1.75x height upward!)
            val baseHeight = (focal / perpWallDist).toInt()
            val wallBottom = min(rh - 1, baseHeight / 2 + halfH)
            val wallTop = max(0, halfH - (baseHeight * 1.45f).toInt())
            val totalWallPx = max(1, (baseHeight / 2 + halfH) - (halfH - (baseHeight * 1.45f).toInt()))

            var wallX = if (side == 0) playerY + perpWallDist * rayDirY else playerX + perpWallDist * rayDirX
            wallX -= floor(wallX)
            var texX = (wallX * 128f).toInt().coerceIn(0, 127)
            if (side == 0 && rayDirX > 0f) texX = 127 - texX
            if (side == 1 && rayDirY < 0f) texX = 127 - texX

            val tex = art.wallTextures[hit.coerceIn(1, 8)]
            val step = 128f / totalWallPx
            val rawTop = halfH - (baseHeight * 1.45f).toInt()
            var texPos = (wallTop - rawTop) * step
            val shade = ((if (side == 1) 0.78f else 1f) / (1f + perpWallDist * 0.055f)).coerceIn(0.25f, 1f)
            val fog = ((perpWallDist - 10f) / 16f).coerceIn(0f, 0.92f)

            for (y in wallTop..wallBottom) {
                val texY = texPos.toInt() and 127
                texPos += step
                pixels[y * rw + x] = shadeAndFog(tex[(texY shl 7) + texX], shade, fog, fogR, fogG, fogB, rTint, gTint, bTint)
            }
        }

        // 4. Z-Buffered Sprites (Live AI/Police Cars + Parked Car + Stations + Pickups + 64x80 Characters)
        val drawList = ArrayList<DrawSprite>(entities.size + aiVehicles.size + pickups.size + 12)
        val maxDistSq = 25f * 25f
        val sirenPhase = if (((sirenTimer * 6f).toInt() and 1) == 0) 0 else 1

        // Helper for multi-angle vehicle rendering
        fun addVehicleSprite(vx: Float, vy: Float, facing: Float, model: VehicleModel, hpRatio: Float, tint: Int, forceSiren: Boolean) {
            val dx = vx - playerX
            val dy = vy - playerY
            val dSq = dx * dx + dy * dy
            if (dSq > maxDistSq) return
            val angleToPlayer = atan2(playerY - vy, playerX - vx)
            val rel = normalizeAngle(angleToPlayer - facing)
            val absRel = abs(rel)
            val (view, flip) = when {
                absRel < 0.70f -> VehicleView.FRONT to false
                absRel > 2.44f -> VehicleView.REAR to false
                else -> VehicleView.SIDE to (rel < 0f)
            }
            val sPhase = if (model.isPolice && forceSiren) sirenPhase else 0
            val vTex = art.vehicleTextures[Triple(model, view, sPhase)] ?: return
            val scW = if (view == VehicleView.SIDE) 2.25f else 1.62f
            val scH = 1.08f
            drawList.add(DrawSprite(vx, vy, dSq, vTex, scW, scH, 16, flip, tint, hpRatio))
        }

        // Live Traffic, NCPD Chase Cars, MaxTac Armored & Gang Convoy!
        for (c in aiVehicles) {
            val tint = when {
                !c.alive -> 0xFF331810.toInt()
                c.hitFlash > 0f -> 0xFFFFEEEE.toInt()
                c.hackStunTimer > 0f -> 0xFF00E5FF.toInt()
                else -> 0
            }
            val hpR = if (c.alive && c.role != AiCarRole.TRAFFIC) c.hp.toFloat() / c.maxHp else -1f
            val flashing = c.alive && (c.role == AiCarRole.NCPD_CHASE || c.role == AiCarRole.MAXTAC_CHASE)
            addVehicleSprite(c.x, c.y, c.angle, c.model, hpR, tint, flashing)
        }

        // Stations & Player's Parked Vehicle
        for (st in stations) {
            val dx = st.x - playerX
            val dy = st.y - playerY
            val dSq = dx * dx + dy * dy
            if (dSq > maxDistSq) continue
            if (st.type == StationType.VEHICLE) {
                if (!inVehicle) addVehicleSprite(st.x, st.y, st.facingAngle, activeVehicleModel, -1f, 0, activeVehicleModel.isPolice)
            } else {
                val tex = art.stationSprites[st.type] ?: continue
                drawList.add(DrawSprite(st.x, st.y, dSq, tex, 0.96f, 1.0f, 6, false, 0, -1f))
            }
        }

        for (pk in pickups) {
            val dx = pk.x - playerX
            val dy = pk.y - playerY
            val dSq = dx * dx + dy * dy
            if (dSq > maxDistSq) continue
            val tex = art.pickupSprites[pk.type] ?: continue
            val bob = (sin(pk.phase) * 6f).toInt()
            drawList.add(DrawSprite(pk.x, pk.y, dSq, tex, 0.48f, 0.48f, 40 + bob, false, 0, -1f))
        }

        for (e in entities) {
            val dx = e.x - playerX
            val dy = e.y - playerY
            val dSq = dx * dx + dy * dy
            if (dSq > maxDistSq) continue
            val frame = when {
                !e.alive -> 3
                e.attackFlash > 0f -> 2
                else -> (e.animTime.toInt() and 1)
            }
            val tex = art.enemySprites[e.role to frame] ?: continue
            val tint = when {
                e.hitFlash > 0f -> 0xFFFFEEEE.toInt()
                e.stunTimer > 0f -> 0xFF00E5FF.toInt()
                e.burnTimer > 0f -> 0xFFFF6D00.toInt()
                e.blindTimer > 0f -> 0xFFD500F9.toInt()
                else -> 0
            }
            val isBoss = e.role == EnemyRole.GANG_BOSS || e.role == EnemyRole.MAXTAC_ELITE || e.role == EnemyRole.CYBERPSYCHO
            val scW = if (isBoss) 0.98f else 0.80f
            val scH = if (isBoss) 1.22f else 1.00f
            val hpR = if (e.alive && e.role != EnemyRole.CIVILIAN) e.hp.toFloat() / e.maxHp else -1f
            drawList.add(DrawSprite(e.x, e.y, dSq, tex, scW, scH, 6, false, tint, hpR))
        }

        drawList.sortByDescending { it.distSq }
        val invDet = 1f / (planeX * dirY - dirX * planeY)

        for (sp in drawList) {
            val sx = sp.x - playerX
            val sy = sp.y - playerY
            val transformX = invDet * (dirY * sx - dirX * sy)
            val transformY = invDet * (-planeY * sx + planeX * sy)
            if (transformY <= 0.22f) continue

            val screenX = ((rw / 2f) * (1f + transformX / transformY)).toInt()
            val spH = abs((focal / transformY) * sp.scaleH).toInt().coerceIn(2, rh * 3)
            val spW = abs((focal / transformY) * sp.scaleW).toInt().coerceIn(2, rw * 3)
            val vMove = (sp.vOffsetPx / transformY).toInt()

            val drawStartY = max(0, -spH / 2 + halfH + vMove)
            val drawEndY = min(rh - 1, spH / 2 + halfH + vMove)
            val drawStartX = max(0, -spW / 2 + screenX)
            val drawEndX = min(rw - 1, spW / 2 + screenX)
            val shade = (1f / (1f + transformY * 0.06f)).coerceIn(0.35f, 1f)
            val fog = ((transformY - 12f) / 15f).coerceIn(0f, 0.82f)
            val tw = sp.tex.w
            val th = sp.tex.h
            val tPix = sp.tex.pixels

            for (stripe in drawStartX..drawEndX) {
                if (transformY >= zBuffer[stripe]) continue
                var texX = ((stripe - (-spW / 2 + screenX)) * tw / spW).coerceIn(0, tw - 1)
                if (sp.flipX) texX = tw - 1 - texX
                for (y in drawStartY..drawEndY) {
                    val d = y - vMove - halfH + spH / 2
                    val texY = (d * th / spH).coerceIn(0, th - 1)
                    val col = tPix[texY * tw + texX]
                    if ((col ushr 24) == 0) continue
                    pixels[y * rw + stripe] = if (sp.tintOverlay != 0) {
                        blendHalf(col, sp.tintOverlay)
                    } else {
                        shadeAndFog(col, shade, fog, fogR, fogG, fogB, rTint, gTint, bTint)
                    }
                }
            }

            if (sp.hpRatio >= 0f && screenX in 14 until rw - 14) {
                val barW = (spW * 0.55f).toInt().coerceIn(16, 62)
                val barY = (drawStartY - 6).coerceIn(2, rh - 6)
                val x0 = (screenX - barW / 2).coerceIn(0, rw - 1)
                val x1 = (screenX + barW / 2).coerceIn(0, rw - 1)
                val fillEnd = x0 + ((x1 - x0) * sp.hpRatio).toInt()
                for (bx in x0..x1) {
                    if (transformY < zBuffer[bx]) {
                        val c = if (bx <= fillEnd) 0xFFFF2A55.toInt() else 0xFF221420.toInt()
                        pixels[barY * rw + bx] = c
                        if (barY + 1 < rh) pixels[(barY + 1) * rw + bx] = c
                    }
                }
            }
        }

        // 5. 3D Hit & Explosion Sparks
        for (sk in sparks) {
            val sx = sk.x - playerX
            val sy = sk.y - playerY
            val transformX = invDet * (dirY * sx - dirX * sy)
            val transformY = invDet * (-planeY * sx + planeX * sy)
            if (transformY <= 0.16f) continue
            val scX = ((rw / 2f) * (1f + transformX / transformY)).toInt()
            val scY = (halfH + ((0.5f - sk.z) * focal / transformY)).toInt()
            if (scX in 2 until rw - 2 && scY in 2 until rh - 2 && transformY < zBuffer[scX]) {
                for (oy in -1..1) {
                    for (ox in -1..1) {
                        pixels[(scY + oy) * rw + (scX + ox)] = sk.color
                    }
                }
            }
        }

        // 6. Optional Neon Rain
        if (rainEnabled) {
            val tick = ((rainTick * 98f).toInt()) and 0x7FFF
            for (i in 0 until 55) {
                val rx = (i * 53 + tick * 2) % rw
                val ry = (i * 37 + tick * 5) % (rh - 7)
                for (k in 0..5) {
                    val px = (rx - k / 2).coerceIn(0, rw - 1)
                    val py = (ry + k).coerceIn(0, rh - 1)
                    pixels[py * rw + px] = blendHalf(pixels[py * rw + px], 0xFF55E8FF.toInt())
                }
            }
        }

        // 7. First-Person 128x96 High-Res Weapons OR High-Res Cyber Cockpit
        if (inVehicle) {
            drawHighResVehicleCockpit()
        } else {
            drawHighResWeaponHud()
        }

        // 8. Crosshair & Hitmarker
        val cx = rw / 2
        val cy = rh / 2
        val chCol = if (hitMarkerTimer > 0f) 0xFFFF2A55.toInt() else 0xFF00F0FF.toInt()
        for (d in 4..9) {
            pixels[cy * rw + (cx - d)] = chCol
            pixels[cy * rw + (cx + d)] = chCol
            pixels[(cy - d) * rw + cx] = chCol
            pixels[(cy + d) * rw + cx] = chCol
        }
        if (hitMarkerTimer > 0f) {
            for (d in 3..8) {
                pixels[(cy - d) * rw + (cx - d)] = 0xFFFF2A55.toInt()
                pixels[(cy - d) * rw + (cx + d)] = 0xFFFF2A55.toInt()
                pixels[(cy + d) * rw + (cx - d)] = 0xFFFF2A55.toInt()
                pixels[(cy + d) * rw + (cx + d)] = 0xFFFF2A55.toInt()
            }
        }

        // 9. Hurt Red Vignette & Police Siren Screen Edge Glow during chase
        if (hurtFlashTimer > 0f) {
            for (y in 0 until rh) {
                if (y < 10 || y > rh - 11) {
                    for (x in 0 until rw) pixels[y * rw + x] = blendHalf(pixels[y * rw + x], 0xFFFF0033.toInt())
                }
            }
        } else if (wantedStars > 0 && audio.policeChaseActive) {
            val edgeCol = if (sirenPhase == 0) 0xFF0055FF.toInt() else 0xFFFF0044.toInt()
            for (y in 0 until rh) {
                for (x in 0..4) pixels[y * rw + x] = blendHalf(pixels[y * rw + x], edgeCol)
                for (x in rw - 5 until rw) pixels[y * rw + x] = blendHalf(pixels[y * rw + x], edgeCol)
            }
        }

        frameBitmap.setPixels(pixels, 0, rw, 0, 0, rw, rh)
    }

    private fun blendHalf(a: Int, b: Int): Int {
        val r = (((a ushr 16) and 0xFF) + ((b ushr 16) and 0xFF)) ushr 1
        val g = (((a ushr 8) and 0xFF) + ((b ushr 8) and 0xFF)) ushr 1
        val bl = ((a and 0xFF) + (b and 0xFF)) ushr 1
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
    }

    private fun drawHighResWeaponHud() {
        val w = currentWeapon()
        val sp = art.weaponSprites[w.type] ?: return
        val drawW = 192
        val drawH = 144

        val bobX = (sin(weaponBobPhase) * 11f * weaponBobAmount).toInt()
        val bobY = (abs(cos(weaponBobPhase)) * 8f * weaponBobAmount).toInt()
        val recoilY = (recoilAmount * 18f).toInt()
        val reloadDip = if (reloadTimer > 0f) (sin((reloadTimer / w.reloadSec) * PI).toFloat() * 64f).toInt() else 0

        val baseX = (rw - drawW) / 2 + bobX
        val baseY = rh - drawH + 14 + bobY + recoilY + reloadDip

        if (muzzleFlashTimer > 0f) {
            val mfW = 72
            val mfX = (rw - mfW) / 2 + bobX
            val mfY = baseY - 26
            for (dy in 0 until mfW) {
                val py = mfY + dy
                if (py !in 0 until rh) continue
                val sy = (dy * 48 / mfW).coerceIn(0, 47)
                for (dx in 0 until mfW) {
                    val px = mfX + dx
                    if (px !in 0 until rw) continue
                    val sx = (dx * 48 / mfW).coerceIn(0, 47)
                    val col = art.muzzleFlashSprite[sy * 48 + sx]
                    if ((col ushr 24) != 0) pixels[py * rw + px] = col
                }
            }
        }

        for (dy in 0 until drawH) {
            val py = baseY + dy
            if (py !in 0 until rh) continue
            val sy = (dy * art.wpH / drawH).coerceIn(0, art.wpH - 1)
            for (dx in 0 until drawW) {
                val px = baseX + dx
                if (px !in 0 until rw) continue
                val sx = (dx * art.wpW / drawW).coerceIn(0, art.wpW - 1)
                val col = sp[sy * art.wpW + sx]
                if ((col ushr 24) != 0) pixels[py * rw + px] = col
            }
        }
    }

    private fun drawHighResVehicleCockpit() {
        val m = activeVehicleModel
        val bodyCol = (0xFF shl 24) or (m.bodyR shl 16) or (m.bodyG shl 8) or m.bodyB
        val bodyDark = (0xFF shl 24) or ((m.bodyR / 2) shl 16) or ((m.bodyG / 2) shl 8) or (m.bodyB / 2)
        val accentCol = (0xFF shl 24) or (m.accentR shl 16) or (m.accentG shl 8) or m.accentB
        val shakeY = (sin(weaponBobPhase) * 2.5f * (abs(vehicleSpeed) / 12f).coerceIn(0f, 1f)).toInt()

        val hoodTop = rh - 74 + shakeY
        val dashTop = rh - 52 + shakeY
        for (y in hoodTop until dashTop) {
            val t = (y - hoodTop).toFloat() / max(1, dashTop - hoodTop)
            val halfSpan = (120 + t * 80).toInt()
            val x0 = max(0, rw / 2 - halfSpan)
            val x1 = min(rw - 1, rw / 2 + halfSpan)
            for (x in x0..x1) {
                val isEdge = x < x0 + 3 || x > x1 - 3
                val isCenterRidge = abs(x - rw / 2) < 4
                pixels[y * rw + x] = when {
                    isEdge -> accentCol
                    isCenterRidge -> bodyDark
                    else -> bodyCol
                }
            }
        }

        if (!m.isBike) {
            for (y in 0 until dashTop) {
                val slant = (y * 0.22f).toInt()
                for (dx in 0..11) {
                    val lx = slant + dx
                    val rx = rw - 1 - slant - dx
                    if (lx in 0 until rw) pixels[y * rw + lx] = if (dx == 11) accentCol else 0xFF141824.toInt()
                    if (rx in 0 until rw) pixels[y * rw + rx] = if (dx == 11) accentCol else 0xFF141824.toInt()
                }
            }
        }

        for (y in max(0, dashTop) until rh) {
            for (x in 0 until rw) {
                pixels[y * rw + x] = when {
                    y == dashTop || y == dashTop + 1 -> accentCol
                    y == dashTop + 3 -> 0xFFFF2A85.toInt()
                    else -> if ((y and 3) == 0) 0xFF101524.toInt() else 0xFF161C2E.toInt()
                }
            }
        }

        val rpmRatio = (abs(vehicleSpeed) / m.maxSpeed).coerceIn(0f, 1.2f)
        val gaugeX0 = rw / 2 - 62
        val gaugeW = 124
        val gaugeY = (dashTop + 9).coerceIn(0, rh - 10)
        val filledW = (gaugeW * min(1f, rpmRatio)).toInt()
        for (y in gaugeY until gaugeY + 7) {
            for (dx in 0 until gaugeW) {
                val px = gaugeX0 + dx
                if (px !in 0 until rw) continue
                val segGap = (dx % 8) == 7
                pixels[y * rw + px] = when {
                    segGap -> 0xFF0A0E18.toInt()
                    dx < filledW -> when {
                        nitroTimer > 0f -> 0xFF00E5FF.toInt()
                        dx > gaugeW * 0.78f -> 0xFFFF1744.toInt()
                        dx > gaugeW * 0.50f -> 0xFFFFD600.toInt()
                        else -> 0xFF00FF9C.toInt()
                    }
                    else -> 0xFF232C42.toInt()
                }
            }
        }

        val cx = rw / 2
        val cy = rh - 8 + shakeY
        val steer = moveStrafeInput * 0.55f
        if (m.isBike) {
            val tilt = (steer * 14f).toInt()
            for (dx in -78..78) {
                val py = (cy - 18 + (dx * tilt) / 78).coerceIn(0, rh - 4)
                val px = (cx + dx).coerceIn(0, rw - 1)
                for (oy in -3..3) {
                    val yy = py + oy
                    if (yy in 0 until rh) pixels[yy * rw + px] = if (abs(dx) > 54) accentCol else 0xFF2E384D.toInt()
                }
            }
        } else {
            for (a in 0 until 120) {
                val ang = a * (2f * PI.toFloat() / 120f) + steer
                val rx = (cx + cos(ang) * 44f).toInt()
                val ry = (cy + sin(ang) * 32f).toInt()
                val isTopMarker = abs(normalizeAngle(ang + PI.toFloat() / 2f - steer)) < 0.12f
                val col = if (isTopMarker) accentCol else 0xFF2E384F.toInt()
                for (oy in -3..3) {
                    for (ox in -3..3) {
                        val px = rx + ox
                        val py = ry + oy
                        if (px in 0 until rw && py in 0 until rh) pixels[py * rw + px] = col
                    }
                }
            }
            for (s in -1..1) {
                val spokeAng = steer + s * 1.15f + PI.toFloat() / 2f
                for (r in 6..40) {
                    val px = (cx + cos(spokeAng) * r).toInt()
                    val py = (cy + sin(spokeAng) * r * 0.72f).toInt()
                    if (px in 1 until rw - 1 && py in 1 until rh - 1) {
                        pixels[py * rw + px] = 0xFF475569.toInt()
                        pixels[(py + 1) * rw + px] = 0xFF475569.toInt()
                    }
                }
            }
            for (oy in -9..9) {
                for (ox in -11..11) {
                    val px = cx + ox
                    val py = cy + oy
                    if (px in 0 until rw && py in 0 until rh && ox * ox + oy * oy < 96) {
                        pixels[py * rw + px] = if (abs(oy) < 2 && abs(ox) < 6) accentCol else 0xFF1E2638.toInt()
                    }
                }
            }
        }
    }

    // ==================== HUD SNAPSHOT & PERSISTENCE ====================

    fun buildSnapshot(): HudSnapshot {
        val w = currentWeapon()
        val target = findTargetedEnemy()
        val district = city.districtAt(playerX, playerY)
        val hour = (worldMinutes / 60f).toInt() % 24
        val min = (worldMinutes % 60f).toInt()
        val timeStr = String.format(Locale.US, "%02d:%02d", hour, min)
        val gigDist = hypot(activeGig.targetX - playerX, activeGig.targetY - playerY).roundToInt() * 3
        val chaseCount = aiVehicles.count { it.alive && (it.role == AiCarRole.NCPD_CHASE || it.role == AiCarRole.MAXTAC_CHASE) }
        return HudSnapshot(
            hp = hp,
            maxHp = computedMaxHp(),
            armor = computedArmor(),
            ram = ram,
            maxRam = computedMaxRam(),
            sandyCharge = sandyCharge,
            sandyActive = sandyActive,
            camoActive = camoActive,
            camoCooldown = camoCooldown,
            hasCamo = hasOpticalCamo(),
            hasFaceplate = hasFaceplate(),
            faceplateReady = faceplateCooldown <= 0f,
            dashCooldown = dashCooldown,
            credits = credits,
            streetCred = streetCred,
            scXp = scXp,
            scrapCount = scrapCount,
            medkits = medkits,
            kills = kills,
            carsDestroyed = carsDestroyed,
            weaponName = w.name,
            weaponType = w.type,
            weaponTier = w.upgradeLevel,
            ammoInMag = w.ammoInMag,
            reserveAmmo = w.reserveAmmo,
            reloading = reloadTimer > 0f,
            wantedStars = wantedStars,
            wantedHeat = wantedHeat,
            wantedPhase = wantedPhase,
            chasingPoliceCars = chaseCount,
            inVehicle = inVehicle,
            activeVehicle = activeVehicleModel,
            vehicleHp = vehicleHp,
            vehicleMaxHp = computedVehicleMaxHp(),
            vehicleSpeedKmh = (abs(vehicleSpeed) * 19f).roundToInt(),
            nitroActive = nitroTimer > 0f,
            districtName = district.titleHe,
            districtColor = district.accentColor,
            muted = audio.muted,
            rainEnabled = rainEnabled,
            timeOfDayStr = timeStr,
            isNight = hour < 6 || hour >= 19,
            activeGigTitle = activeGig.title,
            activeGigDesc = activeGig.desc,
            activeGigProgress = if (activeGig.completed) "הושלם ✓" else "${activeGig.progress}/${activeGig.goal}",
            gigDistanceMeters = gigDist,
            nearStation = nearestStation(),
            nearAiCarLabel = nearestAiCarLabel(),
            targetedEnemyName = target?.role?.labelHe,
            targetedEnemyHp = target?.hp ?: 0,
            targetedEnemyMaxHp = target?.maxHp ?: 1,
            toastText = if (toastTimer > 0f) toastText else "",
            toastAccent = toastAccent,
            hpUpgradeLevel = hpUpgradeLevel,
            ramUpgradeLevel = ramUpgradeLevel,
            sandyUpgradeLevel = sandyUpgradeLevel,
            vehicleArmorLevel = vehicleArmorLevel,
            cyberCapacityUsed = cyberCapacityUsed(),
            cyberCapacityMax = cyberCapacityMax,
            playerDead = playerDead,
            revision = snapshotRevision
        )
    }

    fun saveProgress() {
        try {
            val sp = appContext.getSharedPreferences("cybercity_openworld_v3", Context.MODE_PRIVATE)
            val ed = sp.edit()
            ed.putInt("credits", credits)
            ed.putInt("sc", streetCred)
            ed.putInt("scXp", scXp)
            ed.putInt("scrap", scrapCount)
            ed.putInt("medkits", medkits)
            ed.putInt("kills", kills)
            ed.putInt("carsDest", carsDestroyed)
            ed.putInt("hpUpg", hpUpgradeLevel)
            ed.putInt("ramUpg", ramUpgradeLevel)
            ed.putInt("sandyUpg", sandyUpgradeLevel)
            ed.putInt("vehArmUpg", vehicleArmorLevel)
            ed.putInt("capMax", cyberCapacityMax)
            ed.putString("activeVeh", activeVehicleModel.name)
            for (v in VehicleModel.values()) ed.putBoolean("veh_${v.name}", ownedVehicles.contains(v))
            for (w in weapons) {
                ed.putBoolean("w_${w.type.name}", w.owned)
                ed.putInt("wu_${w.type.name}", w.upgradeLevel)
            }
            for (c in cyberware) {
                ed.putBoolean("c_o_${c.id}", c.owned)
                ed.putBoolean("c_e_${c.id}", c.equipped)
            }
            for (g in gangs) ed.putInt("g_${g.id.name}", g.rep)
            ed.apply()
        } catch (_: Throwable) {
        }
    }

    private fun loadProgress() {
        try {
            val sp = appContext.getSharedPreferences("cybercity_openworld_v3", Context.MODE_PRIVATE)
            if (!sp.contains("credits")) return
            credits = sp.getInt("credits", 650)
            streetCred = sp.getInt("sc", 1)
            scXp = sp.getInt("scXp", 0)
            scrapCount = sp.getInt("scrap", 0)
            medkits = sp.getInt("medkits", 3)
            kills = sp.getInt("kills", 0)
            carsDestroyed = sp.getInt("carsDest", 0)
            hpUpgradeLevel = sp.getInt("hpUpg", 0)
            ramUpgradeLevel = sp.getInt("ramUpg", 0)
            sandyUpgradeLevel = sp.getInt("sandyUpg", 0)
            vehicleArmorLevel = sp.getInt("vehArmUpg", 0)
            cyberCapacityMax = sp.getInt("capMax", 50)
            val savedVeh = sp.getString("activeVeh", VehicleModel.QUADRA_VTECH.name)
            activeVehicleModel = VehicleModel.values().firstOrNull { it.name == savedVeh } ?: VehicleModel.QUADRA_VTECH
            for (v in VehicleModel.values()) {
                if (sp.getBoolean("veh_${v.name}", v == VehicleModel.QUADRA_VTECH)) ownedVehicles.add(v)
            }
            for (w in weapons) {
                w.owned = sp.getBoolean("w_${w.type.name}", w.owned)
                w.upgradeLevel = sp.getInt("wu_${w.type.name}", 0)
            }
            for (c in cyberware) {
                c.owned = sp.getBoolean("c_o_${c.id}", c.owned)
                c.equipped = sp.getBoolean("c_e_${c.id}", c.equipped)
            }
            for (g in gangs) g.rep = sp.getInt("g_${g.id.name}", g.rep)
        } catch (_: Throwable) {
        }
    }
}
