package com.lagradost.quicknovel

import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderProgressTest {
    @Test
    fun progressUsesCharacterPositionWithinEachChapter() {
        assertEquals(0, calculateReaderProgress(0, 4, 0, 100))
        assertEquals(63, calculateReaderProgress(0, 4, 25, 100))
        assertEquals(250, calculateReaderProgress(1, 4, 0, 100))
        assertEquals(313, calculateReaderProgress(1, 4, 25, 100))
    }

    @Test
    fun progressIsContinuousAcrossChapterBoundaries() {
        val endOfFirstChapter = calculateReaderProgress(0, 2, 100, 100)
        val startOfSecondChapter = calculateReaderProgress(1, 2, 0, 100)
        assertEquals(500, endOfFirstChapter)
        assertEquals(endOfFirstChapter, startOfSecondChapter)
    }

    @Test
    fun progressClampsInvalidPositionsAndChapterIndexes() {
        assertEquals(0, calculateReaderProgress(-4, 5, -20, 100))
        assertEquals(1000, calculateReaderProgress(9, 5, 200, 100))
        assertEquals(0, calculateReaderProgress(0, 0, 50, 100))
        assertEquals(250, calculateReaderProgress(1, 4, 50, 0))
    }

    @Test
    fun effectiveProgressReachesBookEndWhenFinalChapterCannotScrollDown() {
        assertEquals(
            1000,
            resolveEffectiveReaderProgress(
                topChapterIndex = 2,
                topCharacterPosition = 400,
                topChapterLength = 1000,
                bottomChapterIndex = 2,
                bottomChapterLength = 1000,
                chapterCount = 3,
                canScrollDown = false,
                hasLaterRenderedChapter = false,
            ),
        )
    }

    @Test
    fun effectiveProgressAdvancesToCurrentChapterEndBeforeNextChapterAppends() {
        assertEquals(
            250,
            resolveEffectiveReaderProgress(
                topChapterIndex = 0,
                topCharacterPosition = 200,
                topChapterLength = 1000,
                bottomChapterIndex = 0,
                bottomChapterLength = 1000,
                chapterCount = 4,
                canScrollDown = false,
                hasLaterRenderedChapter = false,
            ),
        )
    }

    @Test
    fun effectiveProgressUsesTopPositionWhenScrollableOrNextChapterAlreadyRendered() {
        assertEquals(
            700,
            resolveEffectiveReaderProgress(
                topChapterIndex = 2,
                topCharacterPosition = 100,
                topChapterLength = 1000,
                bottomChapterIndex = 2,
                bottomChapterLength = 1000,
                chapterCount = 3,
                canScrollDown = true,
                hasLaterRenderedChapter = false,
            ),
        )
        assertEquals(
            300,
            resolveEffectiveReaderProgress(
                topChapterIndex = 1,
                topCharacterPosition = 200,
                topChapterLength = 1000,
                bottomChapterIndex = 2,
                bottomChapterLength = 1000,
                chapterCount = 4,
                canScrollDown = false,
                hasLaterRenderedChapter = true,
            ),
        )
    }

    @Test
    fun neoQnChapterProgressTracksCurrentChapterSmoothlyAndNeverResetsOnMissingFrame() {
        val items = listOf(0, 0, 1, 1, 1, 1, 1, 1, 2, 2)
        // Chapter 1 spans indices 2..7 (6 items)
        assertEquals(
            0f,
            calculateNeoQnChapterProgress(
                itemIndices = items,
                currentChapterIndex = 1,
                firstVisiblePosition = 2,
                lastVisiblePosition = 4,
                canScrollDown = true,
                firstVisibleScrolledFraction = 0f,
            )!!,
            0.001f,
        )
        val mid = calculateNeoQnChapterProgress(
            itemIndices = items,
            currentChapterIndex = 1,
            firstVisiblePosition = 3,
            lastVisiblePosition = 5,
            canScrollDown = true,
            firstVisibleScrolledFraction = 0.5f,
        )!!
        assertEquals(0.5f, mid, 0.001f)
        // Reaching bottom of chapter when cannot scroll down hits 1f
        assertEquals(
            1f,
            calculateNeoQnChapterProgress(
                itemIndices = items,
                currentChapterIndex = 1,
                firstVisiblePosition = 5,
                lastVisiblePosition = 7,
                canScrollDown = false,
                firstVisibleScrolledFraction = 0f,
            )!!,
            0.001f,
        )
        // Transition frame lacking current chapter returns null so caller preserves previous value
        assertEquals(
            null,
            calculateNeoQnChapterProgress(
                itemIndices = items,
                currentChapterIndex = 5,
                firstVisiblePosition = 0,
                lastVisiblePosition = 2,
                canScrollDown = true,
            ),
        )
    }

    @Test
    fun bottomOverlayInsetReservesProgressBarAndTopSafetyGap() {
        // Overlay (maxOf(110, 75+24)=110) + progress track padding (33) + top safety gap (18) = 161
        assertEquals(
            161,
            calculateReaderBottomOverlayHeight(
                isOverlayVisible = true,
                measuredOverlayHeight = 110,
                minOverlayHeight = 75,
                bottomInset = 24,
                isProgressBarVisible = true,
                progressExtraPaddingPx = 33,
                progressOnlyHeightPx = 42,
                topSafetyGapPx = 18,
            ),
        )

        // When progress bar is shown without clock/battery overlay, reserves progress bar + bottom inset + gap
        assertEquals(
            84,
            calculateReaderBottomOverlayHeight(
                isOverlayVisible = false,
                measuredOverlayHeight = 0,
                minOverlayHeight = 75,
                bottomInset = 24,
                isProgressBarVisible = true,
                progressExtraPaddingPx = 33,
                progressOnlyHeightPx = 42,
                topSafetyGapPx = 18,
            ),
        )

        // When both overlay and progress bar are hidden, reserves only bottom system inset without extra gap
        assertEquals(
            24,
            calculateReaderBottomOverlayHeight(
                isOverlayVisible = false,
                measuredOverlayHeight = 0,
                minOverlayHeight = 75,
                bottomInset = 24,
                isProgressBarVisible = false,
                progressExtraPaddingPx = 6,
                progressOnlyHeightPx = 42,
                topSafetyGapPx = 18,
            ),
        )
    }

    @Test
    fun wholeBookReadingProgressInterpolatesAcrossBookAndPreservesNullTransitions() {
        assertEquals(null, calculateWholeBookReadingProgress(0, 10, null))
        assertEquals(0f, calculateWholeBookReadingProgress(-1, 10, 0.5f)!!, 0.0001f)
        assertEquals(0.25f, calculateWholeBookReadingProgress(0, 4, 1.0f)!!, 0.0001f)
        assertEquals(0.375f, calculateWholeBookReadingProgress(1, 4, 0.5f)!!, 0.0001f)
        assertEquals(1.0f, calculateWholeBookReadingProgress(3, 4, 1.0f)!!, 0.0001f)
        assertEquals(0.6f, calculateWholeBookReadingProgress(0, 0, 0.6f)!!, 0.0001f)
    }

    @Test
    fun progressTrackBottomMarginClearsOverlayAndNavInsets() {
        // Overlay visible: clears maxOf(measured=110, min=75+bottomInset=24) + gap=10 -> 120
        assertEquals(
            120,
            calculateProgressTrackBottomMargin(
                isOverlayVisible = true,
                measuredOverlayHeight = 110,
                minOverlayHeight = 75,
                bottomInset = 24,
                progressGapPx = 10,
            ),
        )
        // Overlay hidden: clears bottomInset=24 + gap=10 -> 34
        assertEquals(
            34,
            calculateProgressTrackBottomMargin(
                isOverlayVisible = false,
                measuredOverlayHeight = 110,
                minOverlayHeight = 75,
                bottomInset = 24,
                progressGapPx = 10,
            ),
        )
    }

    @Test
    fun perChapterProgressResetsImmediatelyAtChapterBoundary() {
        val items = listOf(0, 0, 0, 0, 1, 1, 1, 1)
        val fallbackChapter = 0

        // Still inside chapter 0 -> reaches 1f at end of chapter 0
        val ch0Index = resolveActiveProgressChapterIndex(items, firstVisiblePosition = 1, fallbackChapterIndex = fallbackChapter)
        assertEquals(0, ch0Index)
        assertEquals(
            1f,
            calculateNeoQnChapterProgress(
                itemIndices = items,
                currentChapterIndex = ch0Index,
                firstVisiblePosition = 1,
                lastVisiblePosition = 3,
                canScrollDown = true,
                firstVisibleScrolledFraction = 0f,
            )!!,
            0.001f,
        )

        // First visible row enters chapter 1 (even before scroll-idle updates fallbackChapter) -> resets cleanly to 0f
        val ch1Index = resolveActiveProgressChapterIndex(items, firstVisiblePosition = 4, fallbackChapterIndex = fallbackChapter)
        assertEquals(1, ch1Index)
        assertEquals(
            0f,
            calculateNeoQnChapterProgress(
                itemIndices = items,
                currentChapterIndex = ch1Index,
                firstVisiblePosition = 4,
                lastVisiblePosition = 6,
                canScrollDown = true,
                firstVisibleScrolledFraction = 0f,
            )!!,
            0.001f,
        )

        // Out-of-bounds first visible position falls back safely
        assertEquals(fallbackChapter, resolveActiveProgressChapterIndex(items, firstVisiblePosition = -1, fallbackChapterIndex = fallbackChapter))
    }

    @Test
    fun ttsScrollFollowSkipsOnlyWhenLockDisabledOrFingerDown() {
        assertEquals(false, shouldSkipTtsAutoScroll(ttsLock = true, isUserTouchingReader = false))
        assertEquals(true, shouldSkipTtsAutoScroll(ttsLock = true, isUserTouchingReader = true))
        assertEquals(true, shouldSkipTtsAutoScroll(ttsLock = false, isUserTouchingReader = false))
    }

    @Test
    fun upstreamTtsScrollsOnlyAtEdgesAndNeverMovesWhenAlreadyVisible() {
        // Active line strictly inside viewport -> 0 auto-scroll
        assertEquals(0, computeUpstreamTtsEdgeScrollDelta(topScroll = 420, bottomScroll = -980))

        // Active line top above viewport -> scrolls up by topScroll
        assertEquals(-180, computeUpstreamTtsEdgeScrollDelta(topScroll = -180, bottomScroll = -1200))

        // Active line bottom reaches/passes bottom edge -> advances by topScroll
        assertEquals(1640, computeUpstreamTtsEdgeScrollDelta(topScroll = 1640, bottomScroll = 24))
    }

    @Test
    fun upstreamTtsLockBoundsClampUserDragAndHandleTallItemsSafely() {
        val currentScroll = 1000
        val (lockTop, lockBottom) = computeUpstreamTtsLockBounds(
            currentScroll = currentScroll,
            topScroll = 400,
            bottomScroll = -1100,
        )
        assertEquals(1400, lockTop)
        assertEquals(-100, lockBottom)

        // Dragging inside [lockBottom, lockTop] allowed without clamping
        assertEquals(0, computeUpstreamTtsClampDelta(currentScroll, dy = 200, lockTop, lockBottom))
        assertEquals(0, computeUpstreamTtsClampDelta(currentScroll, dy = -500, lockTop, lockBottom))

        // Dragging past top or bottom boundary clamps smoothly back inside bounds
        assertEquals(-200, computeUpstreamTtsClampDelta(currentScroll, dy = 600, lockTop, lockBottom))
        assertEquals(100, computeUpstreamTtsClampDelta(currentScroll, dy = -1200, lockTop, lockBottom))

        // Line/image taller than viewport -> lockBottom clamped <= lockTop to prevent ping-pong
        val (tallTop, tallBottom) = computeUpstreamTtsLockBounds(
            currentScroll = 500,
            topScroll = 100,
            bottomScroll = 350,
        )
        assertEquals(600, tallTop)
        assertEquals(600, tallBottom)
    }

    @Test
    fun topAnchoredTtsRespectsSafeTopGapAndPreventsClipping() {
        val safeGap = 42
        // Sentence sits inside [safeGap, bottom] -> no scroll
        assertEquals(0, computeUpstreamTtsEdgeScrollDelta(topScroll = 120, bottomScroll = -600, safeTopGapPx = safeGap))

        // Sentence squeezed above safe top margin -> scrolls cleanly down so full top line is visible
        assertEquals(-22, computeUpstreamTtsEdgeScrollDelta(topScroll = 20, bottomScroll = -900, safeTopGapPx = safeGap))

        // Sentence clipped above viewport -> scrolls full start back down to safeGap
        assertEquals(-242, computeUpstreamTtsEdgeScrollDelta(topScroll = -200, bottomScroll = -800, safeTopGapPx = safeGap))

        // Sentence extends past bottom edge -> anchors start of sentence at safeGap
        assertEquals(1458, computeUpstreamTtsEdgeScrollDelta(topScroll = 1500, bottomScroll = 30, safeTopGapPx = safeGap))

        // Oversized item already anchored at safeGap -> does not ping-pong
        assertEquals(0, computeUpstreamTtsEdgeScrollDelta(topScroll = safeGap, bottomScroll = 400, safeTopGapPx = safeGap))

        // Lock bounds align lockTop with safeGap
        val (safeLockTop, safeLockBottom) = computeUpstreamTtsLockBounds(
            currentScroll = 1000,
            topScroll = 400,
            bottomScroll = -1100,
            safeTopGapPx = safeGap,
        )
        assertEquals(1358, safeLockTop)
        assertEquals(-100, safeLockBottom)
    }

    @Test
    fun ttsScrollModesSeparatelyControlAutoFollowAndDragClamp() {
        assertEquals(false, shouldSkipTtsAutoScroll(TtsScrollMode.CLASSIC_TOP, isUserTouchingReader = false))
        assertEquals(true, shouldSkipTtsAutoScroll(TtsScrollMode.CLASSIC_TOP, isUserTouchingReader = true))
        assertEquals(true, shouldClampTtsDrag(TtsScrollMode.CLASSIC_TOP))

        assertEquals(false, shouldSkipTtsAutoScroll(TtsScrollMode.STICKY_LOCK, isUserTouchingReader = false))
        assertEquals(true, shouldSkipTtsAutoScroll(TtsScrollMode.STICKY_LOCK, isUserTouchingReader = true))
        assertEquals(false, shouldClampTtsDrag(TtsScrollMode.STICKY_LOCK))

        assertEquals(true, shouldSkipTtsAutoScroll(TtsScrollMode.MANUAL, isUserTouchingReader = false))
        assertEquals(false, shouldClampTtsDrag(TtsScrollMode.MANUAL))
    }

    @Test
    fun ttsSmoothScrollDurationScalesWithDistanceAndSnapsHugeJumps() {
        assertEquals(0, computeTtsSmoothScrollDurationMs(deltaPx = 0, viewportHeightPx = 2000))
        val shortMs = computeTtsSmoothScrollDurationMs(deltaPx = 80, viewportHeightPx = 2000)
        val mediumMs = computeTtsSmoothScrollDurationMs(deltaPx = 900, viewportHeightPx = 2000)
        val fullPageMs = computeTtsSmoothScrollDurationMs(deltaPx = 2000, viewportHeightPx = 2000)
        assertEquals(true, shortMs in 190..230)
        assertEquals(true, mediumMs > shortMs && mediumMs < fullPageMs)
        assertEquals(440, fullPageMs)
        // Jump > 1.5x viewport snaps immediately
        assertEquals(0, computeTtsSmoothScrollDurationMs(deltaPx = 3200, viewportHeightPx = 2000))
    }

    @Test
    fun dragCooldownAppliesOnlyToFreeDragFollowMode() {
        assertEquals(true, shouldRespectDragCooldown(TtsScrollMode.STICKY_LOCK, elapsedSinceReleaseMs = 400L))
        assertEquals(false, shouldRespectDragCooldown(TtsScrollMode.STICKY_LOCK, elapsedSinceReleaseMs = 1_800L))
        assertEquals(false, shouldRespectDragCooldown(TtsScrollMode.CLASSIC_TOP, elapsedSinceReleaseMs = 200L))
        assertEquals(false, shouldRespectDragCooldown(TtsScrollMode.MANUAL, elapsedSinceReleaseMs = 200L))
    }

    @Test
    fun preloadOrderPrioritizesCurrentAndForwardChapters() {
        assertEquals(
            listOf(880, 881, 882),
            buildPreloadChapterOrder(
                centerIndex = 880,
                paddingBottom = 1,
                paddingTop = 2,
                includePrevious = false,
            ),
        )
        assertEquals(
            listOf(880, 881, 882, 879),
            buildPreloadChapterOrder(
                centerIndex = 880,
                paddingBottom = 1,
                paddingTop = 2,
                includePrevious = true,
            ),
        )
        // Never emits negative chapter indices
        assertEquals(
            listOf(0, 1, 2),
            buildPreloadChapterOrder(
                centerIndex = 0,
                paddingBottom = 2,
                paddingTop = 2,
                includePrevious = true,
            ),
        )
    }

    @Test
    fun chapterPickerCenterOffsetCentersActiveRowSafely() {
        assertEquals(272, resolveChapterPickerScrollOffset(listHeightPx = 600, rowHeightPx = 56))
        assertEquals(0, resolveChapterPickerScrollOffset(listHeightPx = 0, rowHeightPx = 56))
        assertEquals(0, resolveChapterPickerScrollOffset(listHeightPx = 40, rowHeightPx = 80))
    }

    @Test
    fun scrubYMapsLinearlyAndClampsToValidChapterBounds() {
        assertEquals(0, mapScrubYToChapterIndex(touchY = -20f, trackHeightPx = 1000f, chapterCount = 893))
        assertEquals(0, mapScrubYToChapterIndex(touchY = 0f, trackHeightPx = 1000f, chapterCount = 893))
        assertEquals(446, mapScrubYToChapterIndex(touchY = 500f, trackHeightPx = 1000f, chapterCount = 893))
        assertEquals(892, mapScrubYToChapterIndex(touchY = 1000f, trackHeightPx = 1000f, chapterCount = 893))
        assertEquals(892, mapScrubYToChapterIndex(touchY = 1500f, trackHeightPx = 1000f, chapterCount = 893))
        assertEquals(0, mapScrubYToChapterIndex(touchY = 500f, trackHeightPx = 1000f, chapterCount = 1))
        assertEquals(0, mapScrubYToChapterIndex(touchY = 500f, trackHeightPx = 0f, chapterCount = 893))
    }

    @Test
    fun overlayAwareTtsViewportBoundsExcludeVisibleBars() {
        // Hidden UI preserves full reader viewport
        assertEquals(
            80 to 2100,
            computeEffectiveTtsViewportBounds(
                baseTopY = 80,
                baseBottomY = 2100,
                isSystemUiVisible = false,
                toolbarBottomY = 280,
                bottomBarTopY = 1880,
                overlayPaddingPx = 18,
            ),
        )

        // Visible floating bars shrink viewport cleanly so sentences never hide behind bars
        assertEquals(
            298 to 1862,
            computeEffectiveTtsViewportBounds(
                baseTopY = 80,
                baseBottomY = 2100,
                isSystemUiVisible = true,
                toolbarBottomY = 280,
                bottomBarTopY = 1880,
                overlayPaddingPx = 18,
            ),
        )

        // Collapsed/inverted bars fall back safely to base bounds
        assertEquals(
            80 to 2100,
            computeEffectiveTtsViewportBounds(
                baseTopY = 80,
                baseBottomY = 2100,
                isSystemUiVisible = true,
                toolbarBottomY = 1500,
                bottomBarTopY = 1200,
                overlayPaddingPx = 18,
            ),
        )
    }

    @Test
    fun blockFlingDuringTtsClamp_blocksFastAndOutwardFlingsOnly() {
        // Outward downward fling while at/above lockTop is blocked
        assertEquals(
            true,
            shouldBlockFlingDuringTtsClamp(
                scrollMode = TtsScrollMode.CLASSIC_TOP,
                isTtsRunning = true,
                isTtsAutoScrolling = false,
                lockTop = 1000,
                lockBottom = 200,
                currentScroll = 1000,
                velocityY = 600,
            ),
        )

        // Fast downward/upward fling inside bounds is blocked so momentum doesn't jump past chapter
        assertEquals(
            true,
            shouldBlockFlingDuringTtsClamp(
                scrollMode = TtsScrollMode.CLASSIC_TOP,
                isTtsRunning = true,
                isTtsAutoScrolling = false,
                lockTop = 1000,
                lockBottom = 200,
                currentScroll = 600,
                velocityY = 2200,
            ),
        )

        // Gentle inward scroll stays smooth
        assertEquals(
            false,
            shouldBlockFlingDuringTtsClamp(
                scrollMode = TtsScrollMode.CLASSIC_TOP,
                isTtsRunning = true,
                isTtsAutoScrolling = false,
                lockTop = 1000,
                lockBottom = 200,
                currentScroll = 600,
                velocityY = 400,
            ),
        )

        // Never blocks in STICKY_LOCK / MANUAL or during TTS auto-scroll
        assertEquals(
            false,
            shouldBlockFlingDuringTtsClamp(
                scrollMode = TtsScrollMode.STICKY_LOCK,
                isTtsRunning = true,
                isTtsAutoScrolling = false,
                lockTop = 1000,
                lockBottom = 200,
                currentScroll = 1000,
                velocityY = 3000,
            ),
        )
        assertEquals(
            false,
            shouldBlockFlingDuringTtsClamp(
                scrollMode = TtsScrollMode.CLASSIC_TOP,
                isTtsRunning = true,
                isTtsAutoScrolling = true,
                lockTop = 1000,
                lockBottom = 200,
                currentScroll = 1000,
                velocityY = 3000,
            ),
        )
    }

    @Test
    fun findTargetAdapterPosition_prefersTextSpanOverChapterStartAtInnerZero() {
        val dummySpanned = object : android.text.Spanned {
            override val length: Int = 0
            override fun get(index: Int): Char = throw IndexOutOfBoundsException()
            override fun subSequence(startIndex: Int, endIndex: Int): CharSequence = ""
            override fun <T : Any?> getSpans(start: Int, end: Int, type: Class<T>?): Array<T> {
                @Suppress("UNCHECKED_CAST")
                return java.lang.reflect.Array.newInstance(type ?: Any::class.java, 0) as Array<T>
            }
            override fun getSpanStart(tag: Any?): Int = -1
            override fun getSpanEnd(tag: Any?): Int = -1
            override fun getSpanFlags(tag: Any?): Int = 0
            override fun nextSpanTransition(start: Int, limit: Int, type: Class<*>?): Int = limit
        }

        val items = listOf(
            ChapterStartSpanned(index = 5, innerIndex = 0, name = com.lagradost.quicknovel.ui.txt("Ch 6"), canReload = false),
            TextSpan(text = dummySpanned, start = 0, end = 400, index = 5, innerIndex = 0),
            TextSpan(text = dummySpanned, start = 400, end = 950, index = 5, innerIndex = 1),
        )

        // Exact chapter start (0, 0, 0) maps to ChapterStartSpanned at index 0
        assertEquals(0, findTargetAdapterPosition(items, desiredIndex = 5, desiredInnerIndex = 0, desiredChar = 0))

        // Character offset within paragraph 0 selects TextSpan at index 1 instead of header at 0
        assertEquals(1, findTargetAdapterPosition(items, desiredIndex = 5, desiredInnerIndex = 0, desiredChar = 120))

        // Character offset in paragraph 1 selects TextSpan at index 2
        assertEquals(2, findTargetAdapterPosition(items, desiredIndex = 5, desiredInnerIndex = 0, desiredChar = 650))
    }

    @Test
    fun computeLiveTtsPreScrollDy_clampsSynchronouslyWithoutOvershoot() {
        // Active line [400, 480] inside viewport [100, 1000] with safeTopGap=20 (allowedTop=120)
        // Fast downward flick (+900) stops cleanly at allowedTop=120 -> dy=+280
        assertEquals(
            280,
            computeLiveTtsPreScrollDy(
                dy = 900,
                activeLineTop = 400,
                activeLineBottom = 480,
                viewportTopY = 100,
                viewportBottomY = 1000,
                safeTopGapPx = 20,
            ),
        )
        // Gentle downward drag (+50) passes through untouched
        assertEquals(
            50,
            computeLiveTtsPreScrollDy(
                dy = 50,
                activeLineTop = 400,
                activeLineBottom = 480,
                viewportTopY = 100,
                viewportBottomY = 1000,
                safeTopGapPx = 20,
            ),
        )
        // Fast upward flick (-900) stops cleanly with bottom at 1000 -> dy=-520
        assertEquals(
            -520,
            computeLiveTtsPreScrollDy(
                dy = -900,
                activeLineTop = 400,
                activeLineBottom = 480,
                viewportTopY = 100,
                viewportBottomY = 1000,
                safeTopGapPx = 20,
            ),
        )
        // Already above allowedTop (top=80 < 120): further downward drag is completely blocked
        assertEquals(
            0,
            computeLiveTtsPreScrollDy(
                dy = 250,
                activeLineTop = 80,
                activeLineBottom = 160,
                viewportTopY = 100,
                viewportBottomY = 1000,
                safeTopGapPx = 20,
            ),
        )
        // Already below viewportBottom (bottom=1180 > 1000): further upward drag is completely blocked
        assertEquals(
            0,
            computeLiveTtsPreScrollDy(
                dy = -250,
                activeLineTop = 1100,
                activeLineBottom = 1180,
                viewportTopY = 100,
                viewportBottomY = 1000,
                safeTopGapPx = 20,
            ),
        )
        // Tall sentence spanning [0, 1200] (> usableHeight=880): allows inspecting bottom up to +200 and top down to -120
        assertEquals(
            200,
            computeLiveTtsPreScrollDy(
                dy = 500,
                activeLineTop = 0,
                activeLineBottom = 1200,
                viewportTopY = 100,
                viewportBottomY = 1000,
                safeTopGapPx = 20,
            ),
        )
        assertEquals(
            -120,
            computeLiveTtsPreScrollDy(
                dy = -500,
                activeLineTop = 0,
                activeLineBottom = 1200,
                viewportTopY = 100,
                viewportBottomY = 1000,
                safeTopGapPx = 20,
            ),
        )
    }

    @Test
    fun computeTtsFollowScrollDelta_anchorsNewSentencesAtTopAndPreservesPeekPosition() {
        // New sentence in CLASSIC_TOP scrolls smoothly up to safeTopGap even if visible below top
        assertEquals(
            378,
            computeTtsFollowScrollDelta(
                scrollMode = TtsScrollMode.CLASSIC_TOP,
                isNewSentence = true,
                topScroll = 420,
                bottomScroll = -980,
                safeTopGapPx = 42,
            ),
        )
        // New sentence after peeking at the bottom edge jumps cleanly back up to top
        assertEquals(
            1358,
            computeTtsFollowScrollDelta(
                scrollMode = TtsScrollMode.CLASSIC_TOP,
                isNewSentence = true,
                topScroll = 1400,
                bottomScroll = -20,
                safeTopGapPx = 42,
            ),
        )
        // Same sentence after user drags it down to peek stays hung right where they left it
        assertEquals(
            0,
            computeTtsFollowScrollDelta(
                scrollMode = TtsScrollMode.CLASSIC_TOP,
                isNewSentence = false,
                topScroll = 1100,
                bottomScroll = -200,
                safeTopGapPx = 42,
            ),
        )
        // Tall sentence already spanning past top/bottom stays put without ping-ponging
        assertEquals(
            0,
            computeTtsFollowScrollDelta(
                scrollMode = TtsScrollMode.CLASSIC_TOP,
                isNewSentence = true,
                topScroll = -80,
                bottomScroll = 400,
                safeTopGapPx = 42,
            ),
        )
        // STICKY_LOCK keeps edge-only gentle follow even on new sentences
        assertEquals(
            0,
            computeTtsFollowScrollDelta(
                scrollMode = TtsScrollMode.STICKY_LOCK,
                isNewSentence = true,
                topScroll = 420,
                bottomScroll = -980,
                safeTopGapPx = 42,
            ),
        )
    }

    @Test
    fun ttsDragClampToggle_disablesClampWhenOffWhilePreservingModes() {
        assertEquals(true, shouldClampTtsDrag(TtsScrollMode.CLASSIC_TOP, dragClampEnabled = true))
        assertEquals(false, shouldClampTtsDrag(TtsScrollMode.CLASSIC_TOP, dragClampEnabled = false))
        assertEquals(false, shouldClampTtsDrag(TtsScrollMode.STICKY_LOCK, dragClampEnabled = true))
        assertEquals(false, shouldClampTtsDrag(TtsScrollMode.STICKY_LOCK, dragClampEnabled = false))
        assertEquals(false, shouldClampTtsDrag(TtsScrollMode.MANUAL, dragClampEnabled = true))

        assertEquals(
            false,
            shouldBlockFlingDuringTtsClamp(
                scrollMode = TtsScrollMode.CLASSIC_TOP,
                isTtsRunning = true,
                isTtsAutoScrolling = false,
                lockTop = 1000,
                lockBottom = 800,
                currentScroll = 1000,
                velocityY = 600,
                dragClampEnabled = false,
            ),
        )
        assertEquals(
            true,
            shouldBlockFlingDuringTtsClamp(
                scrollMode = TtsScrollMode.CLASSIC_TOP,
                isTtsRunning = true,
                isTtsAutoScrolling = false,
                lockTop = 1000,
                lockBottom = 800,
                currentScroll = 1000,
                velocityY = 600,
                dragClampEnabled = true,
            ),
        )
    }
}
