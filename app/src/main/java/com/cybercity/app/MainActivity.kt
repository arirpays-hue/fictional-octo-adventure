package com.cybercity.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class ActiveModal { NONE, RIPPERDOC, SHOP, GARAGE, GANGS, QUICKHACK }

class MainActivity : ComponentActivity() {
    private var engine: GameEngine? = null
    private val hudState = mutableStateOf(HudSnapshot())
    private val crashLogState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        try {
            val eng = GameEngine(applicationContext)
            engine = eng
            hudState.value = eng.buildSnapshot()
        } catch (t: Throwable) {
            crashLogState.value = t.stackTraceToString()
        }

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                val err = crashLogState.value
                val eng = engine
                if (err != null || eng == null) {
                    CrashFallbackScreen(err ?: "Engine failed to initialize")
                } else {
                    CyberDoomRoot(
                        engine = eng,
                        hud = hudState.value,
                        onSyncHud = {
                            try {
                                hudState.value = eng.buildSnapshot()
                            } catch (t: Throwable) {
                                crashLogState.value = t.stackTraceToString()
                            }
                        },
                        onError = { t ->
                            crashLogState.value = t.stackTraceToString()
                        }
                    )
                }
            }
        }

        window.decorView.post { hideSystemBarsSafely() }
    }

    override fun onResume() {
        super.onResume()
        window.decorView.post { hideSystemBarsSafely() }
        try {
            engine?.audio?.start()
        } catch (_: Throwable) {
        }
    }

    override fun onPause() {
        super.onPause()
        try {
            engine?.let { eng ->
                eng.fireHeld = false
                eng.moveForwardInput = 0f
                eng.moveStrafeInput = 0f
                eng.saveProgress()
                eng.audio.stop()
            }
        } catch (_: Throwable) {
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBarsSafely()
    }

    @Suppress("DEPRECATION")
    private fun hideSystemBarsSafely() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                window.setDecorFitsSystemWindows(false)
                window.insetsController?.let { ctrl ->
                    ctrl.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                    ctrl.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
            } else {
                window.decorView.systemUiVisibility = (
                    View.SYSTEM_UI_FLAG_FULLSCREEN or
                        View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    )
            }
        } catch (_: Throwable) {
        }
    }
}

@Composable
private fun CrashFallbackScreen(trace: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF14070C))
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text("שגיאה בהרצת המשחק (Crash Log):", color = Color(0xFFFF5252), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(trace, color = Color.White, fontSize = 11.sp)
    }
}

class GameCanvasView(
    context: Context,
    private val engine: GameEngine,
    private val onHudUpdate: () -> Unit,
    private val onError: (Throwable) -> Unit
) : View(context) {

    @Volatile var joystickOnRight: Boolean = true

    private val nearestPaint = Paint(0).apply {
        isFilterBitmap = false
        isAntiAlias = false
    }
    private val uiPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xAA00E5FF.toInt()
        textAlign = Paint.Align.CENTER
        textSize = 24f
    }
    private val dstRect = Rect()

    private var lastTimeNs = System.nanoTime()
    private var hudAccumSec = 0f
    private var lastRev = -1
    private var attached = false
    private var failed = false

    private var movePointerId = -1
    private var joyBaseX = 0f
    private var joyBaseY = 0f
    private var joyCurX = 0f
    private var joyCurY = 0f

    private var lookPointerId = -1
    private var lastLookX = 0f

    private val frameRunnable = object : Runnable {
        override fun run() {
            if (!attached || failed) return
            try {
                val now = System.nanoTime()
                val dt = ((now - lastTimeNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastTimeNs = now

                engine.update(dt)
                engine.renderFrame()
                invalidate()

                hudAccumSec += dt
                if (hudAccumSec >= 0.065f || lastRev != engine.snapshotRevision) {
                    hudAccumSec = 0f
                    lastRev = engine.snapshotRevision
                    onHudUpdate()
                }
                postOnAnimation(this)
            } catch (t: Throwable) {
                failed = true
                onError(t)
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        lastTimeNs = System.nanoTime()
        postOnAnimation(frameRunnable)
    }

    override fun onDetachedFromWindow() {
        attached = false
        removeCallbacks(frameRunnable)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0 || failed) return
        try {
            dstRect.set(0, 0, width, height)
            canvas.drawBitmap(engine.frameBitmap, null, dstRect, nearestPaint)

            drawRadarMinimap(canvas)
            drawVirtualJoystick(canvas)
        } catch (t: Throwable) {
            failed = true
            onError(t)
        }
    }

    private fun drawRadarMinimap(canvas: Canvas) {
        val mapPx = min(width, height) * 0.24f
        val left = 18f
        val top = height * 0.19f
        val cell = mapPx / engine.mapW

        uiPaint.style = Paint.Style.FILL
        uiPaint.color = 0xB8080D18.toInt()
        canvas.drawRoundRect(left - 5f, top - 5f, left + mapPx + 5f, top + mapPx + 5f, 10f, 10f, uiPaint)
        uiPaint.style = Paint.Style.STROKE
        uiPaint.strokeWidth = 2.5f
        uiPaint.color = 0xFF00E5FF.toInt()
        canvas.drawRoundRect(left - 5f, top - 5f, left + mapPx + 5f, top + mapPx + 5f, 10f, 10f, uiPaint)

        uiPaint.style = Paint.Style.FILL
        for (y in 0 until engine.mapH) {
            for (x in 0 until engine.mapW) {
                val tile = engine.worldMap[y * engine.mapW + x]
                if (tile > 0) {
                    uiPaint.color = when (tile) {
                        5 -> 0xFF00B8D4.toInt()
                        4 -> 0xFF00C853.toInt()
                        3 -> 0xFFAA00FF.toInt()
                        else -> 0xFF33415C.toInt()
                    }
                    canvas.drawRect(
                        left + x * cell,
                        top + y * cell,
                        left + (x + 1) * cell,
                        top + (y + 1) * cell,
                        uiPaint
                    )
                }
            }
        }

        for (st in engine.stations) {
            uiPaint.color = when (st.type) {
                StationType.RIPPERDOC -> 0xFF00E5FF.toInt()
                StationType.SHOP -> 0xFFFFB300.toInt()
                StationType.TERMINAL -> 0xFF00FF9C.toInt()
                StationType.VEHICLE -> 0xFFFFEA00.toInt()
            }
            val sx = left + st.x * cell
            val sy = top + st.y * cell
            val half = if (st.type == StationType.VEHICLE) 5.5f else 4f
            canvas.drawRect(sx - half, sy - half, sx + half, sy + half, uiPaint)
        }

        if (!engine.activeGig.completed) {
            val gx = left + engine.activeGig.targetX * cell
            val gy = top + engine.activeGig.targetY * cell
            uiPaint.style = Paint.Style.STROKE
            uiPaint.strokeWidth = 3f
            uiPaint.color = 0xFF00FF9C.toInt()
            canvas.drawCircle(gx, gy, 7.5f, uiPaint)
            uiPaint.style = Paint.Style.FILL
            canvas.drawCircle(gx, gy, 3.2f, uiPaint)
        }

        uiPaint.style = Paint.Style.FILL
        uiPaint.color = 0xFFFFD600.toInt()
        for (pk in engine.pickups) {
            canvas.drawCircle(left + pk.x * cell, top + pk.y * cell, 2.5f, uiPaint)
        }

        for (e in engine.entities) {
            if (!e.alive) continue
            uiPaint.color = when (e.role) {
                EnemyRole.CIVILIAN -> 0xFF64FFDA.toInt()
                EnemyRole.GANG_BOSS -> 0xFFFFD600.toInt()
                EnemyRole.NCPD_OFFICER, EnemyRole.MAXTAC_ELITE -> 0xFF2979FF.toInt()
                else -> 0xFFFF1744.toInt()
            }
            val rad = if (e.role == EnemyRole.GANG_BOSS || e.role == EnemyRole.MAXTAC_ELITE) 5f else 3.8f
            canvas.drawCircle(left + e.x * cell, top + e.y * cell, rad, uiPaint)
        }

        val px = left + engine.playerX * cell
        val py = top + engine.playerY * cell
        uiPaint.color = 0xFFFFFFFF.toInt()
        canvas.drawCircle(px, py, 4.5f, uiPaint)
        uiPaint.strokeWidth = 2.8f
        uiPaint.color = 0xFF00E5FF.toInt()
        canvas.drawLine(
            px,
            py,
            px + cos(engine.playerAngle) * cell * 1.8f,
            py + sin(engine.playerAngle) * cell * 1.8f,
            uiPaint
        )
    }

    private fun drawVirtualJoystick(canvas: Canvas) {
        val radius = min(width, height) * 0.165f
        val defaultX = if (joystickOnRight) width * 0.87f else width * 0.13f
        val defaultY = height * 0.72f
        val bx = if (movePointerId != -1) joyBaseX else defaultX
        val by = if (movePointerId != -1) joyBaseY else defaultY
        val kx = if (movePointerId != -1) joyCurX else bx
        val ky = if (movePointerId != -1) joyCurY else by

        uiPaint.style = Paint.Style.FILL
        uiPaint.color = if (movePointerId != -1) 0x3800E5FF else 0x2600E5FF
        canvas.drawCircle(bx, by, radius, uiPaint)

        uiPaint.style = Paint.Style.STROKE
        uiPaint.strokeWidth = 3.5f
        uiPaint.color = if (movePointerId != -1) 0xEE00E5FF.toInt() else 0xAA00E5FF.toInt()
        canvas.drawCircle(bx, by, radius, uiPaint)

        arrowPaint.textSize = radius * 0.24f
        canvas.drawText("▲", bx, by - radius * 0.62f, arrowPaint)
        canvas.drawText("▼", bx, by + radius * 0.78f, arrowPaint)
        canvas.drawText("◄", bx - radius * 0.68f, by + radius * 0.08f, arrowPaint)
        canvas.drawText("►", bx + radius * 0.68f, by + radius * 0.08f, arrowPaint)

        uiPaint.style = Paint.Style.FILL
        uiPaint.color = if (movePointerId != -1) 0xEE00E5FF.toInt() else 0xBB00E5FF.toInt()
        canvas.drawCircle(kx, ky, radius * 0.36f, uiPaint)
        uiPaint.style = Paint.Style.STROKE
        uiPaint.strokeWidth = 2.5f
        uiPaint.color = 0xFFFFFFFF.toInt()
        canvas.drawCircle(kx, ky, radius * 0.36f, uiPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val radius = (min(width, height) * 0.165f).coerceAtLeast(65f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                engine.audio.start()
                val idx = event.actionIndex
                val pid = event.getPointerId(idx)
                val x = event.getX(idx)
                val y = event.getY(idx)

                val inJoyZone = if (joystickOnRight) {
                    x > width * 0.64f && y > height * 0.36f
                } else {
                    x < width * 0.36f && y > height * 0.36f
                }

                if (inJoyZone && movePointerId == -1) {
                    movePointerId = pid
                    joyBaseX = x
                    joyBaseY = y
                    joyCurX = x
                    joyCurY = y
                } else if (lookPointerId == -1) {
                    lookPointerId = pid
                    lastLookX = x
                }
            }

            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.pointerCount) {
                    val pid = event.getPointerId(i)
                    val x = event.getX(i)
                    val y = event.getY(i)
                    if (pid == movePointerId) {
                        val dx = x - joyBaseX
                        val dy = y - joyBaseY
                        val dist = hypot(dx, dy)
                        val clamped = min(dist, radius)
                        val nx = if (dist > 1f) dx / dist else 0f
                        val ny = if (dist > 1f) dy / dist else 0f
                        joyCurX = joyBaseX + nx * clamped
                        joyCurY = joyBaseY + ny * clamped
                        val mag = (clamped / radius).coerceIn(0f, 1f)
                        engine.moveStrafeInput = nx * mag
                        engine.moveForwardInput = -ny * mag
                    } else if (pid == lookPointerId) {
                        val dx = x - lastLookX
                        lastLookX = x
                        engine.rotatePlayer(dx * 0.0052f)
                    }
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                val idx = event.actionIndex
                val pid = event.getPointerId(idx)
                if (pid == movePointerId || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                    movePointerId = -1
                    engine.moveForwardInput = 0f
                    engine.moveStrafeInput = 0f
                }
                if (pid == lookPointerId || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                    lookPointerId = -1
                }
            }
        }
        return true
    }
}

private val CyberBg = Color(0xCC0B101D)
private val CyberPanel = Color(0xEE0D1324)
private val NeonCyan = Color(0xFF00E5FF)
private val NeonPink = Color(0xFFFF2A85)
private val NeonYellow = Color(0xFFFFD600)
private val NeonGreen = Color(0xFF00FF9C)
private val NeonRed = Color(0xFFFF1744)

@Composable
private fun CyberDoomRoot(
    engine: GameEngine,
    hud: HudSnapshot,
    onSyncHud: () -> Unit,
    onError: (Throwable) -> Unit
) {
    var modal by remember { mutableStateOf(ActiveModal.NONE) }
    var joystickOnRight by remember { mutableStateOf(true) }

    LaunchedEffect(modal) {
        engine.paused = (modal != ActiveModal.NONE)
        if (modal != ActiveModal.NONE) {
            engine.fireHeld = false
            engine.moveForwardInput = 0f
            engine.moveStrafeInput = 0f
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    GameCanvasView(ctx, engine, onSyncHud, onError).apply {
                        this.joystickOnRight = joystickOnRight
                    }
                },
                update = { view ->
                    view.joystickOnRight = joystickOnRight
                }
            )

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(CyberBg)
                        .statusBarsPadding()
                        .border(1.dp, NeonCyan.copy(alpha = 0.50f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VitalBar("HP ${hud.hp}/${hud.maxHp}", hud.hp.toFloat() / hud.maxHp.coerceAtLeast(1), NeonRed)
                            VitalBar("RAM ${hud.ram.toInt()}/${hud.maxRam.toInt()}", hud.ram / hud.maxRam.coerceAtLeast(1f), NeonCyan)
                            VitalBar(
                                if (hud.sandyActive) "SANDY!" else "SANDY",
                                hud.sandyCharge,
                                if (hud.sandyActive) NeonGreen else NeonYellow
                            )
                            Text("${hud.credits} €$", color = NeonYellow, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                            Text("SC ${hud.streetCred}", color = NeonGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            TopChip(if (joystickOnRight) "⇄ מתג: ימין" else "⇄ מתג: שמאל", NeonCyan) {
                                joystickOnRight = !joystickOnRight
                            }
                            TopChip(if (hud.rainEnabled) "${hud.timeOfDayStr} 🌧" else "${hud.timeOfDayStr} ☀", Color(0xFFB0BEC5)) {
                                engine.toggleRain()
                                onSyncHud()
                            }
                            TopChip(if (hud.muted) "🔇" else "🔊", if (hud.muted) NeonRed else NeonCyan) {
                                engine.toggleMute()
                                onSyncHud()
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TopChip("Ripperdoc", NeonCyan) { modal = ActiveModal.RIPPERDOC }
                        TopChip("חנות", NeonYellow) { modal = ActiveModal.SHOP }
                        TopChip("רכבים (${hud.activeVehicle.titleHe.substringBefore(" ")})", NeonGreen) { modal = ActiveModal.GARAGE }
                        TopChip("כנופיות", NeonPink) { modal = ActiveModal.GANGS }
                        TopChip("משימה+", NeonGreen) {
                            engine.startNextGig()
                            onSyncHud()
                        }
                        TopChip("+אויב", NeonRed) {
                            engine.spawnTestEnemyWave()
                            onSyncHud()
                        }
                        if (hud.inVehicle) {
                            Text(
                                text = "מהירות: ${hud.vehicleSpeedKmh} קמ\"ש${if (hud.nitroActive) " 🔥NITRO" else ""}",
                                color = NeonYellow,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 60.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .background(CyberBg, RoundedCornerShape(6.dp))
                                .border(1.dp, NeonGreen.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 9.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "${hud.activeGigTitle}  [${hud.activeGigProgress}]",
                                color = NeonGreen,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (hud.wantedStars > 0) {
                            Box(
                                modifier = Modifier
                                    .background(Color(0xDD2A0610), RoundedCornerShape(6.dp))
                                    .border(1.dp, NeonRed, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "${"★".repeat(hud.wantedStars)} ${hud.wantedPhase.labelHe}",
                                    color = NeonRed,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }

                    if (hud.targetedEnemyName != null) {
                        Spacer(Modifier.height(2.dp))
                        Box(
                            modifier = Modifier
                                .background(Color(0xCC220814), RoundedCornerShape(4.dp))
                                .border(1.dp, NeonPink, RoundedCornerShape(4.dp))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "יעד: ${hud.targetedEnemyName} • HP ${hud.targetedEnemyHp}/${hud.targetedEnemyMaxHp}",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (hud.toastText.isNotEmpty()) {
                        Spacer(Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .background(Color(0xDD0A1220), RoundedCornerShape(6.dp))
                                .border(1.dp, Color(hud.toastAccent), RoundedCornerShape(6.dp))
                                .padding(horizontal = 11.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = hud.toastText,
                                color = Color(hud.toastAccent),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            if (hud.inVehicle || hud.nearStation != null) {
                val label = when {
                    hud.inVehicle -> "צא מ-${hud.activeVehicle.titleHe}"
                    hud.nearStation == StationType.RIPPERDOC -> "פתח מרפאת Ripperdoc"
                    hud.nearStation == StationType.SHOP -> "פתח שוק שחור / חנות"
                    hud.nearStation == StationType.TERMINAL -> "פרוץ לטרמינל (3 RAM)"
                    hud.nearStation == StationType.VEHICLE -> "היכנס ל-${hud.activeVehicle.titleHe}"
                    else -> ""
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xEE0B1E2E))
                        .border(2.dp, NeonYellow, RoundedCornerShape(10.dp))
                        .clickable {
                            when {
                                hud.inVehicle -> engine.toggleVehicle()
                                hud.nearStation == StationType.RIPPERDOC -> modal = ActiveModal.RIPPERDOC
                                hud.nearStation == StationType.SHOP -> modal = ActiveModal.SHOP
                                hud.nearStation == StationType.TERMINAL -> engine.castQuickhack(QuickhackType.TERMINAL_BREACH)
                                hud.nearStation == StationType.VEHICLE -> engine.toggleVehicle()
                            }
                            onSyncHud()
                        }
                        .padding(horizontal = 15.dp, vertical = 7.dp)
                ) {
                    Text(label, color = NeonYellow, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                }
            }

            val buttonsAlignment = if (joystickOnRight) Alignment.BottomStart else Alignment.BottomEnd
            val buttonsHorizAlign = if (joystickOnRight) Alignment.Start else Alignment.End

            Column(
                modifier = Modifier
                    .align(buttonsAlignment)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalAlignment = buttonsHorizAlign,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .background(CyberBg, RoundedCornerShape(6.dp))
                        .border(1.dp, NeonCyan.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 9.dp, vertical = 2.dp)
                ) {
                    val ammoStr = if (hud.weaponType == WeaponType.MANTIS_BLADES) "קפא\"פ"
                    else if (hud.reloading) "טוען..."
                    else "${hud.ammoInMag} / ${hud.reserveAmmo}"
                    Text(
                        text = "${hud.weaponName}  •  $ammoStr",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ActionCircle("HACK", NeonCyan, 45) {
                        modal = ActiveModal.QUICKHACK
                    }
                    ActionCircle("נשק", Color(0xFFB388FF), 45) {
                        engine.switchWeapon()
                        onSyncHud()
                    }
                    ActionCircle("ריפוי\n(${hud.medkits})", NeonGreen, 45) {
                        engine.useMedkit()
                        onSyncHud()
                    }
                    if (hud.hasCamo || hud.hasFaceplate) {
                        ActionCircle(
                            if (hud.wantedStars > 0 && hud.hasFaceplate) "FACE" else "CAMO",
                            NeonPink,
                            45
                        ) {
                            engine.triggerCamoOrFaceplate()
                            onSyncHud()
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    val fireBtn: @Composable () -> Unit = {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(NeonRed.copy(alpha = 0.85f))
                                .border(3.dp, Color.White, CircleShape)
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        engine.audio.start()
                                        engine.fireHeld = true
                                        engine.triggerFire()
                                        onSyncHud()
                                        waitForUpOrCancellation()
                                        engine.fireHeld = false
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "FIRE\nירי",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black,
                                textAlign = TextAlign.Center,
                                lineHeight = 14.sp
                            )
                        }
                    }

                    val reloadBtn: @Composable () -> Unit = {
                        ActionCircle("טעינה", Color(0xFFFFAB40), 50) {
                            engine.triggerReload()
                            onSyncHud()
                        }
                    }

                    val dashBtn: @Composable () -> Unit = {
                        val dashText = if (hud.dashCooldown > 0.05f) {
                            String.format(Locale.US, "%.1f", hud.dashCooldown)
                        } else if (hud.inVehicle) {
                            "NITRO"
                        } else {
                            "DASH"
                        }
                        ActionCircle(dashText, if (hud.inVehicle) NeonYellow else NeonCyan, 50) {
                            engine.triggerDash()
                            onSyncHud()
                        }
                    }

                    val sandyBtn: @Composable () -> Unit = {
                        ActionCircle(
                            if (hud.sandyActive) "SANDY\nON" else "SANDY",
                            if (hud.sandyActive) NeonGreen else NeonYellow,
                            50
                        ) {
                            engine.toggleSandevistan()
                            onSyncHud()
                        }
                    }

                    if (joystickOnRight) {
                        fireBtn(); reloadBtn(); dashBtn(); sandyBtn()
                    } else {
                        sandyBtn(); dashBtn(); reloadBtn(); fireBtn()
                    }
                }
            }

            if (modal != ActiveModal.NONE) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xAA040710))
                            .clickable { modal = ActiveModal.NONE },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.86f)
                                .fillMaxHeight(0.88f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(CyberPanel)
                                .border(2.dp, NeonCyan, RoundedCornerShape(14.dp))
                                .clickable(enabled = false) {}
                                .padding(14.dp)
                        ) {
                            when (modal) {
                                ActiveModal.RIPPERDOC -> RipperdocModal(engine, hud, onSyncHud) { modal = ActiveModal.NONE }
                                ActiveModal.SHOP -> ShopModal(engine, hud, onSyncHud) { modal = ActiveModal.NONE }
                                ActiveModal.GARAGE -> GarageModal(engine, hud, onSyncHud) { modal = ActiveModal.NONE }
                                ActiveModal.GANGS -> GangsModal(engine, hud) { modal = ActiveModal.NONE }
                                ActiveModal.QUICKHACK -> QuickhackModal(engine, hud, onSyncHud) { modal = ActiveModal.NONE }
                                ActiveModal.NONE -> {}
                            }
                        }
                    }
                }
            }

            if (hud.playerDead) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xCC1C030A)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("FLATLINED — חוסלת", color = NeonRed, fontSize = 30.sp, fontWeight = FontWeight.Black)
                            Spacer(Modifier.height(10.dp))
                            Text("חיסולים: ${hud.kills}  •  יתרה שמורה: ${hud.credits} €$", color = Color.White, fontSize = 15.sp)
                            Spacer(Modifier.height(16.dp))
                            Button(
                                onClick = {
                                    engine.resetTestRoom()
                                    onSyncHud()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan)
                            ) {
                                Text("התחדש בחדר הניסיון (עם תחמושת מלאה)", color = Color.Black, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NeonProgressBar(progress: Float, color: Color, modifier: Modifier = Modifier) {
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0xFF1F2A3E))
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .fillMaxHeight()
                    .background(color)
            )
        }
    }
}

@Composable
private fun VitalBar(label: String, progress: Float, color: Color) {
    Column(modifier = Modifier.width(78.dp)) {
        Text(label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        NeonProgressBar(
            progress = progress,
            color = color,
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
        )
    }
}

@Composable
private fun TopChip(label: String, borderCol: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xCC11192E))
            .border(1.dp, borderCol, RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun ActionCircle(label: String, borderCol: Color, sizeDp: Int, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(Color(0xBB0D1628))
            .border(2.dp, borderCol, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            lineHeight = 11.sp
        )
    }
}

@Composable
private fun GarageModal(
    engine: GameEngine,
    hud: HudSnapshot,
    onSyncHud: () -> Unit,
    onClose: () -> Unit
) {
    val disc = engine.vendorDiscount()
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("מוסך רכבי סייבר — טקסטורות HD רב-זוויתיות", color = NeonGreen, fontSize = 17.sp, fontWeight = FontWeight.Black)
                Text(
                    "יתרה: ${hud.credits} €$  •  רכב פעיל בחדר: ${hud.activeVehicle.titleHe}",
                    color = NeonYellow,
                    fontSize = 12.sp
                )
            }
            TopChip("סגור ✕", NeonRed, onClose)
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(VehicleModel.values().toList()) { model ->
                val owned = engine.ownedVehicles.contains(model)
                val active = hud.activeVehicle == model
                val price = (model.price * disc).roundToInt()
                val swatch = Color(model.bodyR, model.bodyG, model.bodyB)
                val accent = Color(model.accentR, model.accentG, model.accentB)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF141D33), RoundedCornerShape(10.dp))
                        .border(2.dp, if (active) NeonGreen else accent.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(swatch)
                                .border(2.dp, accent, RoundedCornerShape(8.dp))
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                model.titleHe,
                                color = if (active) NeonGreen else Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                "${model.descHe} • מהירות שיא: ${(model.maxSpeed * 20).roundToInt()} קמ\"ש",
                                color = Color(0xFFB0BEC5),
                                fontSize = 11.sp
                            )
                        }
                    }

                    Button(
                        onClick = {
                            engine.buyOrSelectVehicle(model)
                            onSyncHud()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = when {
                                active -> Color(0xFF37474F)
                                owned -> NeonCyan
                                else -> NeonYellow
                            }
                        )
                    ) {
                        Text(
                            text = when {
                                active -> "בחנייה ✓"
                                owned -> "בחר רכב"
                                else -> "קנה $price €$"
                            },
                            color = if (active) Color.White else Color.Black,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RipperdocModal(
    engine: GameEngine,
    hud: HudSnapshot,
    onSyncHud: () -> Unit,
    onClose: () -> Unit
) {
    val disc = engine.vendorDiscount()
    val hpCost = ((140 + hud.hpUpgradeLevel * 90) * disc).roundToInt()
    val ramCost = ((130 + hud.ramUpgradeLevel * 85) * disc).roundToInt()
    val sandyCost = ((160 + hud.sandyUpgradeLevel * 100) * disc).roundToInt()

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("מרפאת RIPPERDOC — שתלי סייבר ושדרוגים", color = NeonCyan, fontSize = 17.sp, fontWeight = FontWeight.Black)
                Text(
                    "יתרה: ${hud.credits} €$  •  SC: ${hud.streetCred}  •  עומס שתלים (Capacity): ${hud.cyberCapacityUsed}/${hud.cyberCapacityMax}",
                    color = NeonYellow,
                    fontSize = 12.sp
                )
            }
            TopChip("סגור ✕", NeonRed, onClose)
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            UpgradeCard(
                modifier = Modifier.weight(1f),
                title = "הגדלת HP מקסימלי (+25)",
                sub = "רמה ${hud.hpUpgradeLevel} • נוכחי: ${hud.maxHp}",
                cost = "$hpCost €$",
                accent = NeonRed
            ) {
                engine.upgradeHpAtRipperdoc()
                onSyncHud()
            }
            UpgradeCard(
                modifier = Modifier.weight(1f),
                title = "הגדלת RAM (+2)",
                sub = "רמה ${hud.ramUpgradeLevel} • נוכחי: ${hud.maxRam.toInt()}",
                cost = "$ramCost €$",
                accent = NeonCyan
            ) {
                engine.upgradeRamAtRipperdoc()
                onSyncHud()
            }
            UpgradeCard(
                modifier = Modifier.weight(1f),
                title = "טעינת Sandevistan (+35%)",
                sub = "רמה ${hud.sandyUpgradeLevel}",
                cost = "$sandyCost €$",
                accent = NeonGreen
            ) {
                engine.upgradeSandyAtRipperdoc()
                onSyncHud()
            }
        }

        Spacer(Modifier.height(8.dp))
        Text("11 חריצי Cyberware (שתלים מלאים):", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(engine.cyberware) { cw ->
                val price = (cw.price * disc).roundToInt()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF141D33), RoundedCornerShape(8.dp))
                        .border(1.dp, if (cw.equipped) NeonGreen else Color(0xFF2B3A5E), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${cw.slot.labelHe}: ${cw.name} (Tier ${cw.tier})",
                            color = if (cw.equipped) NeonGreen else Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "${cw.desc} • עומס: ${cw.capacityCost} • דרוש SC ${cw.scRequired}",
                            color = Color(0xFFB0BEC5),
                            fontSize = 11.sp
                        )
                    }
                    Button(
                        onClick = {
                            engine.buyOrToggleCyberware(cw.id)
                            onSyncHud()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = when {
                                cw.equipped -> Color(0xFF37474F)
                                cw.owned -> NeonCyan
                                else -> NeonYellow
                            }
                        )
                    ) {
                        Text(
                            text = when {
                                cw.equipped -> "מותקן (הסר)"
                                cw.owned -> "התקן"
                                else -> "קנה $price €$"
                            },
                            color = if (cw.equipped) Color.White else Color.Black,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UpgradeCard(
    modifier: Modifier,
    title: String,
    sub: String,
    cost: String,
    accent: Color,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF141C30))
            .border(1.dp, accent, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(8.dp)
    ) {
        Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text(sub, color = Color(0xFFB0BEC5), fontSize = 10.sp)
        Spacer(Modifier.height(4.dp))
        Text("שדרג • $cost", color = accent, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun ShopModal(
    engine: GameEngine,
    hud: HudSnapshot,
    onSyncHud: () -> Unit,
    onClose: () -> Unit
) {
    val disc = engine.vendorDiscount()
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("שוק שחור — נשקים, אספקה ומסחר", color = NeonYellow, fontSize = 17.sp, fontWeight = FontWeight.Black)
                Text(
                    "יתרה: ${hud.credits} €$  •  שלל למכירה: ${hud.scrapCount}  •  הנחת כנופיות: ${((1f - disc) * 100).roundToInt()}%",
                    color = NeonCyan,
                    fontSize = 12.sp
                )
            }
            TopChip("סגור ✕", NeonRed, onClose)
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            UpgradeCard(Modifier.weight(1f), "חבילת תחמושת", "מוסיף תחמושת לכל הנשקים", "${(60 * disc).roundToInt()} €$", NeonGreen) {
                engine.buyAmmoPack()
                onSyncHud()
            }
            UpgradeCard(Modifier.weight(1f), "ערכת ריפוי (Medkit)", "ברשותך: ${hud.medkits}", "${(75 * disc).roundToInt()} €$", NeonRed) {
                engine.buyMedkit()
                onSyncHud()
            }
            UpgradeCard(Modifier.weight(1f), "מכור שלל (${hud.scrapCount})", "+65 €$ לכל רכיב שלל", "מכירה מהירה", NeonPink) {
                engine.sellAllScrap()
                onSyncHud()
            }
            UpgradeCard(Modifier.weight(1f), "שוחד ניקוי מבוקשות", "כוכבים: ${hud.wantedStars}", "${hud.wantedStars * 110} €$", NeonCyan) {
                engine.bribeWantedClear()
                onSyncHud()
            }
        }

        Spacer(Modifier.height(8.dp))
        Text("קטלוג נשקים:", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(engine.weapons) { w ->
                val price = (w.price * disc).roundToInt()
                val equipped = engine.currentWeapon().type == w.type
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF141D33), RoundedCornerShape(8.dp))
                        .border(1.dp, if (equipped) NeonCyan else Color(0xFF2B3A5E), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(w.name, color = if (equipped) NeonCyan else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "נזק: ${w.damage}x${w.pellets} • מחסנית: ${if (w.isMelee) "אינסוף" else w.magSize} • טווח: ${w.range.toInt()}מ'",
                            color = Color(0xFFB0BEC5),
                            fontSize = 11.sp
                        )
                    }
                    Button(
                        onClick = {
                            engine.buyWeaponOrEquip(w.type)
                            onSyncHud()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = when {
                                equipped -> Color(0xFF37474F)
                                w.owned -> NeonCyan
                                else -> NeonYellow
                            }
                        )
                    ) {
                        Text(
                            text = when {
                                equipped -> "מצויד"
                                w.owned -> "צייד"
                                else -> "קנה $price €$"
                            },
                            color = if (equipped) Color.White else Color.Black,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GangsModal(
    engine: GameEngine,
    hud: HudSnapshot,
    onClose: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("כנופיות, מוניטין ו-Street Cred", color = NeonPink, fontSize = 17.sp, fontWeight = FontWeight.Black)
                Text("Street Cred: רמה ${hud.streetCred} (XP ${hud.scXp}/${hud.streetCred * 100}) • חיסולים: ${hud.kills}", color = NeonGreen, fontSize = 12.sp)
            }
            TopChip("סגור ✕", NeonRed, onClose)
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(engine.gangs) { g ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF141D33), RoundedCornerShape(8.dp))
                        .border(1.dp, Color(g.id.colorInt), RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(g.id.labelHe, color = Color(g.id.colorInt), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                        Text("${g.relationHe} (${g.rep})", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Text("${g.id.styleHe} • הנחת מסחר: ${g.discountPercent}%", color = Color(0xFFB0BEC5), fontSize = 11.sp)
                    Spacer(Modifier.height(5.dp))
                    NeonProgressBar(
                        progress = (g.rep + 100f) / 200f,
                        color = Color(g.id.colorInt),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickhackModal(
    engine: GameEngine,
    hud: HudSnapshot,
    onSyncHud: () -> Unit,
    onClose: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("ממשק פריצה — NETRUNNING QUICKHACKS", color = NeonCyan, fontSize = 16.sp, fontWeight = FontWeight.Black)
                Text(
                    "RAM פנוי: ${hud.ram.toInt()}/${hud.maxRam.toInt()} • יעד מכוון: ${hud.targetedEnemyName ?: "אין אויב בכוונת"}",
                    color = NeonGreen,
                    fontSize = 12.sp
                )
            }
            TopChip("סגור ✕", NeonRed, onClose)
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(QuickhackType.values().toList()) { qh ->
                val canAfford = hud.ram >= qh.ramCost
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF101C2C), RoundedCornerShape(8.dp))
                        .border(1.dp, if (canAfford) NeonCyan else Color(0xFF37474F), RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${qh.labelHe} (${qh.ramCost} RAM)", color = NeonCyan, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                        Text(qh.descHe, color = Color.White, fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            engine.castQuickhack(qh)
                            onSyncHud()
                            onClose()
                        },
                        enabled = canAfford,
                        colors = ButtonDefaults.buttonColors(containerColor = NeonGreen)
                    ) {
                        Text("הפעל", color = Color.Black, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}
