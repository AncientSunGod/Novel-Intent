package com.lagradost.quicknovel

import android.content.Context
import android.content.IntentFilter
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTimestamp
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.text.Spannable
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import com.lagradost.quicknovel.BaseApplication.Companion.removeKey
import com.lagradost.quicknovel.BaseApplication.Companion.setKey
import com.lagradost.quicknovel.mvvm.debugAssert
import com.lagradost.quicknovel.receivers.BecomingNoisyReceiver
import com.lagradost.quicknovel.ui.UiText
import com.lagradost.quicknovel.ui.txt
import com.lagradost.quicknovel.util.UIHelper.requestAudioFocus
import com.lagradost.quicknovel.util.UIHelper.unRequestAudioFocus
import io.noties.markwon.Markwon
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jsoup.Jsoup
import java.io.File
import java.util.Locale
import java.util.Stack
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt
import kotlin.text.replace


class TTSSession(val context: Context, event: (TTSHelper.TTSActionType) -> Boolean) {
    private val intentFilter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
    private val myNoisyAudioStreamReceiver = BecomingNoisyReceiver()

    @Volatile
    private var pausedByTransientFocusLoss = false

    //private var mediaSession: MediaSessionCompat
    private var focusRequest: AudioFocusRequest? = null
    private val myAudioFocusListener =
        AudioManager.OnAudioFocusChangeListener { focusChange ->
            when (focusChange) {
                AudioManager.AUDIOFOCUS_GAIN,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK -> {
                    if (pausedByTransientFocusLoss) {
                        pausedByTransientFocusLoss = false
                        event(TTSHelper.TTSActionType.Resume)
                    }
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    if (event(TTSHelper.TTSActionType.Pause)) {
                        pausedByTransientFocusLoss = true
                    }
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                    // Brief chime/notification: keep reading smoothly instead of hard stopping TTS.
                }
                AudioManager.AUDIOFOCUS_LOSS -> {
                    pausedByTransientFocusLoss = false
                    event(TTSHelper.TTSActionType.Pause)
                }
            }
        }

    fun clearTransientFocusPause() {
        pausedByTransientFocusLoss = false
    }
    private var isRegistered = false
    private var tts: TextToSpeech? = null
    private var TTSQueue: Pair<TTSHelper.TTSLine, Int>? = null

    private val queueIdLock = Any()
    @Volatile
    private var TTSQueueId = 0
    private fun nextQueueId(): Int = synchronized(queueIdLock) { ++TTSQueueId }
    private var TTSStartSpeakId = 0

    @Volatile
    private var TTSEndSpeakId = 0

    private var speed: Float = 1.0f
    private var pitch: Float = 1.0f
    @Volatile
    private var edgeSentenceGapMs: Long = BaseApplication.getKey<Int>(EPUB_EDGE_SENTENCE_GAP_MS)
        ?.toLong()
        ?.coerceIn(0L, EdgeTtsProtocol.MAX_SENTENCE_GAP_MS)
        ?: EdgeTtsProtocol.DEFAULT_SENTENCE_GAP_MS
    @Volatile
    private var edgeGapEnabled: Boolean = BaseApplication.getKey<Boolean>(EPUB_EDGE_SENTENCE_GAP_ENABLED) ?: true
    @Volatile
    private var edgeGapAutoScale: Boolean = BaseApplication.getKey<Boolean>(EPUB_EDGE_GAP_AUTO_SCALE_SPEED) ?: true
    @Volatile
    private var edgeGapRefSpeed: Float = BaseApplication.getKey<Float>(EPUB_EDGE_GAP_REF_SPEED)
        ?.takeIf { it.isFinite() }
        ?.coerceIn(0.25f, 5.0f)
        ?: 1.0f

    private data class PreparedAudioKey(
        val voice: String,
        val speed: Float,
        val pitch: Float,
        val gapMs: Long,
        val spokenText: String,
    )

    private data class DecodedPcmRaw(
        val samples: ShortArray,
        val sampleRate: Int,
        val channelCount: Int,
    )

    private data class PreparedEdgeAudio(
        val key: PreparedAudioKey,
        val pcmSamples: ShortArray,
        val sampleRate: Int,
        val channelCount: Int,
        val playbackSpeed: Float,
        val playbackPitch: Float,
        val fallbackPlayer: MediaPlayer? = null,
        val fallbackFile: File? = null,
    )

    private class ByteArrayMediaDataSource(
        private val data: ByteArray,
    ) : MediaDataSource() {
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (position < 0L || position >= data.size) return -1
            val start = position.toInt()
            val count = (data.size - start).coerceAtMost(size)
            if (count <= 0) return -1
            System.arraycopy(data, start, buffer, offset, count)
            return count
        }

        override fun getSize(): Long = data.size.toLong()

        override fun close() {}
    }

    private val edgeSynthesizer = EdgeTtsSynthesizer()
    private val ttsIoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mediaPlayerLock = Any()
    private var mediaPlayer: MediaPlayer? = null
    private var currentTempAudioFile: File? = null
    private val edgeTrackLock = Any()
    private val edgeAudioTimestamp = AudioTimestamp()
    private val audioTrackGetLatencyMethod by lazy {
        runCatching { AudioTrack::class.java.getMethod("getLatency") }.getOrNull()
    }
    private var edgeAudioTrack: AudioTrack? = null
    private var edgeTrackSampleRate: Int = 0
    private var edgeTrackChannelCount: Int = 0
    private var edgeTrackAppliedSpeed: Float = Float.NaN
    private var edgeTrackAppliedPitch: Float = Float.NaN
    private var edgeTrackFramesWritten: Long = 0L
    private data class QueuedEdgeUtterance(
        val playId: Int,
        val key: PreparedAudioKey,
        val startFrame: Long,
        val endFrame: Long,
        val sampleRate: Int,
        val actualSpeed: Float,
        val durationMs: Long,
        val clip: PreparedEdgeAudio,
        var startedWallMs: Long = 0L,
        var samplesWritten: Int = 0,
    )

    private val edgePlayGeneration = AtomicLong(0L)
    private var edgeWriteJob: Job? = null
    private val edgeFifoQueue = ArrayDeque<QueuedEdgeUtterance>()
    private val edgeQueuedByKey = HashMap<PreparedAudioKey, Int>()
    private val preparedLock = Any()
    private val maxPreparedCacheEntries = 10
    private val preparedCache = LinkedHashMap<PreparedAudioKey, PreparedEdgeAudio>(
        maxPreparedCacheEntries + 2,
        0.75f,
        true,
    )
    private val prePrepareJobs = HashMap<PreparedAudioKey, Job>()
    private val preDecodeSemaphore = Semaphore(3)
    private val prePrepareGeneration = AtomicLong(0L)
    private class CachedPcmDecoder(
        val codec: MediaCodec,
        val mime: String,
        val sampleRate: Int,
        val channelCount: Int,
    ) {
        fun releaseQuietly() {
            runCatching { codec.stop() }
            runCatching { codec.release() }
        }
    }

    private class DirectPcmBuffer(initialCapacity: Int) : ByteArrayOutputStream(initialCapacity) {
        fun toShortArrayLe(): ShortArray? {
            if (count < 2) return null
            val sampleCount = count / 2
            val samples = ShortArray(sampleCount)
            ByteBuffer.wrap(buf, 0, sampleCount * 2)
                .order(ByteOrder.LITTLE_ENDIAN)
                .asShortBuffer()
                .get(samples)
            return samples
        }
    }

    private val maxIdlePcmDecoders = 2
    private val idlePcmDecoders = ConcurrentLinkedQueue<CachedPcmDecoder>()
    private val idlePcmDecoderCount = AtomicInteger(0)

    private fun releaseIdlePcmDecoders() {
        while (true) {
            val decoder = idlePcmDecoders.poll() ?: break
            idlePcmDecoderCount.decrementAndGet()
            decoder.releaseQuietly()
        }
    }

    private fun pollMatchingPcmDecoder(mime: String, sampleRate: Int, channelCount: Int): CachedPcmDecoder? {
        val mismatched = ArrayList<CachedPcmDecoder>()
        var found: CachedPcmDecoder? = null
        while (true) {
            val candidate = idlePcmDecoders.poll() ?: break
            idlePcmDecoderCount.decrementAndGet()
            if (found == null &&
                candidate.mime == mime &&
                candidate.sampleRate == sampleRate &&
                candidate.channelCount == channelCount
            ) {
                found = candidate
                break
            } else {
                mismatched.add(candidate)
            }
        }
        for (other in mismatched) {
            returnPcmDecoderToPool(other)
        }
        return found
    }

    private fun returnPcmDecoderToPool(decoder: CachedPcmDecoder) {
        if (isSessionReleased) {
            decoder.releaseQuietly()
            return
        }
        val flushed = runCatching { decoder.codec.flush() }.isSuccess
        if (!flushed) {
            decoder.releaseQuietly()
            return
        }
        if (idlePcmDecoderCount.incrementAndGet() <= maxIdlePcmDecoders) {
            idlePcmDecoders.offer(decoder)
        } else {
            idlePcmDecoderCount.decrementAndGet()
            decoder.releaseQuietly()
        }
    }

    private val signalLock = Any()
    @Volatile
    private var playbackSignal: CompletableDeferred<Unit>? = null
    @Volatile
    private var isSessionReleased = false
    private val tempFileCounter = AtomicInteger(0)

    @Volatile
    private var edgeLastError: Boolean = false

    @Volatile
    private var lastEdgeErrorToastMs: Long = 0L

    fun isEdgeEngine(): Boolean {
        return BaseApplication.getKey<String>(EPUB_TTS_ENGINE) == EdgeTtsConstants.ENGINE_EDGE
    }

    fun getSelectedEdgeVoiceName(): String {
        return BaseApplication.getKey<String>(EPUB_EDGE_VOICE)
            ?.takeIf { it.isNotBlank() }
            ?: EdgeTtsConstants.DEFAULT_VOICE
    }

    fun setEdgeVoice(voice: EdgeTtsVoice) {
        setKey(EPUB_TTS_ENGINE, EdgeTtsConstants.ENGINE_EDGE)
        setKey(EPUB_EDGE_VOICE, voice.shortName)
        edgeLastError = false
        edgeSynthesizer.clearCache()
        interruptTTS()
    }

    fun setSystemEngine() {
        setKey(EPUB_TTS_ENGINE, EdgeTtsConstants.ENGINE_SYSTEM)
        edgeLastError = false
        stopEdgePlayback(releaseTrack = true)
    }

    fun isValidTTS(): Boolean {
        return if (isEdgeEngine()) {
            !edgeLastError
        } else {
            tts != null
        }
    }

    private fun clearTTS(tts: TextToSpeech) {
        tts.stop()
        TTSQueue = null
    }

    private fun signalPlaybackChanged() {
        val pending = synchronized(signalLock) {
            playbackSignal.also { playbackSignal = null }
        }
        pending?.complete(Unit)
    }

    private fun disposePreparedAudio(prepared: PreparedEdgeAudio?) {
        if (prepared == null) return
        disposeMediaPlayerAndFile(prepared.fallbackPlayer, prepared.fallbackFile)
    }

    private fun disposeMediaPlayerAndFile(mp: MediaPlayer?, file: File?) {
        if (mp != null) {
            runCatching {
                mp.setOnCompletionListener(null)
                mp.setOnErrorListener(null)
                if (mp.isPlaying) {
                    mp.stop()
                }
                mp.release()
            }
        }
        if (file != null) {
            runCatching { file.delete() }
        }
    }

    private fun clearPreparedNext() {
        prePrepareGeneration.incrementAndGet()
        val staleList: List<PreparedEdgeAudio> = synchronized(preparedLock) {
            for (job in prePrepareJobs.values) {
                job.cancel()
            }
            prePrepareJobs.clear()
            preparedCache.values.toList().also { preparedCache.clear() }
        }
        if (staleList.isNotEmpty()) {
            ttsIoScope.launch {
                for (stale in staleList) {
                    disposePreparedAudio(stale)
                }
            }
        }
    }

    private fun consumePreparedNext(key: PreparedAudioKey): PreparedEdgeAudio? {
        return synchronized(preparedLock) {
            preparedCache.remove(key)
        }
    }

    private fun putPreparedAudioLocked(key: PreparedAudioKey, prepared: PreparedEdgeAudio): List<PreparedEdgeAudio> {
        val evicted = ArrayList<PreparedEdgeAudio>()
        preparedCache.put(key, prepared)?.let { old ->
            if (old !== prepared) evicted.add(old)
        }
        while (preparedCache.size > maxPreparedCacheEntries) {
            val it = preparedCache.entries.iterator()
            if (!it.hasNext()) break
            val eldest = it.next().value
            it.remove()
            evicted.add(eldest)
        }
        return evicted
    }

    private fun releasePlayerIfCurrentAsync(finishedMp: MediaPlayer, file: File) {
        val cleared = synchronized(mediaPlayerLock) {
            if (mediaPlayer === finishedMp) {
                mediaPlayer = null
                if (currentTempAudioFile === file) {
                    currentTempAudioFile = null
                }
                true
            } else {
                false
            }
        }
        if (cleared) {
            ttsIoScope.launch {
                disposeMediaPlayerAndFile(finishedMp, file)
            }
        }
    }

    private fun playbackHeadFrames(track: AudioTrack): Long {
        return track.playbackHeadPosition.toLong() and 0xFFFF_FFFFL
    }

    private fun stopEdgePlayback(releaseTrack: Boolean = false) {
        edgePlayGeneration.incrementAndGet()
        clearPreparedNext()
        val writeJob = edgeWriteJob
        edgeWriteJob = null
        writeJob?.cancel()

        synchronized(edgeTrackLock) {
            edgeFifoQueue.clear()
            edgeQueuedByKey.clear()
            val track = edgeAudioTrack
            if (track != null) {
                runCatching {
                    if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        track.pause()
                    }
                    track.flush()
                    if (!releaseTrack) {
                        track.stop()
                    }
                }
                if (releaseTrack) {
                    runCatching {
                        track.stop()
                        track.release()
                    }
                    edgeAudioTrack = null
                    edgeTrackSampleRate = 0
                    edgeTrackChannelCount = 0
                    edgeTrackAppliedSpeed = Float.NaN
                    edgeTrackAppliedPitch = Float.NaN
                    edgeTrackFramesWritten = 0L
                } else {
                    edgeTrackFramesWritten = playbackHeadFrames(track)
                }
            }
        }
        if (releaseTrack) {
            releaseIdlePcmDecoders()
        }

        val (mp, file) = synchronized(mediaPlayerLock) {
            val oldMp = mediaPlayer
            val oldFile = currentTempAudioFile
            mediaPlayer = null
            currentTempAudioFile = null
            oldMp to oldFile
        }
        TTSEndSpeakId = maxOf(TTSEndSpeakId, TTSQueueId)
        signalPlaybackChanged()
        disposeMediaPlayerAndFile(mp, file)
    }

    private fun showEdgeErrorToast(message: String) {
        val now = System.currentTimeMillis()
        if (now - lastEdgeErrorToastMs > 6000L) {
            lastEdgeErrorToastMs = now
            CommonActivity.showToast(message)
        }
    }

    fun setSpeed(speed: Float) {
        if (this.speed != speed) {
            edgeSynthesizer.clearCache()
            clearPreparedNext()
        }
        this.speed = speed
        tts?.setSpeechRate(speed)
    }

    fun setPitch(pitch: Float) {
        if (this.pitch != pitch) {
            edgeSynthesizer.clearCache()
            clearPreparedNext()
        }
        this.pitch = pitch
        tts?.setPitch(pitch)
    }

    private fun currentEdgeSentenceGapMs(): Long {
        return EdgeTtsProtocol.computeConfiguredEdgeGapMs(
            basePauseMs = edgeSentenceGapMs,
            gapEnabled = edgeGapEnabled,
            requestedSpeed = speed,
            autoScaleWithSpeed = edgeGapAutoScale,
            referenceSpeed = edgeGapRefSpeed,
        )
    }

    fun setEdgeSentenceGapMs(gapMs: Int) {
        val clamped = gapMs.toLong().coerceIn(0L, EdgeTtsProtocol.MAX_SENTENCE_GAP_MS)
        if (this.edgeSentenceGapMs != clamped) {
            this.edgeSentenceGapMs = clamped
            clearPreparedNext()
        }
        setKey(EPUB_EDGE_SENTENCE_GAP_MS, clamped.toInt())
    }

    fun setEdgeGapEnabled(enabled: Boolean) {
        if (this.edgeGapEnabled != enabled) {
            this.edgeGapEnabled = enabled
            clearPreparedNext()
        }
        setKey(EPUB_EDGE_SENTENCE_GAP_ENABLED, enabled)
    }

    fun setEdgeGapAutoScale(enabled: Boolean, refSpeed: Float? = null) {
        var changed = this.edgeGapAutoScale != enabled
        this.edgeGapAutoScale = enabled
        setKey(EPUB_EDGE_GAP_AUTO_SCALE_SPEED, enabled)
        if (refSpeed != null && refSpeed.isFinite()) {
            val safeRef = refSpeed.coerceIn(0.25f, 5.0f)
            if (this.edgeGapRefSpeed != safeRef) {
                this.edgeGapRefSpeed = safeRef
                changed = true
            }
            setKey(EPUB_EDGE_GAP_REF_SPEED, safeRef)
        }
        if (changed) {
            clearPreparedNext()
        }
    }

    fun setLanguage(locale: Locale?) {
        val realLocale = locale ?: Locale.US
        setKey(EPUB_LANG, realLocale.displayName)
        val tts = tts ?: return
        clearTTS(tts)
        tts.language = realLocale
    }

    fun setVoice(voice: Voice?) {
        setKey(EPUB_TTS_ENGINE, EdgeTtsConstants.ENGINE_SYSTEM)
        edgeLastError = false
        stopEdgePlayback()
        if (voice == null) {
            removeKey(EPUB_VOICE)
        } else {
            setKey(EPUB_VOICE, voice.name)
        }
        val tts = tts ?: return
        clearTTS(tts)
        tts.voice = voice ?: tts.defaultVoice
    }

    fun interruptTTS() {
        stopEdgePlayback()
        // we don't actually want to initialize tts here
        tts?.let { tts ->
            clearTTS(tts)
        }
    }

    fun ttsInitialized(): Boolean {
        return isEdgeEngine() || tts != null
    }

    suspend fun speak(
        line: TTSHelper.TTSLine,
        next: TTSHelper.TTSLine?,
        action: () -> Boolean
    ): Int? = speak(line, listOfNotNull(next), action)

    suspend fun speak(
        line: TTSHelper.TTSLine,
        lookaheadLines: List<TTSHelper.TTSLine>,
        action: () -> Boolean
    ): Int? {
        if (isEdgeEngine()) {
            return speakWithEdge(line, lookaheadLines, action)
        }

        val tts = requireTTS(action) ?: return null

        val spokenCurrent = AdvancedTtsTextProcessor.cleanSpokenText(line.speakOutMsg)
        if (spokenCurrent.isEmpty()) {
            return null
        }
        val next = lookaheadLines.firstOrNull()
        val spokenNext = next?.let { AdvancedTtsTextProcessor.cleanSpokenText(it.speakOutMsg) }?.takeIf { it.isNotEmpty() }

        val queue = TTSQueue
        val ret = if (queue?.first == line) {
            queue.second
        } else {
            TTSQueueId++
            tts.speak(spokenCurrent, TextToSpeech.QUEUE_FLUSH, null, TTSQueueId.toString())
            TTSQueueId
        }

        if (next != null && spokenNext != null) {
            TTSQueueId++
            TTSQueue = next to TTSQueueId
            tts.speak(spokenNext, TextToSpeech.QUEUE_ADD, null, TTSQueueId.toString())
        }
        return ret
    }

    private fun createEdgeAudioTempFile(audioBytes: ByteArray): File {
        val dir = File(context.cacheDir, "edge_tts")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        val file = File(dir, "tts_${tempFileCounter.incrementAndGet()}.mp3")
        file.writeBytes(audioBytes)
        return file
    }

    private fun createPreparedMediaPlayer(
        file: File,
        playbackSpeed: Float,
        playbackPitch: Float,
    ): MediaPlayer {
        return MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            setDataSource(file.absolutePath)
            prepare()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                (abs(playbackSpeed - 1.0f) > 0.01f || abs(playbackPitch - 1.0f) > 0.01f)
            ) {
                val safePitch = playbackPitch.coerceIn(0.5f, 2.0f)
                val safeSpeed = playbackSpeed.coerceIn(0.25f, 4.0f)
                runCatching {
                    playbackParams = PlaybackParams().setSpeed(safeSpeed).setPitch(safePitch)
                }.onFailure {
                    runCatching {
                        playbackParams = PlaybackParams().setSpeed(safeSpeed.coerceIn(0.5f, 2.0f)).setPitch(safePitch)
                    }
                }
            }
        }
    }

    private fun decodeEdgeMp3ToPcm(mp3Bytes: ByteArray): DecodedPcmRaw? {
        if (mp3Bytes.isEmpty()) return null
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(ByteArrayMediaDataSource(mp3Bytes))
            var audioTrackIndex = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    trackFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || trackFormat == null) return null

            val mime = trackFormat.getString(MediaFormat.KEY_MIME) ?: return null
            val initialSampleRate = if (trackFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else {
                24000
            }
            val initialChannelCount = if (trackFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else {
                1
            }

            extractor.selectTrack(audioTrackIndex)
            val pooledDecoder = pollMatchingPcmDecoder(mime, initialSampleRate, initialChannelCount)
            if (pooledDecoder != null) {
                val decoded = runDecodeLoop(
                    extractor = extractor,
                    codec = pooledDecoder.codec,
                    initialSampleRate = initialSampleRate,
                    initialChannelCount = initialChannelCount,
                    expectedBytes = mp3Bytes.size,
                )
                if (decoded != null) {
                    if (decoded.sampleRate == pooledDecoder.sampleRate &&
                        decoded.channelCount == pooledDecoder.channelCount
                    ) {
                        returnPcmDecoderToPool(pooledDecoder)
                    } else {
                        pooledDecoder.releaseQuietly()
                    }
                    return decoded
                }
                // Pooled decoder failed or produced empty output; discard and retry cleanly once.
                pooledDecoder.releaseQuietly()
                extractor.seekTo(0L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            }

            val createdCodec = MediaCodec.createDecoderByType(mime)
            var activeDecoder: CachedPcmDecoder? = CachedPcmDecoder(
                codec = createdCodec,
                mime = mime,
                sampleRate = initialSampleRate,
                channelCount = initialChannelCount,
            )
            try {
                createdCodec.configure(trackFormat, null, null, 0)
                createdCodec.start()
                val decoded = runDecodeLoop(
                    extractor = extractor,
                    codec = createdCodec,
                    initialSampleRate = initialSampleRate,
                    initialChannelCount = initialChannelCount,
                    expectedBytes = mp3Bytes.size,
                )
                if (decoded != null &&
                    decoded.sampleRate == initialSampleRate &&
                    decoded.channelCount == initialChannelCount
                ) {
                    returnPcmDecoderToPool(activeDecoder!!)
                    activeDecoder = null
                }
                decoded
            } finally {
                activeDecoder?.releaseQuietly()
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun runDecodeLoop(
        extractor: MediaExtractor,
        codec: MediaCodec,
        initialSampleRate: Int,
        initialChannelCount: Int,
        expectedBytes: Int,
    ): DecodedPcmRaw? {
        var sampleRate = initialSampleRate
        var channelCount = initialChannelCount
        val initialPcmCapacity = (expectedBytes * 8).coerceIn(16_384, 1_048_576)
        val pcmOut = DirectPcmBuffer(initialPcmCapacity)
        val bufferInfo = MediaCodec.BufferInfo()
        var scratch = ByteArray(8192)
        var sawInputEos = false
        var sawOutputEos = false
        var idleIterations = 0

        return try {
            while (!sawOutputEos && idleIterations < 400) {
                var progressed = false
                if (!sawInputEos) {
                    val inputIndex = codec.dequeueInputBuffer(2_000L)
                    if (inputIndex >= 0) {
                        progressed = true
                        val inputBuffer = codec.getInputBuffer(inputIndex)
                        if (inputBuffer != null) {
                            val sampleSize = extractor.readSampleData(inputBuffer, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(
                                    inputIndex,
                                    0,
                                    0,
                                    0L,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                )
                                sawInputEos = true
                            } else {
                                val ptsUs = extractor.sampleTime.coerceAtLeast(0L)
                                codec.queueInputBuffer(inputIndex, 0, sampleSize, ptsUs, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                // Drain all immediately available output frames without blocking on input dequeue.
                var outputWaitUs = if (sawInputEos) 4_000L else 1_000L
                while (!sawOutputEos) {
                    val outputIndex = codec.dequeueOutputBuffer(bufferInfo, outputWaitUs)
                    outputWaitUs = 0L
                    when {
                        outputIndex >= 0 -> {
                            progressed = true
                            val outBuffer = codec.getOutputBuffer(outputIndex)
                            val size = bufferInfo.size
                            if (outBuffer != null && size > 0) {
                                if (size > scratch.size) {
                                    scratch = ByteArray(maxOf(size, scratch.size * 2))
                                }
                                outBuffer.position(bufferInfo.offset)
                                outBuffer.limit(bufferInfo.offset + size)
                                outBuffer.get(scratch, 0, size)
                                pcmOut.write(scratch, 0, size)
                            }
                            codec.releaseOutputBuffer(outputIndex, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                sawOutputEos = true
                            }
                        }

                        outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            progressed = true
                            val outFmt = codec.outputFormat
                            if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }
                            if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                channelCount = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            }
                        }

                        else -> break
                    }
                }

                if (progressed) {
                    idleIterations = 0
                } else {
                    idleIterations++
                }
            }

            val samples = pcmOut.toShortArrayLe() ?: return null
            DecodedPcmRaw(
                samples = samples,
                sampleRate = sampleRate.coerceIn(8000, 96000),
                channelCount = channelCount.coerceIn(1, 2),
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun buildPreparedEdgeAudio(
        key: PreparedAudioKey,
        synthAudio: EdgeSynthAudio,
        requestedSpeed: Float,
        requestedPitch: Float,
        sentenceGapMs: Long,
    ): PreparedEdgeAudio? {
        if (synthAudio.mp3Bytes.isEmpty()) return null
        val playbackSpeed = EdgeTtsProtocol.computeResidualPlaybackFactor(
            requested = requestedSpeed,
            appliedServer = synthAudio.appliedServerSpeed,
        )
        val playbackPitch = EdgeTtsProtocol.computeResidualPlaybackFactor(
            requested = requestedPitch,
            appliedServer = synthAudio.appliedServerPitch,
        )

        val decoded = decodeEdgeMp3ToPcm(synthAudio.mp3Bytes)
        if (decoded != null) {
            val trimmedAndPadded = EdgeTtsProtocol.trimAndPadPcm(
                samples = decoded.samples,
                sampleRate = decoded.sampleRate,
                channelCount = decoded.channelCount,
                requestedSpeed = requestedSpeed,
                playbackSpeed = playbackSpeed,
                basePauseMs = sentenceGapMs,
                wallClockGapMsOverride = sentenceGapMs,
            )
            val finalPcm = if (trimmedAndPadded.isNotEmpty()) {
                trimmedAndPadded
            } else {
                val minSilence = EdgeTtsProtocol.computePcmSilenceSampleCount(
                    requestedSpeed = requestedSpeed,
                    playbackSpeed = playbackSpeed,
                    sampleRate = decoded.sampleRate,
                    channelCount = decoded.channelCount,
                    basePauseMs = sentenceGapMs,
                    wallClockGapMsOverride = sentenceGapMs,
                ).coerceAtLeast(decoded.channelCount)
                ShortArray(minSilence)
            }
            return PreparedEdgeAudio(
                key = key,
                pcmSamples = finalPcm,
                sampleRate = decoded.sampleRate,
                channelCount = decoded.channelCount,
                playbackSpeed = playbackSpeed,
                playbackPitch = playbackPitch,
            )
        }

        val file = createEdgeAudioTempFile(synthAudio.mp3Bytes)
        val mp = try {
            createPreparedMediaPlayer(file, playbackSpeed, playbackPitch)
        } catch (t: Throwable) {
            runCatching { file.delete() }
            throw t
        }
        return PreparedEdgeAudio(
            key = key,
            pcmSamples = ShortArray(0),
            sampleRate = 24000,
            channelCount = 1,
            playbackSpeed = playbackSpeed,
            playbackPitch = playbackPitch,
            fallbackPlayer = mp,
            fallbackFile = file,
        )
    }

    private fun applyTrackPlaybackParams(
        track: AudioTrack,
        speed: Float,
        pitch: Float,
    ): Pair<Float, Float> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return 1.0f to 1.0f
        }
        val safePitch = pitch.coerceIn(0.5f, 2.0f)
        val safeSpeed = speed.coerceIn(0.25f, 4.0f)
        val appliedFull = runCatching {
            track.playbackParams = PlaybackParams().setSpeed(safeSpeed).setPitch(safePitch)
        }
        if (appliedFull.isSuccess) {
            return safeSpeed to safePitch
        }
        val clampedSpeed = safeSpeed.coerceIn(0.5f, 2.0f)
        val appliedFallback = runCatching {
            track.playbackParams = PlaybackParams().setSpeed(clampedSpeed).setPitch(safePitch)
        }
        return if (appliedFallback.isSuccess) {
            clampedSpeed to safePitch
        } else {
            1.0f to 1.0f
        }
    }

    private fun ensureEdgeAudioTrackLocked(
        sampleRate: Int,
        channelCount: Int,
        targetSpeed: Float,
        targetPitch: Float,
    ): AudioTrack {
        val channelMask = if (channelCount <= 1) {
            AudioFormat.CHANNEL_OUT_MONO
        } else {
            AudioFormat.CHANNEL_OUT_STEREO
        }
        val existing = edgeAudioTrack
        val needsNew = existing == null ||
            existing.state != AudioTrack.STATE_INITIALIZED ||
            edgeTrackSampleRate != sampleRate ||
            edgeTrackChannelCount != channelCount

        val track = if (needsNew) {
            if (existing != null) {
                runCatching {
                    if (existing.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        existing.pause()
                    }
                    existing.flush()
                    existing.release()
                }
            }
            val minBuffer = AudioTrack.getMinBufferSize(
                sampleRate,
                channelMask,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(4096)
            // 3.0s PCM ring buffer (~1.2s wall-clock cushion even at 2.5x speed) so short back-to-back
            // sentences and transient network jitter never underrun the hardware speaker stream.
            val bufferBytes = maxOf(minBuffer * 3, sampleRate * channelCount * 2 * 3)
            val created = AudioTrack(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(channelMask)
                    .build(),
                bufferBytes,
                AudioTrack.MODE_STREAM,
                AudioManager.AUDIO_SESSION_ID_GENERATE,
            )
            edgeAudioTrack = created
            edgeTrackSampleRate = sampleRate
            edgeTrackChannelCount = channelCount
            edgeTrackFramesWritten = 0L
            edgeTrackAppliedSpeed = Float.NaN
            edgeTrackAppliedPitch = Float.NaN
            created
        } else {
            existing!!
        }

        if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
            track.play()
        }

        val speedChanged = edgeTrackAppliedSpeed.isNaN() || abs(edgeTrackAppliedSpeed - targetSpeed) > 0.005f
        val pitchChanged = edgeTrackAppliedPitch.isNaN() || abs(edgeTrackAppliedPitch - targetPitch) > 0.005f
        if (speedChanged || pitchChanged) {
            val needInitialSet = abs(targetSpeed - 1.0f) > 0.005f ||
                abs(targetPitch - 1.0f) > 0.005f ||
                !edgeTrackAppliedSpeed.isNaN()
            if (needInitialSet) {
                val (appliedSpeed, appliedPitch) = applyTrackPlaybackParams(track, targetSpeed, targetPitch)
                edgeTrackAppliedSpeed = appliedSpeed
                edgeTrackAppliedPitch = appliedPitch
            } else {
                edgeTrackAppliedSpeed = 1.0f
                edgeTrackAppliedPitch = 1.0f
            }
        }
        return track
    }

    private fun presentedSpeakerFrame(
        track: AudioTrack,
        rawHead: Long,
        sampleRate: Int,
        actualSpeed: Float,
    ): Long {
        if (sampleRate <= 0 || rawHead <= 0L) return rawHead.coerceAtLeast(0L)
        val safeSpeed = actualSpeed.takeIf { it.isFinite() && it > 0f } ?: 1.0f
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            val hasTs = runCatching { track.getTimestamp(edgeAudioTimestamp) }.getOrDefault(false)
            if (hasTs && edgeAudioTimestamp.framePosition >= 0L && edgeAudioTimestamp.nanoTime > 0L) {
                val tsFrame = edgeAudioTimestamp.framePosition
                if (tsFrame <= rawHead && (rawHead - tsFrame) <= (sampleRate * 4L)) {
                    val ageNs = (System.nanoTime() - edgeAudioTimestamp.nanoTime).coerceIn(0L, 1_500_000_000L)
                    val extFrames = ((ageNs.toDouble() / 1_000_000_000.0) * sampleRate.toDouble() * safeSpeed.toDouble()).toLong()
                    return (tsFrame + extFrames).coerceIn(0L, rawHead)
                }
            }
        }
        val latencyMs = audioTrackGetLatencyMethod?.let { method ->
            runCatching { (method.invoke(track) as? Int)?.toLong() }.getOrNull()
        }?.coerceIn(0L, 1_500L) ?: 0L
        if (latencyMs <= 0L) return rawHead
        val latencyFrames = ((latencyMs.toDouble() / 1000.0) * sampleRate.toDouble() * safeSpeed.toDouble()).toLong()
        return (rawHead - latencyFrames).coerceAtLeast(0L)
    }

    private fun ensureEdgeDispatcherRunningLocked(myGen: Long, track: AudioTrack) {
        if (edgeWriteJob?.isActive == true) return
        edgeWriteJob = ttsIoScope.launch {
            var lastPresented = -1L
            var lastPresentedAdvanceMs = System.currentTimeMillis()
            while (isActive && !isSessionReleased && edgePlayGeneration.get() == myGen) {
                var finishedPlayId: Int? = null
                var wroteSome = false
                var hasMoreWork = false
                var nextSleepMs = 6L

                synchronized(edgeTrackLock) {
                    if (edgeAudioTrack !== track || edgePlayGeneration.get() != myGen) {
                        edgeFifoQueue.clear()
                        edgeQueuedByKey.clear()
                        return@launch
                    }
                    if (edgeFifoQueue.isEmpty()) {
                        return@launch
                    }
                    hasMoreWork = true

                    // Keep the 3s AudioTrack ring buffer continuously topped up across queued utterances (QUEUE_ADD)
                    // so the hardware stream NEVER runs dry between sentences.
                    var hasPendingWrites = false
                    for (entry in edgeFifoQueue) {
                        val samples = entry.clip.pcmSamples
                        val total = samples.size
                        if (entry.samplesWritten >= total) continue
                        val chunk = (total - entry.samplesWritten).coerceAtMost(8192)
                        val written = track.write(samples, entry.samplesWritten, chunk, AudioTrack.WRITE_NON_BLOCKING)
                        if (written < 0) {
                            edgeFifoQueue.clear()
                            edgeQueuedByKey.clear()
                            return@launch
                        }
                        if (written > 0) {
                            entry.samplesWritten += written
                            wroteSome = true
                        }
                        if (entry.samplesWritten < total) {
                            // Ring buffer is full for now; stop writing further entries until next tick.
                            hasPendingWrites = true
                            break
                        }
                    }

                    val headEntry = edgeFifoQueue.firstOrNull() ?: return@launch
                    val now = System.currentTimeMillis()
                    if (headEntry.startedWallMs == 0L) {
                        headEntry.startedWallMs = now
                        TTSStartSpeakId = maxOf(TTSStartSpeakId, headEntry.playId)
                        lastPresentedAdvanceMs = now
                    }

                    val rawHead = playbackHeadFrames(track)
                    val presentedFrame = presentedSpeakerFrame(
                        track = track,
                        rawHead = rawHead,
                        sampleRate = headEntry.sampleRate,
                        actualSpeed = headEntry.actualSpeed,
                    )
                    if (presentedFrame > lastPresented) {
                        lastPresented = presentedFrame
                        lastPresentedAdvanceMs = now
                    }

                    val clipFrames = (headEntry.endFrame - headEntry.startFrame).coerceAtLeast(1L)
                    val handoffMarginFrames = ((headEntry.sampleRate.toDouble() * 0.005).toLong())
                        .coerceAtMost((clipFrames / 8L).coerceAtLeast(0L))
                    val thresholdFrame = (headEntry.endFrame - handoffMarginFrames).coerceAtLeast(0L)
                    val tailToleranceFrames = (headEntry.sampleRate / 100L).coerceAtLeast(128L)
                    val pipelineLatencyMs = ((rawHead - presentedFrame).coerceAtLeast(0L).toDouble() /
                        (headEntry.sampleRate.toDouble() * headEntry.actualSpeed.toDouble()) * 1000.0)
                        .roundToInt()
                        .toLong()
                        .coerceIn(0L, 1_500L)
                    val wallEndMs = headEntry.startedWallMs + headEntry.durationMs + pipelineLatencyMs

                    val allWritten = headEntry.samplesWritten >= headEntry.clip.pcmSamples.size
                    val reachedByFrame = allWritten && presentedFrame >= thresholdFrame
                    val reachedByTailStall = allWritten &&
                        (headEntry.endFrame - presentedFrame) <= tailToleranceFrames &&
                        (now - lastPresentedAdvanceMs) >= 120L &&
                        now >= wallEndMs - 20L
                    val reachedByWallDeadline = allWritten &&
                        (now - lastPresentedAdvanceMs) >= 250L &&
                        now >= wallEndMs + 250L

                    if (reachedByFrame || reachedByTailStall || reachedByWallDeadline) {
                        edgeFifoQueue.removeFirst()
                        if (edgeQueuedByKey[headEntry.key] == headEntry.playId) {
                            edgeQueuedByKey.remove(headEntry.key)
                        }
                        finishedPlayId = headEntry.playId
                        // Anchor the next pre-queued utterance cleanly right at the speaker boundary
                        edgeFifoQueue.firstOrNull()?.let { nextEntry ->
                            if (nextEntry.startedWallMs == 0L) {
                                nextEntry.startedWallMs = now
                                TTSStartSpeakId = maxOf(TTSStartSpeakId, nextEntry.playId)
                                lastPresentedAdvanceMs = now
                            }
                        }
                    } else if (!wroteSome) {
                        val remainingMs = wallEndMs - now
                        nextSleepMs = if (hasPendingWrites) {
                            16L
                        } else if (remainingMs > 60L) {
                            (remainingMs / 2L).coerceIn(12L, 35L)
                        } else {
                            6L
                        }
                    }
                }

                if (finishedPlayId != null) {
                    TTSEndSpeakId = maxOf(TTSEndSpeakId, finishedPlayId)
                    signalPlaybackChanged()
                }
                if (!hasMoreWork) break
                if (!wroteSome && finishedPlayId == null) {
                    delay(nextSleepMs)
                }
            }
        }
    }

    private fun enqueueEdgePcmClip(
        playId: Int,
        key: PreparedAudioKey,
        clip: PreparedEdgeAudio,
        resetStream: Boolean,
        expectedGenForAppend: Long? = null,
    ): Int? {
        // Release any leftover MediaPlayer fallback if switching back to AudioTrack streaming.
        val (oldMp, oldFile) = synchronized(mediaPlayerLock) {
            mediaPlayer.also { mediaPlayer = null } to currentTempAudioFile.also { currentTempAudioFile = null }
        }
        if (oldMp != null || oldFile != null) {
            ttsIoScope.launch { disposeMediaPlayerAndFile(oldMp, oldFile) }
        }

        val myGen: Long
        val channels = clip.channelCount.coerceAtLeast(1)
        val clipFrames = (clip.pcmSamples.size / channels).toLong()
        synchronized(edgeTrackLock) {
            val formatMismatch = edgeAudioTrack != null && (
                edgeTrackSampleRate != clip.sampleRate ||
                    edgeTrackChannelCount != channels ||
                    edgeTrackAppliedSpeed.isNaN() ||
                    abs(edgeTrackAppliedSpeed - clip.playbackSpeed) > 0.005f ||
                    edgeTrackAppliedPitch.isNaN() ||
                    abs(edgeTrackAppliedPitch - clip.playbackPitch) > 0.005f
                )
            if (resetStream || formatMismatch) {
                myGen = edgePlayGeneration.incrementAndGet()
                edgeWriteJob?.cancel()
                edgeWriteJob = null
                edgeFifoQueue.clear()
                edgeQueuedByKey.clear()
                edgeAudioTrack?.let { existing ->
                    runCatching {
                        if (existing.playState == AudioTrack.PLAYSTATE_PLAYING) {
                            existing.pause()
                        }
                        existing.flush()
                    }
                }
            } else {
                if (expectedGenForAppend != null &&
                    (edgePlayGeneration.get() != expectedGenForAppend || edgeFifoQueue.isEmpty() || edgeFifoQueue.size >= 4)
                ) {
                    return null
                }
                myGen = edgePlayGeneration.get()
            }

            val wasAlreadyPlaying = edgeAudioTrack?.playState == AudioTrack.PLAYSTATE_PLAYING
            val track = ensureEdgeAudioTrackLocked(
                sampleRate = clip.sampleRate,
                channelCount = channels,
                targetSpeed = clip.playbackSpeed,
                targetPitch = clip.playbackPitch,
            )
            val currentHead = playbackHeadFrames(track)
            if (!wasAlreadyPlaying || edgeTrackFramesWritten < currentHead) {
                edgeTrackFramesWritten = currentHead
            }
            val startFrame = edgeTrackFramesWritten
            val endFrame = startFrame + clipFrames
            edgeTrackFramesWritten = endFrame
            val actualSpeed = edgeTrackAppliedSpeed.takeIf { it.isFinite() && it > 0f } ?: clip.playbackSpeed
            val durationMs = ((clipFrames.toDouble() / clip.sampleRate.toDouble()) * 1000.0 / actualSpeed.toDouble())
                .roundToInt()
                .toLong()
                .coerceAtLeast(25L)

            val entry = QueuedEdgeUtterance(
                playId = playId,
                key = key,
                startFrame = startFrame,
                endFrame = endFrame,
                sampleRate = clip.sampleRate,
                actualSpeed = actualSpeed,
                durationMs = durationMs,
                clip = clip,
            )
            edgeFifoQueue.addLast(entry)
            edgeQueuedByKey[key] = playId
            if (edgeFifoQueue.size == 1) {
                TTSStartSpeakId = maxOf(TTSStartSpeakId, playId)
            }
            ensureEdgeDispatcherRunningLocked(myGen, track)
        }
        return playId
    }

    private fun tryPreQueueNextEdgeClip(
        lookaheadLines: List<TTSHelper.TTSLine>,
        voiceName: String,
        activeSpeed: Float,
        activePitch: Float,
        activeGapMs: Long,
    ) {
        if (isSessionReleased || lookaheadLines.isEmpty()) return
        val maxQueuedAhead = 4

        for (nextLine in lookaheadLines) {
            val spokenNext = AdvancedTtsTextProcessor.cleanSpokenText(nextLine.speakOutMsg)
            if (spokenNext.isEmpty()) continue
            val nextKey = PreparedAudioKey(voiceName, activeSpeed, activePitch, activeGapMs, spokenNext)

            val (alreadyQueued, isFullOrEmpty, activeGen) = synchronized(edgeTrackLock) {
                Triple(
                    edgeQueuedByKey.containsKey(nextKey),
                    edgeFifoQueue.isEmpty() || edgeFifoQueue.size >= maxQueuedAhead,
                    edgePlayGeneration.get(),
                )
            }
            if (isFullOrEmpty) return
            if (alreadyQueued) continue

            val readyNext = consumePreparedNext(nextKey) ?: return // Keep queue strictly contiguous
            if (readyNext.fallbackPlayer != null || readyNext.fallbackFile != null) {
                // Leave MediaPlayer fallback for foreground path (do not mix into AudioTrack stream)
                val evicted = synchronized(preparedLock) { putPreparedAudioLocked(nextKey, readyNext) }
                if (evicted.isNotEmpty()) {
                    ttsIoScope.launch { evicted.forEach(::disposePreparedAudio) }
                }
                return
            }

            val compatible = synchronized(edgeTrackLock) {
                edgePlayGeneration.get() == activeGen &&
                    edgeFifoQueue.isNotEmpty() &&
                    edgeAudioTrack != null &&
                    edgeTrackSampleRate == readyNext.sampleRate &&
                    edgeTrackChannelCount == readyNext.channelCount.coerceAtLeast(1) &&
                    !edgeTrackAppliedSpeed.isNaN() &&
                    abs(edgeTrackAppliedSpeed - readyNext.playbackSpeed) <= 0.005f &&
                    !edgeTrackAppliedPitch.isNaN() &&
                    abs(edgeTrackAppliedPitch - readyNext.playbackPitch) <= 0.005f
            }
            if (!compatible) {
                val evicted = synchronized(preparedLock) { putPreparedAudioLocked(nextKey, readyNext) }
                if (evicted.isNotEmpty()) {
                    ttsIoScope.launch { evicted.forEach(::disposePreparedAudio) }
                }
                return
            }

            val nextPlayId = nextQueueId()
            val queued = enqueueEdgePcmClip(
                playId = nextPlayId,
                key = nextKey,
                clip = readyNext,
                resetStream = false,
                expectedGenForAppend = activeGen,
            )
            if (queued == null) {
                val evicted = synchronized(preparedLock) { putPreparedAudioLocked(nextKey, readyNext) }
                if (evicted.isNotEmpty()) {
                    ttsIoScope.launch { evicted.forEach(::disposePreparedAudio) }
                }
                return
            }
        }
    }

    private fun schedulePrePrepareNext(
        currentKey: PreparedAudioKey?,
        lookaheadLines: List<TTSHelper.TTSLine>,
        voiceName: String,
        activeSpeed: Float,
        activePitch: Float,
        activeGapMs: Long,
        action: () -> Boolean,
    ) {
        if (isSessionReleased || lookaheadLines.isEmpty()) return
        val spokenLookahead = lookaheadLines
            .mapNotNull { line -> AdvancedTtsTextProcessor.cleanSpokenText(line.speakOutMsg).takeIf { it.isNotEmpty() } }
        if (spokenLookahead.isEmpty()) return

        val distinctLookahead = spokenLookahead.distinct()
        val targets = distinctLookahead
            .take(6)
            .map { text ->
                text to PreparedAudioKey(voiceName, activeSpeed, activePitch, activeGapMs, text)
            }
        // Only send pure MP3 prefetch on the tail beyond N+1..N+6 so synthesize/pre-decode jobs
        // own the hot window without competing for WebSocket semaphore slots.
        if (distinctLookahead.size > 6) {
            edgeSynthesizer.prefetchLines(distinctLookahead.drop(6), voiceName, activeSpeed, activePitch)
        }
        val keepKeys = targets.mapTo(HashSet()) { it.second }.apply {
            if (currentKey != null) add(currentKey)
        }

        synchronized(preparedLock) {
            // Cancel only jobs no longer relevant to the current window; keep N+1..N+6 running!
            val jobIt = prePrepareJobs.entries.iterator()
            while (jobIt.hasNext()) {
                val entry = jobIt.next()
                if (!entry.value.isActive) {
                    jobIt.remove()
                } else if (entry.key !in keepKeys) {
                    entry.value.cancel()
                    jobIt.remove()
                }
            }

            val gen = prePrepareGeneration.get()
            for ((nextSpoken, targetKey) in targets) {
                if (preparedCache.containsKey(targetKey) || prePrepareJobs[targetKey]?.isActive == true) {
                    continue
                }
                val job = ttsIoScope.launch {
                    try {
                        val synthAudio = edgeSynthesizer.synthesizeWithMeta(
                            text = nextSpoken,
                            voice = voiceName,
                            speed = activeSpeed,
                            pitch = activePitch,
                            shouldAbort = {
                                isSessionReleased ||
                                    !isActive ||
                                    gen != prePrepareGeneration.get() ||
                                    action()
                            },
                        )
                        if (synthAudio.mp3Bytes.isEmpty() ||
                            isSessionReleased ||
                            gen != prePrepareGeneration.get() ||
                            action()
                        ) {
                            return@launch
                        }
                        val prepared = preDecodeSemaphore.withPermit {
                            if (isSessionReleased ||
                                gen != prePrepareGeneration.get() ||
                                action()
                            ) {
                                return@withPermit null
                            }
                            buildPreparedEdgeAudio(
                                key = targetKey,
                                synthAudio = synthAudio,
                                requestedSpeed = activeSpeed,
                                requestedPitch = activePitch,
                                sentenceGapMs = activeGapMs,
                            )
                        } ?: return@launch

                        var stored = false
                        val evicted = synchronized(preparedLock) {
                            val stillValid = !isSessionReleased &&
                                gen == prePrepareGeneration.get() &&
                                !action() &&
                                voiceName == getSelectedEdgeVoiceName() &&
                                activeSpeed == speed &&
                                activePitch == pitch &&
                                activeGapMs == currentEdgeSentenceGapMs()
                            if (stillValid) {
                                stored = true
                                putPreparedAudioLocked(targetKey, prepared)
                            } else {
                                emptyList()
                            }
                        }
                        if (!stored) {
                            disposePreparedAudio(prepared)
                        } else {
                            for (old in evicted) {
                                disposePreparedAudio(old)
                            }
                            if (currentKey != null) {
                                val canAppendNow = synchronized(edgeTrackLock) {
                                    edgeFifoQueue.isNotEmpty() &&
                                        edgeFifoQueue.size < 4 &&
                                        edgeFifoQueue.first().key == currentKey
                                }
                                if (canAppendNow) {
                                    tryPreQueueNextEdgeClip(
                                        lookaheadLines = lookaheadLines,
                                        voiceName = voiceName,
                                        activeSpeed = activeSpeed,
                                        activePitch = activePitch,
                                        activeGapMs = activeGapMs,
                                    )
                                }
                            }
                        }
                    } catch (_: Throwable) {
                        // Best-effort pre-prepare; main playback path will synthesize normally if needed.
                    } finally {
                        synchronized(preparedLock) {
                            if (prePrepareJobs[targetKey]?.isActive != true) {
                                prePrepareJobs.remove(targetKey)
                            }
                        }
                    }
                }
                prePrepareJobs[targetKey] = job
            }
        }
    }

    private suspend fun speakWithEdge(
        line: TTSHelper.TTSLine,
        lookaheadLines: List<TTSHelper.TTSLine>,
        action: () -> Boolean
    ): Int? {
        edgeLastError = false
        val voiceName = getSelectedEdgeVoiceName()
        val activeSpeed = speed
        val activePitch = pitch
        val activeGapMs = currentEdgeSentenceGapMs()
        val spokenCurrent = AdvancedTtsTextProcessor.cleanSpokenText(line.speakOutMsg)
        if (spokenCurrent.isEmpty()) {
            return null
        }

        val currentKey = PreparedAudioKey(voiceName, activeSpeed, activePitch, activeGapMs, spokenCurrent)

        // Prefetch upcoming sentences + pre-decode N+1..N+3 PCM in parallel while N prepares/plays
        schedulePrePrepareNext(currentKey, lookaheadLines, voiceName, activeSpeed, activePitch, activeGapMs, action)

        // FAST PATH (exact System TTS QUEUE_ADD parity): if this sentence is already pre-queued in
        // the unbroken AudioTrack ring buffer, return its playId immediately with 0ms underrun gap.
        val preQueuedId = synchronized(edgeTrackLock) {
            edgeQueuedByKey[currentKey]?.takeIf { id ->
                edgeFifoQueue.any { it.playId == id }
            }
        }
        if (preQueuedId != null && !action()) {
            tryPreQueueNextEdgeClip(lookaheadLines, voiceName, activeSpeed, activePitch, activeGapMs)
            return preQueuedId
        }

        var readyPrepared = consumePreparedNext(currentKey)
        if (readyPrepared == null && !action()) {
            val inFlightJob = synchronized(preparedLock) {
                prePrepareJobs[currentKey]?.takeIf { it.isActive }
            }
            if (inFlightJob != null) {
                inFlightJob.join()
                if (!action()) {
                    readyPrepared = consumePreparedNext(currentKey)
                }
            }
        }

        val preparedClip: PreparedEdgeAudio = if (readyPrepared != null && !action()) {
            readyPrepared
        } else {
            readyPrepared?.let { stale ->
                ttsIoScope.launch { disposePreparedAudio(stale) }
            }
            val synthAudio = try {
                edgeSynthesizer.synthesizeWithMeta(
                    text = spokenCurrent,
                    voice = voiceName,
                    speed = activeSpeed,
                    pitch = activePitch,
                    shouldAbort = action,
                )
            } catch (_: CancellationException) {
                return null
            } catch (t: Throwable) {
                if (!action()) {
                    val hasSpeakableWords = EdgeTtsProtocol.normalizeEdgeSpeechText(spokenCurrent)
                        .any { it.isLetterOrDigit() }
                    if (hasSpeakableWords) {
                        edgeLastError = true
                        val detail = t.message?.takeIf { it.isNotBlank() } ?: t.javaClass.simpleName
                        showEdgeErrorToast("Edge TTS error: $detail")
                    }
                }
                return null
            }

            if (synthAudio.mp3Bytes.isEmpty() || action()) {
                return null
            }

            try {
                withContext(Dispatchers.IO) {
                    buildPreparedEdgeAudio(
                        key = currentKey,
                        synthAudio = synthAudio,
                        requestedSpeed = activeSpeed,
                        requestedPitch = activePitch,
                        sentenceGapMs = activeGapMs,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                if (!action()) {
                    edgeLastError = true
                    showEdgeErrorToast("Edge TTS playback failed: ${t.message ?: t.javaClass.simpleName}")
                }
                null
            } ?: return null
        }

        if (action()) {
            ttsIoScope.launch { disposePreparedAudio(preparedClip) }
            return null
        }

        val playId = nextQueueId()
        val fallbackMp = preparedClip.fallbackPlayer
        val fallbackFile = preparedClip.fallbackFile
        if (fallbackMp == null || fallbackFile == null) {
            return try {
                val shouldReset = synchronized(edgeTrackLock) { edgeFifoQueue.isNotEmpty() }
                val startedId = enqueueEdgePcmClip(playId, currentKey, preparedClip, resetStream = shouldReset)
                    ?: return null
                tryPreQueueNextEdgeClip(lookaheadLines, voiceName, activeSpeed, activePitch, activeGapMs)
                startedId
            } catch (t: Throwable) {
                TTSEndSpeakId = maxOf(TTSEndSpeakId, playId)
                signalPlaybackChanged()
                if (!action()) {
                    edgeLastError = true
                    showEdgeErrorToast("Edge TTS playback failed: ${t.message ?: t.javaClass.simpleName}")
                }
                null
            }
        }

        return try {
            val (previousMp, previousFile) = synchronized(mediaPlayerLock) {
                val oldMp = mediaPlayer
                val oldFile = currentTempAudioFile
                if (oldMp != null) {
                    runCatching {
                        oldMp.setOnCompletionListener(null)
                        oldMp.setOnErrorListener(null)
                        if (oldMp.isPlaying) {
                            oldMp.stop()
                        }
                    }
                }
                fallbackMp.setOnCompletionListener { finishedMp ->
                    TTSEndSpeakId = maxOf(TTSEndSpeakId, playId)
                    signalPlaybackChanged()
                    releasePlayerIfCurrentAsync(finishedMp, fallbackFile)
                }
                fallbackMp.setOnErrorListener { failedMp, _, _ ->
                    TTSEndSpeakId = maxOf(TTSEndSpeakId, playId)
                    signalPlaybackChanged()
                    releasePlayerIfCurrentAsync(failedMp, fallbackFile)
                    true
                }
                currentTempAudioFile = fallbackFile
                mediaPlayer = fallbackMp
                TTSStartSpeakId = maxOf(TTSStartSpeakId, playId)
                fallbackMp.start()
                oldMp to oldFile
            }
            if (previousMp != null || previousFile != null) {
                ttsIoScope.launch {
                    disposeMediaPlayerAndFile(previousMp, previousFile)
                }
            }
            playId
        } catch (t: Throwable) {
            ttsIoScope.launch { disposeMediaPlayerAndFile(fallbackMp, fallbackFile) }
            TTSEndSpeakId = maxOf(TTSEndSpeakId, playId)
            signalPlaybackChanged()
            if (!action()) {
                edgeLastError = true
                showEdgeErrorToast("Edge TTS playback failed: ${t.message ?: t.javaClass.simpleName}")
            }
            null
        }
    }

    /** waits for sentence to be finished or action to be true, if action is true then
     * break early and interrupt TTS */
    suspend fun waitForOr(id: Int?, action: () -> Boolean, then: () -> Unit) {
        if (id == null) return
        while (id > TTSEndSpeakId) {
            if (action()) {
                interruptTTS()
                then()
                break
            }
            val gate = synchronized(signalLock) {
                if (id <= TTSEndSpeakId) {
                    null
                } else {
                    playbackSignal ?: CompletableDeferred<Unit>().also { playbackSignal = it }
                }
            } ?: break
            if (action()) {
                interruptTTS()
                then()
                break
            }
            withTimeoutOrNull(45L) {
                gate.await()
            }
        }
    }

    private val mutex: Mutex = Mutex() // no duplicate tts

    suspend fun requireTTS(action: () -> Boolean = { false }): TextToSpeech? = with(mutex) {
        coroutineScope {
            val currentTTS = tts
            if (currentTTS != null) {
                return@coroutineScope currentTTS
            }

            var waiting = true
            var success = false
            // Fucking retarded leak, we have to use applicationContext
            val pendingTTS = TextToSpeech(context.applicationContext) { status ->
                success = status == TextToSpeech.SUCCESS
                waiting = false
                if (status == TextToSpeech.SUCCESS) {
                    return@TextToSpeech
                }
                val errorMSG = when (status) {
                    TextToSpeech.ERROR -> "ERROR"
                    TextToSpeech.ERROR_INVALID_REQUEST -> "ERROR_INVALID_REQUEST"
                    TextToSpeech.ERROR_NETWORK -> "ERROR_NETWORK"
                    TextToSpeech.ERROR_NETWORK_TIMEOUT -> "ERROR_NETWORK_TIMEOUT"
                    TextToSpeech.ERROR_NOT_INSTALLED_YET -> "ERROR_NOT_INSTALLED_YET"
                    TextToSpeech.ERROR_OUTPUT -> "ERROR_OUTPUT"
                    TextToSpeech.ERROR_SYNTHESIS -> "ERROR_SYNTHESIS"
                    TextToSpeech.ERROR_SERVICE -> "ERROR_SERVICE"
                    else -> status.toString()
                }

                CommonActivity.showToast("Initialization Failed! Error $errorMSG")
                return@TextToSpeech
            }

            while (waiting && isActive) {
                if (action()) {
                    return@coroutineScope null
                }
                delay(100)
            }

            if (!success) return@coroutineScope null

            val voiceName = BaseApplication.getKey<String>(EPUB_VOICE)
            val langName = BaseApplication.getKey<String>(EPUB_LANG)

            val canSetLanguage = pendingTTS.setLanguage(
                pendingTTS.availableLanguages.firstOrNull { it.displayName == langName }
                    ?: Locale.US)
            pendingTTS.voice =
                pendingTTS.voices.firstOrNull { it.name == voiceName }
                    ?: pendingTTS.defaultVoice

            if (canSetLanguage == TextToSpeech.LANG_MISSING_DATA || canSetLanguage == TextToSpeech.LANG_NOT_SUPPORTED) {
                CommonActivity.showToast(R.string.tts_language_error)
                pendingTTS.shutdown()
                return@coroutineScope null
            }

            pendingTTS.setOnUtteranceProgressListener(object :
                UtteranceProgressListener() {
                //MIGHT BE INTERESTING https://stackoverflow.com/questions/44461533/android-o-new-texttospeech-onrangestart-callback
                override fun onDone(utteranceId: String) {
                    utteranceId.toIntOrNull()?.let { id ->
                        TTSEndSpeakId = maxOf(TTSEndSpeakId, id)
                        signalPlaybackChanged()
                    }
                }

                @Deprecated("Deprecated")
                override fun onError(utteranceId: String?) {
                    utteranceId?.toIntOrNull()?.let { id ->
                        TTSEndSpeakId = maxOf(TTSEndSpeakId, id)
                        signalPlaybackChanged()
                    }
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    utteranceId?.toIntOrNull()?.let { id ->
                        TTSEndSpeakId = maxOf(TTSEndSpeakId, id)
                        signalPlaybackChanged()
                    }
                }

                override fun onStart(utteranceId: String) {
                    utteranceId.toIntOrNull()?.let { id ->
                        TTSStartSpeakId = maxOf(TTSStartSpeakId, id)
                    }
                }
            })

            pendingTTS.setPitch(pitch)
            pendingTTS.setSpeechRate(speed)

            tts = pendingTTS
            return@coroutineScope pendingTTS
        }
    }


    fun register() {
        if (isRegistered) return
        isRegistered = true
        pausedByTransientFocusLoss = false
        runCatching { context.registerReceiver(myNoisyAudioStreamReceiver, intentFilter) }
        context.requestAudioFocus(focusRequest, myAudioFocusListener)
    }

    fun release() {
        isSessionReleased = true
        stopEdgePlayback(releaseTrack = true)
        ttsIoScope.cancel()
        edgeSynthesizer.release()
        runCatching {
            val dir = File(context.cacheDir, "edge_tts")
            if (dir.exists()) {
                dir.deleteRecursively()
            }
        }
        tts?.apply {
            stop()
            setOnUtteranceProgressListener(null) // Fucking retarded leak
            shutdown()
        }
        tts = null
        TTSQueue = null

        unregister()
    }

    fun unregister() {
        if (!isRegistered) return
        isRegistered = false
        pausedByTransientFocusLoss = false
        runCatching { context.unregisterReceiver(myNoisyAudioStreamReceiver) }
        context.unRequestAudioFocus(focusRequest, myAudioFocusListener)
    }

    init {
        // mediaSession = TTSHelper.initMediaSession(context, event)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).run {
                setAudioAttributes(AudioAttributes.Builder().run {
                    setUsage(AudioAttributes.USAGE_MEDIA)
                    setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    build()
                })
                setAcceptsDelayedFocusGain(true)
                setOnAudioFocusChangeListener(myAudioFocusListener)
                build()
            }
        }
    }
}

fun generateId(type: Long, index: Int, start: Int, end: Int): Long {
    // 4b bits for type, max 16
    // 16b for chapter, max 65536
    // 22b for start, max 4 194 304
    // 22b for end, max 4 194 304

    val typeBits = type and ((1 shl 5) - 1)
    val indexBits = index.toLong() and ((1 shl 17) - 1)
    val startBits = start.toLong() and ((1 shl 23) - 1)
    val endBits = end.toLong() and ((1 shl 23) - 1)

    return typeBits or (indexBits shl 4) or (startBits shl 20) or (endBits shl 42)
}

data class TextSpan(
    val text: Spanned,
    val start: Int,
    val end: Int,
    override val index: Int,
    override var innerIndex: Int,
) : SpanDisplay() {
    companion object {
        private val BIONIC_WORD_REGEX =
            Regex("([a-zà-ýA-ZÀ-ÝåäöÅÄÖ].*?)[^a-zà-ýA-ZÀ-ÝåäöÅÄÖ'’]")
    }

    val bionicText: Spanned by lazy {
        val wordToSpan: Spannable = SpannableString(text)
        val length = wordToSpan.length
        BIONIC_WORD_REGEX.findAll(text).forEach { match ->
            val range = match.groups[1]!!.range
            // https://github.com/gBloxy/Bionic-Reader/blob/main/bionic-reader.py#L167
            val correctLength = when (val rangeLength = range.last + 1 - range.first) {
                0 -> return@forEach // this should never happened
                1, 2, 3 -> 1
                4 -> 2
                else -> {
                    (rangeLength.toFloat() * 0.4).roundToInt()
                }
            }
            wordToSpan.setSpan(
                StyleSpan(Typeface.BOLD),
                minOf(maxOf(match.range.first, 0), length),
                minOf(maxOf(match.range.first + correctLength, 0), length),
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }

        wordToSpan
    }

    override fun id(): Long {
        return generateId(0, index, start, end)
    }
}

abstract class SpanDisplay {
    val id by lazy { id() }

    abstract val index: Int
    abstract val innerIndex: Int

    protected abstract fun id(): Long
}

// uses the last text inner index
data class ChapterStartSpanned(
    override val index: Int,
    override val innerIndex: Int,
    val name: UiText,
    val canReload: Boolean,
) : SpanDisplay() {
    override fun id(): Long {
        return generateId(1, index, 0, 0)
    }
}

data class LoadingSpanned(val url: String?, override val index: Int) : SpanDisplay() {
    override val innerIndex: Int = 0
    override fun id(): Long {
        return generateId(2, index, 0, 0)
    }

    val text get() = url?.let { txt(R.string.loading_format, it) } ?: txt(R.string.loading)
}

data class FailedSpanned(
    val reason: UiText,
    override val index: Int,
    val cause: Throwable?
) :
    SpanDisplay() {
    override val innerIndex: Int = 0
    override fun id(): Long {
        return generateId(3, index, 0, 0)
    }
}

data class ChapterLoadSpanned(
    override val index: Int,
    override val innerIndex: Int,
    val loadIndex: Int,
    val name: UiText
) : SpanDisplay() {
    override fun id(): Long {
        return generateId(4, loadIndex, 0, 0)
    }
}

data class ChapterOverscrollSpanned(
    override val index: Int,
    override val innerIndex: Int,
    val loadIndex: Int,
    val name: UiText
) : SpanDisplay() {
    override fun id(): Long {
        return generateId(5, loadIndex, 0, 0)
    }
}

object TTSHelper {
    data class TTSLine(
        val speakOutMsg: String,
        val startChar: Int,
        val endChar: Int,
        val index: Int,
    )

    enum class TTSStatus {
        IsRunning,
        IsPaused,
        IsStopped,
    }

    enum class TTSActionType {
        Pause,
        Resume,
        Stop,
        Next,
    }


    /*fun initMediaSession(context: Context, event: (TTSActionType) -> Boolean): MediaSessionCompat {
        val mediaButtonReceiver = ComponentName(context, MediaButtonReceiver::class.java)
        return MediaSessionCompat(context, "TTS", mediaButtonReceiver, null).apply {
            setCallback(
                object : MediaSessionCompat.Callback() {
                    override fun onMediaButtonEvent(mediaButtonEvent: Intent): Boolean {
                        val keyEvent =
                            mediaButtonEvent.getParcelableExtra(Intent.EXTRA_KEY_EVENT) as KeyEvent?

                        if (keyEvent != null && keyEvent.action == KeyEvent.ACTION_DOWN) { // NO DOUBLE SKIP
                            return when (keyEvent.keyCode) {
                                KeyEvent.KEYCODE_MEDIA_PAUSE -> event(TTSActionType.Pause)
                                KeyEvent.KEYCODE_MEDIA_PLAY -> event(TTSActionType.Resume)
                                KeyEvent.KEYCODE_MEDIA_STOP -> event(TTSActionType.Stop)
                                KeyEvent.KEYCODE_MEDIA_NEXT -> event(TTSActionType.Next)
                                else -> false
                            }
                        }

                        return super.onMediaButtonEvent(mediaButtonEvent)
                    }
                }
            )
            setFlags(MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS or MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS)
        }
    }*/

    fun String.replaceAfterIndex(
        oldValue: String,
        newValue: String,
        ignoreCase: Boolean = false,
        startIndex: Int = 0
    ): String {
        run {
            var occurrenceIndex: Int = indexOf(oldValue, startIndex, ignoreCase)
            // FAST PATH: no match
            if (occurrenceIndex < 0) return this

            val oldValueLength = oldValue.length
            val searchStep = oldValueLength.coerceAtLeast(1)
            val newLengthHint = length - oldValueLength + newValue.length
            if (newLengthHint < 0) throw OutOfMemoryError()
            val stringBuilder = StringBuilder(newLengthHint)

            var i = 0
            do {
                stringBuilder.append(this, i, occurrenceIndex).append(newValue)
                i = occurrenceIndex + oldValueLength
                if (occurrenceIndex >= length) break
                occurrenceIndex = indexOf(oldValue, occurrenceIndex + searchStep, ignoreCase)
            } while (occurrenceIndex > 0)
            return stringBuilder.append(this, i, length).toString()
        }
    }

    private fun parseSpan(
        unsegmented: Spanned,
        index: Int,
    ): ArrayList<TextSpan> {
        val spans: ArrayList<TextSpan> = ArrayList()

        var currentOffset = 0
        var innerIndex = 0
        var nextIndex = unsegmented.indexOf('\n')

        while (nextIndex != -1) {
            // don't include duplicate newlines
            if (currentOffset != nextIndex) {
                // Do not include blank text
                val text = unsegmented.subSequence(currentOffset, nextIndex) as Spanned
                if (!text.isBlank()) {
                    spans.add(
                        TextSpan(
                            text,
                            currentOffset,
                            nextIndex,
                            index,
                            innerIndex
                        )
                    )
                    innerIndex++
                }
            }

            currentOffset = nextIndex + 1
            nextIndex = unsegmented.indexOf('\n', currentOffset)
        }

        val text = unsegmented.subSequence(currentOffset, unsegmented.length) as Spanned
        if (currentOffset != unsegmented.length && !text.isBlank())
            spans.add(
                TextSpan(
                    text,
                    currentOffset,
                    unsegmented.length,
                    index,
                    innerIndex
                )
            )

        return spans
    }

    private fun getNewLineLocations(unsegmented: Spanned): Stack<Int> {
        val loc = Stack<Int>()
        val string = unsegmented.toString()


        var next = string.indexOf('\n')
        while (next > 0) {
            //avoid chains of newline characters
            next = if (string[next - 1] != '\n') {
                loc.push(next)
                string.indexOf('\n', loc.peek() + 1)
            } else {
                string.indexOf('\n', next + 1)
            }
            if (next >= string.length) next = -1
        }
        return loc
    }

    private val EPUB_PATH_TITLE_REGEX = Regex("^(/|[a-zA-Z]:[\\\\/]).*")
    private val TRANSLATOR_STRONG_REGEX = "<p>.*<strong>Translator:.*?Editor:.*>".toRegex()
    private val TRANSLATOR_TAG_REGEX = "<.*?Translator:.*?Editor:.*?>".toRegex()

    fun preParseHtml(text: String, authorNotes: Boolean, cleanerMode: Boolean = false): String {
        val document = Jsoup.parse(text)

        // REMOVE USELESS STUFF THAT WONT BE USED IN A NORMAL TXT
        document.select("style").remove()
        document.select("script").remove()
        document.select("img").removeAttr("alt")
        //This is for poorly generated epubs
        val titleElement = document.selectFirst("title")
        if (titleElement != null) {
            val titleText = titleElement.text().trim()
            //Poorly generated epubs often have the location of their HTML as the title. They look very ugly, so I remove them
            if (EPUB_PATH_TITLE_REGEX.matches(titleText)) {
                titleElement.remove()
            }
        }

        if (!authorNotes) {
            document.select("div.qnauthornotecontainer").remove()
        }

        if (cleanerMode) {
            document.select("iframe, ins, form, button, nav, footer, .ads, .advertisement, .ad-container, [id*='adsense'], [class*='ad-slot'], [class*='promo']").remove()
            document.select("p, div, span").forEach { el ->
                if (el.childrenSize() == 0) {
                    val txt = el.text().trim()
                    if (txt.equals("Previous Chapter", ignoreCase = true) ||
                        txt.equals("Next Chapter", ignoreCase = true) ||
                        txt.equals("Sponsored Content", ignoreCase = true) ||
                        txt.contains("If you find any errors", ignoreCase = true) ||
                        txt.contains("Read latest chapters at", ignoreCase = true) ||
                        txt.contains("Support us on Patreon", ignoreCase = true)
                    ) {
                        el.remove()
                    }
                }
            }
        }

        var html = document.html()
            // this makes tables readable, more or less places a newline between rows
            // and space between columns
            .replace("</td>", " </td>")
            .replace("</tr>", "<br/></tr>")
            // MAKES EASIER TO WORK WITH
            .replace("...", "…")
        if (html.contains("Translator:")) {
            html = html
                .replace(TRANSLATOR_STRONG_REGEX, "")
                .replace(TRANSLATOR_TAG_REGEX, "")
        }
        return html
    }

    fun render(html: String, markwon: Markwon): Spanned {
        return markwon.render(
            markwon.parse(
                html
                /*.replaceAfterIndex( // because markwon is fucked we have to replace newlines with breaklines and becausse I dont want 3 br on top I start after body
                "\n",
                "<br>",
                startIndex = index + 7
            )*/
            )
        )
    }

    fun parseTextToSpans(
        render: Spanned,
        index: Int
    ): ArrayList<TextSpan> {
        return parseSpan(render, index)
    }

    private fun isValidSpeakOutMsg(msg: String): Boolean = msg.any { it.isLetter() }
    private val replaceWithSpaceChars =
        Regex("[-<>_^«»「」—–¿*~【】〈〉❬❭〈〉❰❱《》〚〛⟦⟧〘〙❲❳❴❵\\[\\]\u200C]")
    private val endAt = Regex("[.\n;?:!‽।॥\u2026]")
    private val startAt =
        Regex("[^-<>_^/\\\\|()«»「」—–¿*~【】〈〉❬❭〈〉❰❱《》〚〛⟦⟧〘〙❲❳❴❵\\[\\]\u200C\u200B\uFEFF\u00A0\\s.\\n\"'’‘“”…,;?:!‽।॥]")
    private val prePassRegex = arrayOf(
        "(?<=[a-z])\\.([a-z])".toRegex() to ",$1",
        "\\b([A-Z])\\.([A-Z])".toRegex() to "$1,$2",
        "(?<=[0-9])([.:])([0-9])".toRegex() to ",$2",
        "(^|[ \"“‘'])(Dr|Mr|Mrs)\\. ([A-Z])".toRegex() to "$1$2, $3"
    )

    fun ttsParseText(text: String, tag: Int): ArrayList<TTSLine> {
        var cleanText = text
        for ((regex, replacement) in prePassRegex) {
            cleanText = cleanText.replace(regex, replacement)
        }

        //println("SIZE: ${text.length}")

        debugAssert({ cleanText.length != text.length }) {
            "TTS requires same length"
        }

        val ttsLines = ArrayList<TTSLine>()
        var index = 0
        while (true) {
            index = startAt.find(cleanText, index)?.range?.last ?: Int.MAX_VALUE
            if (index >= text.length) {
                break
            }
            var endIndex =
                endAt.find(cleanText, index)?.range?.last?.plus(1)
                /** +1 for inclusive as substring is [start, end) */
                    ?: Int.MAX_VALUE

            if (endIndex > text.length) {
                endIndex = text.length
            }

            try {
                // THIS PART IF FOR THE SPEAK PART, REMOVING STUFF THAT IS WACK
                var msg = text.substring(index, endIndex)
                val oldLength = msg.length
                msg = msg.trimEnd { it.isWhitespace() || it == '\u00A0' || it == '\u200B' || it == '\uFEFF' }
                val newLength = msg.length
                val trimLength = oldLength - newLength

                msg = msg.replace(replaceWithSpaceChars, " ")
                msg = msg.replace("...", " ")
                if (isValidSpeakOutMsg(msg)) {
                    ttsLines.add(TTSLine(msg, index, endIndex - trimLength, index = tag))
                }
            } catch (_: Throwable) {
                break
            }
            index = endIndex
            while (index < text.length &&
                (text[index].isWhitespace() || text[index] == '\u00A0' || text[index] == '\u200B' || text[index] == '\uFEFF')
            ) {
                index++
            }
        }

        return ttsLines
    }
}