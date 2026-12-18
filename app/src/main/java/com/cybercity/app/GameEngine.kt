package com.cybercity.app

import android.content.Context
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.Locale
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

enum class VehicleModel(
    val titleHe: String,
    val descHe: String,
    val price: Int,
    val maxSpeed: Float,
    val accel: Float,
    val bodyR: Int,
    val bodyG: Int,
    val bodyB: Int,
    val accentR: Int,
    val accentG: Int,
    val accentB: Int,
    val isBike: Boolean = false
) {
    QUADRA_VTECH(
        "Quadra Turbo-R V-Tech",
        "מכונית שרירים סייבר • מאוזנת ומהירה",
        0, 9.2f, 13.0f,
        36, 38, 52, 0, 235, 255
    ),
    RAYFIELD_CALIBURN(
        "Rayfield Caliburn",
        "הייפר-קאר לבן-זהב • מהירות שיא",
        420, 11.4f, 16.5f,
        228, 232, 240, 255, 200, 40
    ),
    NCPD_INTERCEPTOR(
        "ניידת NCPD Interceptor",
        "משוריינת עם צ'קלקה • נזק ניגוח כפול",
        360, 10.0f, 14.0f,
        26, 34, 54, 40, 145, 255
    ),
    YAIBA_KUSANAGI(
        "אופנוע Yaiba Kusanagi",
        "אופנוע ניאון אדום • תמרון חד וניטרו",
        300, 11.8f, 18.0f,
        215, 28, 52, 0, 245, 255,
        isBike = true
    )
}

enum class VehicleView { FRONT, SIDE, REAR }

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
    SHOP("שוק שחור / מוסך"),
    TERMINAL("טרמינל אבטחה (RAM)"),
    VEHICLE("רכב סייבר")
}

data class Station(
    val type: StationType,
    var x: Float,
    var y: Float,
    var facingAngle: Float = -PI.toFloat() * 0.75f,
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
    val reserveAmmo: Int = 60,
    val reloading: Boolean = false,
    val wantedStars: Int = 0,
    val wantedHeat: Float = 0f,
    val wantedPhase: WantedPhase = WantedPhase.CLEAN,
    val inVehicle: Boolean = false,
    val activeVehicle: VehicleModel = VehicleModel.QUADRA_VTECH,
    val vehicleSpeedKmh: Int = 0,
    val nitroActive: Boolean = false,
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
    PICKUP, HACK, INSTALL, HURT, CAR_REV, NITRO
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
                        SfxType.CAR_REV -> 0.32f
                        SfxType.NITRO -> 0.40f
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
                val lpAlpha = if (sandy) 0.08f else 0.72f

                for (i in 0 until chunkSize) {
                    rng = rng xor (rng shl 13)
                    rng = rng xor (rng ushr 17)
                    rng = rng xor (rng shl 5)
                    val noise = ((rng and 0xFFFF) / 32768f) - 1f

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
                    val snare = if (snareEnv > 0f) noise * snareEnv * 0.45f else 0f

                    val musicSample = sawBass * 0.14f + sqArp * 0.055f + kick * 0.22f + snare * 0.14f
                    lpState += lpAlpha * (musicSample - lpState)
                    var sample = lpState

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
                            SfxType.HIT -> sin(2.0 * PI * (520.0 - 220.0 * u) * t).toFloat() * env * 0.55f
                            SfxType.KILL -> {
                                val f = if (u < 0.5f) 440.0 else 660.0
                                sin(2.0 * PI * f * t).toFloat() * env * 0.5f
                            }
                            SfxType.PICKUP -> sin(2.0 * PI * (520.0 + 480.0 * u) * t).toFloat() * env * 0.45f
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
                            SfxType.INSTALL -> sin(2.0 * PI * (220.0 + 660.0 * u) * t).toFloat() * sin(PI * u).toFloat() * 0.55f
                            SfxType.HURT -> sin(2.0 * PI * (140.0 - 70.0 * u) * t).toFloat() * env * 0.7f + noise * env * 0.3f
                            SfxType.CAR_REV -> {
                                val f = 68.0 + 145.0 * sin(PI * u)
                                ((t * f % 1.0).toFloat() * 2f - 1f) * env * 0.50f
                            }
                            SfxType.NITRO -> {
                                val roar = noise * sin(PI * u).toFloat() * 0.6f
                                val whine = sin(2.0 * PI * (180.0 + 520.0 * u) * t).toFloat() * env * 0.42f
                                roar + whine
                            }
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

// ==================== HIGH-RES PROCEDURAL DOOM + VEHICLE ART GENERATOR ====================

data class Tex2D(val w: Int, val h: Int, val pixels: IntArray)

class ProceduralArt {
    val texSize = 64
    val wallTextures = Array(6) { IntArray(texSize * texSize) }
    val floorTex = IntArray(texSize * texSize)
    val ceilTex = IntArray(texSize * texSize)

    val spSize = 32
    val enemySprites = HashMap<Pair<EnemyRole, Int>, Tex2D>()
    val pickupSprites = HashMap<PickupType, Tex2D>()
    val stationSprites = HashMap<StationType, Tex2D>()

    // HIGH-QUALITY 128x80 MULTI-ANGLE VEHICLE TEXTURES (4 models x 3 angles = 12 textures!)
    val vehicleTextures = HashMap<Pair<VehicleModel, VehicleView>, Tex2D>()

    val wpSize = 64
    val weaponSprites = HashMap<WeaponType, IntArray>()
    val muzzleFlashSprite = IntArray(32 * 32)

    init {
        buildWallTextures()
        buildFloorAndCeiling()
        buildEnemySprites()
        buildPickupSprites()
        buildStationSprites()
        buildHighResVehicleTextures()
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

    private fun fillRectSq(buf: IntArray, size: Int, x0: Int, y0: Int, rw: Int, rh: Int, col: Int) =
        fillRect(buf, size, size, x0, y0, rw, rh, col)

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
            val spec = max(0f, 1f - abs(t - specularRow) * 7.5f) * 58f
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
                    r = (r * 0.55f).toInt(); g = (g * 0.55f).toInt(); b = (b * 0.55f).toInt()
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
                        if (spoke > 0.72f) rgb(165, 178, 196)
                        else if (dx > 0 && d < radius * 0.50f) rgb(235, 45, 55)
                        else rgb(32, 36, 46)
                    }
                    else -> rgb(210, 220, 235)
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
            val isPolice = model == VehicleModel.NCPD_INTERCEPTOR

            // ---------- 1. FRONT VIEW (128x80) ----------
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
                    for (ty in 48..70 step 4) fillRect(buf, w, h, 56, ty, 16, 1, rgb(36, 40, 48))
                    fillGradientRect(buf, w, h, 47, 26, 5, 36, 175, 185, 200, 90, 96, 110, 0.3f)
                    fillGradientRect(buf, w, h, 76, 26, 5, 36, 175, 185, 200, 90, 96, 110, 0.3f)
                    fillTrapezoid(buf, w, h, 12, 30, 52f, 76f, 38f, 90f, 22, 48, 72, 10, 22, 38, glassSheen = true)
                    fillTrapezoid(buf, w, h, 28, 52, 36f, 92f, 44f, 84f, br, bg, bb, (br * 0.55f).toInt(), (bg * 0.55f).toInt(), (bb * 0.55f).toInt())
                    fillRect(buf, w, h, 24, 24, 80, 4, rgb(42, 46, 56))
                    fillRect(buf, w, h, 22, 23, 10, 6, accentCol)
                    fillRect(buf, w, h, 96, 23, 10, 6, accentCol)
                    drawGlowLight(buf, w, h, 51, 38, 8, 4, rgb(255, 255, 255), accentCol)
                    drawGlowLight(buf, w, h, 77, 38, 8, 4, rgb(255, 255, 255), accentCol)
                    fillRect(buf, w, h, 58, 44, 12, 2, rgb(255, 220, 60))
                } else {
                    fillGradientRect(buf, w, h, 14, 52, 18, 21, 22, 24, 30, 12, 13, 18, 0.15f)
                    fillGradientRect(buf, w, h, 96, 52, 18, 21, 22, 24, 30, 12, 13, 18, 0.15f)
                    fillRect(buf, w, h, 18, 30, 11, 5, shadeRgb(br, bg, bb, 0.85f))
                    fillRect(buf, w, h, 99, 30, 11, 5, shadeRgb(br, bg, bb, 0.85f))
                    fillRect(buf, w, h, 18, 34, 10, 1, accentCol)
                    fillRect(buf, w, h, 100, 34, 10, 1, accentCol)

                    if (isPolice) {
                        fillRect(buf, w, h, 44, 11, 40, 5, rgb(30, 34, 42))
                        drawGlowLight(buf, w, h, 51, 13, 8, 3, rgb(255, 230, 230), rgb(255, 25, 55))
                        drawGlowLight(buf, w, h, 77, 13, 8, 3, rgb(230, 245, 255), rgb(30, 140, 255))
                    }

                    fillTrapezoid(buf, w, h, 16, 22, 36f, 92f, 30f, 98f, br, bg, bb, (br * 0.85f).toInt(), (bg * 0.85f).toInt(), (bb * 0.85f).toInt())
                    fillTrapezoid(buf, w, h, 21, 37, 32f, 96f, 22f, 106f, 24, 56, 86, 10, 20, 36, glassSheen = true)
                    fillTrapezoid(buf, w, h, 37, 49, 18f, 110f, 11f, 117f,
                        min(255, br + 24), min(255, bg + 24), min(255, bb + 24),
                        (br * 0.72f).toInt(), (bg * 0.72f).toInt(), (bb * 0.72f).toInt()
                    )
                    fillRect(buf, w, h, 38, 40, 16, 5, rgb(18, 20, 28))
                    fillRect(buf, w, h, 74, 40, 16, 5, rgb(18, 20, 28))
                    fillRect(buf, w, h, 40, 42, 12, 1, accentCol)
                    fillRect(buf, w, h, 76, 42, 12, 1, accentCol)

                    fillGradientRect(buf, w, h, 10, 48, 108, 17, br, bg, bb, (br * 0.5f).toInt(), (bg * 0.5f).toInt(), (bb * 0.5f).toInt(), 0.25f)
                    if (isPolice) {
                        fillRect(buf, w, h, 42, 38, 44, 11, rgb(225, 232, 242))
                        fillRect(buf, w, h, 40, 47, 4, 21, rgb(90, 100, 116))
                        fillRect(buf, w, h, 84, 47, 4, 21, rgb(90, 100, 116))
                        fillRect(buf, w, h, 40, 53, 48, 3, rgb(110, 122, 138))
                    }

                    fillRect(buf, w, h, 36, 54, 56, 10, rgb(12, 14, 20))
                    for (gx in 38..90 step 4) fillRect(buf, w, h, gx, 55, 1, 8, rgb(28, 34, 46))
                    for (gy in 56..62 step 3) fillRect(buf, w, h, 37, gy, 54, 1, rgb(28, 34, 46))

                    fillRect(buf, w, h, 12, 65, 104, 3, rgb(20, 24, 32))
                    fillRect(buf, w, h, 16, 66, 96, 1, accentCol)
                    drawGlowLight(buf, w, h, 24, 52, 11, 3, rgb(255, 255, 255), accentCol)
                    drawGlowLight(buf, w, h, 104, 52, 11, 3, rgb(255, 255, 255), accentCol)
                    fillRect(buf, w, h, 60, 50, 8, 3, accentCol)
                }
                vehicleTextures[model to VehicleView.FRONT] = Tex2D(w, h, buf)
            }

            // ---------- 2. SIDE VIEW (128x80) ----------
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
                    fillRect(buf, w, h, 46, 52, 32, 8, rgb(125, 138, 156))
                    fillTrapezoid(buf, w, h, 24, 48, 76f, 102f, 44f, 114f, br, bg, bb, (br * 0.65f).toInt(), (bg * 0.65f).toInt(), (bb * 0.65f).toInt())
                    fillTrapezoid(buf, w, h, 30, 44, 18f, 52f, 26f, 66f, br, bg, bb, (br * 0.7f).toInt(), (bg * 0.7f).toInt(), (bb * 0.7f).toInt())
                    fillTrapezoid(buf, w, h, 16, 28, 76f, 88f, 84f, 104f, 24, 62, 92, 12, 24, 40, glassSheen = true)
                    fillRect(buf, w, h, 42, 36, 26, 7, rgb(22, 22, 28))
                    fillRect(buf, w, h, 30, 43, 74, 2, accentCol)
                    drawGlowLight(buf, w, h, 112, 38, 6, 3, rgb(255, 255, 255), accentCol)
                    drawGlowLight(buf, w, h, 18, 34, 5, 3, rgb(255, 180, 180), rgb(255, 25, 45))
                } else {
                    fillRect(buf, w, h, 7, 29, 16, 4, shadeRgb(br, bg, bb, 0.75f))
                    fillRect(buf, w, h, 12, 33, 4, 7, rgb(24, 26, 34))

                    if (isPolice) {
                        fillRect(buf, w, h, 52, 13, 18, 5, rgb(32, 36, 46))
                        drawGlowLight(buf, w, h, 57, 15, 5, 3, rgb(255, 220, 220), rgb(255, 25, 55))
                        drawGlowLight(buf, w, h, 66, 15, 5, 3, rgb(220, 245, 255), rgb(35, 145, 255))
                    }

                    fillTrapezoid(buf, w, h, 18, 38, 36f, 76f, 20f, 96f, br, bg, bb, (br * 0.8f).toInt(), (bg * 0.8f).toInt(), (bb * 0.8f).toInt())
                    fillTrapezoid(buf, w, h, 21, 37, 40f, 74f, 29f, 91f, 26, 58, 88, 10, 20, 36, glassSheen = true)
                    fillRect(buf, w, h, 59, 21, 3, 16, rgb(22, 26, 34))

                    fillTrapezoid(buf, w, h, 37, 50, 10f, 115f, 8f, 121f,
                        min(255, br + 22), min(255, bg + 22), min(255, bb + 22),
                        (br * 0.75f).toInt(), (bg * 0.75f).toInt(), (bb * 0.75f).toInt()
                    )
                    fillGradientRect(buf, w, h, 8, 49, 113, 14, br, bg, bb, (br * 0.45f).toInt(), (bg * 0.45f).toInt(), (bb * 0.45f).toInt(), 0.22f)

                    if (isPolice) {
                        fillGradientRect(buf, w, h, 42, 39, 38, 22, 232, 238, 245, 180, 190, 205, 0.25f)
                        fillRect(buf, w, h, 48, 47, 26, 4, rgb(35, 115, 255))
                    }

                    fillRect(buf, w, h, 44, 38, 1, 23, rgb(18, 20, 28))
                    fillRect(buf, w, h, 78, 38, 1, 23, rgb(18, 20, 28))
                    fillRect(buf, w, h, 28, 47, 14, 7, rgb(14, 16, 24))
                    fillRect(buf, w, h, 10, 52, 108, 2, accentCol)
                    fillRect(buf, w, h, 10, 62, 108, 3, rgb(18, 20, 28))

                    fillRect(buf, w, h, 16, 47, 28, 18, rgb(10, 12, 18))
                    fillRect(buf, w, h, 84, 47, 28, 18, rgb(10, 12, 18))
                    drawDetailedWheel(buf, w, h, 30, 59, 13, ar, ag, ab)
                    drawDetailedWheel(buf, w, h, 98, 59, 13, ar, ag, ab)

                    drawGlowLight(buf, w, h, 118, 47, 5, 3, rgb(255, 255, 255), accentCol)
                    drawGlowLight(buf, w, h, 10, 45, 5, 3, rgb(255, 190, 190), rgb(255, 25, 55))
                }
                vehicleTextures[model to VehicleView.SIDE] = Tex2D(w, h, buf)
            }

            // ---------- 3. REAR VIEW (128x80) ----------
            run {
                val buf = IntArray(w * h)
                fillRect(buf, w, h, 14, 70, 100, 7, rgb(8, 10, 16))
                for (x in 20..108) {
                    val edge = 1f - abs(x - 64f) / 48f
                    setPx(buf, w, h, x, 73, shadeRgb(255, 30, 60, 0.35f + edge * 0.65f))
                    setPx(buf, w, h, x, 74, shadeRgb(ar, ag, ab, 0.25f + edge * 0.45f))
                }

                if (model.isBike) {
                    fillGradientRect(buf, w, h, 48, 44, 32, 29, 20, 22, 28, 10, 12, 16, 0.2f)
                    fillTrapezoid(buf, w, h, 24, 46, 44f, 84f, 36f, 92f, br, bg, bb, (br * 0.55f).toInt(), (bg * 0.55f).toInt(), (bb * 0.55f).toInt())
                    drawGlowLight(buf, w, h, 64, 33, 18, 3, rgb(255, 210, 210), rgb(255, 25, 55))
                    drawGlowLight(buf, w, h, 42, 54, 4, 4, rgb(255, 200, 90), rgb(255, 85, 20))
                    drawGlowLight(buf, w, h, 86, 54, 4, 4, rgb(255, 200, 90), rgb(255, 85, 20))
                } else {
                    fillGradientRect(buf, w, h, 12, 52, 20, 21, 20, 22, 28, 10, 12, 16, 0.15f)
                    fillGradientRect(buf, w, h, 96, 52, 20, 21, 20, 22, 28, 10, 12, 16, 0.15f)

                    if (isPolice) {
                        fillRect(buf, w, h, 44, 11, 40, 5, rgb(30, 34, 42))
                        drawGlowLight(buf, w, h, 51, 13, 8, 3, rgb(255, 230, 230), rgb(255, 25, 55))
                        drawGlowLight(buf, w, h, 77, 13, 8, 3, rgb(230, 245, 255), rgb(30, 140, 255))
                    }

                    fillTrapezoid(buf, w, h, 16, 36, 34f, 94f, 20f, 108f, br, bg, bb, (br * 0.7f).toInt(), (bg * 0.7f).toInt(), (bb * 0.7f).toInt())
                    fillTrapezoid(buf, w, h, 20, 35, 38f, 90f, 28f, 100f, 16, 22, 32, 8, 10, 16)
                    for (ly in 23..33 step 3) fillRect(buf, w, h, 34, ly, 60, 1, rgb(42, 48, 60))

                    fillRect(buf, w, h, 14, 34, 100, 4, shadeRgb(br, bg, bb, 0.88f))
                    fillRect(buf, w, h, 16, 34, 96, 1, accentCol)

                    fillGradientRect(buf, w, h, 10, 38, 108, 28, br, bg, bb, (br * 0.45f).toInt(), (bg * 0.45f).toInt(), (bb * 0.45f).toInt(), 0.25f)
                    fillRect(buf, w, h, 22, 56, 84, 11, rgb(14, 16, 22))
                    for (fx in 36..92 step 10) fillRect(buf, w, h, fx, 57, 2, 9, rgb(34, 38, 48))

                    fillRect(buf, w, h, 14, 42, 100, 7, rgb(18, 10, 16))
                    drawGlowLight(buf, w, h, 32, 45, 16, 3, rgb(255, 220, 220), rgb(255, 20, 55))
                    drawGlowLight(buf, w, h, 64, 45, 20, 2, rgb(255, 120, 140), rgb(255, 20, 55))
                    drawGlowLight(buf, w, h, 96, 45, 16, 3, rgb(255, 220, 220), rgb(255, 20, 55))

                    fillRect(buf, w, h, 54, 51, 20, 6, rgb(12, 24, 34))
                    fillRect(buf, w, h, 56, 53, 16, 2, accentCol)

                    drawGlowLight(buf, w, h, 28, 62, 4, 3, rgb(180, 240, 255), accentCol)
                    drawGlowLight(buf, w, h, 38, 62, 4, 3, rgb(180, 240, 255), accentCol)
                    drawGlowLight(buf, w, h, 90, 62, 4, 3, rgb(180, 240, 255), accentCol)
                    drawGlowLight(buf, w, h, 100, 62, 4, 3, rgb(180, 240, 255), accentCol)
                }
                vehicleTextures[model to VehicleView.REAR] = Tex2D(w, h, buf)
            }
        }
    }

    private fun buildWallTextures() {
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
                        0 -> rgb(0, 225, 255)
                        1 -> rgb(255, 45, 145)
                        2 -> rgb(255, 200, 60)
                        else -> rgb(16, 24, 38)
                    }
                    if (wy == 3 || wx == 3) c = rgb(40, 50, 70)
                }
                if (y in 58..63) {
                    c = if ((x + y) % 8 < 4) rgb(40, 44, 54) else rgb(26, 28, 36)
                }
                w1[y * 64 + x] = c
            }
        }

        val w2 = wallTextures[2]
        for (y in 0 until 64) {
            for (x in 0 until 64) {
                val n = (hash(x, y, 2) and 23) - 11
                var c = rgb(62 + n, 65 + n, 72 + n)
                if (y == 0 || y == 32 || x == 0 || x == 32) c = rgb(36, 38, 44)
                if (abs((x - 20) - (y / 2)) <= 0 && y in 6..42) c = rgb(22, 22, 26)
                if (abs((x - 45) + (y / 3)) <= 0 && y in 18..50) c = rgb(22, 22, 26)
                if (x in 10..24 && y in 10..22) {
                    c = if (y % 3 == 0) rgb(18, 20, 24) else rgb(48, 52, 60)
                }
                if (y in 54..61) {
                    c = if (((x + y) / 5) % 2 == 0) rgb(235, 195, 25) else rgb(24, 24, 28)
                }
                w2[y * 64 + x] = c
            }
        }

        val w3 = wallTextures[3]
        for (y in 0 until 64) {
            for (x in 0 until 64) {
                val n = (hash(x, y, 3) and 11) - 5
                var c = rgb(18 + n, 14 + n, 30 + n)
                if (x in 3..60 && y in 6..52) {
                    c = when {
                        x == 3 || x == 60 || y == 6 || y == 52 -> rgb(255, 30, 150)
                        x == 5 || x == 58 || y == 8 || y == 50 -> rgb(0, 235, 255)
                        y % 2 == 0 -> rgb(24, 14, 44)
                        else -> rgb(16, 10, 32)
                    }
                }
                w3[y * 64 + x] = c
            }
        }
        fillRectSq(w3, 64, 12, 16, 40, 6, rgb(255, 50, 170))
        fillRectSq(w3, 64, 16, 26, 32, 4, rgb(0, 240, 255))
        fillRectSq(w3, 64, 14, 34, 14, 10, rgb(255, 220, 40))
        fillRectSq(w3, 64, 32, 34, 18, 4, rgb(0, 255, 160))
        fillRectSq(w3, 64, 32, 40, 12, 4, rgb(255, 60, 140))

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
        fillRectSq(w5, 64, 28, 16, 8, 32, rgb(0, 250, 255))
        fillRectSq(w5, 64, 16, 28, 32, 8, rgb(0, 250, 255))
        wallTextures[0] = wallTextures[2]
    }

    private fun buildFloorAndCeiling() {
        for (y in 0 until 64) {
            for (x in 0 until 64) {
                val n = (hash(x, y, 10) and 15) - 7
                var f = rgb(28 + n, 30 + n, 36 + n)
                if (x == 0 || y == 0) f = rgb(18, 42, 56)
                if (x == 32 && y % 16 < 8) f = rgb(190, 165, 40)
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
                    fillRectSq(sp, 32, 4, 24, 24, 6, armor)
                    fillRectSq(sp, 32, 8, 23, 12, 3, primary)
                    fillRectSq(sp, 32, 22, 25, 5, 4, skin)
                    fillRectSq(sp, 32, 10, 28, 12, 2, rgb(160, 15, 25))
                } else {
                    val walkShift = if (frame == 0) -1 else if (frame == 1) 1 else 0
                    val isHeavy = role == EnemyRole.GANG_BOSS || role == EnemyRole.MAXTAC_ELITE
                    val bodyW = if (isHeavy) 14 else 10
                    val bodyX = 16 - bodyW / 2

                    fillRectSq(sp, 32, 12, 3, 8, 7, skin)
                    fillRectSq(sp, 32, 11, 2, 10, 3, if (role == EnemyRole.CIVILIAN) rgb(50, 40, 35) else primary)
                    fillRectSq(sp, 32, 12, 5, 8, 2, if (role == EnemyRole.CIVILIAN) rgb(30, 30, 35) else rgb(0, 245, 255))

                    fillRectSq(sp, 32, bodyX, 10, bodyW, 11, armor)
                    fillRectSq(sp, 32, bodyX + 1, 11, bodyW - 2, 2, primary)
                    fillRectSq(sp, 32, 14, 14, 4, 5, primary)

                    fillRectSq(sp, 32, 11, 21 + max(0, walkShift), 4, 9, rgb(22, 24, 34))
                    fillRectSq(sp, 32, 17, 21 + max(0, -walkShift), 4, 9, rgb(22, 24, 34))
                    fillRectSq(sp, 32, 10, 29, 5, 2, primary)
                    fillRectSq(sp, 32, 17, 29, 5, 2, primary)

                    if (role == EnemyRole.MELEE_RUSHER) {
                        val slashY = if (frame == 2) 8 else 14
                        fillRectSq(sp, 32, bodyX - 4, slashY, 4, 8, armor)
                        fillRectSq(sp, 32, bodyX + bodyW, slashY, 4, 8, armor)
                        fillRectSq(sp, 32, bodyX - 6, slashY - 2, 2, 10, rgb(255, 50, 30))
                        fillRectSq(sp, 32, bodyX + bodyW + 4, slashY - 2, 2, 10, rgb(255, 50, 30))
                    } else if (role != EnemyRole.CIVILIAN) {
                        fillRectSq(sp, 32, bodyX - 3, 12, 3, 8, armor)
                        fillRectSq(sp, 32, bodyX + bodyW, 11, 5, 4, armor)
                        fillRectSq(sp, 32, bodyX + bodyW + 2, 11, 6, 3, rgb(180, 195, 210))
                        if (frame == 2) {
                            fillRectSq(sp, 32, bodyX + bodyW + 6, 9, 5, 7, rgb(255, 235, 80))
                            fillRectSq(sp, 32, bodyX + bodyW + 7, 10, 3, 5, rgb(255, 255, 255))
                        }
                    } else {
                        fillRectSq(sp, 32, bodyX - 3, 11 + walkShift, 3, 9, armor)
                        fillRectSq(sp, 32, bodyX + bodyW, 11 - walkShift, 3, 9, armor)
                    }
                }
                enemySprites[role to frame] = Tex2D(32, 32, sp)
            }
        }
    }

    private fun buildPickupSprites() {
        val c = IntArray(spSize * spSize)
        fillRectSq(c, 32, 8, 12, 16, 12, rgb(255, 200, 25))
        fillRectSq(c, 32, 10, 14, 12, 8, rgb(40, 32, 10))
        fillRectSq(c, 32, 12, 16, 8, 4, rgb(255, 235, 90))
        pickupSprites[PickupType.CREDITS] = Tex2D(32, 32, c)

        val a = IntArray(spSize * spSize)
        fillRectSq(a, 32, 7, 13, 18, 13, rgb(30, 95, 50))
        fillRectSq(a, 32, 9, 15, 14, 3, rgb(0, 255, 120))
        fillRectSq(a, 32, 11, 20, 3, 4, rgb(240, 200, 60))
        fillRectSq(a, 32, 16, 20, 3, 4, rgb(240, 200, 60))
        pickupSprites[PickupType.AMMO] = Tex2D(32, 32, a)

        val m = IntArray(spSize * spSize)
        fillRectSq(m, 32, 8, 13, 16, 13, rgb(235, 240, 248))
        fillRectSq(m, 32, 14, 15, 4, 9, rgb(255, 35, 65))
        fillRectSq(m, 32, 11, 18, 10, 3, rgb(255, 35, 65))
        pickupSprites[PickupType.MEDKIT] = Tex2D(32, 32, m)

        val s = IntArray(spSize * spSize)
        fillRectSq(s, 32, 9, 13, 14, 12, rgb(165, 55, 255))
        fillRectSq(s, 32, 11, 15, 10, 8, rgb(32, 16, 52))
        fillRectSq(s, 32, 13, 17, 6, 4, rgb(0, 240, 255))
        pickupSprites[PickupType.SCRAP] = Tex2D(32, 32, s)
    }

    private fun buildStationSprites() {
        val r = IntArray(spSize * spSize)
        fillRectSq(r, 32, 5, 4, 22, 26, rgb(22, 46, 58))
        fillRectSq(r, 32, 7, 6, 18, 12, rgb(8, 22, 32))
        fillRectSq(r, 32, 14, 7, 4, 10, rgb(0, 245, 255))
        fillRectSq(r, 32, 11, 10, 10, 4, rgb(0, 245, 255))
        fillRectSq(r, 32, 8, 20, 16, 8, rgb(42, 74, 88))
        stationSprites[StationType.RIPPERDOC] = Tex2D(32, 32, r)

        val sh = IntArray(spSize * spSize)
        fillRectSq(sh, 32, 4, 5, 24, 25, rgb(48, 32, 18))
        fillRectSq(sh, 32, 6, 7, 20, 11, rgb(24, 14, 10))
        fillRectSq(sh, 32, 8, 11, 16, 4, rgb(255, 185, 20))
        fillRectSq(sh, 32, 10, 15, 4, 3, rgb(255, 185, 20))
        fillRectSq(sh, 32, 6, 20, 20, 3, rgb(255, 120, 20))
        stationSprites[StationType.SHOP] = Tex2D(32, 32, sh)

        val t = IntArray(spSize * spSize)
        fillRectSq(t, 32, 8, 6, 16, 24, rgb(22, 32, 28))
        fillRectSq(t, 32, 10, 8, 12, 10, rgb(6, 24, 14))
        fillRectSq(t, 32, 11, 10, 10, 2, rgb(0, 255, 120))
        fillRectSq(t, 32, 11, 14, 7, 2, rgb(0, 255, 120))
        fillRectSq(t, 32, 14, 2, 4, 4, rgb(0, 255, 170))
        stationSprites[StationType.TERMINAL] = Tex2D(32, 32, t)
    }

    private fun buildWeaponSprites() {
        val p = IntArray(wpSize * wpSize)
        fillRectSq(p, 64, 25, 14, 14, 28, rgb(28, 32, 42))
        fillRectSq(p, 64, 27, 12, 10, 24, rgb(48, 56, 72))
        fillRectSq(p, 64, 29, 10, 6, 4, rgb(16, 18, 24))
        fillRectSq(p, 64, 28, 14, 8, 3, rgb(110, 125, 145))
        fillRectSq(p, 64, 26, 18, 2, 4, rgb(0, 245, 255))
        fillRectSq(p, 64, 36, 18, 2, 4, rgb(0, 245, 255))
        fillRectSq(p, 64, 31, 16, 2, 3, rgb(255, 95, 30))
        fillRectSq(p, 64, 25, 26, 14, 2, rgb(0, 220, 255))
        fillRectSq(p, 64, 24, 40, 16, 24, rgb(32, 30, 38))
        fillRectSq(p, 64, 22, 44, 20, 20, rgb(46, 42, 54))
        fillRectSq(p, 64, 26, 46, 12, 4, rgb(75, 70, 90))
        weaponSprites[WeaponType.UNITY_M10] = p

        val sg = IntArray(wpSize * wpSize)
        fillRectSq(sg, 64, 20, 10, 10, 34, rgb(34, 38, 46))
        fillRectSq(sg, 64, 34, 10, 10, 34, rgb(34, 38, 46))
        fillRectSq(sg, 64, 22, 12, 6, 26, rgb(65, 72, 85))
        fillRectSq(sg, 64, 36, 12, 6, 26, rgb(65, 72, 85))
        fillRectSq(sg, 64, 18, 30, 28, 12, rgb(55, 36, 22))
        fillRectSq(sg, 64, 22, 34, 20, 3, rgb(255, 165, 20))
        fillRectSq(sg, 64, 24, 42, 16, 22, rgb(36, 34, 42))
        weaponSprites[WeaponType.SHOTGUN] = sg

        val tr = IntArray(wpSize * wpSize)
        fillRectSq(tr, 64, 22, 8, 20, 36, rgb(22, 32, 46))
        fillRectSq(tr, 64, 24, 10, 4, 28, rgb(0, 235, 255))
        fillRectSq(tr, 64, 36, 10, 4, 28, rgb(0, 235, 255))
        fillRectSq(tr, 64, 28, 14, 8, 22, rgb(60, 80, 110))
        fillRectSq(tr, 64, 30, 18, 4, 14, rgb(180, 255, 255))
        fillRectSq(tr, 64, 23, 44, 18, 20, rgb(30, 34, 48))
        weaponSprites[WeaponType.TECH_RIFLE] = tr

        val mb = IntArray(wpSize * wpSize)
        for (i in 0 until 32) {
            fillRectSq(mb, 64, 8 + i / 2, 46 - i, 4, 6, rgb(255, 65, 35))
            fillRectSq(mb, 64, 9 + i / 2, 46 - i, 2, 4, rgb(255, 220, 120))
            fillRectSq(mb, 64, 52 - i / 2, 46 - i, 4, 6, rgb(255, 65, 35))
            fillRectSq(mb, 64, 53 - i / 2, 46 - i, 2, 4, rgb(255, 220, 120))
        }
        fillRectSq(mb, 64, 4, 46, 14, 18, rgb(40, 44, 58))
        fillRectSq(mb, 64, 46, 46, 14, 18, rgb(40, 44, 58))
        weaponSprites[WeaponType.MANTIS_BLADES] = mb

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

// ==================== MAIN GAME ENGINE & CRISP DOOM RAYCASTER ====================

class GameEngine(private val appContext: Context) {
    val rw = 480
    val rh = 240
    val pixels = IntArray(rw * rh)
    val frameBitmap: Bitmap = Bitmap.createBitmap(rw, rh, Bitmap.Config.ARGB_8888)
    private val zBuffer = FloatArray(rw)

    val art = ProceduralArt()
    val audio = CyberAudioEngine()

    @Volatile var paused: Boolean = false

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

    var playerX = 8.0f
    var playerY = 13.0f
    var playerAngle = -PI.toFloat() / 2f
    var baseMaxHp = 100
    var hp = 100
    var baseMaxRam = 8f
    var ram = 8f
    var credits = 500
    var streetCred = 1
    var scXp = 0
    var scrapCount = 0
    var medkits = 2
    var kills = 0
    var playerDead = false
    private var spawnGraceTimer = 0f

    var hpUpgradeLevel = 0
    var ramUpgradeLevel = 0
    var sandyUpgradeLevel = 0
    var cyberCapacityMax = 45

    var moveForwardInput = 0f
    var moveStrafeInput = 0f
    var fireHeld = false
    private var dashVx = 0f
    private var dashVy = 0f
    private var dashTimer = 0f
    var dashCooldown = 0f

    var sandyCharge = 1f
    var sandyActive = false
    var camoActive = false
    var camoTimer = 0f
    var camoCooldown = 0f
    var faceplateCooldown = 0f

    var inVehicle = false
    var vehicleSpeed = 0f
    var activeVehicleModel = VehicleModel.QUADRA_VTECH
    val ownedVehicles = HashSet<VehicleModel>().apply { add(VehicleModel.QUADRA_VTECH) }
    var nitroTimer = 0f

    var weaponIndex = 0
    var fireCooldown = 0f
    var reloadTimer = 0f
    var weaponBobPhase = 0f
    var weaponBobAmount = 0f
    var recoilAmount = 0f
    var muzzleFlashTimer = 0f
    var hitMarkerTimer = 0f
    var hurtFlashTimer = 0f

    var wantedHeat = 0f
    var wantedStars = 0
    var wantedPhase = WantedPhase.CLEAN
    private var wantedDecayTimer = 0f
    private var ncpdSpawnTimer = 0f

    var worldMinutes = 22f * 60f + 30f
    var rainEnabled = true
    private var rainTick = 0f

    var toastText = "חדר ניסיון פעיל • אויב אחד לפניך + רכב סייבר משופר"
    var toastAccent = 0xFF00E5FF.toInt()
    var toastTimer = 4.5f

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
        title = "משימת ניסיון: חיסול יעד",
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
                WeaponDef(WeaponType.UNITY_M10, "Unity M-10", 28, 0.24f, 12, 1.15f, 16f, 1, 0.014f, 0, false, owned = true, ammoInMag = 12, reserveAmmo = 60),
                WeaponDef(WeaponType.SHOTGUN, "Crusher שוטגאן", 19, 0.70f, 6, 1.55f, 9.5f, 5, 0.085f, 320, false, owned = false, ammoInMag = 6, reserveAmmo = 24),
                WeaponDef(WeaponType.TECH_RIFLE, "M-179 רובה טק", 23, 0.14f, 24, 1.40f, 18f, 1, 0.024f, 480, false, owned = false, ammoInMag = 24, reserveAmmo = 96),
                WeaponDef(WeaponType.MANTIS_BLADES, "להבי Mantis", 64, 0.32f, 999, 0.1f, 2.5f, 1, 0.0f, 380, true, owned = false, ammoInMag = 999, reserveAmmo = 999)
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
        nitroTimer = 0f
        fireHeld = false
        reloadTimer = 0f
        spawnGraceTimer = 1.6f
        hp = computedMaxHp()
        ram = computedMaxRam()
        sandyCharge = 1f
        sandyActive = false
        audio.sandevistanActive = false
        wantedHeat = 0f
        wantedStars = 0
        wantedPhase = WantedPhase.CLEAN

        for (w in weapons) {
            if (w.owned && !w.isMelee) {
                w.ammoInMag = w.magSize
                if (w.reserveAmmo < w.magSize * 3) w.reserveAmmo = w.magSize * 4
            }
        }
        if (medkits < 2) medkits = 2

        entities.clear()
        pickups.clear()
        sparks.clear()
        stations.clear()

        stations.add(Station(StationType.RIPPERDOC, 6.5f, 1.8f))
        stations.add(Station(StationType.TERMINAL, 12.8f, 2.0f))
        stations.add(Station(StationType.SHOP, 2.2f, 2.2f))
        stations.add(Station(StationType.VEHICLE, 12.4f, 10.6f, facingAngle = -PI.toFloat() * 0.72f))

        spawnEntity(EnemyRole.RANGED_PUNK, GangId.STREET_PUNKS, 8.0f, 5.5f).apply {
            fireCooldown = 1.8f
        }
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
        showToast("חדר ניסיון מוכן • אויב לפניך ורכב ${activeVehicleModel.titleHe} מימין!", 0xFF00E5FF.toInt())
        snapshotRevision++
    }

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

    private data class Quad(val a: Int, val b: Float, val c: Int, val d: Float)

    fun spawnEntity(role: EnemyRole, gang: GangId, x: Float, y: Float): Entity {
        val (maxHp, spd, dmg, range) = when (role) {
            EnemyRole.RANGED_PUNK -> Quad(95, 1.85f, 8, 9.5f)
            EnemyRole.MELEE_RUSHER -> Quad(85, 3.25f, 14, 1.55f)
            EnemyRole.GANG_BOSS -> Quad(220, 2.0f, 13, 10.5f)
            EnemyRole.NCPD_OFFICER -> Quad(105, 2.15f, 9, 9.5f)
            EnemyRole.MAXTAC_ELITE -> Quad(240, 2.85f, 14, 10.5f)
            EnemyRole.CIVILIAN -> Quad(40, 1.05f, 0, 0f)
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
            fireCooldown = Random.nextFloat() * 0.7f + 0.9f
        )
        entities.add(e)
        return e
    }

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
                WeaponType.SHOTGUN -> SfxType.SHOTGUN
                WeaponType.TECH_RIFLE -> SfxType.TECH_RIFLE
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
            var bestDist = wallHit.dist

            for (e in entities) {
                if (!e.alive) continue
                val ex = e.x - playerX
                val ey = e.y - playerY
                val proj = ex * rdx + ey * rdy
                if (proj <= 0.1f || proj >= bestDist) continue
                val perp = abs(ex * (-rdy) + ey * rdx)
                val hitRadius = if (w.isMelee) 0.80f else 0.52f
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
                spawnSparks(bestEnemy.x, bestEnemy.y, 0.52f, if (crit) 0xFFFFD600.toInt() else 0xFFFF3D00.toInt(), 9)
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
            showToast("קנה נשקים נוספים בחנות!", 0xFFFF9800.toInt())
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
            nitroTimer = 1.2f
            dashCooldown = 3.2f
            vehicleSpeed = max(vehicleSpeed, activeVehicleModel.maxSpeed * 1.25f)
            audio.play(SfxType.NITRO)
            showToast("NITRO BOOST הופעל!", 0xFF00E5FF.toInt())
            return
        }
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
        hp = min(maxH, hp + (maxH * 0.50f).roundToInt())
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
            if (dist > 3.8f) {
                showToast("התקרב לטרמינל האבטחה כדי לפרוץ!", 0xFFFFC107.toInt())
                return
            }
            if (term.cooldown > 0f) {
                showToast("הטרמינל נפרץ כבר — המתן ${term.cooldown.toInt()} שנ'", 0xFFFFC107.toInt())
                return
            }
            ram -= type.ramCost
            term.cooldown = 10f
            credits += 150
            addStreetCredXp(25)
            audio.play(SfxType.HACK)
            spawnSparks(term.x, term.y, 0.55f, 0xFF00FF9C.toInt(), 12)
            showToast("פריצה הצליחה! +150 €$  +25 SC", 0xFF00FF9C.toInt())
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
        val car = stations.firstOrNull { it.type == StationType.VEHICLE } ?: return false
        if (inVehicle) {
            inVehicle = false
            car.x = playerX
            car.y = playerY
            car.facingAngle = playerAngle
            vehicleSpeed = 0f
            nitroTimer = 0f
            val offsets = listOf(
                -sin(playerAngle) to cos(playerAngle),
                sin(playerAngle) to -cos(playerAngle),
                -cos(playerAngle) to -sin(playerAngle),
                cos(playerAngle) to sin(playerAngle),
                1f to 0f, -1f to 0f, 0f to 1f, 0f to -1f
            )
            for ((ox, oy) in offsets) {
                val sx = playerX + ox * 1.15f
                val sy = playerY + oy * 1.15f
                if (!isWall(sx, sy, 0.32f)) {
                    playerX = sx
                    playerY = sy
                    break
                }
            }
            showToast("יצאת מ-${activeVehicleModel.titleHe}", 0xFF00E5FF.toInt())
            return true
        } else {
            if (hypot(car.x - playerX, car.y - playerY) <= 3.0f) {
                inVehicle = true
                playerX = car.x
                playerY = car.y
                playerAngle = car.facingAngle
                vehicleSpeed = 0f
                audio.play(SfxType.CAR_REV)
                showToast("נוהג ב-${activeVehicleModel.titleHe}! DASH = ניטרו", 0xFFFFD600.toInt())
                return true
            }
        }
        return false
    }

    fun buyOrSelectVehicle(model: VehicleModel) {
        if (ownedVehicles.contains(model)) {
            activeVehicleModel = model
            audio.play(SfxType.CAR_REV)
            showToast("רכב פעיל בחנייה: ${model.titleHe}", 0xFF00E5FF.toInt())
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
        audio.play(SfxType.CAR_REV)
        showToast("נקנה רכב חדש: ${model.titleHe}! (-$cost €$)", 0xFFFFD600.toInt())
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

    private fun computeStarsFromHeat(heat: Float): Int = when {
        heat >= 90f -> 5
        heat >= 70f -> 4
        heat >= 48f -> 3
        heat >= 28f -> 2
        heat >= 12f -> 1
        else -> 0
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
                    EnemyRole.GANG_BOSS -> 160
                    EnemyRole.MAXTAC_ELITE -> 240
                    else -> Random.nextInt(45, 95)
                }
                pickups.add(Pickup(nextId++, e.x + 0.25f, e.y, PickupType.CREDITS, credDrop))
                pickups.add(Pickup(nextId++, e.x - 0.25f, e.y + 0.2f, PickupType.AMMO, 14))
                if (Random.nextFloat() < 0.7f) {
                    pickups.add(Pickup(nextId++, e.x, e.y - 0.25f, PickupType.SCRAP, 1))
                }
                if (Random.nextFloat() < 0.4f) {
                    pickups.add(Pickup(nextId++, e.x + 0.15f, e.y + 0.3f, PickupType.MEDKIT, 1))
                }

                gangs.firstOrNull { it.id == e.gang }?.let { it.rep = (it.rep - 8).coerceIn(-100, 100) }
                gangs.firstOrNull { it.id == GangId.NET_SYNDICATE && e.gang != GangId.NET_SYNDICATE }?.let {
                    it.rep = (it.rep + 4).coerceIn(-100, 100)
                }

                addStreetCredXp(if (e.role == EnemyRole.GANG_BOSS) 30 else 15)
                showToast("חוסל ${e.role.labelHe}! אסוף €$ ותחמושת", if (crit) 0xFFFFD600.toInt() else 0xFFFF2A85.toInt())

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
                addWantedHeat(28f)
                showToast("פגעת באזרח! NCPD הוזעקו ★", 0xFFFF1744.toInt())
            }
        }
    }

    private fun addWantedHeat(amount: Float) {
        wantedHeat = (wantedHeat + amount).coerceIn(0f, 100f)
        val newStars = computeStarsFromHeat(wantedHeat)
        if (newStars > wantedStars) {
            showToast(
                if (newStars == 5) "★★★★★ התראה: MaxTac נחתו בזירה!" else "מבוקשות עלתה ל-${"★".repeat(newStars)}!",
                0xFFFF1744.toInt()
            )
        }
        wantedStars = newStars
        if (wantedStars > 0) {
            wantedPhase = WantedPhase.COMBAT_PURSUIT
            wantedDecayTimer = 6.5f
        }
    }

    private fun damagePlayer(rawDmg: Int) {
        if (playerDead || spawnGraceTimer > 0f) return
        val vehShield = if (inVehicle) 0.55f else 1f
        val mitigated = max(2, (rawDmg * vehShield * (100f / (100f + computedArmor()))).roundToInt())
        hp = max(0, hp - mitigated)
        hurtFlashTimer = 0.25f
        audio.play(SfxType.HURT)

        if (hp > 0 && hp < computedMaxHp() * 0.30f && hasBiomonitor() && medkits > 0) {
            useMedkit()
            showToast("Biomonitor: ריפוי חירום אוטומטי!", 0xFF00FF9C.toInt())
        }

        if (hp <= 0) {
            playerDead = true
            fireHeld = false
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
        if (paused) return
        val dt = rawDt.coerceIn(0.001f, 0.05f)

        worldMinutes = (worldMinutes + dt * 2f) % (24f * 60f)
        rainTick += dt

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
        audio.timeScale = worldScale
        val worldDt = dt * worldScale

        ram = min(computedMaxRam(), ram + dt * (0.68f + ramUpgradeLevel * 0.12f))
        if (playerDead) return

        if (fireHeld) triggerFire()

        val dirX = cos(playerAngle)
        val dirY = sin(playerAngle)
        var movedDist = 0f

        if (inVehicle) {
            val topSpd = activeVehicleModel.maxSpeed * (if (nitroTimer > 0f) 1.32f else 1f)
            val accel = moveForwardInput * activeVehicleModel.accel
            vehicleSpeed = (vehicleSpeed + accel * dt).coerceIn(-4.8f, topSpd)
            if (abs(moveForwardInput) < 0.06f && nitroTimer <= 0f) {
                vehicleSpeed *= max(0f, 1f - dt * 3.0f)
            }
            if (abs(moveStrafeInput) > 0.05f) {
                val steerSign = if (vehicleSpeed < -0.2f) -1f else 1f
                val speedFactor = (0.45f + abs(vehicleSpeed) * 0.22f).coerceIn(0.45f, 1.35f)
                playerAngle += moveStrafeInput * dt * 2.1f * speedFactor * steerSign
            }

            val nx = playerX + cos(playerAngle) * vehicleSpeed * dt
            val ny = playerY + sin(playerAngle) * vehicleSpeed * dt
            if (!isWall(nx, playerY, 0.48f)) playerX = nx else vehicleSpeed *= -0.30f
            if (!isWall(playerX, ny, 0.48f)) playerY = ny else vehicleSpeed *= -0.30f

            val car = stations.firstOrNull { it.type == StationType.VEHICLE }
            if (car != null) {
                car.x = playerX
                car.y = playerY
                car.facingAngle = playerAngle
            }
            movedDist = abs(vehicleSpeed) * dt

            if (abs(vehicleSpeed) > 2.0f) {
                val ramDmg = if (activeVehicleModel == VehicleModel.NCPD_INTERCEPTOR) 95 else 58
                for (e in entities) {
                    if (e.alive && e.ramCooldown <= 0f && hypot(e.x - playerX, e.y - playerY) < 1.05f) {
                        e.ramCooldown = 0.55f
                        damageEntity(e, ramDmg, true)
                        spawnSparks(e.x, e.y, 0.4f, 0xFFFFD600.toInt(), 12)
                        val kx = e.x + cos(playerAngle) * 1.1f
                        val ky = e.y + sin(playerAngle) * 1.1f
                        if (!isWall(kx, e.y, 0.35f)) e.x = kx
                        if (!isWall(e.x, ky, 0.35f)) e.y = ky
                    }
                }
            }
        } else {
            val moveSpd = 4.4f * computedSpeedMult()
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
            weaponBobPhase += dt * (if (inVehicle) 18f else 9.5f)
            weaponBobAmount = min(1f, weaponBobAmount + dt * 6f)
        } else {
            weaponBobAmount = max(0f, weaponBobAmount - dt * 5f)
        }

        for (st in stations) {
            if (st.cooldown > 0f) st.cooldown = max(0f, st.cooldown - dt)
        }

        var pi = pickups.size - 1
        while (pi >= 0) {
            val pk = pickups[pi]
            pk.phase += dt * 4.5f
            if (hypot(pk.x - playerX, pk.y - playerY) < 1.25f) {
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

        if (wantedStars > 0) {
            val copsAlive = entities.count { it.alive && (it.role == EnemyRole.NCPD_OFFICER || it.role == EnemyRole.MAXTAC_ELITE) }
            val anySeesPlayer = !camoActive && entities.any {
                it.alive && (it.role == EnemyRole.NCPD_OFFICER || it.role == EnemyRole.MAXTAC_ELITE) && hasLineOfSight(it.x, it.y, playerX, playerY)
            }
            if (anySeesPlayer) {
                wantedPhase = WantedPhase.COMBAT_PURSUIT
                wantedDecayTimer = 6.5f
            } else {
                wantedPhase = WantedPhase.SEARCHING
                wantedDecayTimer -= dt
                if (wantedDecayTimer <= 0f) {
                    wantedPhase = WantedPhase.COOLDOWN_CLEAR
                    wantedHeat = max(0f, wantedHeat - dt * 15f)
                    val decayedStars = computeStarsFromHeat(wantedHeat)
                    if (decayedStars != wantedStars) {
                        wantedStars = decayedStars
                        snapshotRevision++
                    }
                    if (wantedStars == 0) {
                        wantedHeat = 0f
                        wantedPhase = WantedPhase.CLEAN
                        showToast("התחמקת מ-NCPD — מבוקשות נוקתה!", 0xFF00FF9C.toInt())
                    }
                }
            }
            ncpdSpawnTimer -= worldDt
            val maxCops = min(3, wantedStars)
            if (ncpdSpawnTimer <= 0f && copsAlive < maxCops) {
                ncpdSpawnTimer = 7.0f
                val role = if (wantedStars >= 5) EnemyRole.MAXTAC_ELITE else EnemyRole.NCPD_OFFICER
                val sx = if (playerX > 8f) 2.5f else 13.5f
                val sy = if (playerY > 8f) 2.5f else 13.5f
                spawnEntity(role, GangId.NCPD_CORP, sx, sy)
            }
        }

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

                e.fireCooldown -= worldDt
                if (canSee && dist <= e.attackRange && e.fireCooldown <= 0f) {
                    e.fireCooldown = when (e.role) {
                        EnemyRole.MELEE_RUSHER -> 0.90f
                        EnemyRole.GANG_BOSS -> 0.95f
                        EnemyRole.MAXTAC_ELITE -> 0.85f
                        else -> 1.35f
                    }
                    e.attackFlash = 0.22f
                    if (e.role == EnemyRole.MELEE_RUSHER) {
                        audio.play(SfxType.MELEE)
                        damagePlayer(e.attackDamage)
                    } else {
                        audio.play(SfxType.PISTOL)
                        val accuracy = (0.64f - dist * 0.04f).coerceIn(0.22f, 0.68f)
                        if (Random.nextFloat() < accuracy) {
                            damagePlayer(e.attackDamage)
                        }
                    }
                }
            }
            ei--
        }
    }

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
            if (perp < 0.90f && hasLineOfSight(playerX, playerY, e.x, e.y)) {
                bestD = proj
                best = e
            }
        }
        return best
    }

    fun nearestStation(): StationType? {
        var best: StationType? = null
        var bestD = 3.0f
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

    private fun shadeColor(argb: Int, factor: Float, rTint: Float, gTint: Float, bTint: Float): Int {
        val r = (((argb ushr 16) and 0xFF) * factor * rTint).toInt().coerceIn(0, 255)
        val g = (((argb ushr 8) and 0xFF) * factor * gTint).toInt().coerceIn(0, 255)
        val b = ((argb and 0xFF) * factor * bTint).toInt().coerceIn(0, 255)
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
        var rTint = if (isNight) 0.94f else 1.12f
        var gTint = if (isNight) 0.96f else 1.08f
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

        for (y in halfH + 1 until rh) {
            val p = y - halfH
            val rowDist = (0.5f * focal) / p
            val floorStepX = rowDist * (rayDirX1 - rayDirX0) / rw
            val floorStepY = rowDist * (rayDirY1 - rayDirY0) / rw
            var fx = playerX + rowDist * rayDirX0
            var fy = playerY + rowDist * rayDirY0
            val shade = (1f / (1f + rowDist * 0.12f)).coerceIn(0.20f, 1f)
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
        val horOff = halfH * rw
        for (x in 0 until rw) pixels[horOff + x] = 0xFF0A0D18.toInt()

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

            val lineHeight = (focal / perpWallDist).toInt()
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
            val shade = ((if (side == 1) 0.78f else 1f) / (1f + perpWallDist * 0.08f)).coerceIn(0.22f, 1f)

            for (y in drawStart..drawEnd) {
                val texY = texPos.toInt() and 63
                texPos += step
                pixels[y * rw + x] = shadeColor(tex[(texY shl 6) + texX], shade, rTint, gTint, bTint)
            }
        }

        val drawList = ArrayList<DrawSprite>(entities.size + pickups.size + stations.size)
        for (st in stations) {
            val dx = st.x - playerX
            val dy = st.y - playerY
            if (st.type == StationType.VEHICLE) {
                if (inVehicle) continue
                val angleToPlayer = atan2(playerY - st.y, playerX - st.x)
                val rel = normalizeAngle(angleToPlayer - st.facingAngle)
                val absRel = abs(rel)
                val (view, flip) = when {
                    absRel < 0.70f -> VehicleView.FRONT to false
                    absRel > 2.44f -> VehicleView.REAR to false
                    else -> VehicleView.SIDE to (rel < 0f)
                }
                val vTex = art.vehicleTextures[activeVehicleModel to view] ?: continue
                val scW = if (view == VehicleView.SIDE) 2.15f else 1.55f
                val scH = 1.05f
                drawList.add(DrawSprite(st.x, st.y, dx * dx + dy * dy, vTex, scW, scH, 16, flip, 0, -1f))
            } else {
                val tex = art.stationSprites[st.type] ?: continue
                drawList.add(DrawSprite(st.x, st.y, dx * dx + dy * dy, tex, 0.95f, 0.98f, 6, false, 0, -1f))
            }
        }
        for (pk in pickups) {
            val dx = pk.x - playerX
            val dy = pk.y - playerY
            val tex = art.pickupSprites[pk.type] ?: continue
            val bob = (sin(pk.phase) * 6f).toInt()
            drawList.add(DrawSprite(pk.x, pk.y, dx * dx + dy * dy, tex, 0.50f, 0.50f, 38 + bob, false, 0, -1f))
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
            val sc = if (e.role == EnemyRole.GANG_BOSS || e.role == EnemyRole.MAXTAC_ELITE) 1.15f else 0.95f
            val hpR = if (e.alive && e.role != EnemyRole.CIVILIAN) e.hp.toFloat() / e.maxHp else -1f
            drawList.add(DrawSprite(e.x, e.y, dx * dx + dy * dy, tex, sc, sc, 6, false, tint, hpR))
        }

        drawList.sortByDescending { it.distSq }
        val invDet = 1f / (planeX * dirY - dirX * planeY)

        for (sp in drawList) {
            val sx = sp.x - playerX
            val sy = sp.y - playerY
            val transformX = invDet * (dirY * sx - dirX * sy)
            val transformY = invDet * (-planeY * sx + planeX * sy)
            if (transformY <= 0.18f) continue

            val screenX = ((rw / 2f) * (1f + transformX / transformY)).toInt()
            val spH = abs((focal / transformY) * sp.scaleH).toInt().coerceIn(2, rh * 3)
            val spW = abs((focal / transformY) * sp.scaleW).toInt().coerceIn(2, rw * 3)
            val vMove = (sp.vOffsetPx / transformY).toInt()

            val drawStartY = max(0, -spH / 2 + halfH + vMove)
            val drawEndY = min(rh - 1, spH / 2 + halfH + vMove)
            val drawStartX = max(0, -spW / 2 + screenX)
            val drawEndX = min(rw - 1, spW / 2 + screenX)
            val shade = (1f / (1f + transformY * 0.075f)).coerceIn(0.32f, 1f)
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
                        shadeColor(col, shade, rTint, gTint, bTint)
                    }
                }
            }

            if (sp.hpRatio >= 0f && screenX in 14 until rw - 14) {
                val barW = (spW * 0.55f).toInt().coerceIn(14, 56)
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

        if (rainEnabled) {
            val tick = ((rainTick * 95f).toInt()) and 0x7FFF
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

        if (inVehicle) {
            drawHighResVehicleCockpit()
        } else {
            drawWeaponHud()
        }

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

        if (hurtFlashTimer > 0f) {
            for (y in 0 until rh) {
                if (y < 10 || y > rh - 11) {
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

        val bobX = (sin(weaponBobPhase) * 11f * weaponBobAmount).toInt()
        val bobY = (abs(cos(weaponBobPhase)) * 8f * weaponBobAmount).toInt()
        val recoilY = (recoilAmount * 16f).toInt()
        val reloadDip = if (reloadTimer > 0f) (sin((reloadTimer / w.reloadSec) * PI).toFloat() * 52f).toInt() else 0

        val baseX = (rw - drawW) / 2 + bobX
        val baseY = rh - drawH + 12 + bobY + recoilY + reloadDip

        if (muzzleFlashTimer > 0f) {
            val mfScale = 2
            val mfW = 32 * mfScale
            val mfX = (rw - mfW) / 2 + bobX
            val mfY = baseY - 24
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

    private fun drawHighResVehicleCockpit() {
        val m = activeVehicleModel
        val bodyCol = (0xFF shl 24) or (m.bodyR shl 16) or (m.bodyG shl 8) or m.bodyB
        val bodyDark = (0xFF shl 24) or ((m.bodyR / 2) shl 16) or ((m.bodyG / 2) shl 8) or (m.bodyB / 2)
        val accentCol = (0xFF shl 24) or (m.accentR shl 16) or (m.accentG shl 8) or m.accentB
        val shakeY = (sin(weaponBobPhase) * 2.2f * (abs(vehicleSpeed) / 10f).coerceIn(0f, 1f)).toInt()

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

        val rpmRatio = (abs(vehicleSpeed) / m.maxSpeed).coerceIn(0f, 1.15f)
        val gaugeX0 = rw / 2 - 58
        val gaugeW = 116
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
                    if (yy in 0 until rh) {
                        pixels[yy * rw + px] = if (abs(dx) > 54) accentCol else 0xFF2E384D.toInt()
                    }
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

    fun buildSnapshot(): HudSnapshot {
        val w = currentWeapon()
        val target = findTargetedEnemy()
        val hour = (worldMinutes / 60f).toInt() % 24
        val min = (worldMinutes % 60f).toInt()
        val timeStr = String.format(Locale.US, "%02d:%02d", hour, min)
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
            activeVehicle = activeVehicleModel,
            vehicleSpeedKmh = (abs(vehicleSpeed) * 20f).roundToInt(),
            nitroActive = nitroTimer > 0f,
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
        try {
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
            ed.putString("activeVeh", activeVehicleModel.name)
            for (v in VehicleModel.values()) ed.putBoolean("veh_${v.name}", ownedVehicles.contains(v))
            for (w in weapons) ed.putBoolean("w_${w.type.name}", w.owned)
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
            val sp = appContext.getSharedPreferences("cyberdoom_save", Context.MODE_PRIVATE)
            if (!sp.contains("credits")) return
            credits = sp.getInt("credits", 500)
            streetCred = sp.getInt("sc", 1)
            scXp = sp.getInt("scXp", 0)
            scrapCount = sp.getInt("scrap", 0)
            medkits = sp.getInt("medkits", 2)
            kills = sp.getInt("kills", 0)
            hpUpgradeLevel = sp.getInt("hpUpg", 0)
            ramUpgradeLevel = sp.getInt("ramUpg", 0)
            sandyUpgradeLevel = sp.getInt("sandyUpg", 0)
            cyberCapacityMax = sp.getInt("capMax", 45)
            val savedVeh = sp.getString("activeVeh", VehicleModel.QUADRA_VTECH.name)
            activeVehicleModel = VehicleModel.values().firstOrNull { it.name == savedVeh } ?: VehicleModel.QUADRA_VTECH
            for (v in VehicleModel.values()) {
                if (sp.getBoolean("veh_${v.name}", v == VehicleModel.QUADRA_VTECH)) ownedVehicles.add(v)
            }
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
