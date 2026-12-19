package com.petsonscreen.app.emote

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class EmoteAudioPlayer(context: Context) {

    private val appContext = context.applicationContext
    private val sfxCacheDir = File(appContext.cacheDir, "emote_sfx").apply { mkdirs() }

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(6)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val loadedSounds = ConcurrentHashMap<String, Int>()
    private val activeStreams = ConcurrentHashMap<String, Int>()
    private val triggeredCues = HashSet<String>()
    private val stoppedCues = HashSet<String>()

    @Volatile
    var isMuted: Boolean = false
        private set

    fun setMuted(muted: Boolean) {
        isMuted = muted
        activeStreams.values.forEach { streamId ->
            val vol = if (muted) 0f else 0.85f
            runCatching { soundPool.setVolume(streamId, vol, vol) }
        }
    }

    fun prepareCuesAsync(scope: CoroutineScope, emoteId: String, cues: List<EmoteAudioCue>) {
        scope.launch(Dispatchers.IO) {
            cues.forEach { cue ->
                if (!loadedSounds.containsKey(cue.cueKey)) {
                    val soundId = loadOrSynthesizeCue(emoteId, cue)
                    if (soundId > 0) {
                        loadedSounds[cue.cueKey] = soundId
                    }
                }
            }
        }
    }

    fun resetPlayback() {
        stopAllActive()
        triggeredCues.clear()
        stoppedCues.clear()
    }

    fun step(cues: List<EmoteAudioCue>, simTimeMs: Long) {
        for (cue in cues) {
            if (simTimeMs >= cue.triggerMs && triggeredCues.add(cue.id)) {
                val soundId = loadedSounds[cue.cueKey]
                if (soundId != null && soundId > 0) {
                    val vol = if (isMuted) 0f else cue.volume.coerceIn(0f, 1f)
                    val loopMode = if (cue.loop) -1 else 0
                    val streamId = soundPool.play(soundId, vol, vol, 1, loopMode, 1f)
                    if (streamId > 0) {
                        activeStreams[cue.id] = streamId
                    }
                }
            }
            val stopAt = cue.stopAtMs
            if (stopAt != null && simTimeMs >= stopAt && stoppedCues.add(cue.id)) {
                activeStreams.remove(cue.id)?.let { streamId ->
                    runCatching { soundPool.stop(streamId) }
                }
            }
        }
    }

    fun stopAllActive() {
        activeStreams.values.forEach { streamId ->
            runCatching { soundPool.stop(streamId) }
        }
        activeStreams.clear()
    }

    fun release() {
        stopAllActive()
        loadedSounds.clear()
        runCatching { soundPool.release() }
    }

    private suspend fun loadOrSynthesizeCue(emoteId: String, cue: EmoteAudioCue): Int =
        withContext(Dispatchers.IO) {
            // 1. Check custom bundled asset first if specified
            if (!cue.assetPath.isNullOrBlank()) {
                val fullPath = "emotes/$emoteId/${cue.assetPath}"
                runCatching {
                    appContext.assets.openFd(fullPath).use { afd ->
                        return@withContext soundPool.load(afd, 1)
                    }
                }
            }

            // 2. Synthesize clean 16-bit mono WAV into cacheDir
            val wavFile = File(sfxCacheDir, "${cue.cueKey.lowercase()}.wav")
            if (!wavFile.exists() || wavFile.length() < 64L) {
                val samples = synthesizeSamples(cue.cueKey)
                writeMonoWav(wavFile, SAMPLE_RATE, samples)
            }
            runCatching { soundPool.load(wavFile.absolutePath, 1) }.getOrDefault(0)
        }

    private fun synthesizeSamples(cueKey: String): ShortArray {
        val rand = Random(cueKey.hashCode())
        return when (cueKey.uppercase()) {
            "COMMAND_WHISTLE" -> {
                val count = (SAMPLE_RATE * 0.42f).toInt()
                ShortArray(count) { i ->
                    val t = i / SAMPLE_RATE.toFloat()
                    val freq = 920f + 980f * (t / 0.42f)
                    val env = sin(PI * (t / 0.42f)).toFloat()
                    val wave = sin(2.0 * PI * freq * t) + 0.25 * sin(4.0 * PI * freq * t)
                    (wave * env * 14500.0).toInt().coerceIn(-32000, 32000).toShort()
                }
            }

            "HELI_ROTOR" -> {
                val count = (SAMPLE_RATE * 0.40f).toInt()
                ShortArray(count) { i ->
                    val t = i / SAMPLE_RATE.toFloat()
                    val chopEnv = (0.38f + 0.62f * kotlin.math.abs(sin(2.0 * PI * 14.0 * t)).toFloat())
                    val lowThump = sin(2.0 * PI * 58.0 * t)
                    val bladeAir = (rand.nextFloat() * 2f - 1f) * 0.45f
                    ((lowThump * 0.65f + bladeAir) * chopEnv * 12000.0)
                        .toInt().coerceIn(-32000, 32000).toShort()
                }
            }

            "HELI_LAND_THUD" -> {
                val count = (SAMPLE_RATE * 0.36f).toInt()
                ShortArray(count) { i ->
                    val t = i / SAMPLE_RATE.toFloat()
                    val freq = 135f * exp(-t * 6.5f) + 42f
                    val env = exp(-t * 9.5f)
                    val thud = sin(2.0 * PI * freq * t) + (rand.nextFloat() * 2f - 1f) * 0.18f * env
                    (thud * env * 22000.0).toInt().coerceIn(-32000, 32000).toShort()
                }
            }

            "DOOR_CHIME" -> {
                val count = (SAMPLE_RATE * 0.45f).toInt()
                ShortArray(count) { i ->
                    val t = i / SAMPLE_RATE.toFloat()
                    val freq = if (t < 0.18f) 660.0 else 880.0
                    val localT = if (t < 0.18f) t else (t - 0.18f)
                    val env = exp(-localT * 9f)
                    val s = sin(2.0 * PI * freq * t) + 0.3 * sin(4.0 * PI * freq * t)
                    (s * env * 13000.0).toInt().coerceIn(-32000, 32000).toShort()
                }
            }

            "GIFT_SHIMMER" -> {
                val notes = doubleArrayOf(1046.5, 1318.5, 1567.98, 2093.0)
                val count = (SAMPLE_RATE * 0.72f).toInt()
                ShortArray(count) { i ->
                    val t = i / SAMPLE_RATE.toFloat()
                    val idx = ((t / 0.14f).toInt()).coerceIn(0, notes.lastIndex)
                    val noteStart = idx * 0.14f
                    val env = exp(-(t - noteStart).coerceAtLeast(0f) * 6.5f)
                    val wave = sin(2.0 * PI * notes[idx] * t) + 0.25 * sin(2.0 * PI * notes[idx] * 2.0 * t)
                    (wave * env * 12500.0).toInt().coerceIn(-32000, 32000).toShort()
                }
            }

            "COIN_BURST" -> {
                val count = (SAMPLE_RATE * 0.32f).toInt()
                ShortArray(count) { i ->
                    val t = i / SAMPLE_RATE.toFloat()
                    val freq = if (t < 0.08f) 1318.5 else 1975.5
                    val env = exp(-t * 11f)
                    (sin(2.0 * PI * freq * t) * env * 15000.0).toInt().coerceIn(-32000, 32000).toShort()
                }
            }

            "VICTORY_FANFARE" -> {
                val chord = doubleArrayOf(523.25, 659.25, 783.99, 1046.5)
                val count = (SAMPLE_RATE * 1.1f).toInt()
                ShortArray(count) { i ->
                    val t = i / SAMPLE_RATE.toFloat()
                    var mix = 0.0
                    chord.forEachIndexed { idx, hz ->
                        val onset = idx * 0.09f
                        if (t >= onset) {
                            val dt = t - onset
                            val env = exp(-dt * 2.6f)
                            mix += (sin(2.0 * PI * hz * t) + 0.3 * sin(4.0 * PI * hz * t)) * env
                        }
                    }
                    (mix * 7200.0).toInt().coerceIn(-32000, 32000).toShort()
                }
            }

            "HORSE_NEIGH" -> {
                val count = (SAMPLE_RATE * 0.72f).toInt()
                ShortArray(count) { i ->
                    val t = i / SAMPLE_RATE.toFloat()
                    val sweep = if (t < 0.25f) 460f + 440f * (t / 0.25f) else 900f - 480f * ((t - 0.25f) / 0.47f)
                    val vibrato = sin(2.0 * PI * 22.0 * t).toFloat() * 48f
                    val env = sin(PI * (t / 0.72f)).toFloat() * exp(-t * 1.2f)
                    val f = sweep + vibrato
                    val wave = 0.65 * sin(2.0 * PI * f * t) +
                        0.30 * sin(2.0 * PI * f * 2.0 * t) +
                        0.15 * sin(2.0 * PI * f * 3.0 * t)
                    (wave * env * 14500.0).toInt().coerceIn(-32000, 32000).toShort()
                }
            }

            "HORSE_GALLOP" -> {
                val count = (SAMPLE_RATE * 0.64f).toInt()
                val beats = floatArrayOf(0.02f, 0.14f, 0.32f, 0.44f)
                ShortArray(count) { i ->
                    val t = i / SAMPLE_RATE.toFloat()
                    var mix = 0.0
                    for (b in beats) {
                        if (t >= b) {
                            val dt = t - b
                            val env = exp(-dt * 42f)
                            val f = 185f * exp(-dt * 12f) + 65f
                            mix += (sin(2.0 * PI * f * dt) + (rand.nextFloat() * 2f - 1f) * 0.4f) * env
                        }
                    }
                    (mix * 17000.0).toInt().coerceIn(-32000, 32000).toShort()
                }
            }

            "FIRE_WHOOSH" -> {
                val count = (SAMPLE_RATE * 0.60f).toInt()
                ShortArray(count) { i ->
                    val t = i / SAMPLE_RATE.toFloat()
                    val env = sin(PI * (t / 0.60f)).toFloat()
                    val rumble = sin(2.0 * PI * (95.0 - 35.0 * t) * t)
                    val flame = (rand.nextFloat() * 2f - 1f) * 0.72f
                    ((rumble * 0.45f + flame) * env * 13500.0).toInt().coerceIn(-32000, 32000).toShort()
                }
            }

            "PETAL_BREEZE" -> {
                val notes = doubleArrayOf(880.0, 1174.66, 1396.91, 1760.0)
                val count = (SAMPLE_RATE * 0.90f).toInt()
                ShortArray(count) { i ->
                    val t = i / SAMPLE_RATE.toFloat()
                    var mix = 0.0
                    notes.forEachIndexed { idx, hz ->
                        val onset = idx * 0.12f
                        if (t >= onset) {
                            val env = exp(-(t - onset) * 4.2f)
                            mix += sin(2.0 * PI * hz * t) * env
                        }
                    }
                    val breeze = (rand.nextFloat() * 2f - 1f) * 0.08f * sin(PI * (t / 0.90f)).toFloat()
                    ((mix * 0.45 + breeze) * 11500.0).toInt().coerceIn(-32000, 32000).toShort()
                }
            }

            "SUPERCAR_REVV" -> {
                val count = (SAMPLE_RATE * 1.15f).toInt()
                ShortArray(count) { i ->
                    val t = i / SAMPLE_RATE.toFloat()
                    val rpm = when {
                        t < 0.45f -> 78.0 + 175.0 * (t / 0.45f)
                        t < 0.75f -> 253.0 - 70.0 * ((t - 0.45f) / 0.30f)
                        else -> 183.0 - 90.0 * ((t - 0.75f) / 0.40f)
                    }
                    val env = sin(PI * (t / 1.15f)).toFloat().coerceAtLeast(0f)
                    val engine = 0.55 * sin(2.0 * PI * rpm * t) +
                        0.30 * sin(2.0 * PI * rpm * 2.0 * t) +
                        0.20 * sin(2.0 * PI * rpm * 3.0 * t) +
                        0.12 * sin(2.0 * PI * rpm * 4.5 * t)
                    val rasp = (rand.nextFloat() * 2f - 1f) * 0.22f
                    ((engine + rasp) * env * 15500.0).toInt().coerceIn(-32000, 32000).toShort()
                }
            }

            "SUPERCAR_BRAKE" -> {
                val count = (SAMPLE_RATE * 0.48f).toInt()
                ShortArray(count) { i ->
                    val t = i / SAMPLE_RATE.toFloat()
                    val screechEnv = exp(-t * 8.0f)
                    val screech = (sin(2.0 * PI * 1450.0 * t) * 0.3 + (rand.nextFloat() * 2f - 1f) * 0.35) * screechEnv
                    val bassDrop = sin(2.0 * PI * (110.0 * exp(-t * 5f) + 38.0) * t) * exp(-t * 7f)
                    ((screech * 0.4 + bassDrop * 0.85) * 16500.0).toInt().coerceIn(-32000, 32000).toShort()
                }
            }

            else -> {
                val count = (SAMPLE_RATE * 0.25f).toInt()
                ShortArray(count) { i ->
                    val t = i / SAMPLE_RATE.toFloat()
                    val env = exp(-t * 10f)
                    (sin(2.0 * PI * 740.0 * t) * env * 12000.0).toInt().coerceIn(-32000, 32000).toShort()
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
            putInt(16) // PCM chunk size
            putShort(1) // PCM format
            putShort(1) // Mono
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

    companion object {
        private const val SAMPLE_RATE = 22050
    }
}
