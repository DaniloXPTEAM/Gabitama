package com.gabi.assistant.mini

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.gabi.assistant.computer.GabiComputer
import com.gabi.assistant.domain.JavisRepository
import com.gabi.assistant.voice.GeminiLiveClient
import com.gabi.assistant.voice.JavisSpeechRecognizer
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@EntryPoint
@InstallIn(SingletonComponent::class)
interface MiniGabiEntry {
    fun live(): GeminiLiveClient
    fun repository(): JavisRepository
    fun speech(): JavisSpeechRecognizer
}

/**
 * A Gabi em miniatura por cima dos outros aplicativos, nos moldes do mascote de mesa do dono:
 * fica parada, passeia, brinca, dorme, mostra quando ouve, fala ou trabalha no computador, avisa
 * quando termina, pode ser arrastada e abre o aplicativo ao toque.
 *
 * A janela é a da acessibilidade (a mesma permissão que a Gabi já usa), sem permissão nova.
 */
object MiniGabi {
    private const val PREFS = "gabi_mini"
    private const val ENABLED = "enabled"
    private const val SIZE = "size"
    private const val X = "x"
    private const val Y = "y"
    const val SIZE_MIN = 56
    const val SIZE_MAX = 200
    private const val SIZE_DEFAULT = 90
    private const val SLEEP_AFTER_MS = 5 * 60_000L
    private const val FRAME_MS = 83L // 12 quadros por segundo bastam no tamanho pequeno

    private enum class Pose(val folder: String?, val still: String?) {
        IDLE("idle", null), LISTENING("listening", null), TALKING("talking", null),
        COMPUTER(null, "gabi-computador.png"), SLEEPING(null, "gabi-dormir.png"),
        READING(null, "gabi-ler.png"), EATING(null, "gabi-comer.png"),
    }

    private var service: AccessibilityService? = null
    private var window: LinearLayout? = null
    private var image: ImageView? = null
    private var balloon: TextView? = null
    private var params: WindowManager.LayoutParams? = null
    private var scope: CoroutineScope? = null
    private var loop: Job? = null
    /** Telas do próprio aplicativo à vista: com ele aberto, a miniatura sai da frente. */
    private var ownScreens = 0
    private var dragging = false
    private var touchedAt = 0L
    private var hopUntil = 0L

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun enabled(context: Context) = prefs(context).getBoolean(ENABLED, false)
    fun size(context: Context) = prefs(context).getInt(SIZE, SIZE_DEFAULT)

    fun setEnabled(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(ENABLED, on).apply()
        refresh()
    }

    fun setSize(context: Context, dp: Int) {
        prefs(context).edit().putInt(SIZE, dp.coerceIn(SIZE_MIN, SIZE_MAX)).apply()
        refresh()
    }

    fun watchApp(app: Application) {
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) { ownScreens++ }
            override fun onActivityStopped(activity: Activity) { ownScreens = (ownScreens - 1).coerceAtLeast(0) }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }

    fun attach(on: AccessibilityService) {
        service = on
        refresh()
    }

    fun detach() {
        remove()
        service = null
    }

    private fun refresh() {
        remove()
        val on = service ?: return
        if (enabled(on)) runCatching { show(on) }.onFailure { remove() }
    }

    private fun remove() {
        loop?.cancel()
        loop = null
        scope = null
        val view = window ?: return
        runCatching { service?.getSystemService(WindowManager::class.java)?.removeView(view) }
        window = null
        image = null
        balloon = null
        params = null
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun show(on: AccessibilityService) {
        val density = on.resources.displayMetrics.density
        fun px(dp: Int) = (dp * density).toInt()
        val height = px(size(on))
        val width = height * 3 / 4

        val text = TextView(on).apply {
            setTextColor(Color.BLACK)
            textSize = 12f
            maxWidth = px(180)
            setPadding(px(10), px(6), px(10), px(6))
            background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = px(12).toFloat() }
            visibility = View.GONE
        }
        val picture = ImageView(on).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Gabi"
        }
        val root = LinearLayout(on).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
            addView(text)
            addView(picture, LinearLayout.LayoutParams(width, height))
        }
        val screen = on.resources.displayMetrics
        // Ancorada embaixo: o balão cresce para cima e os pés não saem do lugar.
        val place = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.START
            x = prefs(on).getInt(X, screen.widthPixels - width - px(8)).coerceIn(0, screen.widthPixels - width)
            y = prefs(on).getInt(Y, px(120)).coerceIn(0, screen.heightPixels - height)
        }
        val windows = on.getSystemService(WindowManager::class.java)
        windows.addView(root, place)
        window = root
        image = picture
        balloon = text
        params = place
        touchedAt = SystemClock.uptimeMillis()

        val slop = ViewConfiguration.get(on).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        picture.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX; downY = event.rawY; startX = place.x; startY = place.y
                    dragging = false
                    touchedAt = SystemClock.uptimeMillis()
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (dragging || abs(dx) > slop || abs(dy) > slop) {
                        dragging = true
                        place.x = (startX + dx.toInt()).coerceIn(0, screen.widthPixels - width)
                        place.y = (startY - dy.toInt()).coerceIn(0, screen.heightPixels - height)
                        runCatching { windows.updateViewLayout(root, place) }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    touchedAt = SystemClock.uptimeMillis()
                    if (dragging) {
                        prefs(on).edit().putInt(X, place.x).putInt(Y, place.y).apply()
                    } else if (event.actionMasked == MotionEvent.ACTION_UP) {
                        openGabi(on)
                    }
                    dragging = false
                }
            }
            true
        }

        val main = MainScope()
        scope = main
        loop = main.launch { live(on, width, height) }
    }

    private fun openGabi(context: Context) {
        runCatching {
            context.startActivity(
                Intent(context, com.gabi.assistant.MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            )
        }
    }

    private suspend fun live(context: Context, width: Int, height: Int) {
        val entry = EntryPointAccessors.fromApplication(context.applicationContext, MiniGabiEntry::class.java)
        val gemini = entry.live()
        val repository = entry.repository()
        val speech = entry.speech()
        val power = context.getSystemService(PowerManager::class.java)
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        val windows = context.getSystemService(WindowManager::class.java)
        val density = context.resources.displayMetrics.density

        val frames = HashMap<String, List<String>>()
        var stillName: String? = null
        var still: Bitmap? = null
        var frame = 0
        var working = GabiComputer.tasks.value.isNotEmpty()
        var balloonUntil = 0L
        var walkTo: Int? = null
        var play: Pose? = null
        var playUntil = 0L
        var nextPlay = SystemClock.uptimeMillis() + Random.nextLong(8_000, 20_000)

        while (currentCoroutineContextIsActive()) {
            val root = window ?: return
            val picture = image ?: return
            val place = params ?: return
            val now = SystemClock.uptimeMillis()
            val hidden = ownScreens > 0 || power?.isInteractive == false || keyguard?.isKeyguardLocked == true
            root.visibility = if (hidden) View.GONE else View.VISIBLE
            if (hidden) {
                walkTo = null
                delay(700L)
                continue
            }

            // Terminou no computador: um pulinho e o balão.
            val busy = GabiComputer.tasks.value.isNotEmpty()
            if (working && !busy) {
                delay(600L) // o resultado é gravado logo depois de a tarefa sair da lista
                val ok = GabiComputer.lastFinished(context)
                balloon?.text = if (ok) "Terminei no computador!" else "Parei no computador."
                balloon?.visibility = View.VISIBLE
                balloonUntil = SystemClock.uptimeMillis() + 8_000L
                hopUntil = SystemClock.uptimeMillis() + 2_000L
                touchedAt = SystemClock.uptimeMillis()
            }
            working = busy
            if (balloonUntil != 0L && now > balloonUntil) {
                balloon?.visibility = View.GONE
                balloonUntil = 0L
            }

            val talking = gemini.isSpeaking.value || repository.isSpeaking.value
            val listening = gemini.isConnected.value || speech.isListening.value
            if (talking || listening || busy || dragging) {
                touchedAt = now
                walkTo = null
                play = null
                nextPlay = now + Random.nextLong(8_000, 20_000)
            }
            val asleep = now - touchedAt > SLEEP_AFTER_MS
            if (play != null && now > playUntil) play = null

            // Parada e acordada: de tempos em tempos passeia ou brinca.
            if (!talking && !listening && !busy && !dragging && !asleep && walkTo == null && play == null && now > nextPlay) {
                when (Random.nextInt(5)) {
                    0 -> play = Pose.READING
                    1 -> play = Pose.EATING
                    else -> walkTo = Random.nextInt(0, (context.resources.displayMetrics.widthPixels - width).coerceAtLeast(1))
                }
                playUntil = now + 8_000L
                nextPlay = now + Random.nextLong(15_000, 35_000)
            }

            val pose = when {
                talking -> Pose.TALKING
                listening -> Pose.LISTENING
                busy -> Pose.COMPUTER
                asleep -> Pose.SLEEPING
                else -> play ?: Pose.IDLE
            }

            // Com o uniforme há animação de corrida; sem ele, o passo é o balanço da pose parada.
            val running = walkTo != null && com.gabi.assistant.ui.theme.GabiStyle.uniform
            if (pose.folder != null) {
                val folder = com.gabi.assistant.ui.theme.GabiStyle.folder(if (running) "walking" else pose.folder)
                val files = frames.getOrPut(folder) {
                    withContext(Dispatchers.IO) {
                        context.assets.list(folder)?.filter { it.endsWith(".webp") }?.sorted().orEmpty()
                    }
                }
                if (files.isNotEmpty()) {
                    // Os vídeos são de 24 quadros por segundo: de dois em dois.
                    val name = "$folder/${files[frame % files.size]}"
                    decode(context, name, height)?.let { picture.setImageBitmap(it) }
                    frame += 2
                }
                stillName = null
            } else {
                val wanted = com.gabi.assistant.ui.theme.GabiStyle.miniImage(pose.still!!)
                if (stillName != wanted) {
                    stillName = wanted
                    still = decode(context, wanted, height)
                }
                still?.let { picture.setImageBitmap(it) }
            }

            // Movimento: passo ao andar, pulo ao comemorar, respiração quando é desenho parado.
            val wave = sin(now / 130.0).toFloat()
            val target = walkTo
            picture.translationY = 0f
            picture.rotation = 0f
            picture.scaleY = 1f
            if (target != null) {
                val step = (4 * density).toInt().coerceAtLeast(1)
                val left = target < place.x
                picture.scaleX = if (left) -1f else 1f
                if (!running) {
                    picture.translationY = -abs(wave) * 3 * density
                    picture.rotation = wave * 4f
                }
                place.x = if (left) (place.x - step).coerceAtLeast(target) else (place.x + step).coerceAtMost(target)
                runCatching { windows.updateViewLayout(root, place) }
                if (place.x == target) {
                    walkTo = null
                    picture.scaleX = 1f
                    prefs(context).edit().putInt(X, place.x).apply()
                }
            } else {
                picture.scaleX = 1f
                if (now < hopUntil) picture.translationY = -abs(wave) * 8 * density
                else if (pose.folder == null) picture.scaleY = 1f + 0.015f * sin(now / 600.0).toFloat()
            }

            delay(if (pose.folder != null || target != null || now < hopUntil) FRAME_MS else 150L)
        }
    }

    private suspend fun currentCoroutineContextIsActive() = kotlinx.coroutines.currentCoroutineContext().isActive

    private suspend fun decode(context: Context, path: String, height: Int): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.assets.open(path).use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outHeight / (sample * 2) >= height) sample *= 2
            context.assets.open(path).use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            }
        }.getOrNull()
    }
}
