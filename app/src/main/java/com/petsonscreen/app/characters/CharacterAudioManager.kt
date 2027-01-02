package com.petsonscreen.app.characters

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class CharacterAudioManager(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val sfxDir = File(appContext.cacheDir, "char_sfx").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val loadedSounds = ConcurrentHashMap<CharacterSfxKind, Int>()
    private val perCharacterCooldownMs = ConcurrentHashMap<String, Long>()

    @Volatile
    private var lastGlobalPlayMs: Long = 0L

    @Volatile
    var isMuted: Boolean = false
        private set

    @Volatile
    var masterVolume: Float = 0.85f
        private set

    @Volatile
    private var ttsEngine: TextToSpeech? = null

    @Volatile
    private var ttsReady: Boolean = false

    @Volatile
    private var ttsInitStarted: Boolean = false

    @Volatile
    private var pendingTtsEvent: CharacterAudioEvent? = null

    @Volatile
    private var released: Boolean = false

    private val audioFocusRequest: AudioFocusRequest? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setWillPauseWhenDucked(false)
            .build()
    } else {
        null
    }

    init {
        preloadAllSfxAsync()
    }

    fun setMuted(muted: Boolean) {
        isMuted = muted
        if (muted) {
            runCatching { ttsEngine?.stop() }
        }
    }

    fun setVolume(volume: Float) {
        masterVolume = volume.coerceIn(0f, 1f)
    }

    fun canEmitNow(
        instanceId: String,
        priority: Int,
        nowMs: Long = SystemClock.uptimeMillis()
    ): Boolean {
        if (released || isMuted || masterVolume <= 0.02f) return false
        val charCooldown = if (priority >= 3) 800L else PER_CHARACTER_COOLDOWN_MS
        val globalGap = if (priority >= 3) 350L else MIN_GLOBAL_GAP_MS
        val lastChar = perCharacterCooldownMs[instanceId] ?: 0L
        if (nowMs - lastChar < charCooldown) return false
        if (nowMs - lastGlobalPlayMs < globalGap) return false
        return true
    }

    fun handleEvent(event: CharacterAudioEvent, nowMs: Long = SystemClock.uptimeMillis()): Boolean {
        if (!canEmitNow(event.instanceId, event.priority, nowMs)) return false
        perCharacterCooldownMs[event.instanceId] = nowMs
        lastGlobalPlayMs = nowMs

        requestTransientFocus()
        playSfxInternal(event.sfxKind)
        val speech = event.speechText?.trim()
        if (!speech.isNullOrEmpty() && !speech.startsWith("Zzz", ignoreCase = true) && !speech.startsWith("*")) {
            speakPhrase(speech, event)
        }
        return true
    }

    fun playSfxOnly(instanceId: String, sfxKind: CharacterSfxKind, priority: Int = 1): Boolean {
        return handleEvent(
            CharacterAudioEvent(
                instanceId = instanceId,
                variantIndex = 0,
                sfxKind = sfxKind,
                speechText = null,
                priority = priority
            )
        )
    }

    private fun playSfxInternal(kind: CharacterSfxKind) {
        val soundId = loadedSounds[kind]
        if (soundId != null && soundId > 0) {
            val vol = masterVolume.coerceIn(0f, 1f)
            runCatching { soundPool.play(soundId, vol, vol, 1, 0, 1f) }
        }
    }

    private fun speakPhrase(text: String, event: CharacterAudioEvent) {
        if (released || isMuted) return
        val engine = ttsEngine
        if (engine == null && !ttsInitStarted) {
            ttsInitStarted = true
            pendingTtsEvent = event
            runCatching {
                ttsEngine = TextToSpeech(appContext) { status ->
                    if (status == TextToSpeech.SUCCESS && !released) {
                        ttsReady = true
                        val active = ttsEngine ?: return@TextToSpeech
                        runCatching { active.language = Locale.US }
                        val pending = pendingTtsEvent
                        pendingTtsEvent = null
                        if (pending != null && !isMuted && !released) {
                            speakWithEngine(active, pending.speechText.orEmpty(), pending)
                        }
                    }
                }
            }
            return
        }
        if (ttsReady && engine != null) {
            speakWithEngine(engine, text, event)
        }
    }

    private fun speakWithEngine(engine: TextToSpeech, text: String, event: CharacterAudioEvent) {
        if (text.isBlank()) return
        runCatching {
            engine.setPitch(event.pitch.coerceIn(0.65f, 1.45f))
            engine.setSpeechRate(event.rate.coerceIn(0.75f, 1.30f))
            val params = android.os.Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, masterVolume.coerceIn(0f, 1f))
            }
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, "char_${event.instanceId}_${System.nanoTime()}")
        }
    }

    private fun requestTransientFocus() {
        val am = audioManager ?: return
        val req = audioFocusRequest ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { am.requestAudioFocus(req) }
        }
    }

    fun release() {
        released = true
        scope.cancel()
        val req = audioFocusRequest
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && req != null) {
            runCatching { audioManager?.abandonAudioFocusRequest(req) }
        }
        runCatching {
            ttsEngine?.stop()
            ttsEngine?.shutdown()
        }
        ttsEngine = null
        ttsReady = false
        loadedSounds.clear()
        runCatching { soundPool.release() }
    }

    private fun preloadAllSfxAsync() {
        scope.launch {
            CharacterSfxKind.entries.forEach { kind ->
                if (released) return@forEach
                val file = File(sfxDir, "${kind.name.lowercase()}.wav")
                if (!file.exists() || file.length() < 64L) {
                    val pcm = synthesizeSfxSamples(kind)
                    writeMonoWav(file, SAMPLE_RATE, pcm)
                }
                val id = runCatching { soundPool.load(file.absolutePath, 1) }.getOrDefault(0)
                if (id > 0) {
                    loadedSounds[kind] = id
                }
            }
        }
    }

    companion object {
        const val SAMPLE_RATE = 22050
        const val PER_CHARACTER_COOLDOWN_MS = 2200L
        const val MIN_GLOBAL_GAP_MS = 900L

        fun synthesizeSfxSamples(kind: CharacterSfxKind): ShortArray {
            val rng = Random(kind.name.hashCode())
            return when (kind) {
                CharacterSfxKind.FOOTSTEP -> {
                    val n = (SAMPLE_RATE * 0.08f).toInt()
                    ShortArray(n) { i ->
                        val t = i / SAMPLE_RATE.toFloat()
                        val env = exp(-t * 48f)
                        val noise = (rng.nextFloat() * 2f - 1f) * 0.45f
                        val thump = sin(2.0 * PI * 140.0 * t)
                        ((thump * 0.65 + noise) * env * 9000.0).toInt().coerceIn(-32000, 32000).toShort()
                    }
                }
                CharacterSfxKind.JUMP_LAND -> {
                    val n = (SAMPLE_RATE * 0.16f).toInt()
                    ShortArray(n) { i ->
                        val t = i / SAMPLE_RATE.toFloat()
                        val env = exp(-t * 22f)
                        val f = 175.0 * exp(-t * 10.0) + 58.0
                        val s = sin(2.0 * PI * f * t) + (rng.nextFloat() * 2f - 1f) * 0.25f
                        (s * env * 14000.0).toInt().coerceIn(-32000, 32000).toShort()
                    }
                }
                CharacterSfxKind.HAMMER_SLAM -> {
                    val n = (SAMPLE_RATE * 0.36f).toInt()
                    ShortArray(n) { i ->
                        val t = i / SAMPLE_RATE.toFloat()
                        val env = exp(-t * 8.5f)
                        val anvil = sin(2.0 * PI * 420.0 * t) * 0.4 + sin(2.0 * PI * 98.0 * exp(-t * 6.0) * t) * 0.8
                        val spark = (rng.nextFloat() * 2f - 1f) * 0.22f * exp(-t * 16f)
                        ((anvil + spark) * env * 18000.0).toInt().coerceIn(-32000, 32000).toShort()
                    }
                }
                CharacterSfxKind.MAGIC_CAST -> {
                    val notes = doubleArrayOf(784.0, 1046.5, 1318.5, 1568.0)
                    val n = (SAMPLE_RATE * 0.52f).toInt()
                    ShortArray(n) { i ->
                        val t = i / SAMPLE_RATE.toFloat()
                        var mix = 0.0
                        notes.forEachIndexed { idx, hz ->
                            val onset = idx * 0.07f
                            if (t >= onset) {
                                val env = exp(-(t - onset) * 7.5f)
                                mix += sin(2.0 * PI * hz * t) * env
                            }
                        }
                        (mix * 9500.0).toInt().coerceIn(-32000, 32000).toShort()
                    }
                }
                CharacterSfxKind.ROYAL_FANFARE -> {
                    val chord = doubleArrayOf(523.25, 659.25, 783.99, 1046.5)
                    val n = (SAMPLE_RATE * 0.65f).toInt()
                    ShortArray(n) { i ->
                        val t = i / SAMPLE_RATE.toFloat()
                        var mix = 0.0
                        chord.forEachIndexed { idx, hz ->
                            val onset = idx * 0.08f
                            if (t >= onset) {
                                val env = exp(-(t - onset) * 4.2f)
                                mix += (sin(2.0 * PI * hz * t) + 0.3 * sin(4.0 * PI * hz * t)) * env
                            }
                        }
                        (mix * 8000.0).toInt().coerceIn(-32000, 32000).toShort()
                    }
                }
                CharacterSfxKind.OCEAN_SPLASH -> {
                    val n = (SAMPLE_RATE * 0.45f).toInt()
                    ShortArray(n) { i ->
                        val t = i / SAMPLE_RATE.toFloat()
                        val env = sin(PI * (t / 0.45f)).toFloat() * exp(-t * 2.5f)
                        val surf = (rng.nextFloat() * 2f - 1f) * 0.72f + sin(2.0 * PI * 210.0 * t) * 0.25f
                        (surf * env * 13500.0).toInt().coerceIn(-32000, 32000).toShort()
                    }
                }
                CharacterSfxKind.ARROW_TWANG -> {
                    val n = (SAMPLE_RATE * 0.28f).toInt()
                    ShortArray(n) { i ->
                        val t = i / SAMPLE_RATE.toFloat()
                        val env = exp(-t * 14f)
                        val f = 680.0 - 420.0 * (t / 0.28f)
                        val w = sin(2.0 * PI * f * t) + 0.35 * sin(4.0 * PI * f * t)
                        (w * env * 13500.0).toInt().coerceIn(-32000, 32000).toShort()
                    }
                }
                CharacterSfxKind.LANTERN_CHIME -> {
                    val notes = doubleArrayOf(987.77, 1318.5, 1760.0)
                    val n = (SAMPLE_RATE * 0.56f).toInt()
                    ShortArray(n) { i ->
                        val t = i / SAMPLE_RATE.toFloat()
                        var mix = 0.0
                        notes.forEachIndexed { idx, hz ->
                            val onset = idx * 0.10f
                            if (t >= onset) {
                                val env = exp(-(t - onset) * 5.8f)
                                mix += sin(2.0 * PI * hz * t) * env
                            }
                        }
                        (mix * 9000.0).toInt().coerceIn(-32000, 32000).toShort()
                    }
                }
                CharacterSfxKind.SPEAR_SWISH -> {
                    val n = (SAMPLE_RATE * 0.24f).toInt()
                    ShortArray(n) { i ->
                        val t = i / SAMPLE_RATE.toFloat()
                        val env = sin(PI * (t / 0.24f)).toFloat()
                        val air = (rng.nextFloat() * 2f - 1f) * 0.65f + sin(2.0 * PI * (500.0 + 900.0 * t) * t) * 0.35f
                        (air * env * 14000.0).toInt().coerceIn(-32000, 32000).toShort()
                    }
                }
                CharacterSfxKind.HARP_CHORD -> {
                    val arp = doubleArrayOf(523.25, 659.25, 783.99, 987.77, 1174.66)
                    val n = (SAMPLE_RATE * 0.72f).toInt()
                    ShortArray(n) { i ->
                        val t = i / SAMPLE_RATE.toFloat()
                        var mix = 0.0
                        arp.forEachIndexed { idx, hz ->
                            val onset = idx * 0.085f
                            if (t >= onset) {
                                val env = exp(-(t - onset) * 4.5f)
                                mix += (sin(2.0 * PI * hz * t) + 0.2 * sin(4.0 * PI * hz * t)) * env
                            }
                        }
                        (mix * 7200.0).toInt().coerceIn(-32000, 32000).toShort()
                    }
                }
                CharacterSfxKind.CAMERA_SHUTTER -> {
                    val n = (SAMPLE_RATE * 0.16f).toInt()
                    ShortArray(n) { i ->
                        val t = i / SAMPLE_RATE.toFloat()
                        val click1 = if (t < 0.04f) exp(-t * 95f) else 0f
                        val click2 = if (t in 0.06f..0.14f) exp(-(t - 0.06f) * 85f) else 0f
                        val snap = (rng.nextFloat() * 2f - 1f) * 0.6f + sin(2.0 * PI * 1850.0 * t) * 0.4f
                        (snap * (click1 + click2) * 16000.0).toInt().coerceIn(-32000, 32000).toShort()
                    }
                }
                CharacterSfxKind.GIGGLE -> {
                    val n = (SAMPLE_RATE * 0.26f).toInt()
                    ShortArray(n) { i ->
                        val t = i / SAMPLE_RATE.toFloat()
                        val chirp = if (t < 0.11f) 760.0 + 380.0 * (t / 0.11f) else 920.0 + 460.0 * ((t - 0.11f) / 0.15f)
                        val env = abs(sin(PI * (t / 0.13f))).toFloat() * exp(-t * 3.0f)
                        (sin(2.0 * PI * chirp * t) * env * 10500.0).toInt().coerceIn(-32000, 32000).toShort()
                    }
                }
                CharacterSfxKind.SLEEP_YAWN -> {
                    val n = (SAMPLE_RATE * 0.42f).toInt()
                    ShortArray(n) { i ->
                        val t = i / SAMPLE_RATE.toFloat()
                        val freq = 340.0 - 150.0 * (t / 0.42f)
                        val env = sin(PI * (t / 0.42f)).toFloat() * 0.7f
                        (sin(2.0 * PI * freq * t) * env * 8500.0).toInt().coerceIn(-32000, 32000).toShort()
                    }
                }
                CharacterSfxKind.DRAGON_WING -> {
                    val n = (SAMPLE_RATE * 0.36f).toInt()
                    ShortArray(n) { i ->
                        val t = i / SAMPLE_RATE.toFloat()
                        val env = sin(PI * (t / 0.36f)).toFloat() * exp(-t * 2.2f)
                        val sweep = 148.0 - 82.0 * (t / 0.36f)
                        val air = (rng.nextFloat() * 2f - 1f) * 0.58f
                        val pulse = sin(2.0 * PI * sweep * t) * 0.55
                        ((air + pulse) * env * 13500.0).toInt().coerceIn(-32000, 32000).toShort()
                    }
                }
                CharacterSfxKind.DRAGON_ROAR -> {
                    val n = (SAMPLE_RATE * 0.68f).toInt()
                    ShortArray(n) { i ->
                        val t = i / SAMPLE_RATE.toFloat()
                        val attack = (t / 0.08f).coerceAtMost(1f)
                        val env = attack * exp(-t * 2.6f)
                        val baseHz = 76.0 - 18.0 * (t / 0.68f)
                        val growl = sin(2.0 * PI * baseHz * t) * 0.65 +
                            sin(2.0 * PI * (baseHz * 2.02) * t) * 0.42 +
                            sin(2.0 * PI * (baseHz * 3.05) * t) * 0.25
                        val breathNoise = (rng.nextFloat() * 2f - 1f) * 0.34f
                        ((growl + breathNoise) * env * 17500.0).toInt().coerceIn(-32000, 32000).toShort()
                    }
                }
                CharacterSfxKind.DRAGON_BREATH -> {
                    val n = (SAMPLE_RATE * 0.50f).toInt()
                    ShortArray(n) { i ->
                        val t = i / SAMPLE_RATE.toFloat()
                        val env = sin(PI * (t / 0.50f)).toFloat() * exp(-t * 1.8f)
                        val roarWind = (rng.nextFloat() * 2f - 1f) * 0.65f
                        val shimmer = sin(2.0 * PI * 320.0 * t) * 0.20 + sin(2.0 * PI * 640.0 * t) * 0.14
                        ((roarWind + shimmer) * env * 13500.0).toInt().coerceIn(-32000, 32000).toShort()
                    }
                }
                CharacterSfxKind.DRAGON_LAND -> {
                    val n = (SAMPLE_RATE * 0.26f).toInt()
                    ShortArray(n) { i ->
                        val t = i / SAMPLE_RATE.toFloat()
                        val env = exp(-t * 14f)
                        val thud = sin(2.0 * PI * (128.0 * exp(-t * 11.0) + 42.0) * t) * 0.85
                        val dust = (rng.nextFloat() * 2f - 1f) * 0.28f * exp(-t * 18f)
                        ((thud + dust) * env * 16500.0).toInt().coerceIn(-32000, 32000).toShort()
                    }
                }
            }
        }

        private fun writeMonoWav(file: File, sampleRate: Int, samples: ShortArray) {
            val dataBytes = samples.size * 2
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray())
                putInt(36 + dataBytes)
                put("WAVE".toByteArray())
                put("fmt ".toByteArray())
                putInt(16)
                putShort(1)
                putShort(1)
                putInt(sampleRate)
                putInt(sampleRate * 2)
                putShort(2)
                putShort(16)
                put("data".toByteArray())
                putInt(dataBytes)
            }.array()

            val pcmBuffer = ByteBuffer.allocate(dataBytes).order(ByteOrder.LITTLE_ENDIAN)
            for (s in samples) pcmBuffer.putShort(s)

            FileOutputStream(file).use { fos ->
                fos.write(header)
                fos.write(pcmBuffer.array())
            }
        }
    }
}
