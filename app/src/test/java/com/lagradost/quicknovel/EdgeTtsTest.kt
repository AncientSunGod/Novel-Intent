package com.lagradost.quicknovel

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class EdgeTtsTest {
    @Test
    fun generateSecMsGecV2_matchesReferenceVectors() {
        assertEquals(
            "2CD23A2CA0B2595A-F3C846C370E05F9CC83ACC5F995C5F5D87A4D0F14CE8936A0F902E64099E38A2",
            EdgeTtsDrm.generateSecMsGecV2(1700000000.0),
        )
        assertEquals(
            "EC5617674015E4FB-2DA558EB184B3A5CEEF8EE6C02A651C9F5555F1A3BDB4B62B9EAFE9BD4908935",
            EdgeTtsDrm.generateSecMsGecV2(1766680000.0),
        )
    }

    @Test
    fun generateMuid_is32UpperHex() {
        val muid = EdgeTtsDrm.generateMuid()
        assertEquals(32, muid.length)
        assertTrue(muid.matches(Regex("[0-9A-F]{32}")))
    }

    @Test
    fun formatEdgeRateAndPitch() {
        assertEquals("+0%", EdgeTtsProtocol.formatEdgeRate(1.0f))
        assertEquals("+25%", EdgeTtsProtocol.formatEdgeRate(1.25f))
        assertEquals("-25%", EdgeTtsProtocol.formatEdgeRate(0.75f))
        assertEquals("+0%", EdgeTtsProtocol.formatEdgeRate(Float.NaN))
        assertEquals("+0Hz", EdgeTtsProtocol.formatEdgePitch(1.0f))
        assertEquals("+25Hz", EdgeTtsProtocol.formatEdgePitch(1.5f))
        assertEquals("-25Hz", EdgeTtsProtocol.formatEdgePitch(0.5f))
    }

    @Test
    fun textSanitizationAndXmlEscaping() {
        assertEquals("a b c\td\ne", EdgeTtsProtocol.stripIncompatibleEdgeChars("a\u0007b\u000bc\td\ne"))
        assertEquals(
            "&lt;tag attr=&quot;a&apos;b&quot;&gt;&amp;",
            EdgeTtsProtocol.escapeXml("<tag attr=\"a'b\">&"),
        )
    }

    @Test
    fun toCanonicalVoiceName_formatsShortAndScriptNames() {
        assertEquals(
            "Microsoft Server Speech Text to Speech Voice (en-US, EmmaMultilingualNeural)",
            EdgeTtsProtocol.toCanonicalVoiceName("en-US-EmmaMultilingualNeural"),
        )
        assertEquals(
            "Microsoft Server Speech Text to Speech Voice (iu-Latn-CA, TaqqiqNeural)",
            EdgeTtsProtocol.toCanonicalVoiceName("iu-Latn-CA-TaqqiqNeural"),
        )
    }

    @Test
    fun buildSsml_containsCanonicalVoiceProsodyAndEscapedText() {
        val ssml = EdgeTtsProtocol.buildSsml(
            text = "Hello & <world>",
            voice = "en-US-AriaNeural",
            rate = "+10%",
            pitch = "-5Hz",
            locale = "en-US",
        )
        assertTrue(ssml.contains("xml:lang='en-US'"))
        assertTrue(ssml.contains("name='Microsoft Server Speech Text to Speech Voice (en-US, AriaNeural)'"))
        assertTrue(ssml.contains("pitch='-5Hz' rate='+10%' volume='+0%'"))
        assertTrue(ssml.contains("Hello &amp; &lt;world&gt;"))
    }

    @Test
    fun extractAudioFromBinaryFrame_parsesAudioAndIgnoresOtherPaths() {
        val headers = "X-RequestId:abc\r\nContent-Type:audio/mpeg\r\nPath:audio\r\n"
            .toByteArray(StandardCharsets.UTF_8)
        val mp3 = byteArrayOf(0xFF.toByte(), 0xF3.toByte(), 0x44, 0x00)
        val frame = ByteArray(2 + headers.size + mp3.size)
        frame[0] = ((headers.size ushr 8) and 0xFF).toByte()
        frame[1] = (headers.size and 0xFF).toByte()
        System.arraycopy(headers, 0, frame, 2, headers.size)
        System.arraycopy(mp3, 0, frame, 2 + headers.size, mp3.size)

        assertArrayEquals(mp3, EdgeTtsProtocol.extractAudioFromBinaryFrame(frame))

        val nonAudioHeaders = "Path:audio.metadata\r\n".toByteArray(StandardCharsets.UTF_8)
        val nonAudioFrame = ByteArray(2 + nonAudioHeaders.size + 2)
        nonAudioFrame[0] = ((nonAudioHeaders.size ushr 8) and 0xFF).toByte()
        nonAudioFrame[1] = (nonAudioHeaders.size and 0xFF).toByte()
        System.arraycopy(nonAudioHeaders, 0, nonAudioFrame, 2, nonAudioHeaders.size)
        assertNull(EdgeTtsProtocol.extractAudioFromBinaryFrame(nonAudioFrame))
    }

    @Test
    fun isTurnEndMessage_detectsTurnEndOnly() {
        assertTrue(EdgeTtsProtocol.isTurnEndMessage("X-RequestId:123\r\nPath:turn.end\r\n\r\n{}"))
        assertFalse(EdgeTtsProtocol.isTurnEndMessage("X-RequestId:123\r\nPath:turn.start\r\n\r\n{}"))
    }

    @Test
    fun parseVoicesJson_andFallbackVoices() {
        val json = """
            [
              {
                "ShortName": "en-US-EmmaMultilingualNeural",
                "FriendlyName": "Microsoft Emma Multilingual Online (Natural) - English (United States)",
                "Gender": "Female",
                "Locale": "en-US",
                "LocaleName": "English (United States)",
                "Status": "GA"
              }
            ]
        """.trimIndent()
        val parsed = EdgeTtsVoiceCatalog.parseVoicesJson(json)
        assertEquals(1, parsed.size)
        assertEquals("en-US-EmmaMultilingualNeural", parsed[0].shortName)
        assertEquals("Female", parsed[0].gender)
        assertEquals("en-US", parsed[0].locale)
        assertTrue(EdgeTtsVoiceCatalog.fallbackVoices.size >= 15)
        assertNotNull(EdgeTtsVoiceCatalog.findVoice(EdgeTtsConstants.DEFAULT_VOICE))
    }

    @Test
    fun parseRfcDateToUnixSeconds_parsesValidHttpDate() {
        val unix = EdgeTtsDrm.parseRfcDateToUnixSeconds("Tue, 14 Nov 2023 22:13:20 GMT")
        assertNotNull(unix)
        assertEquals(1700000000.0, unix!!, 1.0)
        assertNull(EdgeTtsDrm.parseRfcDateToUnixSeconds("not-a-date"))
    }

    @Test
    fun buildSsmlVariant_handlesMultilingualMinimalAndPlainModes() {
        val minimalDefault = EdgeTtsProtocol.buildSsmlVariant(
            text = "Hello there",
            voice = "en-US-AndrewMultilingualNeural",
            rate = "+0%",
            pitch = "+0Hz",
            locale = "en-US",
            mode = EdgeTtsProtocol.SsmlMode.SHORT_MINIMAL_PROSODY,
        )
        assertTrue(minimalDefault.contains("name='en-US-AndrewMultilingualNeural'"))
        assertFalse(minimalDefault.contains("<prosody"))

        val minimalWithRate = EdgeTtsProtocol.buildSsmlVariant(
            text = "Hello there",
            voice = "en-US-AndrewMultilingualNeural",
            rate = "+15%",
            pitch = "+0Hz",
            locale = "en-US",
            mode = EdgeTtsProtocol.SsmlMode.SHORT_MINIMAL_PROSODY,
        )
        assertTrue(minimalWithRate.contains("<prosody rate='+15%'>Hello there</prosody>"))
        assertFalse(minimalWithRate.contains("pitch="))
        assertFalse(minimalWithRate.contains("volume="))

        val plain = EdgeTtsProtocol.buildSsmlVariant(
            text = "Plain <line>",
            voice = "en-US-AndrewMultilingualNeural",
            rate = "+20%",
            pitch = "+10Hz",
            locale = "en-US",
            mode = EdgeTtsProtocol.SsmlMode.SHORT_NO_PROSODY,
        )
        assertTrue(plain.contains("<voice name='en-US-AndrewMultilingualNeural'>Plain &lt;line&gt;</voice>"))
        assertFalse(plain.contains("<prosody"))
    }

    @Test
    fun inferLocaleAndNormalizeEdgeSpeechText() {
        assertEquals("en-GB", EdgeTtsProtocol.inferLocaleFromVoice("en-GB-HollieNeural"))
        assertEquals("fr-FR", EdgeTtsProtocol.inferLocaleFromVoice("fr-FR-HenriNeural"))
        assertEquals("en-US", EdgeTtsProtocol.inferLocaleFromVoice("unknown"))
        assertEquals("Outer God .", EdgeTtsProtocol.normalizeEdgeSpeechText("Outer God ■■■■■."))
        assertEquals("System alert", EdgeTtsProtocol.normalizeEdgeSpeechText("Sy\u200Bst\uFEFFem\u00AD alert"))
        assertEquals("foo bar", EdgeTtsProtocol.normalizeEdgeSpeechText("foo■■■bar"))
    }

    @Test
    fun buildSsmlVariant_canonicalMinimalAndNoProsodyForMultilingual() {
        val canonicalMinimal = EdgeTtsProtocol.buildSsmlVariant(
            text = "Hello world",
            voice = "en-US-AndrewMultilingualNeural",
            rate = "+50%",
            pitch = "+0Hz",
            locale = "en-US",
            mode = EdgeTtsProtocol.SsmlMode.CANONICAL_MINIMAL_PROSODY,
        )
        assertTrue(canonicalMinimal.contains("Microsoft Server Speech Text to Speech Voice (en-US, AndrewMultilingualNeural)"))
        assertTrue(canonicalMinimal.contains("<prosody rate='+50%'>Hello world</prosody>"))
        assertFalse(canonicalMinimal.contains("volume="))

        val canonicalPlain = EdgeTtsProtocol.buildSsmlVariant(
            text = "Hello world",
            voice = "en-US-AndrewMultilingualNeural",
            rate = "+50%",
            pitch = "+10Hz",
            locale = "en-US",
            mode = EdgeTtsProtocol.SsmlMode.CANONICAL_NO_PROSODY,
        )
        assertTrue(canonicalPlain.contains("<voice name='Microsoft Server Speech Text to Speech Voice (en-US, AndrewMultilingualNeural)'>Hello world</voice>"))
        assertFalse(canonicalPlain.contains("<prosody"))
    }

    @Test
    fun speedScaling_capsServerRateAndSyncsInterSentenceGap() {
        // Server SSML caps at 2.0x (+100%) so residual playback speed supplies 1.25x -> 2.5x total
        val serverAt25 = EdgeTtsProtocol.computeServerSynthSpeed(2.5f, EdgeTtsProtocol.SsmlMode.CANONICAL_MINIMAL_PROSODY)
        assertEquals(2.0f, serverAt25, 0.001f)
        assertEquals(1.25f, EdgeTtsProtocol.computeResidualPlaybackFactor(2.5f, serverAt25), 0.001f)

        // When a voice falls back to NO_PROSODY (1.0x), AudioTrack supplies the full 2.5x / 3.0x speed
        val serverNoProsody = EdgeTtsProtocol.computeServerSynthSpeed(3.0f, EdgeTtsProtocol.SsmlMode.CANONICAL_NO_PROSODY)
        assertEquals(1.0f, serverNoProsody, 0.001f)
        assertEquals(3.0f, EdgeTtsProtocol.computeResidualPlaybackFactor(3.0f, serverNoProsody), 0.001f)

        // Wall-clock gap scales proportionally with speed (no 1x fixed stall between sentences)
        val gap1x = EdgeTtsProtocol.computeSpeedSyncedGapMs(1.0f, basePauseMs = 120L)
        val gap25x = EdgeTtsProtocol.computeSpeedSyncedGapMs(2.5f, basePauseMs = 120L)
        val gap3x = EdgeTtsProtocol.computeSpeedSyncedGapMs(3.0f, basePauseMs = 120L)
        assertEquals(120L, gap1x)
        assertEquals(48L, gap25x)
        assertEquals(40L, gap3x)

        // Custom user sentence gaps (0ms continuous, 250ms default, up to 1000ms) scale cleanly with speed
        assertEquals(0L, EdgeTtsProtocol.computeSpeedSyncedGapMs(1.0f, basePauseMs = 0L))
        assertEquals(0L, EdgeTtsProtocol.computeSpeedSyncedGapMs(2.5f, basePauseMs = 0L))
        assertEquals(250L, EdgeTtsProtocol.computeSpeedSyncedGapMs(1.0f))
        assertEquals(100L, EdgeTtsProtocol.computeSpeedSyncedGapMs(2.5f))
        assertEquals(800L, EdgeTtsProtocol.computeSpeedSyncedGapMs(1.0f, basePauseMs = 800L))
        assertEquals(320L, EdgeTtsProtocol.computeSpeedSyncedGapMs(2.5f, basePauseMs = 800L))

        // PCM silence sample count multiplies by playbackSpeed so wall-clock duration matches gap25x
        val pcmSamples = EdgeTtsProtocol.computePcmSilenceSampleCount(
            requestedSpeed = 2.5f,
            playbackSpeed = 1.25f,
            sampleRate = 24000,
            channelCount = 1,
            basePauseMs = 120L,
        )
        // 48ms * 1.25 = 60ms -> 0.06 * 24000 = 1440 samples
        assertEquals(1440, pcmSamples)
    }

    @Test
    fun trimAndPadPcm_stripsEdgeSilenceAndAppendsSpeedSyncedTail() {
        val sampleRate = 24000
        val leadingSilence = ShortArray(3600) // 150ms baked-in leading silence
        val speech = ShortArray(2400) { 4000 } // 100ms speech
        val trailingSilence = ShortArray(9600) // 400ms baked-in trailing silence
        val raw = leadingSilence + speech + trailingSilence

        val out1x = EdgeTtsProtocol.trimAndPadPcm(
            samples = raw,
            sampleRate = sampleRate,
            channelCount = 1,
            requestedSpeed = 1.0f,
            playbackSpeed = 1.0f,
            basePauseMs = 120L,
        )
        val out25x = EdgeTtsProtocol.trimAndPadPcm(
            samples = raw,
            sampleRate = sampleRate,
            channelCount = 1,
            requestedSpeed = 2.5f,
            playbackSpeed = 1.25f,
            basePauseMs = 120L,
        )

        // 400ms trailing + 150ms leading silence should be stripped down to ~26ms lead + ~24ms tail margins
        // so soft consonants stay unclipped while speed-synced wall-clock duration remains shorter at 2.5x.
        val wallMs1x = (out1x.size.toDouble() / sampleRate.toDouble()) * 1000.0
        val wallMs25x = (out25x.size.toDouble() / sampleRate.toDouble()) * 1000.0 / 1.25
        assertTrue(wallMs1x in 255.0..285.0)
        assertTrue(wallMs25x in 155.0..185.0)
        assertTrue(out1x.takeLast(1200).all { it == 0.toShort() })
        assertTrue(out25x.takeLast(1000).all { it == 0.toShort() })
    }

    @Test
    fun ttsParseText_neverSticksPreviousSentenceFragmentAcrossLinesOrPunctuation() {
        val ellipsisText = "Wait… Next sentence."
        val ellipsisLines = TTSHelper.ttsParseText(ellipsisText, 0)
        assertEquals(2, ellipsisLines.size)
        assertEquals("Wait…", ellipsisText.substring(ellipsisLines[0].startChar, ellipsisLines[0].endChar))
        assertEquals("Next sentence.", ellipsisText.substring(ellipsisLines[1].startChar, ellipsisLines[1].endChar))

        val missingSpaceText = "He smiled.Then left."
        val missingSpaceLines = TTSHelper.ttsParseText(missingSpaceText, 0)
        assertEquals(2, missingSpaceLines.size)
        assertEquals("He smiled.", missingSpaceText.substring(missingSpaceLines[0].startChar, missingSpaceLines[0].endChar))
        assertEquals("Then left.", missingSpaceText.substring(missingSpaceLines[1].startChar, missingSpaceLines[1].endChar))

        val nbspText = "Hello.\u00A0\"Wait?!\"\u00A0Next"
        val nbspLines = TTSHelper.ttsParseText(nbspText, 0)
        assertEquals(3, nbspLines.size)
        assertEquals('H', nbspText[nbspLines[0].startChar])
        assertEquals('W', nbspText[nbspLines[1].startChar])
        assertEquals('N', nbspText[nbspLines[2].startChar])

        val numberText = "Pi is 3.14 today. Next."
        val numberLines = TTSHelper.ttsParseText(numberText, 0)
        assertEquals(2, numberLines.size)
        assertEquals("Pi is 3.14 today.", numberText.substring(numberLines[0].startChar, numberLines[0].endChar))
        assertEquals("Next.", numberText.substring(numberLines[1].startChar, numberLines[1].endChar))
    }

    @Test
    fun computeConfiguredEdgeGapMs_respectsEnabledFixedAndCalibratedAutoScale() {
        // Off toggle disables inter-sentence padding completely without altering saved ms
        assertEquals(
            0L,
            EdgeTtsProtocol.computeConfiguredEdgeGapMs(
                basePauseMs = 450L,
                gapEnabled = false,
                requestedSpeed = 2.0f,
                autoScaleWithSpeed = true,
                referenceSpeed = 2.0f,
            ),
        )

        // Fixed mode keeps exact configured ms regardless of playback speed
        assertEquals(
            450L,
            EdgeTtsProtocol.computeConfiguredEdgeGapMs(
                basePauseMs = 450L,
                gapEnabled = true,
                requestedSpeed = 1.0f,
                autoScaleWithSpeed = false,
                referenceSpeed = 2.0f,
            ),
        )
        assertEquals(
            450L,
            EdgeTtsProtocol.computeConfiguredEdgeGapMs(
                basePauseMs = 450L,
                gapEnabled = true,
                requestedSpeed = 3.0f,
                autoScaleWithSpeed = false,
                referenceSpeed = 1.0f,
            ),
        )

        // Calibrated mode preserves basePauseMs at referenceSpeed and scales proportionally at other speeds
        assertEquals(
            400L,
            EdgeTtsProtocol.computeConfiguredEdgeGapMs(
                basePauseMs = 400L,
                gapEnabled = true,
                requestedSpeed = 2.0f,
                autoScaleWithSpeed = true,
                referenceSpeed = 2.0f,
            ),
        )
        assertEquals(
            200L,
            EdgeTtsProtocol.computeConfiguredEdgeGapMs(
                basePauseMs = 400L,
                gapEnabled = true,
                requestedSpeed = 4.0f,
                autoScaleWithSpeed = true,
                referenceSpeed = 2.0f,
            ),
        )
        assertEquals(
            800L,
            EdgeTtsProtocol.computeConfiguredEdgeGapMs(
                basePauseMs = 400L,
                gapEnabled = true,
                requestedSpeed = 1.0f,
                autoScaleWithSpeed = true,
                referenceSpeed = 2.0f,
            ),
        )
    }
}
