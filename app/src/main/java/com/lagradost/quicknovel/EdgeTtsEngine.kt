package com.lagradost.quicknovel

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonProperty
import com.fasterxml.jackson.core.type.TypeReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Microsoft Edge Read Aloud neural voice descriptor returned by the Edge TTS voices endpoint.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
data class EdgeTtsVoice(
    @field:JsonProperty("ShortName")
    @param:JsonProperty("ShortName")
    val shortName: String = "",
    @field:JsonProperty("FriendlyName")
    @param:JsonProperty("FriendlyName")
    val friendlyName: String = "",
    @field:JsonProperty("Gender")
    @param:JsonProperty("Gender")
    val gender: String = "",
    @field:JsonProperty("Locale")
    @param:JsonProperty("Locale")
    val locale: String = "",
    @field:JsonProperty("LocaleName")
    @param:JsonProperty("LocaleName")
    val localeName: String = "",
) {
    companion object {
        private val CAMEL_SPACE_REGEX = Regex("([a-z])([A-Z])")
    }

    /** Compact human-readable name, e.g. "Emma Multilingual (Female · en-US)". */
    fun displayLabel(): String {
        val baseName = shortName
            .removePrefix("$locale-")
            .removeSuffix("Neural")
            .replace(CAMEL_SPACE_REGEX, "$1 $2")
            .trim()
            .ifEmpty { friendlyName.ifEmpty { shortName } }
        val meta = listOfNotNull(
            gender.takeIf { it.isNotBlank() },
            locale.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        return if (meta.isNotEmpty()) "$baseName ($meta)" else baseName
    }

    /** Short voice name shown in compact menus, e.g. "Emma Multilingual (en-US)". */
    fun compactLabel(): String {
        val baseName = shortName
            .removePrefix("$locale-")
            .removeSuffix("Neural")
            .replace(CAMEL_SPACE_REGEX, "$1 $2")
            .trim()
            .ifEmpty { shortName }
        return if (locale.isNotBlank()) "$baseName ($locale)" else baseName
    }
}

/**
 * Protocol constants matching Microsoft Edge Read Aloud (rany2/edge-tts).
 */
object EdgeTtsConstants {
    const val ENGINE_SYSTEM = "system"
    const val ENGINE_EDGE = "edge"

    const val TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
    private const val BASE_URL = "speech.platform.bing.com/consumer/speech/synthesize/readaloud"
    const val WSS_URL = "wss://$BASE_URL/edge/v1?TrustedClientToken=$TRUSTED_CLIENT_TOKEN"
    const val VOICE_LIST_URL = "https://$BASE_URL/voices/list?trustedclienttoken=$TRUSTED_CLIENT_TOKEN"

    const val DEFAULT_VOICE = "en-US-EmmaMultilingualNeural"
    const val CHROMIUM_FULL_VERSION = "143.0.3650.75"
    const val CHROMIUM_MAJOR_VERSION = "143"
    const val SEC_MS_GEC_VERSION = "2-$CHROMIUM_FULL_VERSION"

    const val ORIGIN = "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold"
    const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/$CHROMIUM_MAJOR_VERSION.0.0.0 Safari/537.36 " +
            "Edg/$CHROMIUM_MAJOR_VERSION.0.0.0"

    const val OUTPUT_FORMAT = "audio-24khz-48kbitrate-mono-mp3"
    const val WIN_EPOCH_SECONDS = 11644473600L
    const val TICKS_PER_SECOND = 10_000_000L
}

/**
 * Implements Microsoft Edge TTS Sec-MS-GEC v2 token generation (CS64 + adjusted SHA-256),
 * clock skew correction from server Date headers, and MUID generation.
 * Constants and algorithm mirror rany2/edge-tts `drm.py`.
 */
object EdgeTtsDrm {
    private const val U32_MASK = 0xFFFF_FFFFL

    private val SHA256_INITIAL = longArrayOf(
        0x6A09E667L, 0xBB67AE85L, 0x3C6EF372L, 0xA54FF53AL,
        0x510E527FL, 0x9B05688CL, 0x1F83D9ABL, 0x5BE0CD19L,
    )

    private val SHA256_STATE = longArrayOf(
        0xFD9FBEA2L, 0x91243CE7L, 0xBE499094L, 0xCD2E1E0AL,
        0x6C006F49L, 0x04BD35ABL, 0xFEB0A7E4L, 0x03EFFBD2L,
    )

    private val SHA256_SCHEDULE = longArrayOf(
        0xEB24BF9EL, 0x1558691FL, 0xA0C09EE2L, 0x0CFA32BAL,
        0xA622EE8CL, 0xD1DD9491L, 0xC0DD25A0L, 0xF9E70AB6L,
        0xF0C31573L, 0x7058CE4EL, 0x7188E606L, 0x00E5AB33L,
        0xD258B060L, 0x72766564L,
    )

    private val SHA256_ROUND_CONSTANTS = longArrayOf(
        0x428A2F98L, 0x71374491L, 0xB5C0FBCFL, 0xE9B5DBA5L, 0x3956C25BL, 0x59F111F1L, 0x923F82A4L, 0xAB1C5ED5L,
        0xD807AA98L, 0x12835B01L, 0x243185BEL, 0x550C7DC3L, 0x72BE5D74L, 0x80DEB1FEL, 0x9BDC06A7L, 0xC19BF174L,
        0xE49B69C1L, 0xEFBE4786L, 0x0FC19DC6L, 0x240CA1CCL, 0x2DE92C6FL, 0x4A7484AAL, 0x5CB0A9DCL, 0x76F988DAL,
        0x983E5152L, 0xA831C66DL, 0xB00327C8L, 0xBF597FC7L, 0xC6E00BF3L, 0xD5A79147L, 0x06CA6351L, 0x14292967L,
        0x27B70A85L, 0x2E1B2138L, 0x4D2C6DFCL, 0x53380D13L, 0x650A7354L, 0x766A0ABBL, 0x81C2C92EL, 0x92722C85L,
        0xA2BFE8A1L, 0xA81A664BL, 0xC24B8B70L, 0xC76C51A3L, 0xD192E819L, 0xD6990624L, 0xF40E3585L, 0x106AA070L,
        0x19A4C116L, 0x1E376C08L, 0x2748774CL, 0x34B0BCB5L, 0x391C0CB3L, 0x4ED8AA4AL, 0x5B9CCA4FL, 0x682E6FF3L,
        0x748F82EEL, 0x78A5636FL, 0x84C87814L, 0x8CC70208L, 0x90BEFFFAL, 0xA4506CEBL, 0xBEF9A3F7L, 0xC67178F2L,
    )

    private const val SHA256_ADJUSTMENT = 0xC9DC06A7L
    private const val SHA256_SIGMA0_ADJUSTMENT = 0x059C0B80L
    private const val SHA256_SIGMA1_ADJUSTMENT = 0x000B92C0L

    private val SHA256_BLOCK_CONSTANTS = SHA256_ROUND_CONSTANTS.copyOf().also {
        it[14] = SHA256_ADJUSTMENT
    }

    private val CS64_COEFFICIENTS = arrayOf(
        0xE82E91B1L to 0xB32700D0L,
        0x44DE24C6L to 0x88DFF51DL,
        0x3BEB65BCL to 0x29514038L,
        0xC89C5933L to 0xB328CBDFL,
        0x8D1EC211L to 0xD405B4D5L,
        0x314EF5D5L to 0x26E55F3CL,
        0xE92491B1L to 0x607801C6L,
        0xF0A5B9D5L to 0x82B2C1FBL,
        0x06064CF3L to 0xFA51A3DAL,
        0xDA79FA60L to 0x207CC464L,
        0xBED20560L to 0x3C3C74F3L,
        0x89F9C9F8L to 0xD2D14B61L,
        0x35FA38C6L to 0xBB04A2C1L,
        0xCB49E3C6L to 0xC5626167L,
    )

    private const val CS64_FACTOR = 0x82893933L
    private const val CS64_ADJUSTMENT0 = 0xF2F90B1AL
    private const val CS64_ADJUSTMENT1 = 0x0B1A0000L

    private val HEX_CHARS = "0123456789ABCDEF".toCharArray()
    private val GMT_TZ: TimeZone = TimeZone.getTimeZone("GMT")
    private val RFC_DATE_PATTERNS = arrayOf(
        "EEE, dd MMM yyyy HH:mm:ss zzz",
        "EEEE, dd-MMM-yy HH:mm:ss zzz",
        "EEE MMM d HH:mm:ss yyyy",
        "EEE, dd MMM yyyy HH:mm:ss Z",
    )
    private val rfcDateParsers = object : ThreadLocal<Array<SimpleDateFormat>>() {
        override fun initialValue(): Array<SimpleDateFormat> = Array(RFC_DATE_PATTERNS.size) { i ->
            SimpleDateFormat(RFC_DATE_PATTERNS[i], Locale.US).apply {
                timeZone = GMT_TZ
                isLenient = true
            }
        }
    }

    private val secureRandom = SecureRandom()

    @Volatile
    private var clockSkewSeconds: Double = 0.0

    @Volatile
    private var cachedGecBucket: Long = Long.MIN_VALUE

    @Volatile
    private var cachedGecToken: String = ""

    fun getUnixTimestamp(): Double = (System.currentTimeMillis() / 1000.0) + clockSkewSeconds

    fun adjustClockSkewFromRfcDate(serverDateHeader: String?): Boolean {
        val serverUnix = parseRfcDateToUnixSeconds(serverDateHeader) ?: return false
        val clientUnix = getUnixTimestamp()
        clockSkewSeconds += (serverUnix - clientUnix)
        cachedGecBucket = Long.MIN_VALUE
        return true
    }

    fun parseRfcDateToUnixSeconds(dateHeader: String?): Double? {
        if (dateHeader.isNullOrBlank()) return null
        val trimmed = dateHeader.trim()
        val parsers = rfcDateParsers.get() ?: return null
        for (parser in parsers) {
            try {
                val parsed = parser.parse(trimmed) ?: continue
                return parsed.time / 1000.0
            } catch (_: Exception) {
                // try next RFC date format
            }
        }
        return null
    }

    fun generateMuid(): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        return bytesToUpperHex(bytes)
    }

    fun generateSecMsGecV2(unixTimestamp: Double? = null): String {
        val rawUnix = unixTimestamp ?: getUnixTimestamp()
        val winSeconds = rawUnix + EdgeTtsConstants.WIN_EPOCH_SECONDS.toDouble()
        val roundedSeconds = floor(winSeconds / 300.0).toLong() * 300L
        if (unixTimestamp == null && roundedSeconds == cachedGecBucket) {
            val cached = cachedGecToken
            if (cached.isNotEmpty()) return cached
        }
        val ticks = roundedSeconds * EdgeTtsConstants.TICKS_PER_SECOND
        val data = "${ticks}${EdgeTtsConstants.TRUSTED_CLIENT_TOKEN}"
            .toByteArray(StandardCharsets.US_ASCII)
        val shaDigest = sha256Digest(data)
        val (csA, csB) = cs64Digest(data, shaDigest)
        val csBytes = ByteArray(8)
        writeLe32(csBytes, 0, csA)
        writeLe32(csBytes, 4, csB)
        val token = "${bytesToUpperHex(csBytes)}-${bytesToUpperHex(shaDigest)}"
        if (unixTimestamp == null) {
            cachedGecToken = token
            cachedGecBucket = roundedSeconds
        }
        return token
    }

    private fun rotr32(value: Long, bits: Int): Long {
        val v = value and U32_MASK
        return ((v ushr bits) or (v shl (32 - bits))) and U32_MASK
    }

    private fun rol16(value: Long): Long {
        val v = value and U32_MASK
        return ((v shl 16) or (v ushr 16)) and U32_MASK
    }

    private fun sigma0(value: Long): Long {
        val v = value and U32_MASK
        return (rotr32(v, 7) xor rotr32(v, 18) xor (v ushr 3)) and U32_MASK
    }

    private fun sigma1(value: Long): Long {
        val v = value and U32_MASK
        return (rotr32(v, 17) xor rotr32(v, 19) xor (v ushr 10)) and U32_MASK
    }

    private fun expandSha256Schedule(words: LongArray, firstWord: Int) {
        for (index in firstWord until 64) {
            val s1 = sigma1(words[index - 2])
            val s0 = sigma0(words[index - 15])
            words[index] = (s1 + words[index - 7] + s0 + words[index - 16]) and U32_MASK
        }
    }

    private fun sha256Rounds(state: LongArray, words: LongArray, firstRound: Int): LongArray {
        var a = state[0]
        var b = state[1]
        var c = state[2]
        var d = state[3]
        var e = state[4]
        var f = state[5]
        var g = state[6]
        var h = state[7]
        val constants = if (firstRound == 14) SHA256_BLOCK_CONSTANTS else SHA256_ROUND_CONSTANTS
        for (index in firstRound until 64) {
            val bigSigma1 = rotr32(e, 6) xor rotr32(e, 11) xor rotr32(e, 25)
            val ch = g xor (e and (f xor g))
            val t1 = (h + bigSigma1 + ch + constants[index] + words[index]) and U32_MASK
            val bigSigma0 = rotr32(a, 2) xor rotr32(a, 13) xor rotr32(a, 22)
            val maj = (a and b) or (c and (a or b))
            val t2 = (bigSigma0 + maj) and U32_MASK
            h = g
            g = f
            f = e
            e = (d + t1) and U32_MASK
            d = c
            c = b
            b = a
            a = (t1 + t2) and U32_MASK
        }
        return longArrayOf(a, b, c, d, e, f, g, h)
    }

    private fun sha256Init(data: ByteArray): LongArray {
        val words = LongArray(64)
        words[14] = ((data[0].toLong() and 0xFFL) shl 16) or
            ((data[1].toLong() and 0xFFL) shl 8) or
            (data[2].toLong() and 0xFFL)
        words[15] = ((data[3].toLong() and 0xFFL) shl 24) or
            ((data[4].toLong() and 0xFFL) shl 16) or
            ((data[5].toLong() and 0xFFL) shl 8) or
            (data[6].toLong() and 0xFFL)

        for (index in 16 until 30) {
            var value = SHA256_SCHEDULE[index - 16]
            if (index - 2 >= 14) {
                val s1 = sigma1(words[index - 2])
                value += if (index == 16) (s1 xor SHA256_SIGMA1_ADJUSTMENT) else s1
            }
            if (index - 7 >= 14) {
                value += words[index - 7]
            }
            if (index - 15 >= 14) {
                val s0 = sigma0(words[index - 15])
                value += if (index == 29) (s0 xor SHA256_SIGMA0_ADJUSTMENT) else s0
            }
            words[index] = value and U32_MASK
        }

        words[30] = (
            sigma1(words[28]) +
                words[23] +
                sigma0(words[15]) +
                words[14] +
                SHA256_ADJUSTMENT -
                SHA256_ROUND_CONSTANTS[14]
            ) and U32_MASK

        expandSha256Schedule(words, 31)
        val working = sha256Rounds(SHA256_STATE, words, 14)
        return LongArray(8) { i -> (SHA256_INITIAL[i] + working[i]) and U32_MASK }
    }

    private fun sha256Digest(data: ByteArray): ByteArray {
        require(data.size >= 7) { "Token data must contain at least 7 bytes" }
        val totalLength = 57 + data.size
        val tailLen = data.size - 7
        val zeroPadLen = (((55 - totalLength) % 64) + 64) % 64
        val padded = ByteArray(tailLen + 1 + zeroPadLen + 8)
        System.arraycopy(data, 7, padded, 0, tailLen)
        padded[tailLen] = 0x80.toByte()
        val bitLen = totalLength.toLong() * 8L
        val lenOffset = padded.size - 8
        for (i in 0 until 8) {
            padded[lenOffset + i] = ((bitLen ushr ((7 - i) * 8)) and 0xFFL).toByte()
        }

        var state = sha256Init(data.copyOfRange(0, 7))
        val words = LongArray(64)
        var offset = 0
        while (offset < padded.size) {
            for (i in 0 until 16) {
                val idx = offset + i * 4
                words[i] = ((padded[idx].toLong() and 0xFFL) shl 24) or
                    ((padded[idx + 1].toLong() and 0xFFL) shl 16) or
                    ((padded[idx + 2].toLong() and 0xFFL) shl 8) or
                    (padded[idx + 3].toLong() and 0xFFL)
            }
            expandSha256Schedule(words, 16)
            val working = sha256Rounds(state, words, 0)
            state = LongArray(8) { i -> (state[i] + working[i]) and U32_MASK }
            offset += 64
        }

        val out = ByteArray(32)
        for (i in 0 until 8) {
            val w = state[i]
            out[i * 4] = ((w ushr 24) and 0xFFL).toByte()
            out[i * 4 + 1] = ((w ushr 16) and 0xFFL).toByte()
            out[i * 4 + 2] = ((w ushr 8) and 0xFFL).toByte()
            out[i * 4 + 3] = (w and 0xFFL).toByte()
        }
        return out
    }

    private fun readLe32(bytes: ByteArray, offset: Int): Long {
        val b0 = if (offset < bytes.size) bytes[offset].toLong() and 0xFFL else 0L
        val b1 = if (offset + 1 < bytes.size) bytes[offset + 1].toLong() and 0xFFL else 0L
        val b2 = if (offset + 2 < bytes.size) bytes[offset + 2].toLong() and 0xFFL else 0L
        val b3 = if (offset + 3 < bytes.size) bytes[offset + 3].toLong() and 0xFFL else 0L
        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }

    private fun writeLe32(bytes: ByteArray, offset: Int, value: Long) {
        bytes[offset] = (value and 0xFFL).toByte()
        bytes[offset + 1] = ((value ushr 8) and 0xFFL).toByte()
        bytes[offset + 2] = ((value ushr 16) and 0xFFL).toByte()
        bytes[offset + 3] = ((value ushr 24) and 0xFFL).toByte()
    }

    private fun wordsLe4Even(data: ByteArray): LongArray {
        val paddedWordCount = (data.size + 3) / 4
        val evenCount = if (paddedWordCount % 2 == 1) paddedWordCount + 1 else paddedWordCount
        return LongArray(evenCount) { i -> readLe32(data, i * 4) }
    }

    private fun cs64Digest(data: ByteArray, digest: ByteArray): Pair<Long, Long> {
        val keyA = readLe32(digest, 0) or 1L
        val keyB = readLe32(digest, 4) or 1L
        val factorA = (keyA * CS64_FACTOR) and U32_MASK
        val factorB = (keyB * CS64_FACTOR) and U32_MASK

        val prefixed = ByteArray(1 + data.size)
        prefixed[0] = 0
        System.arraycopy(data, 0, prefixed, 1, data.size)
        val inputWords = wordsLe4Even(prefixed)

        val totalTerms = CS64_COEFFICIENTS.size + inputWords.size
        val terms = LongArray(totalTerms)
        val offsets = LongArray(totalTerms)

        for (index in CS64_COEFFICIENTS.indices) {
            val (coeff, offset) = CS64_COEFFICIENTS[index]
            val factor = if (index % 2 == 0) factorA else factorB
            terms[index] = (coeff * factor) and U32_MASK
            offsets[index] = offset
        }

        for (index in inputWords.indices) {
            val word = inputWords[index]
            val key = if (index % 2 == 0) keyA else keyB
            val mult = if (index % 2 == 0) 0xEF0569FBL else 0xC31713DBL
            var term = word * key
            var offset = rol16(word) * mult
            if (index == 0) {
                term += CS64_ADJUSTMENT0 * factorA
                offset += CS64_ADJUSTMENT1
            }
            val pos = CS64_COEFFICIENTS.size + index
            terms[pos] = term and U32_MASK
            offsets[pos] = offset and U32_MASK
        }

        var swapAcc = 0L
        var swapLast = 0L
        var state = 0L
        var acc = 0L

        var index = 0
        while (index < totalTerms) {
            val x = terms[index]
            val y = terms[index + 1]

            var t = rol16((offsets[index] + x) and U32_MASK)
            var q = (t * 0x76F50F34L) and U32_MASK
            swapAcc = (swapAcc + ((rol16(q) * 0xC3EFEA97L + q) and U32_MASK)) and U32_MASK

            t = rol16((offsets[index + 1] + y) and U32_MASK)
            q = (t * 0x1881CE3CL) and U32_MASK
            swapLast = (rol16(q) * 0x35BD1EC9L + q) and U32_MASK
            swapAcc = (swapAcc + swapLast) and U32_MASK

            state = (state * keyA + x) and U32_MASK
            state = (rol16(state) * 0xCF98B111L) and U32_MASK
            state = (rol16(state) * 0x87085B9FL) and U32_MASK
            state = (rol16(state) * 0x12CEB96DL) and U32_MASK
            state = (rol16(state) * 0x257E1D83L) and U32_MASK
            acc = (acc + state) and U32_MASK

            t = (state * keyB + y) and U32_MASK
            t = (rol16(t) * 0xA27416F5L) and U32_MASK
            t = (rol16(t) * 0xD38396FFL) and U32_MASK
            state = (rol16((rol16(t) * 0x7C932B89L) and U32_MASK) * 0xBFA49F69L) and U32_MASK
            acc = (acc + state) and U32_MASK

            index += 2
        }

        return ((swapLast xor state) and U32_MASK) to ((swapAcc xor acc) and U32_MASK)
    }

    private fun bytesToUpperHex(bytes: ByteArray): String {
        val hexChars = HEX_CHARS
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = hexChars[v ushr 4]
            out[i * 2 + 1] = hexChars[v and 0x0F]
        }
        return String(out)
    }
}

/**
 * Pure protocol formatting and frame parsing helpers for Edge TTS.
 */
object EdgeTtsProtocol {
    private val DAYS = arrayOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
    private val MONTHS = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
    )
    private val SHORT_VOICE_REGEX =
        Regex("^([a-z]{2,}(?:-[A-Z][a-z]{3})?)-([A-Z]{2,})-(.+Neural)$")

    private val UTC_TZ: TimeZone = TimeZone.getTimeZone("UTC")
    private val utcCalendarLocal = object : ThreadLocal<Calendar>() {
        override fun initialValue(): Calendar = Calendar.getInstance(UTC_TZ, Locale.US)
    }
    private const val PATH_AUDIO_LOWER = "path:audio"
    private const val PATH_TURN_END = "Path:turn.end"

    fun newRequestId(): String = UUID.randomUUID().toString().replace("-", "")

    private fun appendTwoDigits(sb: StringBuilder, value: Int) {
        if (value < 10) sb.append('0')
        sb.append(value)
    }

    fun formatJsUtcDate(epochMillis: Long = System.currentTimeMillis()): String {
        val cal = utcCalendarLocal.get() ?: Calendar.getInstance(UTC_TZ, Locale.US)
        cal.timeInMillis = epochMillis
        val sb = StringBuilder(64)
        sb.append(DAYS[cal.get(Calendar.DAY_OF_WEEK) - 1]).append(' ')
        sb.append(MONTHS[cal.get(Calendar.MONTH)]).append(' ')
        appendTwoDigits(sb, cal.get(Calendar.DAY_OF_MONTH))
        sb.append(' ')
        val year = cal.get(Calendar.YEAR)
        if (year < 1000) sb.append('0')
        if (year < 100) sb.append('0')
        if (year < 10) sb.append('0')
        sb.append(year).append(' ')
        appendTwoDigits(sb, cal.get(Calendar.HOUR_OF_DAY))
        sb.append(':')
        appendTwoDigits(sb, cal.get(Calendar.MINUTE))
        sb.append(':')
        appendTwoDigits(sb, cal.get(Calendar.SECOND))
        sb.append(" GMT+0000 (Coordinated Universal Time)")
        return sb.toString()
    }

    /** Formats Android TTS speed multiplier (1.0f = normal) into Edge SSML rate (e.g. "+25%", "-20%"). */
    fun formatEdgeRate(speed: Float): String {
        val safe = speed.takeIf { it.isFinite() }?.coerceIn(0.25f, 3.0f) ?: 1.0f
        val percent = ((safe - 1.0f) * 100f).roundToInt().coerceIn(-75, 200)
        return if (percent >= 0) "+$percent%" else "$percent%"
    }

    /** Formats Android TTS pitch multiplier (1.0f = normal) into Edge SSML pitch (e.g. "+0Hz", "+20Hz", "-15Hz"). */
    fun formatEdgePitch(pitch: Float): String {
        val safe = pitch.takeIf { it.isFinite() }?.coerceIn(0.5f, 2.0f) ?: 1.0f
        val hz = ((safe - 1.0f) * 50f).roundToInt().coerceIn(-50, 50)
        return if (hz >= 0) "+${hz}Hz" else "${hz}Hz"
    }

    /** Replaces control characters rejected by Edge TTS (ASCII 0..8, 11, 12, 14..31) with spaces. */
    fun stripIncompatibleEdgeChars(text: String): String {
        var firstBad = -1
        for (i in text.indices) {
            val code = text[i].code
            if (code in 0..8 || code == 11 || code == 12 || code in 14..31) {
                firstBad = i
                break
            }
        }
        if (firstBad < 0) return text
        val sb = StringBuilder(text.length)
        sb.append(text, 0, firstBad)
        sb.append(' ')
        for (i in (firstBad + 1) until text.length) {
            val ch = text[i]
            val code = ch.code
            if (code in 0..8 || code == 11 || code == 12 || code in 14..31) {
                sb.append(' ')
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun escapeXml(text: String): String {
        var firstSpecial = -1
        for (i in text.indices) {
            when (text[i]) {
                '&', '<', '>', '"', '\'' -> {
                    firstSpecial = i
                    break
                }
            }
        }
        if (firstSpecial < 0) return text
        val sb = StringBuilder(text.length + 16)
        sb.append(text, 0, firstSpecial)
        for (i in firstSpecial until text.length) {
            when (val ch = text[i]) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Converts a ShortName like "en-US-EmmaMultilingualNeural" into the canonical Edge format
     * "Microsoft Server Speech Text to Speech Voice (en-US, EmmaMultilingualNeural)".
     */
    fun toCanonicalVoiceName(voice: String): String {
        val trimmed = voice.trim()
        if (trimmed.startsWith("Microsoft Server Speech Text to Speech Voice (")) {
            return trimmed
        }
        val match = SHORT_VOICE_REGEX.matchEntire(trimmed) ?: return trimmed
        val lang = match.groupValues[1]
        var region = match.groupValues[2]
        var name = match.groupValues[3]
        val dashIdx = name.indexOf('-')
        if (dashIdx != -1) {
            region = "$region-${name.substring(0, dashIdx)}"
            name = name.substring(dashIdx + 1)
        }
        return "Microsoft Server Speech Text to Speech Voice ($lang-$region, $name)"
    }

    private val VOICE_LOCALE_REGEX =
        Regex("^([a-z]{2,}(?:-[A-Z][a-z]{3})?-[A-Z]{2,})-")

    private val ZERO_WIDTH_WATERMARK_REGEX =
        Regex("[\\u200B-\\u200D\\uFEFF\\u00AD]+")

    private val UNPRONOUNCEABLE_SYMBOLS_REGEX =
        Regex("[\\u2500-\\u259F\\u25A0-\\u25FF]+")

    private val DECORATIVE_REPEAT_REGEX = Regex("[*_~=#|]{2,}|[-]{3,}")
    private val COLLAPSE_SPACE_REGEX = Regex("\\s+")

    enum class SsmlMode {
        CANONICAL_PROSODY,
        CANONICAL_MINIMAL_PROSODY,
        CANONICAL_NO_PROSODY,
        SHORT_MINIMAL_PROSODY,
        SHORT_NO_PROSODY,
    }

    fun inferLocaleFromVoice(voice: String, fallback: String = "en-US"): String {
        val trimmed = voice.trim()
        return VOICE_LOCALE_REGEX.find(trimmed)?.groupValues?.getOrNull(1) ?: fallback
    }

    fun normalizeEdgeSpeechText(text: String): String {
        var cleaned = stripIncompatibleEdgeChars(text)
        cleaned = ZERO_WIDTH_WATERMARK_REGEX.replace(cleaned, "")
        cleaned = UNPRONOUNCEABLE_SYMBOLS_REGEX.replace(cleaned, " ")
        cleaned = DECORATIVE_REPEAT_REGEX.replace(cleaned, " ")
        cleaned = cleaned
            .replace('—', ',')
            .replace('–', ' ')
            .replace("’", "'")
            .replace("‘", "'")
            .replace("“", "\"")
            .replace("”", "\"")
        return COLLAPSE_SPACE_REGEX.replace(cleaned, " ").trim()
    }

    fun computeServerSynthSpeed(requestedSpeed: Float, mode: SsmlMode): Float {
        if (mode == SsmlMode.CANONICAL_NO_PROSODY || mode == SsmlMode.SHORT_NO_PROSODY) {
            return 1.0f
        }
        val safe = requestedSpeed.takeIf { it.isFinite() } ?: 1.0f
        // Keep Edge SSML rate within 0.5x..2.0x (-50%..+100%), which all voices support reliably;
        // any speed outside 0.5x..2.0x is applied cleanly by AudioTrack PlaybackParams.
        return safe.coerceIn(0.5f, 2.0f)
    }

    fun computeResidualPlaybackFactor(requested: Float, appliedServer: Float): Float {
        val safeReq = requested.takeIf { it.isFinite() && it > 0f } ?: 1.0f
        val safeApplied = appliedServer.takeIf { it.isFinite() && it > 0f } ?: 1.0f
        return (safeReq / safeApplied).coerceIn(0.25f, 4.0f)
    }

    const val DEFAULT_SENTENCE_GAP_MS: Long = 250L
    const val MAX_SENTENCE_GAP_MS: Long = 1_000L

    fun computeSpeedSyncedGapMs(
        requestedSpeed: Float,
        basePauseMs: Long = DEFAULT_SENTENCE_GAP_MS,
    ): Long {
        val safeBase = basePauseMs.coerceIn(0L, MAX_SENTENCE_GAP_MS)
        if (safeBase == 0L) return 0L
        val safeSpeed = requestedSpeed.takeIf { it.isFinite() }?.coerceIn(0.25f, 5.0f) ?: 1.0f
        return (safeBase / safeSpeed).roundToInt().toLong().coerceIn(0L, MAX_SENTENCE_GAP_MS * 4L)
    }

    /**
     * Computes effective wall-clock pause (ms) between Edge TTS sentences:
     * - If [gapEnabled] is false, returns 0ms (continuous playback without erasing user's base setting).
     * - If [autoScaleWithSpeed] is false, preserves the exact [basePauseMs] chosen by the user.
     * - If [autoScaleWithSpeed] is true, scales proportionally from [referenceSpeed] to [requestedSpeed].
     */
    fun computeConfiguredEdgeGapMs(
        basePauseMs: Long = DEFAULT_SENTENCE_GAP_MS,
        gapEnabled: Boolean = true,
        requestedSpeed: Float = 1.0f,
        autoScaleWithSpeed: Boolean = false,
        referenceSpeed: Float = 1.0f,
    ): Long {
        if (!gapEnabled) return 0L
        val safeBase = basePauseMs.coerceIn(0L, MAX_SENTENCE_GAP_MS)
        if (safeBase == 0L) return 0L
        if (!autoScaleWithSpeed) return safeBase
        val safeReq = requestedSpeed.takeIf { it.isFinite() }?.coerceIn(0.25f, 5.0f) ?: 1.0f
        val safeRef = referenceSpeed.takeIf { it.isFinite() }?.coerceIn(0.25f, 5.0f) ?: 1.0f
        return (safeBase.toDouble() * (safeRef.toDouble() / safeReq.toDouble()))
            .roundToInt()
            .toLong()
            .coerceIn(20L, MAX_SENTENCE_GAP_MS * 4L)
    }

    fun computePcmSilenceSampleCount(
        requestedSpeed: Float,
        playbackSpeed: Float,
        sampleRate: Int,
        channelCount: Int,
        basePauseMs: Long = DEFAULT_SENTENCE_GAP_MS,
        wallClockGapMsOverride: Long? = null,
    ): Int {
        if (sampleRate <= 0 || channelCount <= 0) return 0
        val wallClockGapMs = wallClockGapMsOverride?.coerceAtLeast(0L)
            ?: computeSpeedSyncedGapMs(requestedSpeed, basePauseMs)
        if (wallClockGapMs <= 0L) return 0
        val safePlayback = playbackSpeed.takeIf { it.isFinite() && it > 0f } ?: 1.0f
        val pcmGapMs = wallClockGapMs.toDouble() * safePlayback.toDouble()
        val frames = ((pcmGapMs * sampleRate.toDouble()) / 1000.0).roundToInt().coerceAtLeast(0)
        return frames * channelCount
    }

    /**
     * Trims baked-in leading/trailing silence from Edge TTS MP3->PCM audio, applies tiny anti-click
     * fade ramps, and appends a proportional inter-sentence pause synced to [requestedSpeed].
     */
    fun trimAndPadPcm(
        samples: ShortArray,
        sampleRate: Int,
        channelCount: Int,
        requestedSpeed: Float,
        playbackSpeed: Float,
        basePauseMs: Long = DEFAULT_SENTENCE_GAP_MS,
        silenceThreshold: Int = 35,
        wallClockGapMsOverride: Long? = null,
    ): ShortArray {
        val channels = channelCount.coerceAtLeast(1)
        val totalFrames = samples.size / channels
        if (totalFrames <= 0) return ShortArray(0)

        var firstActiveFrame = -1
        var lastActiveFrame = -1
        if (channels == 1) {
            for (i in 0 until totalFrames) {
                val v = samples[i].toInt()
                if (v > silenceThreshold || v < -silenceThreshold) {
                    if (firstActiveFrame == -1) firstActiveFrame = i
                    lastActiveFrame = i
                }
            }
        } else {
            for (frame in 0 until totalFrames) {
                val base = frame * channels
                var active = false
                for (ch in 0 until channels) {
                    val v = samples[base + ch].toInt()
                    if (v > silenceThreshold || v < -silenceThreshold) {
                        active = true
                        break
                    }
                }
                if (active) {
                    if (firstActiveFrame == -1) firstActiveFrame = frame
                    lastActiveFrame = frame
                }
            }
        }

        // Preserve quiet spoken utterances rather than collapsing them to empty audio.
        val resolvedFirstActive = if (firstActiveFrame == -1 || lastActiveFrame < firstActiveFrame) {
            0
        } else {
            firstActiveFrame
        }
        val resolvedLastActive = if (firstActiveFrame == -1 || lastActiveFrame < firstActiveFrame) {
            totalFrames - 1
        } else {
            lastActiveFrame
        }

        // Keep generous 26ms lead and 24ms tail margins so soft consonants (/s/, /f/, /h/) never clip.
        val leadFrames = ((26.0 * sampleRate) / 1000.0).roundToInt().coerceIn(64, 1536)
        val tailFrames = ((24.0 * sampleRate) / 1000.0).roundToInt().coerceIn(64, 1536)
        val startFrame = (resolvedFirstActive - leadFrames).coerceAtLeast(0)
        val endFrame = (resolvedLastActive + tailFrames).coerceAtMost(totalFrames - 1)
        val activeFrameCount = endFrame - startFrame + 1
        val activeSampleCount = activeFrameCount * channels

        val padSamples = computePcmSilenceSampleCount(
            requestedSpeed = requestedSpeed,
            playbackSpeed = playbackSpeed,
            sampleRate = sampleRate,
            channelCount = channels,
            basePauseMs = basePauseMs,
            wallClockGapMsOverride = wallClockGapMsOverride,
        )

        val out = ShortArray(activeSampleCount + padSamples)
        System.arraycopy(samples, startFrame * channels, out, 0, activeSampleCount)

        // Apply only a gentle 5ms anti-click ramp at the outer margin so phonemes stay at full level.
        val maxFadeFrames = ((5.0 * sampleRate) / 1000.0).roundToInt().coerceIn(1, 256)
        val actualLead = (resolvedFirstActive - startFrame).coerceAtMost(minOf(activeFrameCount, maxFadeFrames))
        if (actualLead > 1) {
            val invLead = 1.0f / actualLead.toFloat()
            if (channels == 1) {
                for (f in 0 until actualLead) {
                    val gain = (f + 1).toFloat() * invLead
                    out[f] = (out[f] * gain).roundToInt().toShort()
                }
            } else {
                for (f in 0 until actualLead) {
                    val gain = (f + 1).toFloat() * invLead
                    val base = f * channels
                    for (ch in 0 until channels) {
                        out[base + ch] = (out[base + ch] * gain).roundToInt().toShort()
                    }
                }
            }
        }

        val actualTail = (endFrame - resolvedLastActive).coerceAtMost(minOf(activeFrameCount, maxFadeFrames))
        if (actualTail > 1) {
            val invTail = 1.0f / actualTail.toFloat()
            if (channels == 1) {
                val tailStart = activeFrameCount - actualTail
                for (i in 0 until actualTail) {
                    val gain = (actualTail - 1 - i).toFloat() * invTail
                    val idx = tailStart + i
                    out[idx] = (out[idx] * gain).roundToInt().toShort()
                }
            } else {
                for (i in 0 until actualTail) {
                    val frameIdx = activeFrameCount - actualTail + i
                    val gain = (actualTail - 1 - i).toFloat() * invTail
                    val base = frameIdx * channels
                    for (ch in 0 until channels) {
                        out[base + ch] = (out[base + ch] * gain).roundToInt().toShort()
                    }
                }
            }
        }

        return out
    }

    fun buildSsml(
        text: String,
        voice: String,
        rate: String,
        pitch: String,
        volume: String = "+0%",
        locale: String = "en-US",
    ): String {
        val safeText = escapeXml(stripIncompatibleEdgeChars(text))
        val safeVoice = escapeXml(toCanonicalVoiceName(voice))
        val safeLocale = escapeXml(locale.ifBlank { "en-US" })
        return "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='$safeLocale'>" +
            "<voice name='$safeVoice'>" +
            "<prosody pitch='$pitch' rate='$rate' volume='$volume'>$safeText</prosody>" +
            "</voice>" +
            "</speak>"
    }

    fun buildSsmlVariant(
        text: String,
        voice: String,
        rate: String,
        pitch: String,
        volume: String = "+0%",
        locale: String = "en-US",
        mode: SsmlMode = SsmlMode.CANONICAL_PROSODY,
    ): String {
        if (mode == SsmlMode.CANONICAL_PROSODY) {
            return buildSsml(text, voice, rate, pitch, volume, locale)
        }
        val safeText = escapeXml(stripIncompatibleEdgeChars(text))
        val safeVoice = escapeXml(
            when (mode) {
                SsmlMode.CANONICAL_MINIMAL_PROSODY,
                SsmlMode.CANONICAL_NO_PROSODY -> toCanonicalVoiceName(voice)
                else -> voice.trim()
            }
        )
        val safeLocale = escapeXml(locale.ifBlank { inferLocaleFromVoice(voice) })
        if (mode == SsmlMode.SHORT_NO_PROSODY || mode == SsmlMode.CANONICAL_NO_PROSODY) {
            return "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='$safeLocale'>" +
                "<voice name='$safeVoice'>$safeText</voice>" +
                "</speak>"
        }
        val attrs = buildList {
            if (rate.isNotBlank() && rate != "+0%") add("rate='$rate'")
            if (pitch.isNotBlank() && pitch != "+0Hz") add("pitch='$pitch'")
        }
        val body = if (attrs.isEmpty()) {
            safeText
        } else {
            "<prosody ${attrs.joinToString(" ")}>$safeText</prosody>"
        }
        return "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='$safeLocale'>" +
            "<voice name='$safeVoice'>$body</voice>" +
            "</speak>"
    }

    fun buildSpeechConfigMessage(timestamp: String = formatJsUtcDate()): String {
        return "X-Timestamp:$timestamp\r\n" +
            "Content-Type:application/json; charset=utf-8\r\n" +
            "Path:speech.config\r\n\r\n" +
            "{\"context\":{\"synthesis\":{\"audio\":{\"metadataoptions\":{" +
            "\"sentenceBoundaryEnabled\":\"false\",\"wordBoundaryEnabled\":\"false\"}," +
            "\"outputFormat\":\"${EdgeTtsConstants.OUTPUT_FORMAT}\"}}}}\r\n"
    }

    fun buildSsmlMessage(
        requestId: String,
        ssml: String,
        timestamp: String = formatJsUtcDate(),
    ): String {
        return "X-RequestId:$requestId\r\n" +
            "Content-Type:application/ssml+xml\r\n" +
            "X-Timestamp:${timestamp}Z\r\n" +
            "Path:ssml\r\n\r\n" +
            ssml
    }

    private fun isAsciiWhitespace(b: Int): Boolean =
        b == ' '.code || b == '\t'.code || b == '\r'.code

    private fun hasPathAudioHeader(bytes: ByteArray, start: Int, end: Int): Boolean {
        val target = PATH_AUDIO_LOWER
        val targetLen = target.length
        var i = start
        while (i < end) {
            var lineEnd = i
            while (lineEnd < end && bytes[lineEnd] != '\n'.code.toByte()) {
                lineEnd++
            }
            var s = i
            var e = lineEnd
            while (s < e && isAsciiWhitespace(bytes[s].toInt() and 0xFF)) s++
            while (e > s && isAsciiWhitespace(bytes[e - 1].toInt() and 0xFF)) e--
            if (e - s == targetLen) {
                var matched = true
                for (k in 0 until targetLen) {
                    val c = bytes[s + k].toInt() and 0xFF
                    val lower = if (c in 'A'.code..'Z'.code) c or 0x20 else c
                    if (lower != target[k].code) {
                        matched = false
                        break
                    }
                }
                if (matched) return true
            }
            i = lineEnd + 1
        }
        return false
    }

    private fun hasPathAudioHeader(bytes: ByteString, start: Int, end: Int): Boolean {
        val target = PATH_AUDIO_LOWER
        val targetLen = target.length
        var i = start
        while (i < end) {
            var lineEnd = i
            while (lineEnd < end && bytes[lineEnd] != '\n'.code.toByte()) {
                lineEnd++
            }
            var s = i
            var e = lineEnd
            while (s < e && isAsciiWhitespace(bytes[s].toInt() and 0xFF)) s++
            while (e > s && isAsciiWhitespace(bytes[e - 1].toInt() and 0xFF)) e--
            if (e - s == targetLen) {
                var matched = true
                for (k in 0 until targetLen) {
                    val c = bytes[s + k].toInt() and 0xFF
                    val lower = if (c in 'A'.code..'Z'.code) c or 0x20 else c
                    if (lower != target[k].code) {
                        matched = false
                        break
                    }
                }
                if (matched) return true
            }
            i = lineEnd + 1
        }
        return false
    }

    /** Returns the payload byte offset of an audio binary frame without copying headers, or -1 if non-audio. */
    internal fun findAudioPayloadOffset(bytes: ByteString): Int {
        val size = bytes.size
        if (size < 2) return -1
        val headerLength = ((bytes[0].toInt() and 0xFF) shl 8) or (bytes[1].toInt() and 0xFF)
        val payloadStart = 2 + headerLength
        if (payloadStart >= size) return -1
        return if (hasPathAudioHeader(bytes, 2, payloadStart)) payloadStart else -1
    }

    /** Extracts raw MP3 bytes from a binary Edge WebSocket frame, or null if not an audio frame. */
    fun extractAudioFromBinaryFrame(bytes: ByteArray): ByteArray? {
        if (bytes.size < 2) return null
        val headerLength = ((bytes[0].toInt() and 0xFF) shl 8) or (bytes[1].toInt() and 0xFF)
        val payloadStart = 2 + headerLength
        if (payloadStart >= bytes.size) return null
        if (!hasPathAudioHeader(bytes, 2, payloadStart)) return null
        return bytes.copyOfRange(payloadStart, bytes.size)
    }

    /** Returns true when a text WebSocket frame signals the end of the synthesis turn. */
    fun isTurnEndMessage(text: String): Boolean {
        val headerEnd = text.indexOf("\r\n\r\n")
        val end = if (headerEnd >= 0) headerEnd else text.length
        val target = PATH_TURN_END
        val targetLen = target.length
        var i = 0
        while (i < end) {
            var lineEnd = text.indexOf('\n', i)
            if (lineEnd < 0 || lineEnd > end) lineEnd = end
            var s = i
            var e = lineEnd
            while (s < e && text[s].isWhitespace()) s++
            while (e > s && text[e - 1].isWhitespace()) e--
            if (e - s == targetLen && text.regionMatches(s, target, 0, targetLen, ignoreCase = true)) {
                return true
            }
            i = lineEnd + 1
        }
        return false
    }
}

/**
 * Fetches, caches, and provides curated offline fallback neural voices for Edge TTS.
 */
object EdgeTtsVoiceCatalog {
    private val voiceListType = object : TypeReference<List<EdgeTtsVoice>>() {}

    internal val sharedConnectionPool: ConnectionPool = ConnectionPool(8, 120, TimeUnit.SECONDS)

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(sharedConnectionPool)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    /** Curated offline fallback list shown instantly when no cache or network is available. */
    val fallbackVoices: List<EdgeTtsVoice> = listOf(
        EdgeTtsVoice("en-US-EmmaMultilingualNeural", "Microsoft Emma Multilingual Online (Natural) - English (United States)", "Female", "en-US", "English (United States)"),
        EdgeTtsVoice("en-US-AndrewMultilingualNeural", "Microsoft Andrew Multilingual Online (Natural) - English (United States)", "Male", "en-US", "English (United States)"),
        EdgeTtsVoice("en-US-AriaNeural", "Microsoft Aria Online (Natural) - English (United States)", "Female", "en-US", "English (United States)"),
        EdgeTtsVoice("en-US-AvaMultilingualNeural", "Microsoft Ava Multilingual Online (Natural) - English (United States)", "Female", "en-US", "English (United States)"),
        EdgeTtsVoice("en-US-BrianMultilingualNeural", "Microsoft Brian Multilingual Online (Natural) - English (United States)", "Male", "en-US", "English (United States)"),
        EdgeTtsVoice("en-US-GuyNeural", "Microsoft Guy Online (Natural) - English (United States)", "Male", "en-US", "English (United States)"),
        EdgeTtsVoice("en-US-JennyNeural", "Microsoft Jenny Online (Natural) - English (United States)", "Female", "en-US", "English (United States)"),
        EdgeTtsVoice("en-US-ChristopherNeural", "Microsoft Christopher Online (Natural) - English (United States)", "Male", "en-US", "English (United States)"),
        EdgeTtsVoice("en-US-EricNeural", "Microsoft Eric Online (Natural) - English (United States)", "Male", "en-US", "English (United States)"),
        EdgeTtsVoice("en-US-MichelleNeural", "Microsoft Michelle Online (Natural) - English (United States)", "Female", "en-US", "English (United States)"),
        EdgeTtsVoice("en-US-RogerNeural", "Microsoft Roger Online (Natural) - English (United States)", "Male", "en-US", "English (United States)"),
        EdgeTtsVoice("en-US-SteffanNeural", "Microsoft Steffan Online (Natural) - English (United States)", "Male", "en-US", "English (United States)"),
        EdgeTtsVoice("en-GB-HollieNeural", "Microsoft Hollie Online (Natural) - English (United Kingdom)", "Female", "en-GB", "English (United Kingdom)"),
        EdgeTtsVoice("en-GB-OliverNeural", "Microsoft Oliver Online (Natural) - English (United Kingdom)", "Male", "en-GB", "English (United Kingdom)"),
        EdgeTtsVoice("en-AU-NatashaNeural", "Microsoft Natasha Online (Natural) - English (Australia)", "Female", "en-AU", "English (Australia)"),
        EdgeTtsVoice("en-AU-WilliamMultilingualNeural", "Microsoft William Multilingual Online (Natural) - English (Australia)", "Male", "en-AU", "English (Australia)"),
        EdgeTtsVoice("en-CA-ClaraNeural", "Microsoft Clara Online (Natural) - English (Canada)", "Female", "en-CA", "English (Canada)"),
        EdgeTtsVoice("en-IN-NeerjaExpressiveNeural", "Microsoft Neerja Expressive Online (Natural) - English (India)", "Female", "en-IN", "English (India)"),
        EdgeTtsVoice("en-IN-PrabhatNeural", "Microsoft Prabhat Online (Natural) - English (India)", "Male", "en-IN", "English (India)"),
    )

    private val fallbackLookupMap: Map<String, EdgeTtsVoice> by lazy {
        fallbackVoices.associateBy { it.shortName.lowercase(Locale.US) }
    }

    @Volatile
    private var memoryVoices: List<EdgeTtsVoice>? = null

    @Volatile
    private var memoryVoiceLookupMap: Map<String, EdgeTtsVoice> = emptyMap()

    private fun storeMemoryVoices(voices: List<EdgeTtsVoice>) {
        memoryVoiceLookupMap = voices.associateBy { it.shortName.lowercase(Locale.US) }
        memoryVoices = voices
    }

    fun parseVoicesJson(json: String): List<EdgeTtsVoice> {
        if (json.isBlank()) return emptyList()
        return try {
            val parsed: List<EdgeTtsVoice> = DataStore.mapper.readValue(json, voiceListType)
            parsed.filter { it.shortName.isNotBlank() && it.locale.isNotBlank() }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /** Returns cached voices immediately (memory → DataStore → curated fallback). */
    fun getCachedVoices(): List<EdgeTtsVoice> {
        memoryVoices?.takeIf { it.isNotEmpty() }?.let { return it }
        val cachedJson = runCatching { BaseApplication.getKey<String>(EPUB_EDGE_VOICES_CACHE) }.getOrNull()
        if (!cachedJson.isNullOrBlank()) {
            val parsed = parseVoicesJson(cachedJson)
            if (parsed.isNotEmpty()) {
                storeMemoryVoices(parsed)
                return parsed
            }
        }
        return fallbackVoices
    }

    /** Fetches live Edge TTS voices, caching on success and falling back cleanly offline. */
    suspend fun fetchVoices(forceRefresh: Boolean = false): List<EdgeTtsVoice> =
        withContext(Dispatchers.IO) {
            if (!forceRefresh) {
                memoryVoices?.takeIf { it.isNotEmpty() }?.let { return@withContext it }
                val cachedJson =
                    runCatching { BaseApplication.getKey<String>(EPUB_EDGE_VOICES_CACHE) }.getOrNull()
                if (!cachedJson.isNullOrBlank()) {
                    val parsed = parseVoicesJson(cachedJson)
                    if (parsed.isNotEmpty()) {
                        storeMemoryVoices(parsed)
                        return@withContext parsed
                    }
                }
            }

            try {
                val request = Request.Builder()
                    .url(EdgeTtsConstants.VOICE_LIST_URL)
                    .header("User-Agent", EdgeTtsConstants.USER_AGENT)
                    .header("Accept", "*/*")
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .header("Sec-Fetch-Site", "none")
                    .header("Sec-Fetch-Mode", "cors")
                    .header("Sec-Fetch-Dest", "empty")
                    .header("Sec-CH-UA-Mobile", "?0")
                    .header(
                        "Sec-CH-UA",
                        "\" Not;A Brand\";v=\"99\", \"Microsoft Edge\";v=\"${EdgeTtsConstants.CHROMIUM_MAJOR_VERSION}\", " +
                            "\"Chromium\";v=\"${EdgeTtsConstants.CHROMIUM_MAJOR_VERSION}\""
                    )
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    response.header("Date")?.let { EdgeTtsDrm.adjustClockSkewFromRfcDate(it) }
                    if (response.isSuccessful) {
                        val body = response.body?.string().orEmpty()
                        val parsed = parseVoicesJson(body)
                        if (parsed.isNotEmpty()) {
                            storeMemoryVoices(parsed)
                            runCatching { BaseApplication.setKey(EPUB_EDGE_VOICES_CACHE, body) }
                            return@withContext parsed
                        }
                    }
                }
            } catch (_: Throwable) {
                // Fall back to cached or curated voices below
            }

            getCachedVoices()
        }

    @Volatile
    private var lastClockSkewSyncMs: Long = 0L

    /** Syncs Edge DRM clock skew via lightweight HTTP request to Edge TTS endpoint. */
    suspend fun syncClockSkew(): Boolean = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (now - lastClockSkewSyncMs < 4_000L) return@withContext false
        lastClockSkewSyncMs = now
        try {
            val request = Request.Builder()
                .url(EdgeTtsConstants.VOICE_LIST_URL)
                .header("User-Agent", EdgeTtsConstants.USER_AGENT)
                .header("Accept", "*/*")
                .build()
            httpClient.newCall(request).execute().use { response ->
                val dateHeader = response.header("Date")
                return@withContext EdgeTtsDrm.adjustClockSkewFromRfcDate(dateHeader)
            }
        } catch (_: Throwable) {
            false
        }
    }

    fun findVoice(shortName: String?): EdgeTtsVoice? {
        if (shortName.isNullOrBlank()) return null
        val key = shortName.lowercase(Locale.US)
        if (memoryVoices == null) {
            getCachedVoices()
        }
        return memoryVoiceLookupMap[key] ?: fallbackLookupMap[key]
    }

    /** Sorts voices with English (and preferred locale) first, then alphabetically by locale and name. */
    fun sortedVoices(voices: List<EdgeTtsVoice>, preferredLocale: String? = null): List<EdgeTtsVoice> {
        val pref = preferredLocale?.lowercase(Locale.US)
        return voices.sortedWith(
            compareBy<EdgeTtsVoice>(
                {
                    when {
                        pref != null && it.locale.lowercase(Locale.US) == pref -> 0
                        pref != null && it.locale.lowercase(Locale.US).startsWith(pref.substringBefore('-')) -> 1
                        it.locale.equals("en-US", ignoreCase = true) -> 2
                        it.locale.startsWith("en-", ignoreCase = true) -> 3
                        else -> 4
                    }
                },
                { it.localeName.ifBlank { it.locale } },
                { it.shortName },
            )
        )
    }
}

data class EdgeSynthAudio(
    val mp3Bytes: ByteArray,
    val appliedServerSpeed: Float,
    val appliedServerPitch: Float,
)

/**
 * OkHttp WebSocket client that synthesizes Edge TTS neural audio into MP3 bytes,
 * with clock-skew retry on HTTP 403, in-memory LRU caching, and background prefetch.
 */
class EdgeTtsSynthesizer {
    private data class CacheKey(
        val voice: String,
        val rate: String,
        val pitch: String,
        val text: String,
    )

    private val client: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 16
                maxRequestsPerHost = 8
            }
        )
        .connectionPool(EdgeTtsVoiceCatalog.sharedConnectionPool)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .pingInterval(15, TimeUnit.SECONDS)
        .build()

    private val sessionMuid: String by lazy { EdgeTtsDrm.generateMuid() }
    private val maxCacheEntries = 128
    private val maxCacheBytes = 8L * 1024L * 1024L
    private var cachedAudioBytes = 0L
    private val cacheLock = Any()
    private val audioCache = object : LinkedHashMap<CacheKey, EdgeSynthAudio>(maxCacheEntries + 2, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<CacheKey, EdgeSynthAudio>?): Boolean {
            val shouldEvict = size > maxCacheEntries || cachedAudioBytes > maxCacheBytes
            if (shouldEvict && eldest != null) {
                cachedAudioBytes = (cachedAudioBytes - eldest.value.mp3Bytes.size.toLong()).coerceAtLeast(0L)
            }
            return shouldEvict
        }
    }

    private fun getCachedEntry(key: CacheKey): EdgeSynthAudio? = synchronized(cacheLock) {
        audioCache[key]
    }

    private fun hasCachedEntry(key: CacheKey): Boolean = synchronized(cacheLock) {
        audioCache.containsKey(key)
    }

    private fun putCachedEntry(key: CacheKey, audio: EdgeSynthAudio) = synchronized(cacheLock) {
        audioCache.remove(key)?.let { old ->
            cachedAudioBytes = (cachedAudioBytes - old.mp3Bytes.size.toLong()).coerceAtLeast(0L)
        }
        cachedAudioBytes += audio.mp3Bytes.size.toLong()
        audioCache[key] = audio
        while (cachedAudioBytes > maxCacheBytes && audioCache.size > 1) {
            val it = audioCache.entries.iterator()
            if (!it.hasNext()) break
            val oldest = it.next()
            cachedAudioBytes = (cachedAudioBytes - oldest.value.mp3Bytes.size.toLong()).coerceAtLeast(0L)
            it.remove()
        }
    }

    private val maxIdleSockets = 3
    private val maxIdleSocketAgeMs = 45_000L
    private val maxTurnsPerSocket = 20
    private val idleSockets = ConcurrentLinkedQueue<PooledSocket>()
    private val idleSocketCount = AtomicInteger(0)
    private val released = AtomicBoolean(false)

    private val inFlight = ConcurrentHashMap<CacheKey, CompletableDeferred<ByteArray>>()
    private val inFlightRequested = ConcurrentHashMap<CacheKey, CompletableDeferred<EdgeSynthAudio>>()
    private val preferredModeByVoice = ConcurrentHashMap<String, EdgeTtsProtocol.SsmlMode>()
    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefetchSemaphore = Semaphore(4)

    fun clearCache() {
        synchronized(cacheLock) {
            audioCache.clear()
            cachedAudioBytes = 0L
        }
    }

    fun getCachedAudio(text: String, voice: String, speed: Float, pitch: Float): ByteArray? {
        return getCachedSynthAudio(text, voice, speed, pitch)?.mp3Bytes
    }

    fun getCachedSynthAudio(text: String, voice: String, speed: Float, pitch: Float): EdgeSynthAudio? {
        val cleaned = EdgeTtsProtocol.normalizeEdgeSpeechText(text)
        if (cleaned.isEmpty()) return null
        val key = CacheKey(
            voice = voice,
            rate = EdgeTtsProtocol.formatEdgeRate(speed),
            pitch = EdgeTtsProtocol.formatEdgePitch(pitch),
            text = cleaned,
        )
        return getCachedEntry(key)
    }

    fun prefetch(text: String, voice: String, speed: Float, pitch: Float) {
        val cleaned = EdgeTtsProtocol.normalizeEdgeSpeechText(text)
        if (cleaned.isEmpty() || cleaned.none { it.isLetterOrDigit() }) return
        val rate = EdgeTtsProtocol.formatEdgeRate(speed)
        val pitchStr = EdgeTtsProtocol.formatEdgePitch(pitch)
        val key = CacheKey(voice, rate, pitchStr, cleaned)
        if (hasCachedEntry(key) || inFlightRequested.containsKey(key)) return
        prefetchScope.launch {
            prefetchSemaphore.withPermit {
                try {
                    if (released.get() || hasCachedEntry(key) || inFlightRequested.containsKey(key)) return@withPermit
                    synthesizeWithMeta(cleaned, voice, speed, pitch) { !isActive || released.get() }
                } catch (_: Throwable) {
                    // Best-effort prefetch; errors are surfaced when playback actually requests this line
                }
            }
        }
    }

    fun prefetchLines(lines: List<String>, voice: String, speed: Float, pitch: Float) {
        for (line in lines) {
            prefetch(line, voice, speed, pitch)
        }
    }

    private fun buildVoiceFallbackChain(requestedVoice: String): List<String> {
        val candidates = linkedSetOf(requestedVoice.trim().ifBlank { EdgeTtsConstants.DEFAULT_VOICE })
        if (requestedVoice.contains("MultilingualNeural", ignoreCase = true)) {
            candidates.add(requestedVoice.replace("MultilingualNeural", "Neural", ignoreCase = true))
        }
        if (requestedVoice.contains("ExpressiveNeural", ignoreCase = true)) {
            candidates.add(requestedVoice.replace("ExpressiveNeural", "Neural", ignoreCase = true))
        }
        candidates.add("en-US-AriaNeural")
        candidates.add(EdgeTtsConstants.DEFAULT_VOICE)
        return candidates.toList()
    }

    private fun buildModeOrder(voice: String): List<EdgeTtsProtocol.SsmlMode> {
        val cached = preferredModeByVoice[voice]
        val defaultOrder = if (
            voice.contains("Multilingual", ignoreCase = true) ||
            voice.contains("Expressive", ignoreCase = true) ||
            voice.contains("Dragon", ignoreCase = true)
        ) {
            listOf(
                EdgeTtsProtocol.SsmlMode.CANONICAL_MINIMAL_PROSODY,
                EdgeTtsProtocol.SsmlMode.SHORT_MINIMAL_PROSODY,
                EdgeTtsProtocol.SsmlMode.CANONICAL_NO_PROSODY,
                EdgeTtsProtocol.SsmlMode.SHORT_NO_PROSODY,
                EdgeTtsProtocol.SsmlMode.CANONICAL_PROSODY,
            )
        } else {
            listOf(
                EdgeTtsProtocol.SsmlMode.CANONICAL_PROSODY,
                EdgeTtsProtocol.SsmlMode.CANONICAL_MINIMAL_PROSODY,
                EdgeTtsProtocol.SsmlMode.SHORT_MINIMAL_PROSODY,
                EdgeTtsProtocol.SsmlMode.CANONICAL_NO_PROSODY,
                EdgeTtsProtocol.SsmlMode.SHORT_NO_PROSODY,
            )
        }
        if (cached == null) return defaultOrder
        return buildList {
            add(cached)
            for (mode in defaultOrder) {
                if (mode != cached) add(mode)
            }
        }
    }

    private fun isOfflineNetworkFailure(t: Throwable): Boolean {
        return t is UnknownHostException ||
            t is ConnectException ||
            t is NoRouteToHostException
    }

    suspend fun synthesize(
        text: String,
        voice: String,
        speed: Float,
        pitch: Float,
        shouldAbort: () -> Boolean = { false },
    ): ByteArray = synthesizeWithMeta(text, voice, speed, pitch, shouldAbort).mp3Bytes

    /**
     * Synthesizes [text] into MP3 bytes plus server-applied rate/pitch metadata.
     * Automatically adapts SSML compatibility modes (e.g. for MultilingualNeural voices)
     * and recovers from clock-skew 403s. Cancels promptly if [shouldAbort] returns true.
     */
    suspend fun synthesizeWithMeta(
        text: String,
        voice: String,
        speed: Float,
        pitch: Float,
        shouldAbort: () -> Boolean = { false },
    ): EdgeSynthAudio = withContext(Dispatchers.IO) {
        val cleaned = EdgeTtsProtocol.normalizeEdgeSpeechText(text)
        if (cleaned.isEmpty() || cleaned.none { it.isLetterOrDigit() }) {
            return@withContext EdgeSynthAudio(ByteArray(0), 1.0f, 1.0f)
        }

        val reqRateKey = EdgeTtsProtocol.formatEdgeRate(speed)
        val reqPitchKey = EdgeTtsProtocol.formatEdgePitch(pitch)
        val requestedKey = CacheKey(voice, reqRateKey, reqPitchKey, cleaned)

        getCachedEntry(requestedKey)?.let { return@withContext it }

        // Deduplicate concurrent synthesis requests for the exact same (voice, rate, pitch, text)
        // so prefetch, pre-decode, and foreground playback never open redundant WebSockets.
        val newDeferred = CompletableDeferred<EdgeSynthAudio>()
        val existingDeferred = inFlightRequested.putIfAbsent(requestedKey, newDeferred)
        if (existingDeferred != null) {
            return@withContext awaitEdgeAudioDeferred(existingDeferred, shouldAbort)
        }

        try {
            var lastError: Throwable? = null
            val voiceChain = buildVoiceFallbackChain(voice)

            for (candidateVoice in voiceChain) {
                val modes = buildModeOrder(candidateVoice)
                for (mode in modes) {
                    if (shouldAbort()) throw CancellationException("Edge TTS aborted")
                    val serverSpeed = EdgeTtsProtocol.computeServerSynthSpeed(speed, mode)
                    val serverRateStr = EdgeTtsProtocol.formatEdgeRate(serverSpeed)
                    val noProsody = mode == EdgeTtsProtocol.SsmlMode.CANONICAL_NO_PROSODY ||
                        mode == EdgeTtsProtocol.SsmlMode.SHORT_NO_PROSODY
                    val serverPitchValue = if (noProsody) 1.0f else pitch
                    val serverPitchStr = EdgeTtsProtocol.formatEdgePitch(serverPitchValue)
                    val attemptKey = CacheKey("${candidateVoice}#${mode.name}", serverRateStr, serverPitchStr, cleaned)

                    for (retry in 0..1) {
                        if (shouldAbort()) throw CancellationException("Edge TTS aborted")
                        try {
                            val bytes = synthesizeOnce(
                                cacheKey = attemptKey,
                                voiceForSsml = candidateVoice,
                                rate = serverRateStr,
                                pitch = serverPitchStr,
                                text = cleaned,
                                mode = mode,
                                shouldAbort = shouldAbort,
                            )
                            val synthAudio = EdgeSynthAudio(
                                mp3Bytes = bytes,
                                appliedServerSpeed = serverSpeed,
                                appliedServerPitch = serverPitchValue,
                            )
                            preferredModeByVoice[candidateVoice] = mode
                            putCachedEntry(requestedKey, synthAudio)
                            newDeferred.complete(synthAudio)
                            return@withContext synthAudio
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Http403Exception) {
                            lastError = e
                            val adjusted = if (retry == 0) {
                                EdgeTtsDrm.adjustClockSkewFromRfcDate(e.serverDateHeader) ||
                                    EdgeTtsVoiceCatalog.syncClockSkew()
                            } else {
                                false
                            }
                            if (adjusted) continue
                            throw e
                        } catch (e: EdgeRejectedOrEmptyException) {
                            // Server closed/returned empty audio for this voice/SSML variant;
                            // immediately move to the next SSML mode or fallback voice without waiting.
                            lastError = e
                            break
                        } catch (e: Throwable) {
                            lastError = e
                            if (isOfflineNetworkFailure(e)) {
                                if (retry == 0 && !shouldAbort()) {
                                    delay(120)
                                    continue
                                }
                                throw e
                            }
                            if (retry == 0 && !shouldAbort()) {
                                delay(60)
                                continue
                            }
                            // Socket/protocol close during this SSML variant: try next mode / fallback voice
                            break
                        }
                    }
                }
            }
            val finalError = lastError ?: IOException("Edge TTS synthesis failed")
            throw finalError
        } catch (t: Throwable) {
            newDeferred.completeExceptionally(t)
            throw t
        } finally {
            inFlightRequested.remove(requestedKey, newDeferred)
        }
    }

    private suspend fun awaitEdgeAudioDeferred(
        deferred: CompletableDeferred<EdgeSynthAudio>,
        shouldAbort: () -> Boolean,
    ): EdgeSynthAudio = withTimeout(12_000L) {
        if (shouldAbort()) {
            throw CancellationException("Edge TTS aborted")
        }
        val result = CompletableDeferred<EdgeSynthAudio>()
        coroutineScope {
            val relay = launch {
                try {
                    result.complete(deferred.await())
                } catch (t: Throwable) {
                    result.completeExceptionally(t)
                }
            }
            val watcher = launch {
                while (isActive && !result.isCompleted) {
                    if (shouldAbort()) {
                        result.completeExceptionally(CancellationException("Edge TTS aborted"))
                        break
                    }
                    delay(40)
                }
            }
            try {
                result.await()
            } finally {
                watcher.cancel()
                relay.cancel()
            }
        }
    }

    private class Http403Exception(
        val serverDateHeader: String?,
        message: String,
    ) : IOException(message)

    private class EdgeRejectedOrEmptyException(
        message: String,
    ) : IOException(message)

    private class TurnState(
        val deferred: CompletableDeferred<ByteArray>,
        val voiceForSsml: String,
        val mode: EdgeTtsProtocol.SsmlMode,
        val ssml: String,
        val audioStream: ByteArrayOutputStream = ByteArrayOutputStream(32_768),
        val chunkScratch: ByteArray = ByteArray(4096),
        val completed: AtomicBoolean = AtomicBoolean(false),
        val sentSsml: AtomicBoolean = AtomicBoolean(false),
    )

    private class PooledSocket(
        val createdAtMs: Long,
        @Volatile var turnsUsed: Int = 0,
        @Volatile var closedOrFailed: Boolean = false,
        val activeTurn: AtomicReference<TurnState?> = AtomicReference(null),
        @Volatile var webSocket: WebSocket? = null,
    ) {
        fun isReusable(nowMs: Long, maxAgeMs: Long, maxTurns: Int): Boolean {
            return !closedOrFailed &&
                turnsUsed < maxTurns &&
                (nowMs - createdAtMs) < maxAgeMs &&
                webSocket != null &&
                activeTurn.get() == null
        }

        fun closeQuietly() {
            closedOrFailed = true
            runCatching { webSocket?.close(1000, null) }
        }

        fun cancelQuietly() {
            closedOrFailed = true
            runCatching { webSocket?.cancel() }
        }
    }

    private fun pollReusableSocket(): PooledSocket? {
        val now = System.currentTimeMillis()
        while (true) {
            val socket = idleSockets.poll() ?: return null
            idleSocketCount.decrementAndGet()
            if (!released.get() && socket.isReusable(now, maxIdleSocketAgeMs, maxTurnsPerSocket)) {
                return socket
            }
            socket.closeQuietly()
        }
    }

    private fun returnSocketToPool(pooled: PooledSocket) {
        if (released.get() ||
            !pooled.isReusable(System.currentTimeMillis(), maxIdleSocketAgeMs, maxTurnsPerSocket)
        ) {
            pooled.closeQuietly()
            return
        }
        if (idleSocketCount.incrementAndGet() <= maxIdleSockets) {
            idleSockets.offer(pooled)
        } else {
            idleSocketCount.decrementAndGet()
            pooled.closeQuietly()
        }
    }

    private fun createSocketListener(pooled: PooledSocket): WebSocketListener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            pooled.webSocket = webSocket
            val timestamp = EdgeTtsProtocol.formatJsUtcDate()
            if (!webSocket.send(EdgeTtsProtocol.buildSpeechConfigMessage(timestamp))) {
                pooled.closedOrFailed = true
                val turn = pooled.activeTurn.getAndSet(null)
                if (turn != null && turn.completed.compareAndSet(false, true)) {
                    turn.deferred.completeExceptionally(IOException("Failed to send Edge speech.config"))
                }
                webSocket.cancel()
                return
            }
            val turn = pooled.activeTurn.get()
            if (turn != null && turn.sentSsml.compareAndSet(false, true)) {
                val ssmlMsg = EdgeTtsProtocol.buildSsmlMessage(
                    requestId = EdgeTtsProtocol.newRequestId(),
                    ssml = turn.ssml,
                    timestamp = timestamp,
                )
                if (!webSocket.send(ssmlMsg)) {
                    pooled.closedOrFailed = true
                    pooled.activeTurn.compareAndSet(turn, null)
                    if (turn.completed.compareAndSet(false, true)) {
                        turn.deferred.completeExceptionally(IOException("Failed to send Edge SSML"))
                    }
                    webSocket.cancel()
                }
            }
        }

        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            val turn = pooled.activeTurn.get() ?: return
            if (turn.completed.get()) return
            val payloadStart = EdgeTtsProtocol.findAudioPayloadOffset(bytes)
            if (payloadStart < 0) return
            val payloadLen = bytes.size - payloadStart
            val buf = bytes.asByteBuffer()
            buf.position(payloadStart)
            // Okio's asByteBuffer() is read-only (hasArray() == false), so copy only the payload slice once.
            synchronized(turn.audioStream) {
                var remaining = payloadLen
                val scratch = turn.chunkScratch
                while (remaining > 0) {
                    val toRead = minOf(remaining, scratch.size)
                    buf.get(scratch, 0, toRead)
                    turn.audioStream.write(scratch, 0, toRead)
                    remaining -= toRead
                }
            }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            if (!EdgeTtsProtocol.isTurnEndMessage(text)) return
            val turn = pooled.activeTurn.get() ?: return
            if (!turn.completed.compareAndSet(false, true)) return
            val result = synchronized(turn.audioStream) { turn.audioStream.toByteArray() }
            pooled.activeTurn.compareAndSet(turn, null)
            pooled.turnsUsed++
            if (result.isEmpty()) {
                pooled.closeQuietly()
                turn.deferred.completeExceptionally(
                    EdgeRejectedOrEmptyException("Edge TTS returned empty audio for ${turn.voiceForSsml} (${turn.mode})")
                )
            } else {
                returnSocketToPool(pooled)
                turn.deferred.complete(result)
            }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            pooled.closedOrFailed = true
            webSocket.close(code, reason)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            pooled.closedOrFailed = true
            val turn = pooled.activeTurn.getAndSet(null) ?: return
            if (!turn.completed.compareAndSet(false, true)) return
            val result = synchronized(turn.audioStream) { turn.audioStream.toByteArray() }
            if (result.isNotEmpty() && code == 1000) {
                turn.deferred.complete(result)
            } else {
                turn.deferred.completeExceptionally(
                    EdgeRejectedOrEmptyException("Edge TTS connection closed ($code): $reason")
                )
            }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            pooled.closedOrFailed = true
            val turn = pooled.activeTurn.getAndSet(null) ?: return
            if (!turn.completed.compareAndSet(false, true)) return
            if (response?.code == 403) {
                turn.deferred.completeExceptionally(
                    Http403Exception(
                        serverDateHeader = response.header("Date"),
                        message = "Edge TTS rejected handshake (HTTP 403)",
                    )
                )
            } else {
                turn.deferred.completeExceptionally(t)
            }
        }
    }

    private suspend fun executeTurnOnFreshSocket(
        voiceForSsml: String,
        mode: EdgeTtsProtocol.SsmlMode,
        ssml: String,
        shouldAbort: () -> Boolean,
    ): ByteArray {
        val turnDeferred = CompletableDeferred<ByteArray>()
        val turn = TurnState(
            deferred = turnDeferred,
            voiceForSsml = voiceForSsml,
            mode = mode,
            ssml = ssml,
        )
        val pooled = PooledSocket(createdAtMs = System.currentTimeMillis())
        pooled.activeTurn.set(turn)

        val connectId = EdgeTtsProtocol.newRequestId()
        val gec = EdgeTtsDrm.generateSecMsGecV2()
        val url = "${EdgeTtsConstants.WSS_URL}" +
            "&ConnectionId=$connectId" +
            "&Sec-MS-GEC=$gec" +
            "&Sec-MS-GEC-Version=${EdgeTtsConstants.SEC_MS_GEC_VERSION}"

        val request = Request.Builder()
            .url(url)
            .header("Pragma", "no-cache")
            .header("Cache-Control", "no-cache")
            .header("Origin", EdgeTtsConstants.ORIGIN)
            .header("Sec-WebSocket-Version", "13")
            .header("User-Agent", EdgeTtsConstants.USER_AGENT)
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Cookie", "muid=$sessionMuid;")
            .build()

        val wsRef = AtomicReference<WebSocket?>()
        return try {
            val ws = client.newWebSocket(request, createSocketListener(pooled))
            pooled.webSocket = ws
            wsRef.set(ws)
            awaitDeferred(turnDeferred, shouldAbort, wsRef, pooled)
        } finally {
            if (!turnDeferred.isCompleted) {
                pooled.activeTurn.compareAndSet(turn, null)
                pooled.cancelQuietly()
            }
        }
    }

    private suspend fun executeTurnOnPooledSocket(
        pooled: PooledSocket,
        voiceForSsml: String,
        mode: EdgeTtsProtocol.SsmlMode,
        ssml: String,
        shouldAbort: () -> Boolean,
    ): ByteArray {
        val ws = pooled.webSocket ?: throw IOException("Pooled Edge WebSocket missing")
        val turnDeferred = CompletableDeferred<ByteArray>()
        val turn = TurnState(
            deferred = turnDeferred,
            voiceForSsml = voiceForSsml,
            mode = mode,
            ssml = ssml,
        )
        turn.sentSsml.set(true)
        pooled.activeTurn.set(turn)
        val wsRef = AtomicReference<WebSocket?>(ws)

        val timestamp = EdgeTtsProtocol.formatJsUtcDate()
        val ssmlMsg = EdgeTtsProtocol.buildSsmlMessage(
            requestId = EdgeTtsProtocol.newRequestId(),
            ssml = ssml,
            timestamp = timestamp,
        )
        if (!ws.send(ssmlMsg)) {
            pooled.activeTurn.compareAndSet(turn, null)
            pooled.cancelQuietly()
            throw IOException("Pooled Edge WebSocket send failed")
        }

        return try {
            awaitDeferred(turnDeferred, shouldAbort, wsRef, pooled)
        } finally {
            if (!turnDeferred.isCompleted) {
                pooled.activeTurn.compareAndSet(turn, null)
                pooled.cancelQuietly()
            }
        }
    }

    private suspend fun synthesizeOnce(
        cacheKey: CacheKey,
        voiceForSsml: String,
        rate: String,
        pitch: String,
        text: String,
        mode: EdgeTtsProtocol.SsmlMode,
        shouldAbort: () -> Boolean,
    ): ByteArray {
        val outerDeferred = CompletableDeferred<ByteArray>()
        val existing = inFlight.putIfAbsent(cacheKey, outerDeferred)
        if (existing != null) {
            return awaitDeferred(existing, shouldAbort)
        }

        val locale = EdgeTtsVoiceCatalog.findVoice(voiceForSsml)?.locale
            ?: EdgeTtsProtocol.inferLocaleFromVoice(voiceForSsml)
        val ssml = EdgeTtsProtocol.buildSsmlVariant(
            text = text,
            voice = voiceForSsml,
            rate = rate,
            pitch = pitch,
            volume = "+0%",
            locale = locale,
            mode = mode,
        )

        return try {
            val pooled = pollReusableSocket()
            val bytes = if (pooled != null) {
                try {
                    executeTurnOnPooledSocket(pooled, voiceForSsml, mode, ssml, shouldAbort)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Http403Exception) {
                    throw e
                } catch (_: Throwable) {
                    if (shouldAbort()) throw CancellationException("Edge TTS aborted")
                    executeTurnOnFreshSocket(voiceForSsml, mode, ssml, shouldAbort)
                }
            } else {
                executeTurnOnFreshSocket(voiceForSsml, mode, ssml, shouldAbort)
            }
            outerDeferred.complete(bytes)
            bytes
        } catch (t: Throwable) {
            outerDeferred.completeExceptionally(t)
            throw t
        } finally {
            inFlight.remove(cacheKey, outerDeferred)
        }
    }

    private suspend fun awaitDeferred(
        deferred: CompletableDeferred<ByteArray>,
        shouldAbort: () -> Boolean,
        wsRef: AtomicReference<WebSocket?>? = null,
        pooled: PooledSocket? = null,
    ): ByteArray = withTimeout(12_000L) {
        if (shouldAbort()) {
            pooled?.closedOrFailed = true
            wsRef?.get()?.cancel()
            deferred.cancel(CancellationException("Edge TTS aborted"))
            throw CancellationException("Edge TTS aborted")
        }
        coroutineScope {
            val watcher = launch {
                while (isActive && !deferred.isCompleted) {
                    if (shouldAbort()) {
                        pooled?.closedOrFailed = true
                        wsRef?.get()?.cancel()
                        deferred.cancel(CancellationException("Edge TTS aborted"))
                        break
                    }
                    delay(50)
                }
            }
            try {
                deferred.await()
            } finally {
                watcher.cancel()
            }
        }
    }

    fun release() {
        released.set(true)
        prefetchScope.cancel()
        clearCache()
        while (true) {
            val socket = idleSockets.poll() ?: break
            idleSocketCount.decrementAndGet()
            socket.cancelQuietly()
        }
        inFlightRequested.values.forEach { it.cancel() }
        inFlightRequested.clear()
        inFlight.values.forEach { it.cancel() }
        inFlight.clear()
    }
}
