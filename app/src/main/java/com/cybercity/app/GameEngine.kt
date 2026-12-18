package com.cybercity.app

import android.content.Context
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.ConcurrentLinkedQueue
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

// ==================== DATA MODELS ====================

enum class WeaponType { UNITY_M10, SHOTGUN, TECH_RIFLE, MANTIS_BLADES }

data class WeaponDef(
    val type: WeaponType,
    val name: String,
    val damage: Int,
    val fireCooldown: Float,
    val magSize: Int,
    val reloadSec: Float,
    val range: Float,
    val pellets: Int,
    val spread: Float,
    val price: Int,
    val isMelee: Boolean = false,
    var owned: Boolean = false,
    var ammoInMag: Int = magSize,
    var reserveAmmo: Int = magSize * 4
)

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

enum class GigType { KILL_BOSS, HACK_TERMINAL, CLEAR_SQUAD }

data class GigState(
    val id: Int,
    val title: String,
    val desc: String,
    val type: GigType,
    val targetX: Float,
    val targetY: Float,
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
    var fireCooldown: Float = 0.8f,
    var animTime: Float = 0f,
    var hitFlash: Float = 0f,
    var attackFlash: Float = 0f,
    var strafeDir: Float = 1f,
    var strafeTimer: Float = 1.5f,
    var burnTimer: Float = 0f,
    var stunTimer: Float = 0f,
    var blindTimer: Float = 0f,
    var alive: Boolean = true,
    var deathTimer: Float = 0f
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
    SHOP("שוק שחור / חנות"),
    TERMINAL("טרמינל אבטחה (RAM)"),
    VEHICLE("רכב סייבר Quadra")
}

data class Station(
    val type: StationType,
    var x: Float,
    var y: Float,
    var cooldown: Float = 0f
)

enum class QuickhackType(val labelHe: String, val ramCost: Int, val descHe: String) {
    SHORT_CIRCUIT("קצר חשמלי", 3, "נזק חשמלי + הלם ל-2.5 שנ'"),
    OVERHEAT("התחממות יתר", 2, "שריפה מתמשכת לאויב"),
    REBOOT_OPTICS("אתחול אופטיקה", 2, "מעוור אויב ל-4.5 שנ'"),
    TERMINAL_BREACH("פריצת טרמינל", 3, "פורץ טרמינל לקבלת €$ ו-SC")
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
    val credits: Int = 500,
    val streetCred: Int = 1,
    val scXp: Int = 0,
    val scrapCount: Int = 0,
    val medkits: Int = 2,
    val kills: Int = 0,
    val weaponName: String = "Unity M-10",
    val weaponType: WeaponType = WeaponType.UNITY_M10,
    val ammoInMag: Int = 12,
    val reserveAmmo: Int = 48,
    val reloading: Boolean = false,
    val wantedStars: Int = 0,
    val wantedHeat: Float = 0f,
    val wantedPhase: WantedPhase = WantedPhase.CLEAN,
    val inVehicle: Boolean = false,
    val vehicleSpeedKmh: Int = 0,
    val muted: Boolean = false,
    val rainEnabled: Boolean = true,
    val timeOfDayStr: String = "22:30",
    val isNight: Boolean = true,
    val activeGigTitle: String = "",
    val activeGigDesc: String = "",
    val activeGigProgress: String = "",
    val nearStation: StationType? = null,
    val targetedEnemyName: String? = null,
    val targetedEnemyHp: Int = 0,
    val targetedEnemyMaxHp: Int = 1,
    val toastText: String = "",
    val toastAccent: Int = 0xFF00E5FF.toInt(),
    val hpUpgradeLevel: Int = 0,
    val ramUpgradeLevel: Int = 0,
    val sandyUpgradeLevel: Int = 0,
    val cyberCapacityUsed: Int = 0,
    val cyberCapacityMax: Int = 45,
    val playerDead: Boolean = false,
    val revision: Int = 0
)

// ==================== PROCEDURAL AUDIO SYNTH (NO EXTERNAL FILES) ====================

enum class SfxType {
    PISTOL, SHOTGUN, TECH_RIFLE, MELEE, RELOAD,
    SANDEVISTAN_ON, SANDEVISTAN_OFF, DASH, HIT, KILL,
    PICKUP, HACK, INSTALL, HURT, CAR_REV
}

class CyberAudioEngine {
    private data class Voice(
        val type: SfxType,
        var ageSec: Float = 0f,
        val durationSec: Float
    )

    @Volatile var muted: Boolean = false
    @Volatile var sandevistanActive: Boolean = false
    @Volatile var timeScale: Float = 1f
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
        val voices = ArrayList<Voice>(16)
        val dt = 1f / sampleRate

        // Synthwave minor-key 16-step sequence (Hz)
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
        var lpState = 0f
        var rng = 0x1337BEEF

        while (running) {
            while (true) {
                val next = queue.poll() ?: break
                val dur = when (next) {
                    SfxType.PISTOL -> 0.16f
                    SfxType.SHOTGUN -> 0.30f
                    SfxType.TECH_RIFLE -> 0.18f
                    SfxType.MELEE -> 0.15f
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
                    SfxType.CAR_REV -> 0.28f
                }
                if (voices.size < 14) voices.add(Voice(next, 0f, dur))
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
            val tempoScale = if (sandy) 0.40 else 1.0
            val stepsPerSec = 7.2 * tempoScale
            val lpAlpha = if (sandy) 0.09f else 0.72f

            for (i in 0 until chunkSize) {
                // Fast deterministic noise
                rng = rng xor (rng shl 13)
                rng = rng xor (rng ushr 17)
                rng = rng xor (rng shl 5)
                val noise = ((rng and 0xFFFF) / 32768f) - 1f

                // Synthwave loop
                musicBeatPos += stepsPerSec * dt
                val step = musicBeatPos.toInt() and 15
                val frac = (musicBeatPos - floor(musicBeatPos)).toFloat()

                val bassFreq = bassNotes[step] * (if (sandy) 0.78f else 1f)
                bassPhase = (bassPhase + bassFreq * dt) % 1.0
                val sawBass = (bassPhase.toFloat() * 2f - 1f) * (1f - frac * 0.45f)

                val arpFreq = arpNotes[step] * (if (sandy) 0.75f else 1f)
                arpPhase = (arpPhase + arpFreq * dt) % 1.0
                val sqArp = (if (arpPhase < 0.35) 1f else -1f) * max(0f, 1f - frac * 2.4f)

                // Kick on 0, 4, 8, 12; Snare on 4, 12
                val kickEnv = if ((step and 3) == 0 && frac < 0.35f) (1f - frac / 0.35f) else 0f
                val kick = if (kickEnv > 0f) sin(2.0 * PI * (48.0 + 110.0 * kickEnv) * frac).toFloat() * kickEnv else 0f
                val snareEnv = if ((step == 4 || step == 12) && frac < 0.25f) (1f - frac / 0.25f) else 0f
                val snare = if (snareEnv > 0f) noise * snareEnv * 0.45f else 0f

                var musicSample = sawBass * 0.14f + sqArp * 0.055f + kick * 0.22f + snare * 0.14f
                lpState += lpAlpha * (musicSample - lpState)
                var sample = lpState

                // Mix active SFX
                var idx = voices.size - 1
                while (idx >= 0) {
                    val v = voices[idx]
                    val t = v.ageSec
                    val u = (t / v.durationSec).coerceIn(0f, 1f)
                    val env = 1f - u
                    val sfx = when (v.type) {
                        SfxType.PISTOL -> {
                            val punch = sin(2.0 * PI * (180.0 * env + 55.0) * t).toFloat() * env * 0.65f
                            val crack = noise * (env * env) * 0.75f
                            punch + crack
                        }
                        SfxType.SHOTGUN -> {
                            val boom = sin(2.0 * PI * (110.0 * env + 36.0) * t).toFloat() * env * 0.85f
                            val blast = noise * env * 0.9f
                            boom + blast
                        }
                        SfxType.TECH_RIFLE -> {
                            val zap = sin(2.0 * PI * (920.0 * env + 180.0) * t).toFloat() * env * 0.55f
                            zap + noise * (env * env) * 0.35f
                        }
                        SfxType.MELEE -> {
                            val swish = noise * sin(PI * u).toFloat() * 0.6f
                            val ring = sin(2.0 * PI * (680.0 + 240.0 * u) * t).toFloat() * env * 0.28f
                            swish + ring
                        }
                        SfxType.RELOAD -> {
                            val click1 = if (u in 0.05f..0.18f) noise * 0.5f + sin(2.0 * PI * 900.0 * t).toFloat() * 0.3f else 0f
                            val click2 = if (u in 0.60f..0.82f) noise * 0.55f + sin(2.0 * PI * 1350.0 * t).toFloat() * 0.35f else 0f
                            click1 + click2
                        }
                        SfxType.SANDEVISTAN_ON -> {
                            val sweepFreq = 460.0 * (1.0 - u * 0.84)
                            sin(2.0 * PI * sweepFreq * t).toFloat() * env * 0.7f +
                                sin(2.0 * PI * (sweepFreq * 0.5) * t).toFloat() * env * 0.4f
                        }
                        SfxType.SANDEVISTAN_OFF -> {
                            val sweepFreq = 90.0 + 380.0 * u
                            sin(2.0 * PI * sweepFreq * t).toFloat() * env * 0.5f
                        }
                        SfxType.DASH -> {
                            val whoosh = noise * sin(PI * u).toFloat() * 0.65f
                            val sub = sin(2.0 * PI * (160.0 - 95.0 * u) * t).toFloat() * env * 0.35f
                            whoosh + sub
                        }
                        SfxType.HIT -> {
                            sin(2.0 * PI * (520.0 - 220.0 * u) * t).toFloat() * env * 0.55f
                        }
                        SfxType.KILL -> {
                            val f = if (u < 0.5f) 440.0 else 660.0
                            sin(2.0 * PI * f * t).toFloat() * env * 0.5f
                        }
                        SfxType.PICKUP -> {
                            val f = 520.0 + 480.0 * u
                            sin(2.0 * PI * f * t).toFloat() * env * 0.45f
                        }
                        SfxType.HACK -> {
                            val stepF = when ((u * 5f).toInt()) {
                                0 -> 580.0
                                1 -> 820.0
                                2 -> 640.0
                                3 -> 980.0
                                else -> 1240.0
                            }
                            (if (sin(2.0 * PI * stepF * t) >= 0) 1f else -1f) * env * 0.35f
                        }
                        SfxType.INSTALL -> {
                            val f = 220.0 + 660.0 * u
                            sin(2.0 * PI * f * t).toFloat() * sin(PI * u).toFloat() * 0.55f
                        }
                        SfxType.HURT -> {
                            sin(2.0 * PI * (140.0 - 70.0 * u) * t).toFloat() * env * 0.7f + noise * env * 0.3f
                        }
                        SfxType.CAR_REV -> {
                            val f = 65.0 + 135.0 * sin(PI * u)
                            ((t * f % 1.0).toFloat() * 2f - 1f) * env * 0.45f
                        }
                    }
                    sample += sfx
                    v.ageSec += dt
                    if (v.ageSec >= v.durationSec) {
                        voices.removeAt(idx)
                    }
                    idx--
                }

                // Soft clip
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
            // Audio failure must never crash the game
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

// ==================== PROCEDURAL DOOM PIXEL-ART GENERATOR ====================

class ProceduralArt {
    val texSize = 64
    val wallTextures = Array(6) { IntArray(texSize * texSize) }
    val floorTex = IntArray(texSize * texSize)
    val ceilTex = IntArray(texSize * texSize)

    // Sprites: 32x32 ARGB
    val spSize = 32
    val enemySprites = HashMap<Pair<EnemyRole, Int>, IntArray>() // frame 0:walkA, 1:walkB, 2:attack, 3:dead
    val pickupSprites = HashMap<PickupType, IntArray>()
    val stationSprites = HashMap<StationType, IntArray>()

    // First-person weapon sprites: 64x64 ARGB
    val wpSize = 64
    val weaponSprites = HashMap<WeaponType, IntArray>()
    val muzzleFlashSprite = IntArray(32 * 32)

    init {
        buildWallTextures()
        buildFloorAndCeiling()
        buildEnemySprites()
        buildPickupSprites()
        buildStationSprites()
        buildWeaponSprites()
    }

    private fun hash(x: Int, y: Int, seed: Int): Int {
        var h = x * 374761393 + y * 668265263 + seed * 1442695041
        h = (h xor (h ushr 13)) * 1274126177
        return h xor (h ushr 16)
    }

    private fun rgb(r: Int, g: Int, b: Int, a: Int = 255): Int {
        return (a.coerceIn(0, 255) shl 24) or
            (r.coerceIn(0, 255) shl 16) or
            (g.coerceIn(0, 255) shl 8) or
            b.coerceIn(0, 255)
    }

    private fun setPx(buf: IntArray, size: Int, x: Int, y: Int, col: Int) {
        if (x in 0 until size && y in 0 until size) buf[y * size + x] = col
    }

    private fun fillRect(buf: IntArray, size: Int, x0: Int, y0: Int, w: Int, h: Int, col: Int) {
        for (y in y0 until y0 + h) {
            for (x in x0 until x0 + w) setPx(buf, size, x, y, col)
        }
    }

    private fun buildWallTextures() {
        // 1: Neon Windows Building
        val w1 = wallTextures[1]
        for (y in 0 until 64) {
            for (x in 0 until 64) {
                val n = (hash(x, y, 1) and 15) - 8
                var c = rgb(24 + n, 26 + n, 38 + n)
                if (y % 16 == 0 || x % 16 == 0) c = rgb(14, 15, 22)
                val wx = x % 16
                val wy = y % 16
                if (wx in 3..12 && wy in 3..11) {
                    val cell = (x / 16) * 7 + (y / 16) * 13
                    c = when (cell % 5) {
                        0 -> rgb(0, 225, 255) // cyan neon window
                        1 -> rgb(255, 45, 145) // magenta neon window
                        2 -> rgb(255, 200, 60) // warm lit window
                        else -> rgb(16, 24, 38) // dark glass
                    }
                    if (wy == 3 || wx == 3) c = rgb(40, 50, 70)
                }
                if (y in 58..63) {
                    c = if ((x + y) % 8 < 4) rgb(40, 44, 54) else rgb(26, 28, 36)
                }
                w1[y * 64 + x] = c
            }
        }

        // 2: Cracked Cyberpunk Concrete + Hazard Stripe
        val w2 = wallTextures[2]
        for (y in 0 until 64) {
            for (x in 0 until 64) {
                val n = (hash(x, y, 2) and 23) - 11
                var c = rgb(62 + n, 65 + n, 72 + n)
                if (y == 0 || y == 32 || x == 0 || x == 32) c = rgb(36, 38, 44)
                // Cracks
                if (abs((x - 20) - (y / 2)) <= 0 && y in 6..42) c = rgb(22, 22, 26)
                if (abs((x - 45) + (y / 3)) <= 0 && y in 18..50) c = rgb(22, 22, 26)
                // Vent grate
                if (x in 10..24 && y in 10..22) {
                    c = if (y % 3 == 0) rgb(18, 20, 24) else rgb(48, 52, 60)
                }
                // Yellow-black hazard strip at bottom
                if (y in 54..61) {
                    c = if (((x + y) / 5) % 2 == 0) rgb(235, 195, 25) else rgb(24, 24, 28)
                }
                w2[y * 64 + x] = c
            }
        }

        // 3: Glowing Neon Ad Billboard
        val w3 = wallTextures[3]
        for (y in 0 until 64) {
            for (x in 0 until 64) {
                val n = (hash(x, y, 3) and 11) - 5
                var c = rgb(18 + n, 14 + n, 30 + n)
                // Neon border
                if (x in 3..60 && y in 6..52) {
                    if (x == 3 || x == 60 || y == 6 || y == 52) {
                        c = rgb(255, 30, 150)
                    } else if (x == 5 || x == 58 || y == 8 || y == 50) {
                        c = rgb(0, 235, 255)
                    } else {
                        c = if (y % 2 == 0) rgb(24, 14, 44) else rgb(16, 10, 32)
                    }
                }
                w3[y * 64 + x] = c
            }
        }
        // Stylized neon logo inside billboard
        fillRect(w3, 64, 12, 16, 40, 6, rgb(255, 50, 170))
        fillRect(w3, 64, 16, 26, 32, 4, rgb(0, 240, 255))
        fillRect(w3, 64, 14, 34, 14, 10, rgb(255, 220, 40))
        fillRect(w3, 64, 32, 34, 18, 4, rgb(0, 255, 160))
        fillRect(w3, 64, 32, 40, 12, 4, rgb(255, 60, 140))

        // 4: Tech Server / Circuit Wall
        val w4 = wallTextures[4]
        for (y in 0 until 64) {
            for (x in 0 until 64) {
                val n = (hash(x, y, 4) and 9)
                var c = rgb(20 + n, 28 + n, 34 + n)
                if (x % 16 == 0 || x % 16 == 15) c = rgb(12, 16, 22)
                if (y % 8 == 0) c = rgb(10, 14, 20)
                if (x % 16 in 3..12 && y % 8 in 2..5) {
                    val led = hash(x / 4, y / 8, 99) and 7
                    c = when (led) {
                        0 -> rgb(0, 255, 170)
                        1 -> rgb(0, 220, 255)
                        2 -> rgb(255, 70, 90)
                        else -> rgb(14, 22, 28)
                    }
                }
                w4[y * 64 + x] = c
            }
        }

        // 5: Ripperdoc Clinic Wall
        val w5 = wallTextures[5]
        for (y in 0 until 64) {
            for (x in 0 until 64) {
                val n = (hash(x, y, 5) and 9)
                var c = rgb(20 + n, 40 + n, 48 + n)
                if (x % 16 == 0 || y % 16 == 0) c = rgb(12, 26, 32)
                if (y in 4..7 || y in 56..59) c = rgb(0, 225, 255)
                w5[y * 64 + x] = c
            }
        }
        // Glowing medical cross
        fillRect(w5, 64, 28, 16, 8, 32, rgb(0, 250, 255))
        fillRect(w5, 64, 16, 28, 32, 8, rgb(0, 250, 255))
        wallTextures[0] = wallTextures[2]
    }

    private fun buildFloorAndCeiling() {
        for (y in 0 until 64) {
            for (x in 0 until 64) {
                val n = (hash(x, y, 10) and 15) - 7
                var f = rgb(28 + n, 30 + n, 36 + n)
                // Asphalt tile seam + neon cyber grid line
                if (x == 0 || y == 0) f = rgb(18, 42, 56)
                if (x == 32 && y % 16 < 8) f = rgb(190, 165, 40) // road dash
                if ((x == 1 || y == 1) && (x + y) % 4 == 0) f = rgb(0, 110, 145)
                floorTex[y * 64 + x] = f

                val cn = (hash(x, y, 20) and 9)
                var c = rgb(12 + cn, 10 + cn, 24 + cn)
                if (x % 32 == 0 || y % 32 == 0) c = rgb(26, 18, 46)
                if (x in 28..35 && y in 28..35) c = rgb(45, 25, 85)
                ceilTex[y * 64 + x] = c
            }
        }
    }

    private fun buildEnemySprites() {
        for (role in EnemyRole.values()) {
            for (frame in 0..3) {
                val sp = IntArray(spSize * spSize)
                val primary = when (role) {
                    EnemyRole.RANGED_PUNK -> rgb(235, 35, 130)
                    EnemyRole.MELEE_RUSHER -> rgb(255, 65, 35)
                    EnemyRole.GANG_BOSS -> rgb(255, 195, 20)
                    EnemyRole.NCPD_OFFICER -> rgb(45, 125, 255)
                    EnemyRole.MAXTAC_ELITE -> rgb(0, 245, 255)
                    EnemyRole.CIVILIAN -> rgb(75, 205, 165)
                }
                val armor = when (role) {
                    EnemyRole.GANG_BOSS -> rgb(55, 25, 85)
                    EnemyRole.MAXTAC_ELITE -> rgb(25, 35, 60)
                    EnemyRole.NCPD_OFFICER -> rgb(24, 38, 72)
                    EnemyRole.MELEE_RUSHER -> rgb(48, 22, 26)
                    EnemyRole.CIVILIAN -> rgb(45, 58, 70)
                    EnemyRole.RANGED_PUNK -> rgb(34, 28, 46)
                }
                val skin = rgb(215, 175, 150)

                if (frame == 3) {
                    // Dead collapsed sprite on ground
                    fillRect(sp, 32, 4, 24, 24, 6, armor)
                    fillRect(sp, 32, 8, 23, 12, 3, primary)
                    fillRect(sp, 32, 22, 25, 5, 4, skin)
                    fillRect(sp, 32, 10, 28, 12, 2, rgb(160, 15, 25))
                } else {
                    val walkShift = if (frame == 0) -1 else if (frame == 1) 1 else 0
                    val isHeavy = role == EnemyRole.GANG_BOSS || role == EnemyRole.MAXTAC_ELITE
                    val bodyW = if (isHeavy) 14 else 10
                    val bodyX = 16 - bodyW / 2

                    // Head & Cyber Visor
                    fillRect(sp, 32, 12, 3, 8, 7, skin)
                    fillRect(sp, 32, 11, 2, 10, 3, if (role == EnemyRole.CIVILIAN) rgb(50, 40, 35) else primary)
                    fillRect(sp, 32, 12, 5, 8, 2, if (role == EnemyRole.CIVILIAN) rgb(30, 30, 35) else rgb(0, 245, 255))

                    // Torso + Neon Armor Trim
                    fillRect(sp, 32, bodyX, 10, bodyW, 11, armor)
                    fillRect(sp, 32, bodyX + 1, 11, bodyW - 2, 2, primary)
                    fillRect(sp, 32, 14, 14, 4, 5, primary)

                    // Legs (animated stride)
                    fillRect(sp, 32, 11, 21 + max(0, walkShift), 4, 9, rgb(22, 24, 34))
                    fillRect(sp, 32, 17, 21 + max(0, -walkShift), 4, 9, rgb(22, 24, 34))
                    fillRect(sp, 32, 10, 29, 5, 2, primary)
                    fillRect(sp, 32, 17, 29, 5, 2, primary)

                    // Arms & Weapon
                    if (role == EnemyRole.MELEE_RUSHER) {
                        val slashY = if (frame == 2) 8 else 14
                        fillRect(sp, 32, bodyX - 4, slashY, 4, 8, armor)
                        fillRect(sp, 32, bodyX + bodyW, slashY, 4, 8, armor)
                        // Glowing red Mantis blades
                        fillRect(sp, 32, bodyX - 6, slashY - 2, 2, 10, rgb(255, 50, 30))
                        fillRect(sp, 32, bodyX + bodyW + 4, slashY - 2, 2, 10, rgb(255, 50, 30))
                    } else if (role != EnemyRole.CIVILIAN) {
                        fillRect(sp, 32, bodyX - 3, 12, 3, 8, armor)
                        fillRect(sp, 32, bodyX + bodyW, 11, 5, 4, armor)
                        // Gun barrel
                        fillRect(sp, 32, bodyX + bodyW + 2, 11, 6, 3, rgb(180, 195, 210))
                        if (frame == 2) {
                            // Muzzle flash on enemy attack!
                            fillRect(sp, 32, bodyX + bodyW + 6, 9, 5, 7, rgb(255, 235, 80))
                            fillRect(sp, 32, bodyX + bodyW + 7, 10, 3, 5, rgb(255, 255, 255))
                        }
                    } else {
                        fillRect(sp, 32, bodyX - 3, 11 + walkShift, 3, 9, armor)
                        fillRect(sp, 32, bodyX + bodyW, 11 - walkShift, 3, 9, armor)
                    }
                }
                enemySprites[role to frame] = sp
            }
        }
    }

    private fun buildPickupSprites() {
        // CREDITS (€$ gold credchip)
        val c = IntArray(spSize * spSize)
        fillRect(c, 32, 8, 12, 16, 12, rgb(255, 200, 25))
        fillRect(c, 32, 10, 14, 12, 8, rgb(40, 32, 10))
        fillRect(c, 32, 12, 16, 8, 4, rgb(255, 235, 90))
        pickupSprites[PickupType.CREDITS] = c

        // AMMO (neon green box)
        val a = IntArray(spSize * spSize)
        fillRect(a, 32, 7, 13, 18, 13, rgb(30, 95, 50))
        fillRect(a, 32, 9, 15, 14, 3, rgb(0, 255, 120))
        fillRect(a, 32, 11, 20, 3, 4, rgb(240, 200, 60))
        fillRect(a, 32, 16, 20, 3, 4, rgb(240, 200, 60))
        pickupSprites[PickupType.AMMO] = a

        // MEDKIT
        val m = IntArray(spSize * spSize)
        fillRect(m, 32, 8, 13, 16, 13, rgb(235, 240, 248))
        fillRect(m, 32, 14, 15, 4, 9, rgb(255, 35, 65))
        fillRect(m, 32, 11, 18, 10, 3, rgb(255, 35, 65))
        pickupSprites[PickupType.MEDKIT] = m

        // SCRAP / LOOT
        val s = IntArray(spSize * spSize)
        fillRect(s, 32, 9, 13, 14, 12, rgb(165, 55, 255))
        fillRect(s, 32, 11, 15, 10, 8, rgb(32, 16, 52))
        fillRect(s, 32, 13, 17, 6, 4, rgb(0, 240, 255))
        pickupSprites[PickupType.SCRAP] = s
    }

    private fun buildStationSprites() {
        // RIPPERDOC POD
        val r = IntArray(spSize * spSize)
        fillRect(r, 32, 5, 4, 22, 26, rgb(22, 46, 58))
        fillRect(r, 32, 7, 6, 18, 12, rgb(8, 22, 32))
        fillRect(r, 32, 14, 7, 4, 10, rgb(0, 245, 255))
        fillRect(r, 32, 11, 10, 10, 4, rgb(0, 245, 255))
        fillRect(r, 32, 8, 20, 16, 8, rgb(42, 74, 88))
        stationSprites[StationType.RIPPERDOC] = r

        // BLACK MARKET SHOP KIOSK
        val sh = IntArray(spSize * spSize)
        fillRect(sh, 32, 4, 5, 24, 25, rgb(48, 32, 18))
        fillRect(sh, 32, 6, 7, 20, 11, rgb(24, 14, 10))
        fillRect(sh, 32, 8, 11, 16, 4, rgb(255, 185, 20))
        fillRect(sh, 32, 10, 15, 4, 3, rgb(255, 185, 20))
        fillRect(sh, 32, 6, 20, 20, 3, rgb(255, 120, 20))
        stationSprites[StationType.SHOP] = sh

        // HACKABLE SECURITY TERMINAL
        val t = IntArray(spSize * spSize)
        fillRect(t, 32, 8, 6, 16, 24, rgb(22, 32, 28))
        fillRect(t, 32, 10, 8, 12, 10, rgb(6, 24, 14))
        fillRect(t, 32, 11, 10, 10, 2, rgb(0, 255, 120))
        fillRect(t, 32, 11, 14, 7, 2, rgb(0, 255, 120))
        fillRect(t, 32, 14, 2, 4, 4, rgb(0, 255, 170))
        stationSprites[StationType.TERMINAL] = t

        // PARKED CYBER-CAR (Quadra Neon Coupe)
        val v = IntArray(spSize * spSize)
        fillRect(v, 32, 2, 15, 28, 11, rgb(32, 28, 48))
        fillRect(v, 32, 6, 10, 20, 6, rgb(18, 40, 68)) // windshield
        fillRect(v, 32, 3, 18, 26, 2, rgb(255, 35, 150)) // neon side strip
        fillRect(v, 32, 4, 20, 5, 3, rgb(0, 245, 255)) // headlight L
        fillRect(v, 32, 23, 20, 5, 3, rgb(0, 245, 255)) // headlight R
        fillRect(v, 32, 4, 25, 6, 5, rgb(14, 14, 18)) // wheel L
        fillRect(v, 32, 22, 25, 6, 5, rgb(14, 14, 18)) // wheel R
        stationSprites[StationType.VEHICLE] = v
    }

    private fun buildWeaponSprites() {
        // 1. Unity M-10 Cyberpunk Pistol (pixel art)
        val p = IntArray(wpSize * wpSize)
        // Barrel & matte-black slide
        fillRect(p, 64, 25, 14, 14, 28, rgb(28, 32, 42))
        fillRect(p, 64, 27, 12, 10, 24, rgb(48, 56, 72))
        fillRect(p, 64, 29, 10, 6, 4, rgb(16, 18, 24)) // muzzle bore
        // Chrome top highlight & glowing cyan iron sights
        fillRect(p, 64, 28, 14, 8, 3, rgb(110, 125, 145))
        fillRect(p, 64, 26, 18, 2, 4, rgb(0, 245, 255))
        fillRect(p, 64, 36, 18, 2, 4, rgb(0, 245, 255))
        fillRect(p, 64, 31, 16, 2, 3, rgb(255, 95, 30)) // orange front sight
        // Smart-link side stripe
        fillRect(p, 64, 25, 26, 14, 2, rgb(0, 220, 255))
        // Tactical gloved hand & grip
        fillRect(p, 64, 24, 40, 16, 24, rgb(32, 30, 38))
        fillRect(p, 64, 22, 44, 20, 20, rgb(46, 42, 54))
        fillRect(p, 64, 26, 46, 12, 4, rgb(75, 70, 90))
        weaponSprites[WeaponType.UNITY_M10] = p

        // 2. Crusher Shotgun
        val sg = IntArray(wpSize * wpSize)
        fillRect(sg, 64, 20, 10, 10, 34, rgb(34, 38, 46))
        fillRect(sg, 64, 34, 10, 10, 34, rgb(34, 38, 46))
        fillRect(sg, 64, 22, 12, 6, 26, rgb(65, 72, 85))
        fillRect(sg, 64, 36, 12, 6, 26, rgb(65, 72, 85))
        fillRect(sg, 64, 18, 30, 28, 12, rgb(55, 36, 22)) // pump grip
        fillRect(sg, 64, 22, 34, 20, 3, rgb(255, 165, 20)) // amber glow
        fillRect(sg, 64, 24, 42, 16, 22, rgb(36, 34, 42))
        weaponSprites[WeaponType.SHOTGUN] = sg

        // 3. Tech Pulse Rifle
        val tr = IntArray(wpSize * wpSize)
        fillRect(tr, 64, 22, 8, 20, 36, rgb(22, 32, 46))
        fillRect(tr, 64, 24, 10, 4, 28, rgb(0, 235, 255))
        fillRect(tr, 64, 36, 10, 4, 28, rgb(0, 235, 255))
        fillRect(tr, 64, 28, 14, 8, 22, rgb(60, 80, 110))
        fillRect(tr, 64, 30, 18, 4, 14, rgb(180, 255, 255))
        fillRect(tr, 64, 23, 44, 18, 20, rgb(30, 34, 48))
        weaponSprites[WeaponType.TECH_RIFLE] = tr

        // 4. Mantis Thermal Blades
        val mb = IntArray(wpSize * wpSize)
        for (i in 0 until 32) {
            fillRect(mb, 64, 8 + i / 2, 46 - i, 4, 6, rgb(255, 65, 35))
            fillRect(mb, 64, 9 + i / 2, 46 - i, 2, 4, rgb(255, 220, 120))
            fillRect(mb, 64, 52 - i / 2, 46 - i, 4, 6, rgb(255, 65, 35))
            fillRect(mb, 64, 53 - i / 2, 46 - i, 2, 4, rgb(255, 220, 120))
        }
        fillRect(mb, 64, 4, 46, 14, 18, rgb(40, 44, 58))
        fillRect(mb, 64, 46, 46, 14, 18, rgb(40, 44, 58))
        weaponSprites[WeaponType.MANTIS_BLADES] = mb

        // Muzzle Flash 32x32 starburst
        for (y in 0 until 32) {
            for (x in 0 until 32) {
                val dx = x - 16f
                val dy = y - 16f
                val d = hypot(dx, dy)
                val ang = atan2(dy, dx)
                val spike = 9f + 6f * abs(sin(ang * 4f))
                if (d < spike) {
                    muzzleFlashSprite[y * 32 + x] = when {
                        d < 4.5f -> rgb(255, 255, 255)
                        d < 9.5f -> rgb(255, 235, 90)
                        else -> rgb(255, 110, 20)
                    }
                }
            }
        }
    }
}

// ==================== MAIN GAME ENGINE & DOOM RAYCASTER ====================

class GameEngine(private val appContext: Context) {
    val rw = 320
    val rh = 180
    val pixels = IntArray(rw * rh)
    val frameBitmap: Bitmap = Bitmap.createBitmap(rw, rh, Bitmap.Config.ARGB_8888)
    private val zBuffer = FloatArray(rw)

    val art = ProceduralArt()
    val audio = CyberAudioEngine()

    // Single Test Room (16x16) with perimeter Doom neon walls + 4 tactical pillars
    val mapW = 16
    val mapH = 16
    val worldMap = intArrayOf(
        1, 3, 1, 2, 1, 5, 5, 5, 1, 3, 1, 4, 4, 4, 1, 1,
        3, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 3,
        1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1,
        2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 2,
        1, 0, 0, 0, 2, 0, 0, 0, 0, 0, 0, 2, 0, 0, 0, 1,
        1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 3,
        3, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1,
        2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 2,
        1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1,
        3, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 3,
        1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1,
        2, 0, 0, 0, 3, 0, 0, 0, 0, 0, 0, 4, 0, 0, 0, 2,
        1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1,
        1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 3,
        3, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1,
        1, 2, 3, 1, 2, 1, 3, 1, 2, 3, 1, 2, 3, 1, 2, 1
    )

    // Player state
    var playerX = 8.0f
    var playerY = 13.0f
    var playerAngle = -PI.toFloat() / 2f // facing north toward the enemy!
    var baseMaxHp = 100
    var hp = 100
    var baseMaxRam = 8f
    var ram = 8f
    var credits = 450
    var streetCred = 1
    var scXp = 0
    var scrapCount = 0
    var medkits = 2
    var kills = 0
    var playerDead = false

    // Ripperdoc direct upgrades
    var hpUpgradeLevel = 0
    var ramUpgradeLevel = 0
    var sandyUpgradeLevel = 0
    var cyberCapacityMax = 45

    // Movement & Action state
    var moveForwardInput = 0f // -1..1
    var moveStrafeInput = 0f  // -1..1
    var fireHeld = false
    private var dashVx = 0f
    private var dashVy = 0f
    private var dashTimer = 0f
    var dashCooldown = 0f

    // Sandevistan & Camo & Faceplate
    var sandyCharge = 1f
    var sandyActive = false
    var camoActive = false
    var camoTimer = 0f
    var camoCooldown = 0f
    var faceplateCooldown = 0f

    // Vehicle Mode
    var inVehicle = false
    var vehicleSpeed = 0f

    // Weapon animation
    var weaponIndex = 0
    var fireCooldown = 0f
    var reloadTimer = 0f
    var weaponBobPhase = 0f
    var weaponBobAmount = 0f
    var recoilAmount = 0f
    var muzzleFlashTimer = 0f
    var hitMarkerTimer = 0f
    var hurtFlashTimer = 0f

    // Wanted System (1-5 stars)
    var wantedHeat = 0f // 0..100
    var wantedStars = 0
    var wantedPhase = WantedPhase.CLEAN
    private var wantedDecayTimer = 0f
    private var ncpdSpawnTimer = 0f

    // World Clock & Weather
    var worldMinutes = 22f * 60f + 30f
    var rainEnabled = true
    private var rainTick = 0f

    // Toast
    var toastText = "חדר ניסיון פעיל • חסל את האויב מולך או גש ל-Ripperdoc"
    var toastAccent = 0xFF00E5FF.toInt()
    var toastTimer = 5f

    // Entities, Pickups, Sparks, Stations
    private var nextId = 1
    val entities = ArrayList<Entity>()
    val pickups = ArrayList<Pickup>()
    val sparks = ArrayList<Spark3D>()
    val stations = ArrayList<Station>()
    val weapons = ArrayList<WeaponDef>()
    val cyberware = ArrayList<CyberwareDef>()
    val gangs = ArrayList<GangState>()
    var activeGig: GigState = GigState(
        id = 1,
        title = "חיסול ניסיון: לוחם כנופיה",
        desc = "חסל את אויב הכנופיה במרכז החדר ואסוף €$",
        type = GigType.KILL_BOSS,
        targetX = 8f,
        targetY = 5.5f,
        rewardCredits = 250,
        rewardSc = 40,
        progress = 0,
        goal = 1
    )
    private var gigCycle = 1
    var snapshotRevision = 0

    init {
        initCatalogs()
        loadProgress()
        resetTestRoom()
    }

    private fun initCatalogs() {
        weapons.clear()
        weapons.addAll(
            listOf(
                WeaponDef(WeaponType.UNITY_M10, "Unity M-10", 28, 0.24f, 12, 1.15f, 16f, 1, 0.015f, 0, false, owned = true, ammoInMag = 12, reserveAmmo = 60),
                WeaponDef(WeaponType.SHOTGUN, "Crusher שוטגאן", 18, 0.72f, 6, 1.6f, 9f, 5, 0.095f, 320, false, owned = false, ammoInMag = 6, reserveAmmo = 24),
                WeaponDef(WeaponType.TECH_RIFLE, "M-179 רובה טק", 22, 0.14f, 24, 1.45f, 18f, 1, 0.028f, 480, false, owned = false, ammoInMag = 24, reserveAmmo = 96),
                WeaponDef(WeaponType.MANTIS_BLADES, "להבי Mantis", 62, 0.34f, 999, 0.1f, 2.4f, 1, 0.0f, 380, true, owned = false, ammoInMag = 999, reserveAmmo = 999)
            )
        )

        cyberware.clear()
        cyberware.addAll(
            listOf(
                CyberwareDef("cw_ram", "EX-Disk RAM", CyberwareSlot.FRONTAL_CORTEX, 2, 6, 220, 1, "+4 RAM מקסימלי", bonusRam = 4),
                CyberwareDef("cw_sandy2", "Sandevistan Mk.2", CyberwareSlot.OPERATING_SYSTEM, 3, 10, 350, 1, "טעינת Sandevistan מהירה ב-35%", sandyCdMult = 0.65f, owned = true, equipped = true),
                CyberwareDef("cw_arms", "Gorilla / Mantis Link", CyberwareSlot.ARMS, 2, 7, 260, 1, "+15% סיכוי פגיעה קריטית", critBonus = 0.15f),
                CyberwareDef("cw_skel", "שלד טיטניום", CyberwareSlot.SKELETON, 2, 8, 240, 1, "+45 HP מקסימלי ו-+10 שריון", bonusHp = 45, bonusArmor = 10),
                CyberwareDef("cw_nerv", "Kerenzikov רפלקס", CyberwareSlot.NERVOUS_SYSTEM, 2, 5, 210, 1, "+20% מהירות תנועה", speedBonus = 0.20f),
                CyberwareDef("cw_camo", "Optical Camo", CyberwareSlot.INTEGUMENTARY, 3, 8, 300, 1, "הסוואה אופטית (שריון +12)", bonusArmor = 12, unlocksCamo = true),
                CyberwareDef("cw_bio", "Biomonitor", CyberwareSlot.CIRCULATORY, 2, 6, 230, 1, "ריפוי אוטומטי כש-HP נמוך מ-30%", autoHeal = true),
                CyberwareDef("cw_legs", "גידים מחוזקים", CyberwareSlot.LEGS, 2, 5, 190, 1, "+15% מהירות ו-Dash מהיר", speedBonus = 0.15f),
                CyberwareDef("cw_hands", "Smart Link", CyberwareSlot.HANDS, 2, 4, 180, 1, "+12% פגיעה קריטית", critBonus = 0.12f),
                CyberwareDef("cw_eyes", "Kiroshi Optics Mk.3", CyberwareSlot.EYES, 3, 5, 220, 1, "+15% קריטי וסורק משופר", critBonus = 0.15f),
                CyberwareDef("cw_face", "Faceplate (איפוס מבוקשות)", CyberwareSlot.FACEPLATE, 4, 7, 340, 2, "מאפס כוכבי מבוקשות NCPD מיד!", unlocksFaceplate = true)
            )
        )

        gangs.clear()
        gangs.addAll(
            listOf(
                GangState(GangId.STREET_PUNKS, -15),
                GangState(GangId.CHROME_BRUISERS, 0),
                GangState(GangId.NET_SYNDICATE, 25),
                GangState(GangId.NCPD_CORP, 0)
            )
        )
    }

    fun resetTestRoom() {
        playerX = 8.0f
        playerY = 13.0f
        playerAngle = -PI.toFloat() / 2f
        playerDead = false
        inVehicle = false
        vehicleSpeed = 0f
        hp = computedMaxHp()
        ram = computedMaxRam()
        wantedHeat = 0f
        wantedStars = 0
        wantedPhase = WantedPhase.CLEAN

        entities.clear()
        pickups.clear()
        sparks.clear()
        stations.clear()

        // 4 interactive stations inside the single Test Room
        stations.add(Station(StationType.RIPPERDOC, 6.5f, 1.8f))
        stations.add(Station(StationType.TERMINAL, 12.8f, 2.0f))
        stations.add(Station(StationType.SHOP, 2.2f, 2.2f))
        stations.add(Station(StationType.VEHICLE, 13.2f, 12.5f))

        // Starting setup: 1 active Enemy right in front of the player for testing!
        spawnEntity(EnemyRole.RANGED_PUNK, GangId.STREET_PUNKS, 8.0f, 5.5f)
        // Plus 1 peaceful civilian on the far left so Wanted system can be tested optionally
        spawnEntity(EnemyRole.CIVILIAN, GangId.NCPD_CORP, 2.6f, 8.5f)

        activeGig = GigState(
            id = 1,
            title = "משימת ניסיון: חיסול יעד",
            desc = "חסל את אויב הכנופיה מולך ואסוף את השלל",
            type = GigType.KILL_BOSS,
            targetX = 8.0f,
            targetY = 5.5f,
            rewardCredits = 220,
            rewardSc = 35,
            progress = 0,
            goal = 1
        )
        showToast("חדר ניסיון מוכן • אויב אחד לפניך!", 0xFF00E5FF.toInt())
    }

    // ==================== COMPUTED PLAYER STATS ====================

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
        toastTimer = 3.2f
        snapshotRevision++
    }

    // ==================== SPAWNING & GIGS ====================

    fun spawnEntity(role: EnemyRole, gang: GangId, x: Float, y: Float): Entity {
        val (maxHp, spd, dmg, range) = when (role) {
            EnemyRole.RANGED_PUNK -> Quad(95, 1.85f, 9, 9.5f)
            EnemyRole.MELEE_RUSHER -> Quad(85, 3.35f, 15, 1.55f)
            EnemyRole.GANG_BOSS -> Quad(220, 2.0f, 14, 10.5f)
            EnemyRole.NCPD_OFFICER -> Quad(115, 2.3f, 11, 10f)
            EnemyRole.MAXTAC_ELITE -> Quad(280, 3.1f, 18, 11f)
            EnemyRole.CIVILIAN -> Quad(40, 1.1f, 0, 0f)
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
            fireCooldown = Random.nextFloat() * 0.8f + 0.5f
        )
        entities.add(e)
        return e
    }

    private data class Quad(val a: Int, val b: Float, val c: Int, val d: Float)

    fun spawnTestEnemyWave() {
        val spots = listOf(5.5f to 4.5f, 10.5f to 4.5f, 8.0f to 3.2f, 3.2f to 6.5f)
        val p = spots[Random.nextInt(spots.size)]
        val role = if (Random.nextBoolean()) EnemyRole.RANGED_PUNK else EnemyRole.MELEE_RUSHER
        val gang = if (role == EnemyRole.MELEE_RUSHER) GangId.CHROME_BRUISERS else GangId.STREET_PUNKS
        spawnEntity(role, gang, p.first, p.second)
        showToast("זומן אויב חדש: ${role.labelHe}", 0xFFFF2A85.toInt())
    }

    fun startNextGig() {
        gigCycle++
        val term = stations.first { it.type == StationType.TERMINAL }
        activeGig = when (gigCycle % 3) {
            0 -> {
                spawnEntity(EnemyRole.GANG_BOSS, GangId.CHROME_BRUISERS, 8.0f, 4.2f)
                spawnEntity(EnemyRole.MELEE_RUSHER, GangId.CHROME_BRUISERS, 6.2f, 5.2f)
                GigState(
                    id = gigCycle,
                    title = "Gig: חיסול מנהיג כנופיה",
                    desc = "חסל את מנהיג מכתשי הכרום (מסומן בירוק במפה)",
                    type = GigType.KILL_BOSS,
                    targetX = 8.0f,
                    targetY = 4.2f,
                    rewardCredits = 360,
                    rewardSc = 55,
                    goal = 1
                )
            }
            1 -> {
                term.cooldown = 0f
                GigState(
                    id = gigCycle,
                    title = "Gig: פריצה לטרמינל אבטחה",
                    desc = "התקרב לטרמינל (פינה צפון-מזרח) ופרוץ עם 3 RAM",
                    type = GigType.HACK_TERMINAL,
                    targetX = term.x,
                    targetY = term.y,
                    rewardCredits = 280,
                    rewardSc = 45,
                    goal = 1
                )
            }
            else -> {
                spawnEntity(EnemyRole.RANGED_PUNK, GangId.NET_SYNDICATE, 5.5f, 4.2f)
                spawnEntity(EnemyRole.MELEE_RUSHER, GangId.STREET_PUNKS, 10.5f, 4.8f)
                GigState(
                    id = gigCycle,
                    title = "Gig: ניקוי חוליית רחוב",
                    desc = "חסל 2 אויבים עוינים בזירת הניסיון",
                    type = GigType.CLEAR_SQUAD,
                    targetX = 8.0f,
                    targetY = 4.5f,
                    rewardCredits = 310,
                    rewardSc = 50,
                    goal = 2
                )
            }
        }
        showToast("משימה חדשה: ${activeGig.title}", 0xFF00FF9C.toInt())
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
        if (playerDead || inVehicle || fireCooldown > 0f || reloadTimer > 0f) return
        val w = currentWeapon()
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
                WeaponType.SHOTGUN -> SfxType.SHOTGUN
                WeaponType.TECH_RIFLE -> SfxType.TECH_RIFLE
                WeaponType.MANTIS_BLADES -> SfxType.MELEE
            }
        )

        val dirX = cos(playerAngle)
        val dirY = sin(playerAngle)
        var anyHit = false

        for (p in 0 until w.pellets) {
            val spreadAngle = (Random.nextFloat() - 0.5f) * w.spread
            val rayAng = playerAngle + spreadAngle
            val rdx = cos(rayAng)
            val rdy = sin(rayAng)

            // Wall hit distance
            val wallHit = castHitRay(playerX, playerY, rdx, rdy, w.range)

            // Find closest alive entity along ray
            var bestEnemy: Entity? = null
            var bestDist = wallHit.dist

            for (e in entities) {
                if (!e.alive) continue
                val ex = e.x - playerX
                val ey = e.y - playerY
                val proj = ex * rdx + ey * rdy
                if (proj <= 0.1f || proj >= bestDist) continue
                val perp = abs(ex * (-rdy) + ey * rdx)
                val hitRadius = if (w.isMelee) 0.72f else 0.42f
                if (perp < hitRadius) {
                    bestDist = proj
                    bestEnemy = e
                }
            }

            if (bestEnemy != null) {
                anyHit = true
                val crit = Random.nextFloat() < computedCritChance()
                val dmg = if (crit) (w.damage * 1.6f).roundToInt() else w.damage
                damageEntity(bestEnemy, dmg, crit)
                spawnSparks(bestEnemy.x, bestEnemy.y, 0.52f, if (crit) 0xFFFFD600.toInt() else 0xFFFF3D00.toInt(), 8)
            } else if (!w.isMelee && wallHit.hitWall) {
                // Wall impact sparks!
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
        if (playerDead || inVehicle || reloadTimer > 0f) return
        val w = currentWeapon()
        if (w.isMelee || w.ammoInMag >= w.magSize || w.reserveAmmo <= 0) return
        reloadTimer = w.reloadSec
        audio.play(SfxType.RELOAD)
        showToast("טוען מחסנית ${w.name}...", 0xFFFFC107.toInt())
    }

    fun switchWeapon() {
        val ownedIndices = weapons.indices.filter { weapons[it].owned }
        if (ownedIndices.size <= 1) {
            showToast("קנה נשקים נוספים בשוק השחור!", 0xFFFF9800.toInt())
            return
        }
        val pos = ownedIndices.indexOf(weaponIndex)
        weaponIndex = ownedIndices[(pos + 1) % ownedIndices.size]
        reloadTimer = 0f
        audio.play(SfxType.RELOAD)
        showToast("נשק פעיל: ${currentWeapon().name}", 0xFF00E5FF.toInt())
    }

    fun triggerDash() {
        if (playerDead || inVehicle || dashCooldown > 0f) return
        val fwd = if (abs(moveForwardInput) > 0.1f || abs(moveStrafeInput) > 0.1f) moveForwardInput else 1f
        val str = moveStrafeInput
        val dx = cos(playerAngle) * fwd - sin(playerAngle) * str
        val dy = sin(playerAngle) * fwd + cos(playerAngle) * str
        val len = hypot(dx, dy).coerceAtLeast(0.001f)
        dashVx = (dx / len) * 11.5f
        dashVy = (dy / len) * 11.5f
        dashTimer = 0.18f
        dashCooldown = if (cyberware.any { it.equipped && it.slot == CyberwareSlot.LEGS }) 1.15f else 1.75f
        audio.play(SfxType.DASH)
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
    }

    fun triggerCamoOrFaceplate() {
        if (playerDead) return
        if (wantedStars > 0 && hasFaceplate() && faceplateCooldown <= 0f) {
            wantedHeat = 0f
            wantedStars = 0
            wantedPhase = WantedPhase.CLEAN
            faceplateCooldown = 25f
            entities.removeAll { it.role == EnemyRole.NCPD_OFFICER || it.role == EnemyRole.MAXTAC_ELITE }
            audio.play(SfxType.HACK)
            showToast("Faceplate: זהות הוחלפה! כוכבי מבוקשות אופסו", 0xFF00E5FF.toInt())
            return
        }
        if (hasOpticalCamo() && camoCooldown <= 0f) {
            camoActive = true
            camoTimer = 6.0f
            camoCooldown = 14.0f
            audio.play(SfxType.HACK)
            showToast("Optical Camo פעיל (6 שניות הסוואה)", 0xFF00E5FF.toInt())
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
        hp = min(maxH, hp + (maxH * 0.48f).roundToInt())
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
            val term = stations.first { it.type == StationType.TERMINAL }
            val dist = hypot(term.x - playerX, term.y - playerY)
            if (dist > 3.6f) {
                showToast("התקרב לטרמינל האבטחה כדי לפרוץ!", 0xFFFFC107.toInt())
                return
            }
            if (term.cooldown > 0f) {
                showToast("הטרמינל נפרץ כבר — המתן ${term.cooldown.toInt()} שנ'", 0xFFFFC107.toInt())
                return
            }
            ram -= type.ramCost
            term.cooldown = 12f
            credits += 140
            addStreetCredXp(20)
            audio.play(SfxType.HACK)
            spawnSparks(term.x, term.y, 0.55f, 0xFF00FF9C.toInt(), 12)
            showToast("פריצה הצליחה! +140 €$  +20 SC", 0xFF00FF9C.toInt())
            if (activeGig.type == GigType.HACK_TERMINAL && !activeGig.completed) {
                activeGig.progress = activeGig.goal
                completeActiveGig()
            }
            saveProgress()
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
                damageEntity(target, 48, true)
                spawnSparks(target.x, target.y, 0.55f, 0xFF00E5FF.toInt(), 12)
                showToast("קצר חשמלי על ${target.role.labelHe}!", 0xFF00E5FF.toInt())
            }
            QuickhackType.OVERHEAT -> {
                target.burnTimer = 4.5f
                spawnSparks(target.x, target.y, 0.55f, 0xFFFF6D00.toInt(), 10)
                showToast("התחממות יתר הופעלה!", 0xFFFF6D00.toInt())
            }
            QuickhackType.REBOOT_OPTICS -> {
                target.blindTimer = 4.5f
                spawnSparks(target.x, target.y, 0.65f, 0xFFD500F9.toInt(), 10)
                showToast("אופטיקה אותחלה — האויב עיוור ל-4.5 שנ'!", 0xFFD500F9.toInt())
            }
            else -> {}
        }
    }

    fun toggleVehicle(): Boolean {
        if (playerDead) return false
        val car = stations.first { it.type == StationType.VEHICLE }
        if (inVehicle) {
            inVehicle = false
            car.x = playerX
            car.y = playerY
            vehicleSpeed = 0f
            // Step slightly aside
            val sx = playerX - sin(playerAngle) * 0.9f
            val sy = playerY + cos(playerAngle) * 0.9f
            if (!isWall(sx, sy)) {
                playerX = sx
                playerY = sy
            }
            showToast("יצאת מרכב ה-Quadra", 0xFF00E5FF.toInt())
            return true
        } else {
            if (hypot(car.x - playerX, car.y - playerY) <= 2.6f) {
                inVehicle = true
                playerX = car.x
                playerY = car.y
                vehicleSpeed = 0f
                audio.play(SfxType.CAR_REV)
                showToast("נכנסת לרכב סייבר Quadra! נהג ונגח אויבים", 0xFFFFD600.toInt())
                return true
            }
        }
        return false
    }

    fun toggleMute() {
        audio.muted = !audio.muted
        snapshotRevision++
    }

    fun toggleRain() {
        rainEnabled = !rainEnabled
        snapshotRevision++
    }

    // ==================== RIPPERDOC, SHOP & ECONOMY ====================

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
        showToast("מהירות טעינת Sandevistan שודרגה לרמה ${sandyUpgradeLevel + 1}!", 0xFF00FF9C.toInt())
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
        w.reserveAmmo = w.magSize * 4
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
            if (!w.isMelee) w.reserveAmmo += w.magSize * 2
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
        val earned = scrapCount * 65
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
        audio.play(SfxType.HACK)
        showToast("מבוקשות נוקתה דרך הפיקסר (-$cost €$)", 0xFF00FF9C.toInt())
        saveProgress()
    }

    // ==================== COMBAT, AI, WANTED & UPDATE LOOP ====================

    private fun damageEntity(e: Entity, dmg: Int, crit: Boolean) {
        if (!e.alive) return
        e.hp -= dmg
        e.hitFlash = 0.16f

        if (e.role == EnemyRole.CIVILIAN || e.role == EnemyRole.NCPD_OFFICER || e.role == EnemyRole.MAXTAC_ELITE) {
            addWantedHeat(if (e.role == EnemyRole.CIVILIAN) 28f else 22f)
        }

        if (e.hp <= 0) {
            e.alive = false
            e.deathTimer = 7.0f
            audio.play(SfxType.KILL)

            if (e.role != EnemyRole.CIVILIAN) {
                kills++
                val credDrop = when (e.role) {
                    EnemyRole.GANG_BOSS -> 160
                    EnemyRole.MAXTAC_ELITE -> 240
                    else -> Random.nextInt(45, 95)
                }
                // Drop €$, ammo & scrap physically on the floor!
                pickups.add(Pickup(nextId++, e.x + 0.25f, e.y, PickupType.CREDITS, credDrop))
                pickups.add(Pickup(nextId++, e.x - 0.25f, e.y + 0.2f, PickupType.AMMO, 12))
                if (Random.nextFloat() < 0.7f) {
                    pickups.add(Pickup(nextId++, e.x, e.y - 0.25f, PickupType.SCRAP, 1))
                }
                if (Random.nextFloat() < 0.35f) {
                    pickups.add(Pickup(nextId++, e.x + 0.15f, e.y + 0.3f, PickupType.MEDKIT, 1))
                }

                // Update Gang reputation
                gangs.firstOrNull { it.id == e.gang }?.let { it.rep = (it.rep - 8).coerceIn(-100, 100) }
                gangs.firstOrNull { it.id == GangId.NET_SYNDICATE && e.gang != GangId.NET_SYNDICATE }?.let {
                    it.rep = (it.rep + 4).coerceIn(-100, 100)
                }

                addStreetCredXp(if (e.role == EnemyRole.GANG_BOSS) 30 else 15)
                showToast("חוסל ${e.role.labelHe}! אסוף €$ ותחמושת", if (crit) 0xFFFFD600.toInt() else 0xFFFF2A85.toInt())

                // Gig progress check
                if (!activeGig.completed) {
                    if (activeGig.type == GigType.KILL_BOSS && (e.role == EnemyRole.GANG_BOSS || activeGig.id == 1)) {
                        activeGig.progress++
                        if (activeGig.progress >= activeGig.goal) completeActiveGig()
                    } else if (activeGig.type == GigType.CLEAR_SQUAD) {
                        activeGig.progress++
                        if (activeGig.progress >= activeGig.goal) completeActiveGig()
                    }
                }
                saveProgress()
            } else {
                addWantedHeat(32f)
                showToast("פגעת באזרח! NCPD הוזעקו ★", 0xFFFF1744.toInt())
            }
        }
    }

    private fun addWantedHeat(amount: Float) {
        wantedHeat = (wantedHeat + amount).coerceIn(0f, 100f)
        val newStars = when {
            wantedHeat >= 90f -> 5
            wantedHeat >= 70f -> 4
            wantedHeat >= 48f -> 3
            wantedHeat >= 28f -> 2
            wantedHeat >= 12f -> 1
            else -> 0
        }
        if (newStars > wantedStars) {
            showToast(
                if (newStars == 5) "★★★★★ התראה: MaxTac נחתו בזירה!" else "מבוקשות עלתה ל-${"★".repeat(newStars)}!",
                0xFFFF1744.toInt()
            )
        }
        wantedStars = newStars
        if (wantedStars > 0) {
            wantedPhase = WantedPhase.COMBAT_PURSUIT
            wantedDecayTimer = 8.0f
        }
    }

    private fun damagePlayer(rawDmg: Int) {
        if (playerDead) return
        val mitigated = max(2, (rawDmg * (100f / (100f + computedArmor()))).roundToInt())
        hp = max(0, hp - mitigated)
        hurtFlashTimer = 0.25f
        audio.play(SfxType.HURT)

        if (hp > 0 && hp < computedMaxHp() * 0.30f && hasBiomonitor() && medkits > 0) {
            useMedkit()
            showToast("Biomonitor: ריפוי חירום אוטומטי!", 0xFF00FF9C.toInt())
        }

        if (hp <= 0) {
            playerDead = true
            sandyActive = false
            audio.sandevistanActive = false
            showToast("חוסלת! לחץ להתחדשות בחדר הניסיון", 0xFFFF1744.toInt())
        }
    }

    private fun spawnSparks(x: Float, y: Float, z: Float, color: Int, count: Int) {
        for (i in 0 until count) {
            val ang = Random.nextFloat() * 2f * PI.toFloat()
            val spd = 1.2f + Random.nextFloat() * 2.4f
            sparks.add(
                Spark3D(
                    x = x,
                    y = y,
                    z = z,
                    vx = cos(ang) * spd,
                    vy = sin(ang) * spd,
                    vz = (Random.nextFloat() - 0.2f) * 2.2f,
                    color = color,
                    life = 0.28f,
                    maxLife = 0.28f
                )
            )
        }
    }

    fun update(rawDt: Float) {
        val dt = rawDt.coerceIn(0.001f, 0.05f)

        // World clock (1 real sec = 2 game minutes)
        worldMinutes = (worldMinutes + dt * 2f) % (24f * 60f)
        rainTick += dt

        if (toastTimer > 0f) toastTimer -= dt
        if (fireCooldown > 0f) fireCooldown -= dt
        if (dashCooldown > 0f) dashCooldown -= dt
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

        // Reload completion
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

        // Sandevistan drain / recharge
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
        audio.timeScale = worldScale
        val worldDt = dt * worldScale

        // RAM auto-regen
        ram = min(computedMaxRam(), ram + dt * (0.65f + ramUpgradeLevel * 0.12f))

        if (playerDead) return

        // Auto-fire if held
        if (fireHeld && !inVehicle) triggerFire()

        // Player Movement (On Foot vs Vehicle!)
        val dirX = cos(playerAngle)
        val dirY = sin(playerAngle)
        var movedDist = 0f

        if (inVehicle) {
            val accel = moveForwardInput * 11.5f
            vehicleSpeed = (vehicleSpeed + accel * dt).coerceIn(-4.2f, 8.2f)
            if (abs(moveForwardInput) < 0.08f) vehicleSpeed *= max(0f, 1f - dt * 3.2f)
            if (abs(vehicleSpeed) > 0.25f) {
                playerAngle += moveStrafeInput * dt * 2.4f * (if (vehicleSpeed >= 0f) 1f else -1f)
            }
            val nx = playerX + cos(playerAngle) * vehicleSpeed * dt
            val ny = playerY + sin(playerAngle) * vehicleSpeed * dt
            if (!isWall(nx, playerY, 0.45f)) playerX = nx else vehicleSpeed *= -0.35f
            if (!isWall(playerX, ny, 0.45f)) playerY = ny else vehicleSpeed *= -0.35f

            val car = stations.first { it.type == StationType.VEHICLE }
            car.x = playerX
            car.y = playerY
            movedDist = abs(vehicleSpeed) * dt

            // Ramming enemies with Cyber-Car!
            if (abs(vehicleSpeed) > 2.2f) {
                for (e in entities) {
                    if (e.alive && hypot(e.x - playerX, e.y - playerY) < 0.95f) {
                        damageEntity(e, 65, true)
                        spawnSparks(e.x, e.y, 0.4f, 0xFFFFD600.toInt(), 10)
                    }
                }
            }
        } else {
            val moveSpd = 4.2f * computedSpeedMult()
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

        // Weapon Bobbing
        if (movedDist > 0.002f) {
            weaponBobPhase += dt * (if (inVehicle) 18f else 9.5f)
            weaponBobAmount = min(1f, weaponBobAmount + dt * 6f)
        } else {
            weaponBobAmount = max(0f, weaponBobAmount - dt * 5f)
        }

        // Update station cooldowns
        for (st in stations) {
            if (st.cooldown > 0f) st.cooldown = max(0f, st.cooldown - dt)
        }

        // Update Pickups (auto-collect on proximity)
        var pi = pickups.size - 1
        while (pi >= 0) {
            val pk = pickups[pi]
            pk.phase += dt * 4.5f
            if (hypot(pk.x - playerX, pk.y - playerY) < 1.05f) {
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
                        showToast("+1 שלל סייבר (מכור בחנות!)", 0xFFD500F9.toInt())
                    }
                }
                audio.play(SfxType.PICKUP)
                pickups.removeAt(pi)
            }
            pi--
        }

        // Update 3D Hit Sparks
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

        // Update Wanted System (NCPD / MaxTac escalation & line-of-sight cooldown)
        if (wantedStars > 0) {
            val copsAlive = entities.count { it.alive && (it.role == EnemyRole.NCPD_OFFICER || it.role == EnemyRole.MAXTAC_ELITE) }
            val anySeesPlayer = !camoActive && entities.any {
                it.alive && (it.role == EnemyRole.NCPD_OFFICER || it.role == EnemyRole.MAXTAC_ELITE) && hasLineOfSight(it.x, it.y, playerX, playerY)
            }
            if (anySeesPlayer) {
                wantedPhase = WantedPhase.COMBAT_PURSUIT
                wantedDecayTimer = 7.5f
            } else {
                wantedPhase = WantedPhase.SEARCHING
                wantedDecayTimer -= dt
                if (wantedDecayTimer <= 0f) {
                    wantedPhase = WantedPhase.COOLDOWN_CLEAR
                    wantedHeat = max(0f, wantedHeat - dt * 14f)
                    if (wantedHeat < 10f) {
                        wantedHeat = 0f
                        wantedStars = 0
                        wantedPhase = WantedPhase.CLEAN
                        showToast("התחמקת מ-NCPD — מבוקשות נוקתה!", 0xFF00FF9C.toInt())
                    }
                }
            }
            ncpdSpawnTimer -= worldDt
            val maxCops = min(3, wantedStars)
            if (ncpdSpawnTimer <= 0f && copsAlive < maxCops) {
                ncpdSpawnTimer = 6.5f
                val role = if (wantedStars >= 5) EnemyRole.MAXTAC_ELITE else EnemyRole.NCPD_OFFICER
                val sx = if (playerX > 8f) 2.5f else 13.5f
                val sy = if (playerY > 8f) 2.5f else 13.5f
                spawnEntity(role, GangId.NCPD_CORP, sx, sy)
            }
        }

        // Update Enemy & Civilian AI
        var ei = entities.size - 1
        while (ei >= 0) {
            val e = entities[ei]
            if (e.hitFlash > 0f) e.hitFlash -= dt
            if (e.attackFlash > 0f) e.attackFlash -= dt

            if (!e.alive) {
                e.deathTimer -= dt
                if (e.deathTimer <= 0f) entities.removeAt(ei)
                ei--
                continue
            }

            // Quickhack DoTs / Debuffs
            if (e.burnTimer > 0f) {
                e.burnTimer -= worldDt
                if (Random.nextFloat() < worldDt * 3.5f) {
                    damageEntity(e, 8, false)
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
            val canSee = !camoActive && e.blindTimer <= 0f && hasLineOfSight(e.x, e.y, playerX, playerY)

            if (e.role == EnemyRole.CIVILIAN) {
                // Peaceful wandering civilian
                e.strafeTimer -= worldDt
                if (e.strafeTimer <= 0f) {
                    e.strafeTimer = 2.5f + Random.nextFloat() * 2f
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
                // Smart Combat AI (Melee Rusher vs Ranged Tactical Strafe)
                var mx = 0f
                var my = 0f
                val nxDir = dx / dist
                val nyDir = dy / dist

                if (e.role == EnemyRole.MELEE_RUSHER) {
                    if (dist > 1.25f) {
                        mx = nxDir * e.speed
                        my = nyDir * e.speed
                    }
                } else {
                    // Ranged tactical movement: keep ideal distance & strafe!
                    e.strafeTimer -= worldDt
                    if (e.strafeTimer <= 0f) {
                        e.strafeTimer = 1.4f + Random.nextFloat() * 1.4f
                        e.strafeDir = -e.strafeDir
                    }
                    if (!canSee || dist > 6.8f) {
                        mx = nxDir * e.speed
                        my = nyDir * e.speed
                    } else if (dist < 3.2f) {
                        mx = -nxDir * e.speed * 0.65f + (-nyDir) * e.strafeDir * e.speed * 0.6f
                        my = -nyDir * e.speed * 0.65f + nxDir * e.strafeDir * e.speed * 0.6f
                    } else {
                        mx = (-nyDir) * e.strafeDir * e.speed * 0.72f
                        my = nxDir * e.strafeDir * e.speed * 0.72f
                    }
                }

                val nex = e.x + mx * worldDt
                val ney = e.y + my * worldDt
                if (!isWall(nex, e.y, 0.32f)) e.x = nex
                if (!isWall(e.x, ney, 0.32f)) e.y = ney
                e.animTime += worldDt * (if (e.role == EnemyRole.MELEE_RUSHER) 8f else 5f)

                // Attack logic
                e.fireCooldown -= worldDt
                if (canSee && dist <= e.attackRange && e.fireCooldown <= 0f) {
                    e.fireCooldown = when (e.role) {
                        EnemyRole.MELEE_RUSHER -> 0.85f
                        EnemyRole.GANG_BOSS -> 0.75f
                        EnemyRole.MAXTAC_ELITE -> 0.55f
                        else -> 1.25f
                    }
                    e.attackFlash = 0.22f
                    if (e.role == EnemyRole.MELEE_RUSHER) {
                        audio.play(SfxType.MELEE)
                        damagePlayer(e.attackDamage)
                    } else {
                        audio.play(SfxType.PISTOL)
                        val accuracy = (0.72f - dist * 0.04f).coerceIn(0.25f, 0.75f)
                        if (Random.nextFloat() < accuracy) {
                            damagePlayer(e.attackDamage)
                        }
                    }
                }
            }
            ei--
        }
    }

    // ==================== RAYCASTING & HELPERS ====================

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
        val tex: IntArray,
        val scale: Float,
        val vOffsetPx: Int,
        val tintOverlay: Int,
        val hpRatio: Float
    )

    private data class RayHit(val dist: Float, val hitWall: Boolean, val hx: Float, val hy: Float)

    private fun castHitRay(ox: Float, oy: Float, dx: Float, dy: Float, maxDist: Float): RayHit {
        var dist = 0.05f
        val step = 0.08f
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
        return !hit.hitWall || hit.dist >= d - 0.2f
    }

    fun findTargetedEnemy(): Entity? {
        val dirX = cos(playerAngle)
        val dirY = sin(playerAngle)
        var best: Entity? = null
        var bestD = 14f
        for (e in entities) {
            if (!e.alive || e.role == EnemyRole.CIVILIAN) continue
            val ex = e.x - playerX
            val ey = e.y - playerY
            val proj = ex * dirX + ey * dirY
            if (proj <= 0.2f || proj >= bestD) continue
            val perp = abs(ex * (-dirY) + ey * dirX)
            if (perp < 0.85f && hasLineOfSight(playerX, playerY, e.x, e.y)) {
                bestD = proj
                best = e
            }
        }
        return best
    }

    fun nearestStation(): StationType? {
        var best: StationType? = null
        var bestD = 2.6f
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

    // ==================== DOOM 2.5D RENDERER (TEXTURES + BILLBOARDS + HUD WEAPON) ====================

    private fun shadeColor(argb: Int, factor: Float, rTint: Float, gTint: Float, bTint: Float): Int {
        val r = (((argb ushr 16) and 0xFF) * factor * rTint).toInt().coerceIn(0, 255)
        val g = (((argb ushr 8) and 0xFF) * factor * gTint).toInt().coerceIn(0, 255)
        val b = ((argb and 0xFF) * factor * bTint).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun renderFrame() {
        val dirX = cos(playerAngle)
        val dirY = sin(playerAngle)
        val fov = 0.66f
        val planeX = -dirY * fov
        val planeY = dirX * fov

        // Day/Night + Sandevistan color grading
        val hour = worldMinutes / 60f
        val isNight = hour < 6f || hour >= 19f
        var rTint = if (isNight) 0.92f else 1.12f
        var gTint = if (isNight) 0.94f else 1.08f
        var bTint = if (isNight) 1.12f else 0.96f
        if (sandyActive) {
            rTint *= 0.72f
            gTint *= 1.25f
            bTint *= 1.15f
        } else if (camoActive) {
            rTint *= 0.75f
            gTint *= 1.1f
            bTint *= 1.3f
        }

        val halfH = rh / 2
        val rayDirX0 = dirX - planeX
        val rayDirY0 = dirY - planeY
        val rayDirX1 = dirX + planeX
        val rayDirY1 = dirY + planeY

        // 1. Textured Floor & Ceiling (Doom-style flat casting)
        for (y in halfH + 1 until rh) {
            val p = y - halfH
            val rowDist = (0.5f * rh) / p
            val floorStepX = rowDist * (rayDirX1 - rayDirX0) / rw
            val floorStepY = rowDist * (rayDirY1 - rayDirY0) / rw
            var fx = playerX + rowDist * rayDirX0
            var fy = playerY + rowDist * rayDirY0
            val shade = (1f / (1f + rowDist * 0.13f)).coerceIn(0.18f, 1f)
            val ceilY = rh - 1 - y
            val rowOffFloor = y * rw
            val rowOffCeil = ceilY * rw

            for (x in 0 until rw) {
                val tx = (floor(fx * 64f).toInt()) and 63
                val ty = (floor(fy * 64f).toInt()) and 63
                val tIdx = (ty shl 6) + tx
                pixels[rowOffFloor + x] = shadeColor(art.floorTex[tIdx], shade, rTint, gTint, bTint)
                pixels[rowOffCeil + x] = shadeColor(art.ceilTex[tIdx], shade * 0.9f, rTint, gTint, bTint)
                fx += floorStepX
                fy += floorStepY
            }
        }
        // Horizon line
        val horOff = halfH * rw
        for (x in 0 until rw) pixels[horOff + x] = 0xFF0A0D18.toInt()

        // 2. Textured Walls (DDA Raycaster)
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
            while (hit == 0 && guard < 40) {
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

            val perpWallDist = (if (side == 0) sideDistX - deltaDistX else sideDistY - deltaDistY).coerceAtLeast(0.05f)
            zBuffer[x] = perpWallDist

            val lineHeight = (rh / perpWallDist).toInt()
            val drawStart = max(0, -lineHeight / 2 + halfH)
            val drawEnd = min(rh - 1, lineHeight / 2 + halfH)

            var wallX = if (side == 0) playerY + perpWallDist * rayDirY else playerX + perpWallDist * rayDirX
            wallX -= floor(wallX)

            var texX = (wallX * 64f).toInt().coerceIn(0, 63)
            if (side == 0 && rayDirX > 0f) texX = 63 - texX
            if (side == 1 && rayDirY < 0f) texX = 63 - texX

            val tex = art.wallTextures[hit.coerceIn(1, 5)]
            val step = 64f / lineHeight.coerceAtLeast(1)
            var texPos = (drawStart - halfH + lineHeight / 2) * step
            val shade = ((if (side == 1) 0.78f else 1f) / (1f + perpWallDist * 0.085f)).coerceIn(0.2f, 1f)

            for (y in drawStart..drawEnd) {
                val texY = texPos.toInt() and 63
                texPos += step
                pixels[y * rw + x] = shadeColor(tex[(texY shl 6) + texX], shade, rTint, gTint, bTint)
            }
        }

        // 3. Z-Buffered 2D Billboarded Sprites (Stations + Pickups + Enemies)


        val drawList = ArrayList<DrawSprite>(entities.size + pickups.size + stations.size)
        for (st in stations) {
            if (st.type == StationType.VEHICLE && inVehicle) continue
            val dx = st.x - playerX
            val dy = st.y - playerY
            val tex = art.stationSprites[st.type] ?: continue
            val sc = if (st.type == StationType.VEHICLE) 1.15f else 0.95f
            drawList.add(DrawSprite(st.x, st.y, dx * dx + dy * dy, tex, sc, 4, 0, -1f))
        }
        for (pk in pickups) {
            val dx = pk.x - playerX
            val dy = pk.y - playerY
            val tex = art.pickupSprites[pk.type] ?: continue
            val bob = (sin(pk.phase) * 5f).toInt()
            drawList.add(DrawSprite(pk.x, pk.y, dx * dx + dy * dy, tex, 0.52f, 28 + bob, 0, -1f))
        }
        for (e in entities) {
            val dx = e.x - playerX
            val dy = e.y - playerY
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
            val sc = if (e.role == EnemyRole.GANG_BOSS || e.role == EnemyRole.MAXTAC_ELITE) 1.18f else 0.96f
            val hpR = if (e.alive && e.role != EnemyRole.CIVILIAN) e.hp.toFloat() / e.maxHp else -1f
            drawList.add(DrawSprite(e.x, e.y, dx * dx + dy * dy, tex, sc, 4, tint, hpR))
        }

        drawList.sortByDescending { it.distSq }
        val invDet = 1f / (planeX * dirY - dirX * planeY)

        for (sp in drawList) {
            val sx = sp.x - playerX
            val sy = sp.y - playerY
            val transformX = invDet * (dirY * sx - dirX * sy)
            val transformY = invDet * (-planeY * sx + planeX * sy)
            if (transformY <= 0.16f) continue

            val screenX = ((rw / 2f) * (1f + transformX / transformY)).toInt()
            val spH = abs((rh / transformY) * sp.scale).toInt().coerceIn(2, rh * 2)
            val spW = spH
            val vMove = (sp.vOffsetPx / transformY).toInt()

            val drawStartY = max(0, -spH / 2 + halfH + vMove)
            val drawEndY = min(rh - 1, spH / 2 + halfH + vMove)
            val drawStartX = max(0, -spW / 2 + screenX)
            val drawEndX = min(rw - 1, spW / 2 + screenX)
            val shade = (1f / (1f + transformY * 0.08f)).coerceIn(0.28f, 1f)

            for (stripe in drawStartX..drawEndX) {
                if (transformY >= zBuffer[stripe]) continue
                val texX = ((stripe - (-spW / 2 + screenX)) * 32 / spW).coerceIn(0, 31)
                for (y in drawStartY..drawEndY) {
                    val d = y - vMove - halfH + spH / 2
                    val texY = (d * 32 / spH).coerceIn(0, 31)
                    val col = sp.tex[(texY shl 5) + texX]
                    if ((col ushr 24) == 0) continue
                    pixels[y * rw + stripe] = if (sp.tintOverlay != 0) {
                        blendHalf(col, sp.tintOverlay)
                    } else {
                        shadeColor(col, shade, rTint, gTint, bTint)
                    }
                }
            }

            // Floating pixel HP bar above enemy
            if (sp.hpRatio >= 0f && screenX in 12 until rw - 12) {
                val barW = (spW * 0.55f).toInt().coerceIn(10, 44)
                val barY = (drawStartY - 5).coerceIn(2, rh - 5)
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

        // 4. 3D Hit Sparks
        for (sk in sparks) {
            val sx = sk.x - playerX
            val sy = sk.y - playerY
            val transformX = invDet * (dirY * sx - dirX * sy)
            val transformY = invDet * (-planeY * sx + planeX * sy)
            if (transformY <= 0.15f) continue
            val scX = ((rw / 2f) * (1f + transformX / transformY)).toInt()
            val scY = (halfH + ((0.5f - sk.z) * rh / transformY)).toInt()
            if (scX in 2 until rw - 2 && scY in 2 until rh - 2 && transformY < zBuffer[scX]) {
                for (oy in -1..1) {
                    for (ox in -1..1) {
                        pixels[(scY + oy) * rw + (scX + ox)] = sk.color
                    }
                }
            }
        }

        // 5. Optional Neon Rain Overlay
        if (rainEnabled) {
            val tick = ((rainTick * 90f).toInt()) and 0x7FFF
            for (i in 0 until 45) {
                val rx = (i * 47 + tick * 2) % rw
                val ry = (i * 31 + tick * 5) % (rh - 6)
                for (k in 0..4) {
                    val px = (rx - k / 2).coerceIn(0, rw - 1)
                    val py = (ry + k).coerceIn(0, rh - 1)
                    pixels[py * rw + px] = blendHalf(pixels[py * rw + px], 0xFF55E8FF.toInt())
                }
            }
        }

        // 6. First-Person HUD Weapon (Stage 2) or Cyber-Car Dashboard
        if (inVehicle) {
            drawVehicleHud()
        } else {
            drawWeaponHud()
        }

        // 7. Crosshair & Hitmarker
        val cx = rw / 2
        val cy = rh / 2
        val chCol = if (hitMarkerTimer > 0f) 0xFFFF2A55.toInt() else 0xFF00F0FF.toInt()
        for (d in 3..7) {
            pixels[cy * rw + (cx - d)] = chCol
            pixels[cy * rw + (cx + d)] = chCol
            pixels[(cy - d) * rw + cx] = chCol
            pixels[(cy + d) * rw + cx] = chCol
        }
        if (hitMarkerTimer > 0f) {
            for (d in 2..6) {
                pixels[(cy - d) * rw + (cx - d)] = 0xFFFF2A55.toInt()
                pixels[(cy - d) * rw + (cx + d)] = 0xFFFF2A55.toInt()
                pixels[(cy + d) * rw + (cx - d)] = 0xFFFF2A55.toInt()
                pixels[(cy + d) * rw + (cx + d)] = 0xFFFF2A55.toInt()
            }
        }

        // 8. Hurt Red Vignette Flash
        if (hurtFlashTimer > 0f) {
            for (y in 0 until rh) {
                if (y < 8 || y > rh - 9) {
                    for (x in 0 until rw) pixels[y * rw + x] = blendHalf(pixels[y * rw + x], 0xFFFF0033.toInt())
                }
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

    private fun drawWeaponHud() {
        val w = currentWeapon()
        val sp = art.weaponSprites[w.type] ?: return
        val scale = 2
        val drawW = art.wpSize * scale
        val drawH = art.wpSize * scale

        val bobX = (sin(weaponBobPhase) * 9f * weaponBobAmount).toInt()
        val bobY = (abs(cos(weaponBobPhase)) * 7f * weaponBobAmount).toInt()
        val recoilY = (recoilAmount * 14f).toInt()
        val reloadDip = if (reloadTimer > 0f) (sin((reloadTimer / w.reloadSec) * PI).toFloat() * 44f).toInt() else 0

        val baseX = (rw - drawW) / 2 + bobX
        val baseY = rh - drawH + 10 + bobY + recoilY + reloadDip

        // Draw Muzzle Flash behind/above barrel on FIRE!
        if (muzzleFlashTimer > 0f) {
            val mfScale = 2
            val mfW = 32 * mfScale
            val mfX = (rw - mfW) / 2 + bobX
            val mfY = baseY - 22
            for (sy in 0 until 32) {
                for (sx in 0 until 32) {
                    val col = art.muzzleFlashSprite[sy * 32 + sx]
                    if ((col ushr 24) == 0) continue
                    for (dy in 0 until mfScale) {
                        for (dx in 0 until mfScale) {
                            val px = mfX + sx * mfScale + dx
                            val py = mfY + sy * mfScale + dy
                            if (px in 0 until rw && py in 0 until rh) pixels[py * rw + px] = col
                        }
                    }
                }
            }
        }

        // Draw Pixel-Art First-Person Weapon
        for (sy in 0 until art.wpSize) {
            for (sx in 0 until art.wpSize) {
                val col = sp[sy * art.wpSize + sx]
                if ((col ushr 24) == 0) continue
                for (dy in 0 until scale) {
                    for (dx in 0 until scale) {
                        val px = baseX + sx * scale + dx
                        val py = baseY + sy * scale + dy
                        if (px in 0 until rw && py in 0 until rh) pixels[py * rw + px] = col
                    }
                }
            }
        }
    }

    private fun drawVehicleHud() {
        // Retro cyberpunk dashboard & neon steering wheel
        val dashY = rh - 38
        for (y in dashY until rh) {
            for (x in 0 until rw) {
                pixels[y * rw + x] = when {
                    y == dashY || y == dashY + 1 -> 0xFF00E5FF.toInt()
                    y == dashY + 3 -> 0xFFFF2A85.toInt()
                    else -> 0xFF121626.toInt()
                }
            }
        }
        // Steering wheel ring
        val cx = rw / 2
        val cy = rh - 10
        val steer = moveStrafeInput * 0.45f
        for (a in 0 until 90) {
            val ang = a * (2f * PI.toFloat() / 90f) + steer
            val rx = (cx + cos(ang) * 28f).toInt()
            val ry = (cy + sin(ang) * 22f).toInt()
            for (oy in -2..2) {
                for (ox in -2..2) {
                    val px = rx + ox
                    val py = ry + oy
                    if (px in 0 until rw && py in 0 until rh) pixels[py * rw + px] = 0xFF2B354D.toInt()
                }
            }
        }
    }

    // ==================== HUD SNAPSHOT & PERSISTENCE ====================

    fun buildSnapshot(): HudSnapshot {
        val w = currentWeapon()
        val target = findTargetedEnemy()
        val hour = (worldMinutes / 60f).toInt() % 24
        val min = (worldMinutes % 60f).toInt()
        val timeStr = String.format(java.util.Locale.US, "%02d:%02d", hour, min)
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
            weaponName = w.name,
            weaponType = w.type,
            ammoInMag = w.ammoInMag,
            reserveAmmo = w.reserveAmmo,
            reloading = reloadTimer > 0f,
            wantedStars = wantedStars,
            wantedHeat = wantedHeat,
            wantedPhase = wantedPhase,
            inVehicle = inVehicle,
            vehicleSpeedKmh = (abs(vehicleSpeed) * 18f).roundToInt(),
            muted = audio.muted,
            rainEnabled = rainEnabled,
            timeOfDayStr = timeStr,
            isNight = hour < 6 || hour >= 19,
            activeGigTitle = activeGig.title,
            activeGigDesc = activeGig.desc,
            activeGigProgress = if (activeGig.completed) "הושלם ✓" else "${activeGig.progress}/${activeGig.goal}",
            nearStation = nearestStation(),
            targetedEnemyName = target?.role?.labelHe,
            targetedEnemyHp = target?.hp ?: 0,
            targetedEnemyMaxHp = target?.maxHp ?: 1,
            toastText = if (toastTimer > 0f) toastText else "",
            toastAccent = toastAccent,
            hpUpgradeLevel = hpUpgradeLevel,
            ramUpgradeLevel = ramUpgradeLevel,
            sandyUpgradeLevel = sandyUpgradeLevel,
            cyberCapacityUsed = cyberCapacityUsed(),
            cyberCapacityMax = cyberCapacityMax,
            playerDead = playerDead,
            revision = snapshotRevision
        )
    }

    fun saveProgress() {
        val sp = appContext.getSharedPreferences("cyberdoom_save", Context.MODE_PRIVATE)
        val ed = sp.edit()
        ed.putInt("credits", credits)
        ed.putInt("sc", streetCred)
        ed.putInt("scXp", scXp)
        ed.putInt("scrap", scrapCount)
        ed.putInt("medkits", medkits)
        ed.putInt("kills", kills)
        ed.putInt("hpUpg", hpUpgradeLevel)
        ed.putInt("ramUpg", ramUpgradeLevel)
        ed.putInt("sandyUpg", sandyUpgradeLevel)
        ed.putInt("capMax", cyberCapacityMax)
        for (w in weapons) ed.putBoolean("w_${w.type.name}", w.owned)
        for (c in cyberware) {
            ed.putBoolean("c_o_${c.id}", c.owned)
            ed.putBoolean("c_e_${c.id}", c.equipped)
        }
        for (g in gangs) ed.putInt("g_${g.id.name}", g.rep)
        ed.apply()
    }

    private fun loadProgress() {
        try {
        val sp = appContext.getSharedPreferences("cyberdoom_save", Context.MODE_PRIVATE)
        if (!sp.contains("credits")) return
        credits = sp.getInt("credits", 450)
        streetCred = sp.getInt("sc", 1)
        scXp = sp.getInt("scXp", 0)
        scrapCount = sp.getInt("scrap", 0)
        medkits = sp.getInt("medkits", 2)
        kills = sp.getInt("kills", 0)
        hpUpgradeLevel = sp.getInt("hpUpg", 0)
        ramUpgradeLevel = sp.getInt("ramUpg", 0)
        sandyUpgradeLevel = sp.getInt("sandyUpg", 0)
        cyberCapacityMax = sp.getInt("capMax", 45)
        for (w in weapons) w.owned = sp.getBoolean("w_${w.type.name}", w.owned)
        for (c in cyberware) {
            c.owned = sp.getBoolean("c_o_${c.id}", c.owned)
            c.equipped = sp.getBoolean("c_e_${c.id}", c.equipped)
        }
        for (g in gangs) g.rep = sp.getInt("g_${g.id.name}", g.rep)
        } catch (_: Throwable) {
        }
    }
}
