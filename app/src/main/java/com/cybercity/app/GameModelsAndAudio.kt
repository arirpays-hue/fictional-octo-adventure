package com.cybercity.app

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

// ==================== DISTRICTS & WORLD MODELS ====================

enum class DistrictId(
    val titleHe: String,
    val gang: GangId,
    val accentColor: Int
) {
    NEON_DOWNTOWN("מרכז הניאון (Corp Plaza)", GangId.NCPD_CORP, 0xFF00E5FF.toInt()),
    WATSON_ALLEYS("רובע הניאון (Watson)", GangId.STREET_PUNKS, 0xFFFF2A85.toInt()),
    CHROME_INDUSTRIAL("אזור התעשייה (Chrome)", GangId.CHROME_BRUISERS, 0xFFFF9800.toInt()),
    NET_HARBOR("נמל הרשת (Net Harbor)", GangId.NET_SYNDICATE, 0xFF00FF9C.toInt())
}

// ==================== WEAPONS (8 WEAPONS + UPGRADE TIERS) ====================

enum class WeaponType {
    UNITY_M10,
    LEXINGTON_SMG,
    SHOTGUN,
    TECH_RIFLE,
    MALORIAN_3516,
    NEKOMATA_SNIPER,
    SMART_LMG,
    MANTIS_BLADES
}

data class WeaponDef(
    val type: WeaponType,
    val name: String,
    val rarityHe: String,
    val baseDamage: Int,
    val fireCooldown: Float,
    val baseMagSize: Int,
    val reloadSec: Float,
    val range: Float,
    val pellets: Int,
    val spread: Float,
    val price: Int,
    val isMelee: Boolean = false,
    var owned: Boolean = false,
    var upgradeLevel: Int = 0, // 0..5
    var ammoInMag: Int = baseMagSize,
    var reserveAmmo: Int = baseMagSize * 5
) {
    val damage: Int
        get() = (baseDamage * (1f + upgradeLevel * 0.22f)).toInt()

    val magSize: Int
        get() = if (isMelee) 999 else baseMagSize + upgradeLevel * max(1, baseMagSize / 5)

    val upgradeCost: Int
        get() = 140 + upgradeLevel * 125
}

// ==================== VEHICLES (5 MODELS + MULTI-ANGLE HD) ====================

enum class VehicleModel(
    val titleHe: String,
    val descHe: String,
    val price: Int,
    val maxSpeed: Float,
    val accel: Float,
    val maxHp: Int,
    val ramPower: Int,
    val bodyR: Int,
    val bodyG: Int,
    val bodyB: Int,
    val accentR: Int,
    val accentG: Int,
    val accentB: Int,
    val isBike: Boolean = false,
    val isPolice: Boolean = false
) {
    QUADRA_VTECH(
        "Quadra Turbo-R V-Tech",
        "מכונית שרירים סייבר • מאוזנת ומהירה",
        0, 12.2f, 16.0f, 220, 68,
        38, 42, 58, 0, 238, 255
    ),
    RAYFIELD_CALIBURN(
        "Rayfield Caliburn",
        "הייפר-קאר לבן-זהב • מהירות שיא בכבישים",
        480, 15.2f, 20.0f, 200, 75,
        232, 236, 244, 255, 205, 45
    ),
    NCPD_INTERCEPTOR(
        "ניידת NCPD Interceptor",
        "ניידת משטרה משוריינת • צ'קלקה וניגוח כפול",
        380, 13.4f, 17.5f, 300, 110,
        24, 34, 56, 45, 155, 255,
        isPolice = true
    ),
    MAXTAC_ARMORED(
        "משוריין MaxTac Heavy",
        "רכב סייבר-עלית כבד • שריון עצום וכוח פריצה",
        650, 12.6f, 15.0f, 440, 145,
        18, 26, 38, 0, 255, 185,
        isPolice = true
    ),
    YAIBA_KUSANAGI(
        "אופנוע Yaiba Kusanagi",
        "אופנוע ניאון אדום • תאוצה מטורפת ופניות חדות",
        320, 15.6f, 22.5f, 165, 52,
        218, 28, 52, 0, 245, 255,
        isBike = true
    )
}

enum class VehicleView { FRONT, SIDE, REAR }

enum class AiCarRole { TRAFFIC, NCPD_CHASE, MAXTAC_CHASE, GANG_CONVOY }

data class AiVehicle(
    val id: Int,
    var x: Float,
    var y: Float,
    var angle: Float,
    var speed: Float,
    val model: VehicleModel,
    val role: AiCarRole,
    var hp: Int,
    val maxHp: Int,
    var targetAngle: Float = angle,
    var turnCooldown: Float = 0f,
    var shootCooldown: Float = 1.6f,
    var ramCooldown: Float = 0f,
    var hitFlash: Float = 0f,
    var hackStunTimer: Float = 0f,
    var alive: Boolean = true,
    var wreckTimer: Float = 0f
)

// ==================== CYBERWARE (11 SLOTS) ====================

enum class CyberwareSlot(val labelHe: String) {
    FRONTAL_CORTEX("קורטקס קדמי"),
    OPERATING_SYSTEM("מערכת הפעלה"),
    ARMS("זרועות"),
    SKELETON("שלד"),
    NERVOUS_SYSTEM("מערכת עצבים"),
    INTEGUMENTARY("עור תת-עורי"),
    CIRCULATORY("מערכת דם"),
    LEGS("רגליים"),
    HANDS("ידיים"),
    EYES("עיניים"),
    FACEPLATE("לוח פנים")
}

data class CyberwareDef(
    val id: String,
    val name: String,
    val slot: CyberwareSlot,
    val tier: Int,
    val capacityCost: Int,
    val price: Int,
    val scRequired: Int,
    val desc: String,
    val bonusHp: Int = 0,
    val bonusRam: Int = 0,
    val bonusArmor: Int = 0,
    val sandyCdMult: Float = 1f,
    val speedBonus: Float = 0f,
    val critBonus: Float = 0f,
    val unlocksCamo: Boolean = false,
    val unlocksFaceplate: Boolean = false,
    val autoHeal: Boolean = false,
    var owned: Boolean = false,
    var equipped: Boolean = false
)

// ==================== GANGS, WANTED, GIGS, ENTITIES ====================

enum class GangId(val labelHe: String, val styleHe: String, val colorInt: Int) {
    STREET_PUNKS("כנופיית הניאון", "מהירים • אקדחים ורחוב", 0xFFFF2A85.toInt()),
    CHROME_BRUISERS("מכתשי הכרום", "כוח ושריון • קפא\"פ ושוטגאן", 0xFFFF9800.toInt()),
    NET_SYNDICATE("סינדיקט הרשת", "האקרים • נשקי טק ופלזמה", 0xFF00E5FF.toInt()),
    NCPD_CORP("NCPD / MaxTac", "כוחות אכיפה ותאגיד", 0xFF448AFF.toInt())
}

data class GangState(
    val id: GangId,
    var rep: Int
) {
    val relationHe: String
        get() = when {
            rep <= -40 -> "עוין (HOSTILE)"
            rep < -10 -> "מתוח (UNFRIENDLY)"
            rep < 25 -> "ניטרלי (NEUTRAL)"
            rep < 60 -> "ידידותי (FRIENDLY)"
            else -> "בן ברית (ALLIED)"
        }

    val discountPercent: Int
        get() = when {
            rep >= 60 -> 20
            rep >= 25 -> 10
            else -> 0
        }
}

enum class WantedPhase(val labelHe: String) {
    CLEAN("נקי"),
    COMBAT_PURSUIT("מרדף פעיל"),
    SEARCHING("בחיפוש"),
    COOLDOWN_CLEAR("נרגע")
}

enum class GigType { KILL_BOSS, HACK_TERMINAL, CLEAR_SQUAD, CAR_CHASE_CONVOY, CYBERPSYCHO_HUNT }

data class GigState(
    val id: Int,
    val title: String,
    val desc: String,
    val type: GigType,
    var targetX: Float,
    var targetY: Float,
    val rewardCredits: Int,
    val rewardSc: Int,
    var progress: Int = 0,
    val goal: Int = 1,
    var completed: Boolean = false
)

enum class EnemyRole(val labelHe: String) {
    RANGED_PUNK("יורה כנופיה"),
    MELEE_RUSHER("תוקף קפא\"פ"),
    GANG_BOSS("מנהיג כנופיה"),
    CYBERPSYCHO("סייבר-פסיכו"),
    NCPD_OFFICER("שוטר NCPD"),
    MAXTAC_ELITE("יחידת MaxTac"),
    CIVILIAN("אזרח")
}

data class Entity(
    val id: Int,
    var x: Float,
    var y: Float,
    var vx: Float = 0f,
    var vy: Float = 0f,
    val role: EnemyRole,
    val gang: GangId,
    var hp: Int,
    val maxHp: Int,
    val speed: Float,
    val attackDamage: Int,
    val attackRange: Float,
    var fireCooldown: Float = 1.4f,
    var ramCooldown: Float = 0f,
    var animTime: Float = 0f,
    var hitFlash: Float = 0f,
    var attackFlash: Float = 0f,
    var strafeDir: Float = 1f,
    var strafeTimer: Float = 1.5f,
    var burnTimer: Float = 0f,
    var stunTimer: Float = 0f,
    var blindTimer: Float = 0f,
    var alive: Boolean = true,
    var deathTimer: Float = 0f,
    val isGigTarget: Boolean = false
)

enum class PickupType { CREDITS, AMMO, MEDKIT, SCRAP }

data class Pickup(
    val id: Int,
    val x: Float,
    val y: Float,
    val type: PickupType,
    val amount: Int,
    var phase: Float = 0f
)

data class Spark3D(
    var x: Float,
    var y: Float,
    var z: Float,
    var vx: Float,
    var vy: Float,
    var vz: Float,
    val color: Int,
    var life: Float,
    val maxLife: Float
)

enum class StationType(val labelHe: String) {
    RIPPERDOC("מרפאת Ripperdoc"),
    SHOP("שוק שחור / נשקים"),
    GARAGE("מוסך ורכבים"),
    TERMINAL("טרמינל אבטחה (RAM)"),
    VEHICLE("רכב סייבר")
}

data class Station(
    val type: StationType,
    var x: Float,
    var y: Float,
    val district: DistrictId,
    var facingAngle: Float = 0f,
    var cooldown: Float = 0f
)

enum class QuickhackType(val labelHe: String, val ramCost: Int, val descHe: String) {
    SHORT_CIRCUIT("קצר חשמלי", 3, "נזק חשמלי כבד + הלם ל-2.5 שנ'"),
    OVERHEAT("התחממות יתר", 2, "שריפה מתמשכת לאויב"),
    REBOOT_OPTICS("אתחול אופטיקה", 2, "מעוור אויב ל-4.5 שנ'"),
    VEHICLE_BRAKE("נעילת בלמים (רכבים)", 3, "משבית ומזיק לניידת/רכב אויב רודף!"),
    TERMINAL_BREACH("פריצת טרמינל", 3, "פורץ טרמינל קרוב לקבלת €$ ו-SC")
}

data class HudSnapshot(
    val hp: Int = 100,
    val maxHp: Int = 100,
    val armor: Int = 10,
    val ram: Float = 8f,
    val maxRam: Float = 8f,
    val sandyCharge: Float = 1f,
    val sandyActive: Boolean = false,
    val camoActive: Boolean = false,
    val camoCooldown: Float = 0f,
    val hasCamo: Boolean = false,
    val hasFaceplate: Boolean = false,
    val faceplateReady: Boolean = true,
    val dashCooldown: Float = 0f,
    val credits: Int = 650,
    val streetCred: Int = 1,
    val scXp: Int = 0,
    val scrapCount: Int = 0,
    val medkits: Int = 3,
    val kills: Int = 0,
    val carsDestroyed: Int = 0,
    val weaponName: String = "Unity M-10",
    val weaponType: WeaponType = WeaponType.UNITY_M10,
    val weaponTier: Int = 0,
    val ammoInMag: Int = 12,
    val reserveAmmo: Int = 72,
    val reloading: Boolean = false,
    val wantedStars: Int = 0,
    val wantedHeat: Float = 0f,
    val wantedPhase: WantedPhase = WantedPhase.CLEAN,
    val chasingPoliceCars: Int = 0,
    val inVehicle: Boolean = false,
    val activeVehicle: VehicleModel = VehicleModel.QUADRA_VTECH,
    val vehicleHp: Int = 220,
    val vehicleMaxHp: Int = 220,
    val vehicleSpeedKmh: Int = 0,
    val nitroActive: Boolean = false,
    val districtName: String = "מרכז הניאון (Corp Plaza)",
    val districtColor: Int = 0xFF00E5FF.toInt(),
    val muted: Boolean = false,
    val rainEnabled: Boolean = true,
    val timeOfDayStr: String = "22:30",
    val isNight: Boolean = true,
    val activeGigTitle: String = "",
    val activeGigDesc: String = "",
    val activeGigProgress: String = "",
    val gigDistanceMeters: Int = 0,
    val nearStation: StationType? = null,
    val nearAiCarLabel: String? = null,
    val targetedEnemyName: String? = null,
    val targetedEnemyHp: Int = 0,
    val targetedEnemyMaxHp: Int = 1,
    val toastText: String = "",
    val toastAccent: Int = 0xFF00E5FF.toInt(),
    val hpUpgradeLevel: Int = 0,
    val ramUpgradeLevel: Int = 0,
    val sandyUpgradeLevel: Int = 0,
    val vehicleArmorLevel: Int = 0,
    val cyberCapacityUsed: Int = 0,
    val cyberCapacityMax: Int = 50,
    val playerDead: Boolean = false,
    val revision: Int = 0
)

// ==================== PROCEDURAL AUDIO SYNTH (SYNTHWAVE + POLICE SIRENS + EXPLOSIONS) ====================

enum class SfxType {
    PISTOL, SMG, SHOTGUN, TECH_RIFLE, CANNON, SNIPER, LMG, MELEE, RELOAD,
    SANDEVISTAN_ON, SANDEVISTAN_OFF, DASH, HIT, KILL,
    PICKUP, HACK, INSTALL, HURT, CAR_REV, NITRO, CRASH, EXPLOSION
}

class CyberAudioEngine {
    private data class Voice(
        val type: SfxType,
        var ageSec: Float = 0f,
        val durationSec: Float
    )

    @Volatile var muted: Boolean = false
    @Volatile var sandevistanActive: Boolean = false
    @Volatile var policeChaseActive: Boolean = false
    @Volatile var engineSpeedNorm: Float = 0f
    @Volatile private var running: Boolean = false

    private val queue = ConcurrentLinkedQueue<SfxType>()
    private var thread: Thread? = null

    fun play(type: SfxType) {
        if (!muted) queue.offer(type)
    }

    fun start() {
        if (running) return
        running = true
        thread = Thread({ runLoop() }, "CyberSynthAudio").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        running = false
        try {
            thread?.join(250)
        } catch (_: Throwable) {
        }
        thread = null
    }

    private fun runLoop() {
        var track: AudioTrack? = null
        try {
            val sampleRate = 44100
            val rawMinBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (rawMinBuf <= 0) return
            val bufBytes = (rawMinBuf * 2).coerceAtLeast(4096)

            val built = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            if (built.state != AudioTrack.STATE_INITIALIZED) {
                built.release()
                return
            }
            track = built
            built.play()

            val chunkSize = 1024
            val pcm = ShortArray(chunkSize)
            val voices = ArrayList<Voice>(18)
            val dt = 1f / sampleRate

            val bassNotes = floatArrayOf(
                55f, 55f, 55f, 65.4f, 55f, 55f, 49f, 55f,
                43.65f, 43.65f, 43.65f, 49f, 49f, 49f, 65.4f, 61.7f
            )
            val arpNotes = floatArrayOf(
                220f, 261.6f, 329.6f, 440f, 329.6f, 261.6f, 220f, 196f,
                174.6f, 220f, 261.6f, 349.2f, 293.7f, 246.9f, 196f, 246.9f
            )

            var musicBeatPos = 0.0
            var bassPhase = 0.0
            var arpPhase = 0.0
            var sirenPhase = 0.0
            var sirenLfo = 0.0
            var engPhase = 0.0
            var lpState = 0f
            var rng = 0x1337BEEF

            while (running) {
                while (true) {
                    val next = queue.poll() ?: break
                    val dur = when (next) {
                        SfxType.PISTOL -> 0.16f
                        SfxType.SMG -> 0.10f
                        SfxType.SHOTGUN -> 0.30f
                        SfxType.TECH_RIFLE -> 0.18f
                        SfxType.CANNON -> 0.34f
                        SfxType.SNIPER -> 0.38f
                        SfxType.LMG -> 0.11f
                        SfxType.MELEE -> 0.14f
                        SfxType.RELOAD -> 0.36f
                        SfxType.SANDEVISTAN_ON -> 0.55f
                        SfxType.SANDEVISTAN_OFF -> 0.35f
                        SfxType.DASH -> 0.22f
                        SfxType.HIT -> 0.09f
                        SfxType.KILL -> 0.24f
                        SfxType.PICKUP -> 0.16f
                        SfxType.HACK -> 0.34f
                        SfxType.INSTALL -> 0.42f
                        SfxType.HURT -> 0.20f
                        SfxType.CAR_REV -> 0.32f
                        SfxType.NITRO -> 0.42f
                        SfxType.CRASH -> 0.28f
                        SfxType.EXPLOSION -> 0.65f
                    }
                    if (voices.size < 16) voices.add(Voice(next, 0f, dur))
                }

                if (muted) {
                    pcm.fill(0.toShort())
                    voices.clear()
                    try {
                        built.write(pcm, 0, chunkSize)
                    } catch (_: Throwable) {
                        break
                    }
                    continue
                }

                val sandy = sandevistanActive
                val chase = policeChaseActive
                val engSpd = engineSpeedNorm.coerceIn(0f, 1.3f)
                val tempoScale = if (sandy) 0.40 else if (chase) 1.18 else 1.0
                val stepsPerSec = 7.2 * tempoScale
                val lpAlpha = if (sandy) 0.08f else 0.74f

                for (i in 0 until chunkSize) {
                    rng = rng xor (rng shl 13)
                    rng = rng xor (rng ushr 17)
                    rng = rng xor (rng shl 5)
                    val noise = ((rng and 0xFFFF) / 32768f) - 1f

                    // Synthwave soundtrack
                    musicBeatPos += stepsPerSec * dt
                    val step = musicBeatPos.toInt() and 15
                    val frac = (musicBeatPos - floor(musicBeatPos)).toFloat()

                    val bassFreq = bassNotes[step] * (if (sandy) 0.78f else 1f)
                    bassPhase = (bassPhase + bassFreq * dt) % 1.0
                    val sawBass = (bassPhase.toFloat() * 2f - 1f) * (1f - frac * 0.45f)

                    val arpFreq = arpNotes[step] * (if (sandy) 0.75f else 1f)
                    arpPhase = (arpPhase + arpFreq * dt) % 1.0
                    val sqArp = (if (arpPhase < 0.35) 1f else -1f) * max(0f, 1f - frac * 2.4f)

                    val kickEnv = if ((step and 3) == 0 && frac < 0.35f) (1f - frac / 0.35f) else 0f
                    val kick = if (kickEnv > 0f) sin(2.0 * PI * (48.0 + 110.0 * kickEnv) * frac).toFloat() * kickEnv else 0f
                    val snareEnv = if ((step == 4 || step == 12) && frac < 0.25f) (1f - frac / 0.25f) else 0f
                    val snare = if (snareEnv > 0f) noise * snareEnv * 0.42f else 0f

                    var musicSample = sawBass * 0.13f + sqArp * 0.05f + kick * 0.20f + snare * 0.13f

                    // Live Cyberpunk Vehicle Engine Purr when driving
                    if (engSpd > 0.02f) {
                        val eFreq = (48.0 + engSpd * 115.0) * (if (sandy) 0.65 else 1.0)
                        engPhase = (engPhase + eFreq * dt) % 1.0
                        val sawEng = (engPhase.toFloat() * 2f - 1f) * 0.075f * min(1f, engSpd + 0.3f)
                        musicSample += sawEng
                    }

                    // Live Wailing NCPD Police Siren during car chases!
                    if (chase) {
                        sirenLfo = (sirenLfo + 1.65 * dt) % 1.0
                        val sSweep = if (sirenLfo < 0.5) sirenLfo * 2.0 else (1.0 - sirenLfo) * 2.0
                        val sFreq = (580.0 + sSweep * 440.0) * (if (sandy) 0.6 else 1.0)
                        sirenPhase = (sirenPhase + sFreq * dt) % 1.0
                        musicSample += sin(2.0 * PI * sirenPhase).toFloat() * 0.085f
                    }

                    lpState += lpAlpha * (musicSample - lpState)
                    var sample = lpState

                    // Mix one-shot SFX
                    var idx = voices.size - 1
                    while (idx >= 0) {
                        val v = voices[idx]
                        val t = v.ageSec
                        val u = (t / v.durationSec).coerceIn(0f, 1f)
                        val env = 1f - u
                        val sfx = when (v.type) {
                            SfxType.PISTOL -> sin(2.0 * PI * (180.0 * env + 55.0) * t).toFloat() * env * 0.65f + noise * env * env * 0.72f
                            SfxType.SMG -> sin(2.0 * PI * (240.0 * env + 80.0) * t).toFloat() * env * 0.48f + noise * env * env * 0.55f
                            SfxType.SHOTGUN -> sin(2.0 * PI * (110.0 * env + 36.0) * t).toFloat() * env * 0.85f + noise * env * 0.9f
                            SfxType.TECH_RIFLE -> sin(2.0 * PI * (940.0 * env + 180.0) * t).toFloat() * env * 0.55f + noise * env * env * 0.35f
                            SfxType.CANNON -> sin(2.0 * PI * (150.0 * env + 42.0) * t).toFloat() * env * 0.92f + noise * env * 0.88f
                            SfxType.SNIPER -> sin(2.0 * PI * (1350.0 * env + 120.0) * t).toFloat() * env * 0.78f + noise * env * 0.65f
                            SfxType.LMG -> sin(2.0 * PI * (190.0 * env + 65.0) * t).toFloat() * env * 0.55f + noise * env * 0.60f
                            SfxType.MELEE -> noise * sin(PI * u).toFloat() * 0.6f + sin(2.0 * PI * (680.0 + 240.0 * u) * t).toFloat() * env * 0.28f
                            SfxType.RELOAD -> {
                                val c1 = if (u in 0.05f..0.18f) noise * 0.5f + sin(2.0 * PI * 900.0 * t).toFloat() * 0.3f else 0f
                                val c2 = if (u in 0.60f..0.82f) noise * 0.55f + sin(2.0 * PI * 1350.0 * t).toFloat() * 0.35f else 0f
                                c1 + c2
                            }
                            SfxType.SANDEVISTAN_ON -> {
                                val f = 460.0 * (1.0 - u * 0.84)
                                sin(2.0 * PI * f * t).toFloat() * env * 0.7f + sin(2.0 * PI * f * 0.5 * t).toFloat() * env * 0.4f
                            }
                            SfxType.SANDEVISTAN_OFF -> sin(2.0 * PI * (90.0 + 380.0 * u) * t).toFloat() * env * 0.5f
                            SfxType.DASH -> noise * sin(PI * u).toFloat() * 0.65f + sin(2.0 * PI * (160.0 - 95.0 * u) * t).toFloat() * env * 0.35f
                            SfxType.HIT -> sin(2.0 * PI * (520.0 - 220.0 * u) * t).toFloat() * env * 0.55f
                            SfxType.KILL -> sin(2.0 * PI * (if (u < 0.5f) 440.0 else 660.0) * t).toFloat() * env * 0.5f
                            SfxType.PICKUP -> sin(2.0 * PI * (520.0 + 480.0 * u) * t).toFloat() * env * 0.45f
                            SfxType.HACK -> {
                                val sf = when ((u * 5f).toInt()) {
                                    0 -> 580.0; 1 -> 820.0; 2 -> 640.0; 3 -> 980.0; else -> 1240.0
                                }
                                (if (sin(2.0 * PI * sf * t) >= 0) 1f else -1f) * env * 0.35f
                            }
                            SfxType.INSTALL -> sin(2.0 * PI * (220.0 + 660.0 * u) * t).toFloat() * sin(PI * u).toFloat() * 0.55f
                            SfxType.HURT -> sin(2.0 * PI * (140.0 - 70.0 * u) * t).toFloat() * env * 0.7f + noise * env * 0.3f
                            SfxType.CAR_REV -> ((t * (68.0 + 145.0 * sin(PI * u)) % 1.0).toFloat() * 2f - 1f) * env * 0.50f
                            SfxType.NITRO -> noise * sin(PI * u).toFloat() * 0.6f + sin(2.0 * PI * (180.0 + 520.0 * u) * t).toFloat() * env * 0.42f
                            SfxType.CRASH -> noise * env * 0.85f + sin(2.0 * PI * (95.0 * env + 28.0) * t).toFloat() * env * 0.8f
                            SfxType.EXPLOSION -> noise * (env * 0.95f) + sin(2.0 * PI * (72.0 * env + 20.0) * t).toFloat() * env * 0.95f
                        }
                        sample += sfx
                        v.ageSec += dt
                        if (v.ageSec >= v.durationSec) voices.removeAt(idx)
                        idx--
                    }

                    val clipped = (sample.coerceIn(-0.98f, 0.98f) * 32000f).toInt()
                    pcm[i] = clipped.toShort()
                }

                try {
                    built.write(pcm, 0, chunkSize)
                } catch (_: Throwable) {
                    break
                }
            }
        } catch (_: Throwable) {
        } finally {
            try {
                track?.stop()
            } catch (_: Throwable) {
            }
            try {
                track?.release()
            } catch (_: Throwable) {
            }
        }
    }
}

private fun min(a: Float, b: Float): Float = if (a < b) a else b
