package com.lagradost.quicknovel

import android.animation.ObjectAnimator
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.provider.OpenableColumns
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.AbsListView
import android.widget.ArrayAdapter
import android.widget.FrameLayout
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import androidx.activity.OnBackPressedCallback
import androidx.activity.viewModels
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.animation.doOnEnd
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.children
import androidx.core.view.isGone
import androidx.core.view.isVisible
import android.view.animation.PathInterpolator
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.slider.Slider
import com.jaredrummler.android.colorpicker.ColorPickerDialog
import com.jaredrummler.android.colorpicker.ColorPickerDialogListener
import com.lagradost.quicknovel.CommonActivity.showToast
import com.lagradost.quicknovel.DataStore.getKey
import com.lagradost.quicknovel.DataStore.setKey
import com.lagradost.quicknovel.TTSNotifications.TTS_NOTIFICATION_ID
import com.lagradost.quicknovel.databinding.ColorRoundCheckmarkBinding
import com.lagradost.quicknovel.databinding.ReadBottomSettingsBinding
import com.lagradost.quicknovel.databinding.ReadMainBinding
import com.lagradost.quicknovel.databinding.SingleOverscrollChapterBinding
import com.lagradost.quicknovel.databinding.SingleTextBinding
import com.lagradost.quicknovel.mvvm.Resource
import com.lagradost.quicknovel.mvvm.observe
import com.lagradost.quicknovel.mvvm.observeNullable
import com.lagradost.quicknovel.ui.CONFIG_COLOR
import com.lagradost.quicknovel.ui.CONFIG_FONT
import com.lagradost.quicknovel.ui.CONFIG_FONT_BOLD
import com.lagradost.quicknovel.ui.OrientationType
import com.lagradost.quicknovel.ui.ReadingType
import com.lagradost.quicknovel.ui.ScrollIndex
import com.lagradost.quicknovel.ui.ScrollVisibilityIndex
import com.lagradost.quicknovel.ui.ScrollVisibilityItem
import com.lagradost.quicknovel.ui.TextAdapter
import com.lagradost.quicknovel.ui.FrostedPanelDrawable
import com.lagradost.quicknovel.ui.TextConfig
import com.lagradost.quicknovel.ui.TextVisualLine
import com.lagradost.quicknovel.ui.ViewHolderState
import com.lagradost.quicknovel.ui.removeHighLightedText
import com.lagradost.quicknovel.util.Coroutines.ioSafe
import com.lagradost.quicknovel.util.SingleSelectionHelper.showDialog
import com.lagradost.quicknovel.util.UIHelper.colorFromAttribute
import com.lagradost.quicknovel.util.UIHelper.fixPaddingStatusbar
import com.lagradost.quicknovel.util.UIHelper.getStatusBarHeight
import com.lagradost.quicknovel.util.UIHelper.popupMenu
import com.lagradost.quicknovel.util.UIHelper.systemFonts
import com.lagradost.quicknovel.util.divCeil
import com.lagradost.quicknovel.util.toPx
import java.io.File
import java.lang.Integer.max
import java.lang.ref.WeakReference
import java.util.Locale
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import kotlin.properties.Delegates
import com.google.android.material.tabs.TabLayout
import com.lagradost.quicknovel.ReadActivityViewModel.MLSettings.Companion.AUTO_LANG
import com.lagradost.quicknovel.util.SubtitleHelper
import com.lagradost.quicknovel.util.UIHelper.fixSystemBarsPadding
import kotlin.collections.map
import com.lagradost.quicknovel.util.translation.models.TranslationEngineMode
import com.lagradost.quicknovel.util.translation.models.TranslatorAgents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun shouldSkipTtsAutoScroll(
    ttsLock: Boolean,
    isUserTouchingReader: Boolean,
): Boolean {
    return !ttsLock || isUserTouchingReader
}

internal fun shouldSkipTtsAutoScroll(
    scrollMode: TtsScrollMode,
    isUserTouchingReader: Boolean,
): Boolean {
    return scrollMode == TtsScrollMode.MANUAL || isUserTouchingReader
}

internal fun shouldClampTtsDrag(
    scrollMode: TtsScrollMode,
    dragClampEnabled: Boolean = true,
): Boolean {
    return dragClampEnabled && scrollMode == TtsScrollMode.CLASSIC_TOP
}

internal fun computeUpstreamTtsLockBounds(
    currentScroll: Int,
    topScroll: Int,
    bottomScroll: Int,
    safeTopGapPx: Int = 0,
): Pair<Int, Int> {
    val nextLockTop = currentScroll + topScroll - safeTopGapPx
    // Clamp lockBottom <= lockTop so a line/image taller than the viewport never ping-pongs
    val nextLockBottom = minOf(currentScroll + bottomScroll, nextLockTop)
    return nextLockTop to nextLockBottom
}

internal fun computeUpstreamTtsEdgeScrollDelta(
    topScroll: Int,
    bottomScroll: Int,
    safeTopGapPx: Int = 0,
): Int {
    val exceedsViewportFromSafeTop = bottomScroll > 0 && topScroll <= safeTopGapPx
    return if (topScroll < safeTopGapPx || (bottomScroll > 0 && !exceedsViewportFromSafeTop)) {
        topScroll - safeTopGapPx
    } else {
        0
    }
}

/**
 * Matches QuickNovel / NeoQN Top-Anchored Lock (`CLASSIC_TOP`):
 * - When a new sentence starts, smoothly scroll its top to `safeTopGapPx` (even if the user had
 *   dragged the previous sentence down toward the bottom to peek at earlier lines).
 * - While staying on the same sentence, preserve the user's manual peek position as long as it
 *   remains inside `[safeTopGapPx, viewportBottom]`.
 */
internal fun computeTtsFollowScrollDelta(
    scrollMode: TtsScrollMode,
    isNewSentence: Boolean,
    topScroll: Int,
    bottomScroll: Int,
    safeTopGapPx: Int = 0,
): Int {
    if (scrollMode == TtsScrollMode.CLASSIC_TOP && isNewSentence) {
        return if (topScroll >= safeTopGapPx || bottomScroll <= 0) {
            topScroll - safeTopGapPx
        } else {
            0
        }
    }
    return computeUpstreamTtsEdgeScrollDelta(
        topScroll = topScroll,
        bottomScroll = bottomScroll,
        safeTopGapPx = safeTopGapPx,
    )
}

internal fun computeUpstreamTtsClampDelta(
    currentScroll: Int,
    dy: Int,
    lockTop: Int?,
    lockBottom: Int?,
): Int {
    if (lockTop == null || lockBottom == null) return 0
    val newScroll = currentScroll + dy
    return when {
        newScroll > lockTop -> lockTop - newScroll
        newScroll < lockBottom -> lockBottom - newScroll
        else -> 0
    }
}

internal fun computeTtsSmoothScrollDurationMs(
    deltaPx: Int,
    viewportHeightPx: Int,
): Int {
    val distance = kotlin.math.abs(deltaPx)
    if (distance <= 0) return 0
    val viewport = viewportHeightPx.coerceAtLeast(1)
    // Snap only for very large jumps (> 1.5x viewport) so chapter skips feel instantaneous.
    if (distance > (viewport * 3) / 2) return 0
    val normalized = (distance.toFloat() / viewport.toFloat()).coerceIn(0f, 1f)
    return (190f + normalized * 250f).toInt().coerceIn(190, 440)
}

internal fun shouldRespectDragCooldown(
    scrollMode: TtsScrollMode,
    elapsedSinceReleaseMs: Long,
    cooldownMs: Long = 1_600L,
): Boolean {
    return scrollMode == TtsScrollMode.STICKY_LOCK && elapsedSinceReleaseMs in 0L until cooldownMs
}

internal fun computeEffectiveTtsViewportBounds(
    baseTopY: Int,
    baseBottomY: Int,
    isSystemUiVisible: Boolean,
    toolbarBottomY: Int?,
    bottomBarTopY: Int?,
    overlayPaddingPx: Int = 0,
): Pair<Int, Int> {
    var effectiveTop = baseTopY
    var effectiveBottom = baseBottomY
    if (isSystemUiVisible) {
        if (toolbarBottomY != null) {
            effectiveTop = maxOf(effectiveTop, toolbarBottomY + overlayPaddingPx)
        }
        if (bottomBarTopY != null) {
            effectiveBottom = minOf(effectiveBottom, bottomBarTopY - overlayPaddingPx)
        }
    }
    if (effectiveBottom <= effectiveTop) {
        return baseTopY to maxOf(baseTopY + 1, baseBottomY)
    }
    return effectiveTop to effectiveBottom
}

internal fun shouldBlockFlingDuringTtsClamp(
    scrollMode: TtsScrollMode,
    isTtsRunning: Boolean,
    isTtsAutoScrolling: Boolean,
    lockTop: Int?,
    lockBottom: Int?,
    currentScroll: Int,
    velocityY: Int,
    dragClampEnabled: Boolean = true,
): Boolean {
    if (!isTtsRunning || isTtsAutoScrolling || !shouldClampTtsDrag(scrollMode, dragClampEnabled)) return false
    if (lockTop == null || lockBottom == null || velocityY == 0) return false
    if (velocityY > 0 && currentScroll >= lockTop) return true
    if (velocityY < 0 && currentScroll <= lockBottom) return true
    return kotlin.math.abs(velocityY) > 1_400
}

/**
 * Computes the maximum allowed RecyclerView vertical scroll delta for the current frame
 * using live window coordinates of the active TTS sentence (no drift-prone accumulated scroll).
 */
internal fun computeLiveTtsPreScrollDy(
    dy: Int,
    activeLineTop: Int,
    activeLineBottom: Int,
    viewportTopY: Int,
    viewportBottomY: Int,
    safeTopGapPx: Int = 0,
): Int {
    if (dy == 0) return 0
    val allowedTopY = viewportTopY + safeTopGapPx
    val lineHeight = (activeLineBottom - activeLineTop).coerceAtLeast(1)
    val usableHeight = (viewportBottomY - allowedTopY).coerceAtLeast(1)

    if (lineHeight > usableHeight) {
        return if (dy > 0) {
            val maxDown = (activeLineBottom - viewportBottomY).coerceAtLeast(0)
            dy.coerceAtMost(maxDown)
        } else {
            val minUp = (activeLineTop - allowedTopY).coerceAtMost(0)
            dy.coerceAtLeast(minUp)
        }
    }

    return if (dy > 0) {
        // Dragging finger UP (scrolling down toward chapter end): never push active sentence above allowedTopY.
        val maxDown = (activeLineTop - allowedTopY).coerceAtLeast(0)
        dy.coerceAtMost(maxDown)
    } else {
        // Dragging finger DOWN (scrolling up toward chapter start): never push active sentence below viewportBottomY.
        val minUp = (activeLineBottom - viewportBottomY).coerceAtMost(0)
        dy.coerceAtLeast(minUp)
    }
}

internal fun findTargetAdapterPosition(
    cachedChapter: List<SpanDisplay>,
    desiredIndex: Int,
    desiredInnerIndex: Int,
    desiredChar: Int,
): Int {
    if (desiredChar > 0) {
        val byCharRange = cachedChapter.indexOfFirst { display ->
            display is TextSpan &&
                display.index == desiredIndex &&
                desiredChar >= display.start &&
                desiredChar < display.end
        }
        if (byCharRange != -1) return byCharRange

        val byCharEnd = cachedChapter.indexOfFirst { display ->
            display is TextSpan &&
                display.index == desiredIndex &&
                display.end > desiredChar
        }
        if (byCharEnd != -1) return byCharEnd
    }

    if (desiredInnerIndex > 0) {
        val byTextInner = cachedChapter.indexOfFirst { display ->
            display is TextSpan &&
                display.index == desiredIndex &&
                display.innerIndex == desiredInnerIndex
        }
        if (byTextInner != -1) return byTextInner
    }

    val exact = cachedChapter.indexOfFirst { display ->
        display.index == desiredIndex && display.innerIndex == desiredInnerIndex
    }
    if (exact != -1) return exact

    return cachedChapter.indexOfFirst { display -> display.index == desiredIndex }
}

class ReadActivity2 : AppCompatActivity(), ColorPickerDialogListener {
    companion object {
        private var _readActivity: WeakReference<ReadActivity2>? = null
        var readActivity
            get() = _readActivity?.get()
            private set(value) {
                _readActivity = WeakReference(value)
            }
    }

    private var isSystemUiVisible: Boolean = false
    private var bottomNavAnimator: ObjectAnimator? = null
    private var progressBarAnimator: ObjectAnimator? = null
    private var toolbarAnimator: ObjectAnimator? = null
    private var pendingBottomNavShowRunnable: Runnable? = null

    private fun cancelSystemUiTransitions() {
        pendingBottomNavShowRunnable?.let { runnable ->
            binding.readerBottomViewHolder.removeCallbacks(runnable)
        }
        pendingBottomNavShowRunnable = null
        bottomNavAnimator?.cancel()
        bottomNavAnimator = null
        progressBarAnimator?.cancel()
        progressBarAnimator = null
        toolbarAnimator?.cancel()
        toolbarAnimator = null
    }

    private fun hideSystemUI() {
        isSystemUiVisible = false
        cancelSystemUiTransitions()

        WindowInsetsControllerCompat(window, binding.readerContainer).let { controller ->
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

        val bottomView = binding.readerBottomViewHolder
        val bottomParams = bottomView.layoutParams as? android.view.ViewGroup.MarginLayoutParams
        val bottomMargin = bottomParams?.bottomMargin?.toFloat() ?: 0f
        bottomView.translationY = 0f
        bottomNavAnimator = ObjectAnimator.ofFloat(
            bottomView,
            "translationY",
            bottomView.height.toFloat() + bottomMargin
        ).apply {
            duration = 200
            doOnEnd {
                if (!isSystemUiVisible) {
                    bottomView.isVisible = false
                }
            }
            start()
        }

        progressBarAnimator = ObjectAnimator.ofFloat(binding.readerProgressContainer, "translationY", 0f).apply {
            duration = 250
            start()
        }

        val topParams = binding.readToolbarHolder.layoutParams as? android.view.ViewGroup.MarginLayoutParams
        val topMargin = topParams?.topMargin?.toFloat() ?: (12 * resources.displayMetrics.density)
        binding.readToolbarHolder.translationY = 0f
        toolbarAnimator = ObjectAnimator.ofFloat(
            binding.readToolbarHolder,
            "translationY",
            -(binding.readToolbarHolder.height.toFloat() + topMargin)
        ).apply {
            duration = 200
            doOnEnd {
                if (!isSystemUiVisible) {
                    binding.readToolbarHolder.isVisible = false
                }
            }
            start()
        }
    }

    private fun showSystemUI() {
        isSystemUiVisible = true
        cancelSystemUiTransitions()

        WindowInsetsControllerCompat(
            window,
            binding.readerContainer
        ).show(WindowInsetsCompat.Type.systemBars())

        binding.readToolbarHolder.isVisible = true

        val bottomView = binding.readerBottomViewHolder
        bottomView.isVisible = true
        val runnable = Runnable {
            if (!isSystemUiVisible || !bottomView.isAttachedToWindow) return@Runnable
            pendingBottomNavShowRunnable = null
            val params = bottomView.layoutParams as? android.view.ViewGroup.MarginLayoutParams
            val margin = params?.bottomMargin?.toFloat() ?: 0f
            bottomView.translationY = bottomView.height.toFloat() + margin
            bottomNavAnimator = ObjectAnimator.ofFloat(bottomView, "translationY", 0f).apply {
                duration = 250
                start()
            }
            val progressParams = binding.readerProgressContainer.layoutParams as? android.view.ViewGroup.MarginLayoutParams
            val progressBottomMargin = progressParams?.bottomMargin?.toFloat() ?: 0f
            val targetProgressY = -((bottomView.height.toFloat() + margin - progressBottomMargin) + 10.toPx)
                .coerceAtLeast(0f)
            progressBarAnimator = ObjectAnimator.ofFloat(
                binding.readerProgressContainer,
                "translationY",
                targetProgressY
            ).apply {
                duration = 250
                start()
            }
        }
        pendingBottomNavShowRunnable = runnable
        bottomView.post(runnable)

        val topParams = binding.readToolbarHolder.layoutParams as? android.view.ViewGroup.MarginLayoutParams
        val topMargin = topParams?.topMargin?.toFloat() ?: (12 * resources.displayMetrics.density)
        binding.readToolbarHolder.translationY = -(binding.readToolbarHolder.height.toFloat() + topMargin)

        toolbarAnimator = ObjectAnimator.ofFloat(binding.readToolbarHolder, "translationY", 0f).apply {
            duration = 250
            start()
        }
        binding.readToolbarHolder.post { refreshLiquidGlassBackdrops(force = true) }
        bottomView.post {
            if (isSystemUiVisible) {
                refreshLiquidGlassBackdrops(force = true)
            }
        }
    }

    lateinit var binding: ReadMainBinding
    private val viewModel: ReadActivityViewModel by viewModels()

    private val importFontLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        try {
            val displayName = contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } ?: "custom-font.ttf"
            val safeName = displayName.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._ -]"), "_")
            val extension = safeName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            if (extension !in setOf("ttf", "otf", "ttc", "otc")) {
                showToast("Choose a .ttf, .otf, .ttc or .otc font file")
                return@registerForActivityResult
            }
            val directory = File(filesDir, "reader-fonts").apply { mkdirs() }
            val destination = File(directory, safeName)
            contentResolver.openInputStream(uri)?.use { input ->
                destination.outputStream().use { output -> input.copyTo(output) }
            } ?: throw IllegalStateException("Unable to open selected font")
            // Validate the font before making it the active reader typeface.
            android.graphics.Typeface.createFromFile(destination)
            viewModel.textFont = destination.name
            updateTextAdapterConfig()
            showToast("Font imported: " + destination.name)
        } catch (error: Exception) {
            showToast("Could not import font: " + (error.message ?: "unknown error"))
        }
    }


    private var _imageHolder: WeakReference<LinearLayout>? = null
    var imageHolder
        get() = _imageHolder?.get()
        set(value) {
            _imageHolder = WeakReference(value)
        }

    override fun onColorSelected(dialog: Int, color: Int) {
        when (dialog) {
            0 -> setBackgroundColor(color)
            1 -> setTextColor(color)
            2 -> viewModel.progressColor = color
        }
    }

    private fun setBackgroundColor(color: Int) {
        viewModel.backgroundColor = color
    }

    private fun setTextColor(color: Int) {
        viewModel.textColor = color
    }

    private var activeReaderSettingsSheet: Pair<ReadBottomSettingsBinding, Boolean>? = null
    private var dictionaryTts: TextToSpeech? = null
    private var dictionaryTtsReady: Boolean = false

    override fun onDialogDismissed(dialog: Int) {
        if (dialog == 2 && ::textAdapter.isInitialized) {
            updateOtherTextConfig(textAdapter.config)
        }
        activeReaderSettingsSheet?.let { (sheetBinding, blurEnabled) ->
            applyReaderSettingsSheetPalette(sheetBinding, buildReaderDialogPalette(), blurEnabled)
        }
        updateImages()
    }

    private fun updateImages() {
        val presets = ReaderThemePresets.all
        val color = viewModel.backgroundColor
        val colorPrimary = colorFromAttribute(R.attr.colorPrimary)
        val colorPrim = ColorStateList.valueOf(colorPrimary)
        val colorTrans = ColorStateList.valueOf(Color.TRANSPARENT)
        var foundCurrentColor = false
        val fullAlpha = 200
        val fadedAlpha = 50

        for ((index, imgHolder) in imageHolder?.children?.withIndex() ?: return) {
            val img = imgHolder.findViewById<ImageView>(R.id.image1) ?: return

            if (index == presets.size) { // CUSTOM COLOR
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    img.foregroundTintList = colorPrim
                    img.foreground = ContextCompat.getDrawable(
                        this,
                        if (foundCurrentColor) R.drawable.ic_baseline_add_24 else R.drawable.ic_baseline_check_24
                    )
                }
                img.imageAlpha = if (foundCurrentColor) fadedAlpha else fullAlpha
                val customBg = if (foundCurrentColor) Color.parseColor("#161616") else color
                val ringColor = if (androidx.core.graphics.ColorUtils.calculateLuminance(customBg) > 0.72) {
                    0x5518181B
                } else {
                    0x44FFFFFF
                }
                img.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(customBg)
                    setStroke(1.5f.toPx.roundToInt().coerceAtLeast(1), ringColor)
                }
                img.backgroundTintList = null
                continue
            }

            val preset = presets.getOrNull(index) ?: continue
            val isActive = color == preset.backgroundColor && viewModel.textColor == preset.textColor
            if (isActive) {
                foundCurrentColor = true
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    val checkColor = if (androidx.core.graphics.ColorUtils.calculateLuminance(preset.backgroundColor) > 0.55) {
                        0xFF18181B.toInt()
                    } else {
                        Color.WHITE
                    }
                    img.foregroundTintList = ColorStateList.valueOf(checkColor)
                }
                img.imageAlpha = fullAlpha
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    img.foregroundTintList = colorTrans
                }
                img.imageAlpha = fadedAlpha
            }
            val swatchBg = preset.backgroundColor
            val ringColor = if (isActive) {
                colorPrimary
            } else if (androidx.core.graphics.ColorUtils.calculateLuminance(swatchBg) > 0.72) {
                0x5518181B
            } else {
                0x44FFFFFF
            }
            val strokePx = if (isActive) 2.5f.toPx.roundToInt().coerceAtLeast(2) else 1.5f.toPx.roundToInt().coerceAtLeast(1)
            img.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(swatchBg)
                setStroke(strokePx, ringColor)
            }
            img.backgroundTintList = null
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if ((keyCode != KeyEvent.KEYCODE_VOLUME_DOWN && keyCode != KeyEvent.KEYCODE_VOLUME_UP)) {
            return super.onKeyDown(keyCode, event)
        }

        // if we have the bottom bar up then we ignore the override functionality
        if (viewModel.bottomVisibility.isInitialized && viewModel.bottomVisibility.value == true) return false

        when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                if (viewModel.isTTSRunning()) {
                    viewModel.forwardsTTS()
                    return true
                } else if (viewModel.scrollWithVolume) {
                    val bottomY = getBottomY()
                    val lines = getAllLines()
                    val line = lines.firstOrNull {
                        it.bottom >= bottomY
                    } ?: lines.lastOrNull() ?: return true
                    binding.realText.scrollBy(0, line.top - getTopY())
                    binding.realText.post { onScroll() }

                    return true
                }
            }

            KeyEvent.KEYCODE_VOLUME_UP -> {
                if (viewModel.isTTSRunning()) {
                    viewModel.backwardsTTS()
                    return true
                } else if (viewModel.scrollWithVolume) {
                    binding.realText.scrollBy(0, getTopY() - getBottomY())
                    binding.realText.post {
                        val lines = getAllLines()
                        val topY = getTopY()
                        val line = lines.firstOrNull {
                            it.top >= topY
                        } ?: return@post
                        binding.realText.scrollBy(0, line.top - getTopY())
                        onScroll()
                    }

                    return true
                }
            }
        }

        return super.onKeyDown(keyCode, event)
    }

    private fun kill() {
        with(NotificationManagerCompat.from(this)) { // KILLS NOTIFICATION
            cancel(TTS_NOTIFICATION_ID)
        }
        finish()
    }

    private var isBatteryReceiverRegistered: Boolean = false

    val mBatInfoReceiver: BroadcastReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctxt: Context?, intent: Intent) {
            updateBatteryDisplay(intent)
        }
    }

    private fun extractBatteryPercent(intent: Intent?): Int? {
        if (intent != null) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level >= 0 && scale > 0) {
                return ((level * 100f) / scale).roundToInt().coerceIn(0, 100)
            }
        }
        val bm = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val cap = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return cap?.takeIf { it in 0..100 }
    }

    private fun updateBatteryDisplay(intent: Intent? = null) {
        if (!::binding.isInitialized) return
        val pct = extractBatteryPercent(intent) ?: return
        binding.readBattery.text =
            binding.readBattery.context?.getString(R.string.battery_format)?.format(pct)
                ?: "$pct%"
    }

    private fun refreshBatteryDisplay() {
        val sticky = runCatching {
            ContextCompat.registerReceiver(
                this,
                null,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                ContextCompat.RECEIVER_EXPORTED,
            )
        }.getOrNull()
        updateBatteryDisplay(sticky)
    }

    private fun registerBattery() {
        if (!isBatteryReceiverRegistered) {
            val sticky = runCatching {
                ContextCompat.registerReceiver(
                    this,
                    mBatInfoReceiver,
                    IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                    ContextCompat.RECEIVER_EXPORTED,
                )
            }.getOrNull()
            isBatteryReceiverRegistered = true
            updateBatteryDisplay(sticky)
        } else {
            refreshBatteryDisplay()
        }
    }

    fun parseAction(input: TTSHelper.TTSActionType): Boolean {
        return viewModel.parseAction(input)
    }

    private lateinit var textAdapter: TextAdapter
    private lateinit var textLayoutManager: LinearLayoutManager

    private fun transformIndexToScrollVisibilityItem(adapterPosition: Int): ScrollVisibilityItem {
        return ScrollVisibilityItem(
            adapterPosition = adapterPosition,
            viewHolder = binding.realText.findViewHolderForAdapterPosition(adapterPosition),
        )
    }

    private fun getTopY(): Int {
        val outLocation = IntArray(2)
        // realText sits BELOW readTopItem (the cutout spacer), so measuring readTopItem.top
        // returned 0 and scrolled TTS lines straight behind the cutout/top clip edge.
        binding.realText.getLocationInWindow(outLocation)
        return outLocation[1] + binding.realText.paddingTop
    }

    private fun ttsSafeTopGapPx(): Int = 14.toPx

    private var lastOverlayBottomInset: Int = 0
    private var lastOverlayLeftInset: Int = 0
    private var lastOverlayRightInset: Int = 0
    private var isProgressVisibleInOverlay: Boolean = false
    private var autoScrollJob: Job? = null
    private var isUserTouchingReader: Boolean = false
    private var lastUserDragReleaseUptimeMs: Long = 0L
    private var isTtsAutoScrolling: Boolean = false
    private val ttsSmoothInterpolator = PathInterpolator(0.4f, 0.0f, 0.2f, 1.0f)
    private var lastScrollUpdate: Long = 0L
    private var sessionStartMs: Long = 0L

    private fun syncOverlayPadding() {
        val baseHorizontal = maxOf(20.toPx, lastOverlayLeftInset)
        val baseRight = maxOf(20.toPx, lastOverlayRightInset)
        val extraTop = 2.toPx
        val targetBottom = lastOverlayBottomInset + 2.toPx
        if (binding.readOverlay.paddingLeft != baseHorizontal ||
            binding.readOverlay.paddingTop != extraTop ||
            binding.readOverlay.paddingRight != baseRight ||
            binding.readOverlay.paddingBottom != targetBottom
        ) {
            binding.readOverlay.setPadding(
                baseHorizontal,
                extraTop,
                baseRight,
                targetBottom,
            )
        }
    }

    private fun syncProgressBarBounds() {
        val targetLeftMargin = maxOf(20.toPx, lastOverlayLeftInset)
        val targetRightMargin = maxOf(20.toPx, lastOverlayRightInset)
        val targetHeight = viewModel.progressHeightDp.coerceIn(2, 8).toPx
        val targetBottomMargin = calculateProgressTrackBottomMargin(
            isOverlayVisible = binding.readOverlay.isVisible,
            measuredOverlayHeight = binding.readOverlay.height,
            minOverlayHeight = 25.toPx,
            bottomInset = lastOverlayBottomInset,
            progressGapPx = 6.toPx,
        )

        val lp = binding.readerProgressContainer.layoutParams as? FrameLayout.LayoutParams ?: return
        if (lp.height != targetHeight ||
            lp.leftMargin != targetLeftMargin ||
            lp.rightMargin != targetRightMargin ||
            lp.bottomMargin != targetBottomMargin
        ) {
            lp.height = targetHeight
            lp.leftMargin = targetLeftMargin
            lp.rightMargin = targetRightMargin
            lp.bottomMargin = targetBottomMargin
            binding.readerProgressContainer.layoutParams = lp
        }
    }

    private fun syncBottomReaderInset() {
        syncOverlayPadding()
        syncProgressBarBounds()
        val progressHeightPx = viewModel.progressHeightDp.coerceIn(2, 8).toPx
        val overlayHeight = calculateReaderBottomOverlayHeight(
            isOverlayVisible = binding.readOverlay.isVisible,
            measuredOverlayHeight = binding.readOverlay.height,
            minOverlayHeight = 25.toPx,
            bottomInset = lastOverlayBottomInset,
            isProgressBarVisible = binding.readerProgressContainer.isVisible,
            progressExtraPaddingPx = if (binding.readerProgressContainer.isVisible) progressHeightPx + 12.toPx else 2.toPx,
            progressOnlyHeightPx = progressHeightPx + 12.toPx,
            topSafetyGapPx = 10.toPx,
        )
        val params = binding.readBottomItem.layoutParams
        if (params != null && params.height != overlayHeight) {
            params.height = overlayHeight
            binding.readBottomItem.layoutParams = params
        }
    }

    private fun updateBottomOverlayVisibility() {
        val canShowInReader = binding.readNormalLayout.isVisible
        val showTimeOrBattery = viewModel.showTime || viewModel.showBattery
        val showProgressPref = viewModel.showReaderProgressLive.value != false
        val showProgress = canShowInReader && isProgressVisibleInOverlay && showProgressPref
        binding.readOverflowProgress.isVisible = false
        binding.readTimeClock.isVisible = viewModel.showTime
        binding.readBattery.isVisible = viewModel.showBattery
        if (viewModel.showBattery && binding.readBattery.text.isNullOrBlank()) {
            refreshBatteryDisplay()
        }
        binding.readOverlay.isVisible = canShowInReader && showTimeOrBattery
        binding.readerProgressContainer.isVisible = showProgress
        if (!isSystemUiVisible && progressBarAnimator?.isRunning != true && binding.readerProgressContainer.translationY != 0f) {
            binding.readerProgressContainer.translationY = 0f
        }
        syncBottomReaderInset()
    }

    private fun getBottomY(): Int {
        val outLocation = IntArray(2)
        binding.readBottomItem.getLocationInWindow(outLocation)
        val (_, bottomY) = outLocation
        // readBottomItem already sits immediately above readOverlay/readerProgressContainer;
        // only fall back to subtracting readOverlay height if readBottomItem has not laid out yet.
        val unreservedOverlayHeight =
            if (binding.readOverlay.isVisible && binding.readBottomItem.height == 0) {
                binding.readOverlay.height
            } else {
                0
            }
        return bottomY - max(binding.realText.paddingBottom, unreservedOverlayHeight)
    }

    /**

    ________________
    [ hello ]
    -- screen cut --
    [ world ]
    [ ! ]
    [ From kotlin ]
    ________________

    here the first index of "world" would be stored as it is the first whole line visible,
    while "hello" would be stored as the first invisible line, this is used to scroll the exact char
    you are on. so while rotating you would rotate to the first line that contains "world"

    This is also used for TTS because TTS *must* start at the first visible whole sentence,
    so in this case it would start at "From kotlin" because hello is not visible.
     */

    private fun getAllLines(): ArrayList<TextVisualLine> {
        val lines: ArrayList<TextVisualLine> = arrayListOf()
        val firstVisible = textLayoutManager.findFirstVisibleItemPosition()
        val lastVisible = textLayoutManager.findLastVisibleItemPosition()
        if (firstVisible == RecyclerView.NO_POSITION ||
            lastVisible == RecyclerView.NO_POSITION ||
            lastVisible < firstVisible
        ) return lines

        for (i in firstVisible..lastVisible) {
            lines.addAll(textAdapter.getLines(transformIndexToScrollVisibilityItem(i)))
        }
        return lines
    }

    private var userScrolledUpInReader: Boolean = false
    private var seekRetryGeneration: Int = 0
    private var returnAnchorDismissed: Boolean = false
    private var lastSeenSavedAnchor: ScrollIndex? = null

    private fun postLines(lines: ArrayList<TextVisualLine>, forceFlush: Boolean = false) {
        // RecyclerView can dispatch its initial layout callbacks before the async book
        // loader has constructed the book and renderer. Ignore those callbacks safely.
        if (!viewModel.isReaderReady() || lines.isEmpty()) {
            return
        }

        val topY = getTopY()
        val bottomY = getBottomY()
        val ttsStartTopY = getEffectiveTtsBounds().first

        viewModel.onScroll(
            ScrollVisibilityIndex(
                firstInMemory = lines.first(),
                lastInMemory = lines.last(),
                firstFullyVisible = lines.firstOrNull {
                    it.top >= topY
                },
                firstFullyVisibleUnderLine = lines.firstOrNull {
                    it.top >= ttsStartTopY
                } ?: lines.firstOrNull {
                    it.bottom > ttsStartTopY
                },
                lastHalfVisible = lines.firstOrNull {
                    it.bottom >= bottomY
                },
            ),
            allowPreviousPreload = userScrolledUpInReader,
            forceFlush = forceFlush,
        )
    }

    private fun chapterRenderedLength(chapterIndex: Int): Int {
        // TextSpan.start/end are offsets in the complete rendered chapter, not offsets
        // within an adapter row. The maximum end therefore gives a stable chapter length.
        return textAdapter.immutableCurrentList
            .asSequence()
            .filterIsInstance<TextSpan>()
            .filter { it.index == chapterIndex }
            .maxOfOrNull { it.end }
            ?: 0
    }

    private var cachedProgressItemsRef: List<SpanDisplay>? = null
    private var cachedProgressFirstId: Long = Long.MIN_VALUE
    private var cachedProgressLastId: Long = Long.MIN_VALUE
    private var cachedProgressItemIndices: List<Int> = emptyList()

    private fun updateChapterReadingProgress() {
        if (!::textAdapter.isInitialized || !::textLayoutManager.isInitialized) return
        if (!viewModel.isReaderReady()) {
            isProgressVisibleInOverlay = false
            updateBottomOverlayVisibility()
            return
        }

        val fill = binding.readerReadingProgressFill
        fill.pivotX = 0f

        val items = textAdapter.immutableCurrentList
        val firstVisible = textLayoutManager.findFirstVisibleItemPosition()
        val lastVisible = textLayoutManager.findLastVisibleItemPosition()
        val firstChild = if (firstVisible != RecyclerView.NO_POSITION) {
            textLayoutManager.findViewByPosition(firstVisible)
        } else null
        val firstVisibleFraction = if (firstChild != null && firstChild.height > 0) {
            ((-firstChild.top).toFloat() / firstChild.height.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

        val firstId = items.firstOrNull()?.id ?: Long.MIN_VALUE
        val lastId = items.lastOrNull()?.id ?: Long.MIN_VALUE
        val itemIndices = if (
            cachedProgressItemsRef === items &&
            cachedProgressItemIndices.size == items.size &&
            cachedProgressFirstId == firstId &&
            cachedProgressLastId == lastId
        ) {
            cachedProgressItemIndices
        } else {
            items.map { it.index }.also { mapped ->
                cachedProgressItemsRef = items
                cachedProgressFirstId = firstId
                cachedProgressLastId = lastId
                cachedProgressItemIndices = mapped
            }
        }
        val activeChapterIndex = resolveActiveProgressChapterIndex(
            itemIndices = itemIndices,
            firstVisiblePosition = firstVisible,
            fallbackChapterIndex = viewModel.currentIndex,
        )
        val withinChapterProgress = calculateNeoQnChapterProgress(
            itemIndices = itemIndices,
            currentChapterIndex = activeChapterIndex,
            firstVisiblePosition = firstVisible,
            lastVisiblePosition = lastVisible,
            canScrollDown = binding.realText.canScrollVertically(1),
            firstVisibleScrolledFraction = firstVisibleFraction,
        )
        val progress = if (viewModel.progressWholeBook) {
            calculateWholeBookReadingProgress(
                currentChapterIndex = activeChapterIndex,
                chapterCount = viewModel.getTotalChapterCount(),
                withinChapterProgress = withinChapterProgress,
            )
        } else {
            withinChapterProgress
        }
        if (progress != null) {
            fill.scaleX = progress
            binding.readOverflowProgress.progress = (progress * 1000f).roundToInt()
        }
        isProgressVisibleInOverlay = true
        updateBottomOverlayVisibility()
    }

    fun onScroll(forceFlush: Boolean = false) {
        if (!viewModel.isReaderReady()) {
            isProgressVisibleInOverlay = false
            updateBottomOverlayVisibility()
            updateReturnParagraphButtonVisibility()
            return
        }
        postLines(getAllLines(), forceFlush = forceFlush)
        updateChapterReadingProgress()
        updateReturnParagraphButtonVisibility()
    }

    private fun updateReturnParagraphButtonVisibility() {
        if (!::binding.isInitialized) return
        // Return to saved paragraph now lives in Reader Settings instead of floating over the page.
        binding.readerReturnParagraphHolder.isVisible = false
    }

    private var cachedChapter: List<SpanDisplay> = emptyList()

    private fun applyExactCharScrollWithRetry(
        desired: ScrollIndex,
        generation: Int,
        attempt: Int,
        markSettledWhenDone: Boolean,
    ) {
        binding.realText.post {
            if (isFinishing || isDestroyed || generation != seekRetryGeneration || viewModel.desiredIndex != desired) {
                return@post
            }
            val lines = getAllLines()
            val match = lines.firstOrNull { line ->
                line.index == desired.index && line.endChar > desired.char
            } ?: lines.firstOrNull { line ->
                line.index == desired.index && line.endChar >= desired.char
            }
            if (match != null) {
                val delta = match.top - getTopY()
                if (delta != 0) {
                    binding.realText.scrollBy(0, delta)
                }
                binding.realText.post {
                    if (isFinishing || isDestroyed || generation != seekRetryGeneration) return@post
                    if (markSettledWhenDone) {
                        viewModel.markSeekSettled(desired.index)
                    }
                    onScroll(forceFlush = true)
                    if (isSystemUiVisible || binding.readerReturnParagraphHolder.isVisible) {
                        refreshLiquidGlassBackdrops(force = true)
                    }
                }
            } else if (attempt < 6) {
                val targetPos = findTargetAdapterPosition(
                    cachedChapter = cachedChapter,
                    desiredIndex = desired.index,
                    desiredInnerIndex = desired.innerIndex,
                    desiredChar = desired.char,
                )
                if (targetPos != -1) {
                    textLayoutManager.scrollToPositionWithOffset(targetPos, 1)
                }
                applyExactCharScrollWithRetry(
                    desired = desired,
                    generation = generation,
                    attempt = attempt + 1,
                    markSettledWhenDone = markSettledWhenDone,
                )
            } else {
                if (markSettledWhenDone) {
                    viewModel.markSeekSettled(desired.index)
                }
                onScroll(forceFlush = true)
                if (isSystemUiVisible || binding.readerReturnParagraphHolder.isVisible) {
                    refreshLiquidGlassBackdrops(force = true)
                }
            }
        }
    }

    private fun scrollToDesired(markSettledWhenDone: Boolean = false) {
        val desired: ScrollIndex = viewModel.desiredIndex ?: run {
            if (markSettledWhenDone) viewModel.markSeekSettled()
            return
        }
        val adapterPosition = findTargetAdapterPosition(
            cachedChapter = cachedChapter,
            desiredIndex = desired.index,
            desiredInnerIndex = desired.innerIndex,
            desiredChar = desired.char,
        )
        if (adapterPosition == -1) {
            if (markSettledWhenDone) viewModel.markSeekSettled()
            return
        }

        textLayoutManager.scrollToPositionWithOffset(adapterPosition, 1)
        val gen = ++seekRetryGeneration

        // don't inner-seek if both paragraph and char offset are at chapter start
        if (desired.innerIndex == 0 && desired.char <= 0) {
            if (markSettledWhenDone) {
                binding.realText.post {
                    if (isFinishing || isDestroyed || gen != seekRetryGeneration) return@post
                    viewModel.markSeekSettled(desired.index)
                    onScroll(forceFlush = true)
                    if (isSystemUiVisible || binding.readerReturnParagraphHolder.isVisible) {
                        refreshLiquidGlassBackdrops(force = true)
                    }
                }
            }
            return
        }

        if (desired.char > 0) {
            applyExactCharScrollWithRetry(
                desired = desired,
                generation = gen,
                attempt = 0,
                markSettledWhenDone = markSettledWhenDone,
            )
        } else if (markSettledWhenDone) {
            binding.realText.post {
                if (isFinishing || isDestroyed || gen != seekRetryGeneration) return@post
                viewModel.markSeekSettled(desired.index)
                onScroll(forceFlush = true)
                if (isSystemUiVisible || binding.readerReturnParagraphHolder.isVisible) {
                    refreshLiquidGlassBackdrops(force = true)
                }
            }
        }
    }

    private fun View.fixLine(offset: Int) {
        // this.setPadding(0, 200, 0, 0)
        val layoutParams =
            this.layoutParams as FrameLayout.LayoutParams// FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,offset)
        layoutParams.setMargins(0, offset, 0, 0)
        this.layoutParams = layoutParams
    }

    private fun getEffectiveTtsBounds(): Pair<Int, Int> {
        val baseTop = getTopY()
        val baseBottom = getBottomY()
        if (!isSystemUiVisible) {
            return baseTop to baseBottom
        }
        val toolbarBottom = binding.readToolbarHolder.takeIf { it.isVisible && it.height > 0 }?.let { bar ->
            val loc = IntArray(2)
            bar.getLocationInWindow(loc)
            val restingTop = loc[1] - bar.translationY.roundToInt()
            restingTop + bar.height
        }
        val bottomBarTop = binding.readerBottomViewHolder.takeIf { it.isVisible && it.height > 0 }?.let { bar ->
            val loc = IntArray(2)
            bar.getLocationInWindow(loc)
            loc[1] - bar.translationY.roundToInt()
        }
        return computeEffectiveTtsViewportBounds(
            baseTopY = baseTop,
            baseBottomY = baseBottom,
            isSystemUiVisible = true,
            toolbarBottomY = toolbarBottom,
            bottomBarTopY = bottomBarTop,
            overlayPaddingPx = 6.toPx,
        )
    }

    private fun findActiveTtsLineWindowBounds(line: TTSHelper.TTSLine): Pair<Int, Int>? {
        if (!::textAdapter.isInitialized || !::textLayoutManager.isInitialized) return null
        val matchingLines = ArrayList<TextVisualLine>(4)
        for (i in 0 until binding.realText.childCount) {
            val child = binding.realText.getChildAt(i) ?: continue
            val vh = binding.realText.getChildViewHolder(child) as? ViewHolderState<*> ?: continue
            val itemBinding = vh.view
            if (itemBinding !is SingleTextBinding) continue
            val pos = vh.bindingAdapterPosition
            if (pos == RecyclerView.NO_POSITION) continue
            val realPos = pos - textAdapter.headers
            val span = (itemBinding.root.tag as? TextSpan)
                ?: (textAdapter.immutableCurrentList.getOrNull(realPos) as? TextSpan)
                ?: continue
            if (span.index != line.index || span.end <= line.startChar || span.start > line.endChar) continue
            matchingLines.addAll(textAdapter.getLines(transformIndexToScrollVisibilityItem(pos)))
        }
        if (matchingLines.isEmpty()) return null
        val topLine = matchingLines.firstOrNull { it.index == line.index && it.endChar > line.startChar }
            ?: return null
        val bottomLine =
            matchingLines.firstOrNull { it.index == line.index && it.startChar <= line.endChar && line.endChar <= it.endChar }
                ?: matchingLines.lastOrNull { it.index == line.index && it.startChar < line.endChar }
                ?: return null
        return topLine.top to bottomLine.bottom
    }

    private fun clampTtsPreScrollDy(dy: Int): Int {
        if (dy == 0 || isTtsAutoScrolling || isApplyingTtsClamp) return dy
        if (!viewModel.isTtsPauseLockMatchActive()) return dy
        val activeLine = viewModel.ttsLine.value ?: return dy
        val effMode = viewModel.effectiveTtsScrollModeNow()
        val effClamp = viewModel.effectiveTtsDragClampNow()
        val (ttsTopY, ttsBottomY) = getEffectiveTtsBounds()
        val safeTopGap = ttsSafeTopGapPx()
        var allowedDy = dy

        if (shouldClampTtsDrag(effMode, effClamp)) {
            val bounds = findActiveTtsLineWindowBounds(activeLine)
            if (bounds != null) {
                allowedDy = computeLiveTtsPreScrollDy(
                    dy = allowedDy,
                    activeLineTop = bounds.first,
                    activeLineBottom = bounds.second,
                    viewportTopY = ttsTopY,
                    viewportBottomY = ttsBottomY,
                    safeTopGapPx = safeTopGap,
                )
            } else {
                val innerIndex = viewModel.innerCharToIndex(activeLine.index, activeLine.startChar) ?: 0
                val targetPos = findTargetAdapterPosition(
                    cachedChapter = cachedChapter,
                    desiredIndex = activeLine.index,
                    desiredInnerIndex = innerIndex,
                    desiredChar = activeLine.startChar,
                )
                if (targetPos != -1) {
                    val firstVisible = textLayoutManager.findFirstVisibleItemPosition()
                    val lastVisible = textLayoutManager.findLastVisibleItemPosition()
                    allowedDy = when {
                        firstVisible != RecyclerView.NO_POSITION && targetPos < firstVisible && allowedDy > 0 -> 0
                        lastVisible != RecyclerView.NO_POSITION && targetPos > lastVisible && allowedDy < 0 -> 0
                        else -> allowedDy
                    }
                }
            }
        }

        if (allowedDy != 0 && viewModel.shouldLockChapterDuringTts()) {
            val items = textAdapter.immutableCurrentList
            val firstIdx = items.indexOfFirst { it.index == activeLine.index && it !is ChapterOverscrollSpanned }
            val lastIdx = items.indexOfLast { it.index == activeLine.index && it !is ChapterOverscrollSpanned }
            if (firstIdx != -1 && lastIdx != -1) {
                val minPos = firstIdx + textAdapter.headers
                val maxPos = lastIdx + textAdapter.headers
                val firstVisible = textLayoutManager.findFirstVisibleItemPosition()
                val lastVisible = textLayoutManager.findLastVisibleItemPosition()
                if (allowedDy < 0) {
                    if (lastVisible != RecyclerView.NO_POSITION && lastVisible < minPos) {
                        allowedDy = 0
                    } else {
                        textLayoutManager.findViewByPosition(minPos)?.let { topChild ->
                            val minUp = (topChild.top - (ttsTopY + safeTopGap)).coerceAtMost(0)
                            allowedDy = allowedDy.coerceAtLeast(minUp)
                        }
                    }
                } else {
                    if (firstVisible != RecyclerView.NO_POSITION && firstVisible > maxPos) {
                        allowedDy = 0
                    } else {
                        textLayoutManager.findViewByPosition(maxPos)?.let { bottomChild ->
                            val maxDown = (bottomChild.bottom - ttsBottomY).coerceAtLeast(0)
                            allowedDy = allowedDy.coerceAtMost(maxDown)
                        }
                    }
                }
            }
        }
        return allowedDy
    }

    var lockTop: Int? = null
    var lockBottom: Int? = null
    private var lastLockBoundsLine: TTSHelper.TTSLine? = null
    private var lastAutoScrolledLine: TTSHelper.TTSLine? = null
    private var isApplyingTtsClamp: Boolean = false
    var currentScroll: Int = 0

    private fun updateTTSLine(line: TTSHelper.TTSLine?, depth: Int = 0) {
        val previouslyHighlightedIds = textAdapter.getHighlightedSpanIds()
        textAdapter.updateTTSLine(line)

        // Immediately sync every currently attached paragraph TextView so previous-line highlights
        // clear in the same frame even during RecyclerView layout/scroll transitions.
        val updatedPositions = HashSet<Int>()
        for (i in 0 until binding.realText.childCount) {
            val child = binding.realText.getChildAt(i) ?: continue
            val vh = binding.realText.getChildViewHolder(child) as? ViewHolderState<*> ?: continue
            val itemBinding = vh.view
            if (itemBinding is SingleTextBinding) {
                val realPos = vh.bindingAdapterPosition - textAdapter.headers
                val span = (itemBinding.root.tag as? TextSpan)
                    ?: textAdapter.immutableCurrentList.getOrNull(realPos) as? TextSpan
                if (span != null) {
                    textAdapter.updateTTSLine(itemBinding, span, line)
                    if (vh.bindingAdapterPosition != RecyclerView.NO_POSITION) {
                        updatedPositions.add(vh.bindingAdapterPosition)
                    }
                } else {
                    removeHighLightedText(itemBinding.root)
                }
            }
        }

        val syncAdapterPayloads = {
            val first = textLayoutManager.findFirstVisibleItemPosition()
            val last = textLayoutManager.findLastVisibleItemPosition()
            if (first != RecyclerView.NO_POSITION && last != RecyclerView.NO_POSITION && last >= first) {
                for (pos in first..last) {
                    if (pos !in updatedPositions) {
                        textAdapter.notifyItemChanged(pos, TextAdapter.TTS_HIGHLIGHT_PAYLOAD)
                    }
                }
            }
            if (previouslyHighlightedIds.isNotEmpty()) {
                val items = textAdapter.immutableCurrentList
                for (idx in items.indices) {
                    if (items[idx].id in previouslyHighlightedIds) {
                        val adapterPos = idx + textAdapter.headers
                        if (adapterPos !in updatedPositions &&
                            (first == RecyclerView.NO_POSITION || last == RecyclerView.NO_POSITION || adapterPos !in first..last)
                        ) {
                            textAdapter.notifyItemChanged(adapterPos, TextAdapter.TTS_HIGHLIGHT_PAYLOAD)
                        }
                    }
                }
            }
        }
        if (binding.realText.isComputingLayout) {
            binding.realText.post {
                if (!isFinishing && !isDestroyed) {
                    syncAdapterPayloads()
                }
            }
        } else {
            syncAdapterPayloads()
        }

        val scrollMode = viewModel.effectiveTtsScrollModeNow()
        val dragClamp = viewModel.effectiveTtsDragClampNow()
        val safeTopGap = ttsSafeTopGapPx()
        val (ttsTopY, ttsBottomY) = getEffectiveTtsBounds()

        if (line == null || shouldSkipTtsAutoScroll(scrollMode, isUserTouchingReader)) {
            if (line == null) {
                lockTop = null
                lockBottom = null
                lastLockBoundsLine = null
                lastAutoScrolledLine = null
            } else if (shouldClampTtsDrag(scrollMode, dragClamp)) {
                // Keep live clamp bounds synchronized during finger drags so fast swipes
                // cannot break out of Top-Anchored Lock when a sentence advances.
                val lines = getAllLines()
                val topLine = lines.firstOrNull { it.index == line.index && it.endChar > line.startChar }
                val bottomLine =
                    lines.firstOrNull { it.index == line.index && it.startChar <= line.endChar && line.endChar <= it.endChar }
                        ?: lines.lastOrNull { it.index == line.index && it.startChar < line.endChar }
                if (topLine != null && bottomLine != null) {
                    val (nextLockTop, nextLockBottom) = computeUpstreamTtsLockBounds(
                        currentScroll = currentScroll,
                        topScroll = topLine.top - ttsTopY,
                        bottomScroll = bottomLine.bottom - ttsBottomY,
                        safeTopGapPx = safeTopGap,
                    )
                    lockTop = nextLockTop
                    lockBottom = nextLockBottom
                    lastLockBoundsLine = line
                }
            }
            return
        }

        val lines = getAllLines()
        postLines(lines)

        val top = lines.firstOrNull { it.index == line.index && it.endChar > line.startChar }
        val bottom =
            lines.firstOrNull { it.index == line.index && it.startChar <= line.endChar && line.endChar <= it.endChar }
                ?: lines.lastOrNull { it.index == line.index && it.startChar < line.endChar }

        val effectiveTopOffsetPx = (ttsTopY - getTopY()).coerceAtLeast(0) + safeTopGap

        if (top == null || bottom == null) {
            val innerIndex = viewModel.innerCharToIndex(line.index, line.startChar) ?: return
            val adapterPosition = findTargetAdapterPosition(
                cachedChapter = cachedChapter,
                desiredIndex = line.index,
                desiredInnerIndex = innerIndex,
                desiredChar = line.startChar,
            )

            if (adapterPosition == -1) {
                viewModel.scrollToDesired(
                    ScrollIndex(
                        index = line.index,
                        innerIndex = innerIndex,
                        line.startChar
                    )
                )
                return
            }

            if (depth < 4) {
                binding.realText.stopScroll()
                textLayoutManager.scrollToPositionWithOffset(adapterPosition, effectiveTopOffsetPx)
                binding.realText.post {
                    if (!isFinishing && !isDestroyed && viewModel.ttsLine.value == line) {
                        updateTTSLine(line, depth = depth + 1)
                    }
                }
            }
            return
        }

        val topScroll = top.top - ttsTopY
        val bottomScroll = bottom.bottom - ttsBottomY

        if (shouldClampTtsDrag(scrollMode, dragClamp)) {
            // Top-Anchored Lock: clamp drag bounds so the active sentence stays framed cleanly
            val (nextLockTop, nextLockBottom) = computeUpstreamTtsLockBounds(
                currentScroll = currentScroll,
                topScroll = topScroll,
                bottomScroll = bottomScroll,
                safeTopGapPx = safeTopGap,
            )
            lockTop = nextLockTop
            lockBottom = nextLockBottom
            lastLockBoundsLine = line
        } else {
            // Free Drag (Smooth Follow): allow free dragging without clamping
            lockTop = null
            lockBottom = null
            lastLockBoundsLine = null
        }

        // Scroll cleanly with distance-adaptive easing so both Top-Anchored Lock
        // and Free Drag Follow glide smoothly without jarring snaps or fighting gestures.
        val elapsedSinceRelease = SystemClock.uptimeMillis() - lastUserDragReleaseUptimeMs
        if (lastUserDragReleaseUptimeMs > 0L &&
            shouldRespectDragCooldown(scrollMode, elapsedSinceRelease)
        ) {
            return
        }

        val isNewSentence = line != lastAutoScrolledLine
        val edgeDelta = computeTtsFollowScrollDelta(
            scrollMode = scrollMode,
            isNewSentence = isNewSentence,
            topScroll = topScroll,
            bottomScroll = bottomScroll,
            safeTopGapPx = safeTopGap,
        )
        lastAutoScrolledLine = line
        if ((edgeDelta > 0 && binding.realText.canScrollVertically(1)) ||
            (edgeDelta < 0 && binding.realText.canScrollVertically(-1))
        ) {
            val viewportH = (ttsBottomY - ttsTopY).coerceAtLeast(binding.realText.height)
            val durationMs = computeTtsSmoothScrollDurationMs(edgeDelta, viewportH)
            if (durationMs <= 0) {
                isTtsAutoScrolling = true
                binding.realText.stopScroll()
                binding.realText.scrollBy(0, edgeDelta)
                isTtsAutoScrolling = false
            } else {
                isTtsAutoScrolling = true
                binding.realText.smoothScrollBy(0, edgeDelta, ttsSmoothInterpolator, durationMs)
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        // we save this just in case the user fucks it up somehow
        postDesired(binding.realText)
        super.onConfigurationChanged(newConfig)
    }

    private fun updateOtherTextConfig(config: TextConfig) {
        config.setArgs(binding.loadingText, CONFIG_FONT or CONFIG_COLOR)
        config.setArgs(binding.readBattery, CONFIG_FONT or CONFIG_COLOR or CONFIG_FONT_BOLD)
        config.setArgs(binding.readTimeClock, CONFIG_FONT or CONFIG_COLOR or CONFIG_FONT_BOLD)
        config.setArgs(binding.readLoadingBar)
        val primary = ContextCompat.getColor(this, R.color.colorPrimary)
        val configuredColor = viewModel.progressColor
        val indicatorColor = when {
            configuredColor == 1 -> androidx.core.graphics.ColorUtils.setAlphaComponent(config.textColor, 220)
            configuredColor != 0 -> configuredColor
            androidx.core.graphics.ColorUtils.calculateContrast(primary, config.backgroundColor) >= 2.5 -> primary
            else -> androidx.core.graphics.ColorUtils.setAlphaComponent(config.textColor, 220)
        }
        val trackColor = androidx.core.graphics.ColorUtils.setAlphaComponent(config.textColor, 60)
        binding.readOverflowProgress.progressTintList = ColorStateList.valueOf(indicatorColor)
        binding.readOverflowProgress.progressBackgroundTintList = ColorStateList.valueOf(trackColor)
        val pillRadius = if (viewModel.progressRounded) {
            (viewModel.progressHeightDp.coerceIn(2, 8) / 2f).toPx
        } else {
            0f
        }
        binding.readerReadingProgressFill.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = pillRadius
            setColor(indicatorColor)
        }
        binding.readerProgressContainer.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = pillRadius
            setColor(trackColor)
        }
        binding.readerProgressContainer.clipToOutline = viewModel.progressRounded
    }

    private fun updatePadding() {
        val h = viewModel.paddingHorizontal.toPx
        val v = viewModel.paddingVertical.toPx
        binding.realText.apply {
            if (paddingLeft == h && paddingRight == h && paddingBottom == v && paddingTop == v) return
            setPadding(
                h,
                v,
                h,
                v
            )
            scrollToDesired()
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    private fun updateTextAdapterConfig() {
        // this did not work so I just rebind everything, it does not happend often so idc
        textAdapter.notifyDataSetChanged()
        updateOtherTextConfig(textAdapter.config)
        /* binding.realText.apply {
             for (idx in 0..childCount) {//textLayoutManager.findFirstVisibleItemPosition()..textLayoutManager.findLastVisibleItemPosition()) {
                 val viewHolder = getChildViewHolder(getChildAt(idx) ?: continue) ?: continue
                 if (viewHolder !is TextAdapter.TextAdapterHolder) continue
                 viewHolder.setConfig(textAdapter.config)
             }
         }*/
    }

    private fun postDesired(view: View) {
        val currentDesired = viewModel.desiredIndex
        view.post {
            viewModel.desiredIndex = currentDesired
            scrollToDesired()
            updateTTSLine(viewModel.ttsLine.value)
        }
    }

    private fun updateAutoScrollLoop() {
        autoScrollJob?.cancel()
        if (viewModel.autoScrollEnabledLive.value != true) return
        autoScrollJob = lifecycleScope.launch {
            var accumulator = 0f
            val density = resources.displayMetrics.density
            while (isActive && viewModel.autoScrollEnabledLive.value == true) {
                delay(16L)
                if (!isUserTouchingReader &&
                    !viewModel.isTTSRunning() &&
                    viewModel.bottomVisibility.value != true &&
                    binding.readNormalLayout.isVisible
                ) {
                    if (!binding.realText.canScrollVertically(1)) {
                        viewModel.autoScrollEnabledLive.postValue(false)
                        break
                    }
                    val speed = viewModel.autoScrollSpeed.coerceIn(1f, 10f)
                    accumulator += speed * density * 0.45f
                    val step = accumulator.toInt()
                    if (step >= 1) {
                        accumulator -= step
                        binding.realText.scrollBy(0, step)
                    }
                }
            }
        }
    }

    private fun formatReadingDuration(totalMs: Long): String {
        val totalMinutes = (totalMs / 60_000L).coerceAtLeast(0L)
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return if (hours > 0L) "${hours}h ${minutes}m" else "${minutes}m"
    }

    override fun onResume() {
        sessionStartMs = System.currentTimeMillis()
        viewModel.resumedApp()
        if (::binding.isInitialized) {
            applyLiquidGlassChrome(viewModel.backgroundColor)
            refreshBatteryDisplay()
        }
        super.onResume()
    }

    private var topFrostedDrawable: FrostedPanelDrawable? = null
    private var bottomFrostedDrawable: FrostedPanelDrawable? = null
    private var ttsFollowFrostedDrawable: FrostedPanelDrawable? = null
    private var returnParagraphFrostedDrawable: FrostedPanelDrawable? = null
    private var readerGlassTouchLensesInstalled: Boolean = false
    private var lastBackdropCaptureMs: Long = 0L

    @SuppressLint("ClickableViewAccessibility")
    private fun installReaderGlassTouchLenses() {
        if (readerGlassTouchLensesInstalled || !::binding.isInitialized) return
        readerGlassTouchLensesInstalled = true

        fun attachPassive(target: View, ownerPill: View, drawableProvider: () -> FrostedPanelDrawable?) {
            target.setOnTouchListener { v, event ->
                val drawable = drawableProvider() ?: return@setOnTouchListener false
                var offsetX = 0f
                var offsetY = 0f
                var cur: View? = v
                while (cur != null && cur !== ownerPill) {
                    offsetX += cur.left + cur.translationX
                    offsetY += cur.top + cur.translationY
                    cur = cur.parent as? View
                }
                val localX = event.x + offsetX
                val localY = event.y + offsetY
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                        drawable.setTouchHighlight(localX, localY, true)
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        drawable.setTouchHighlight(localX, localY, false)
                    }
                }
                // Never consume events — clicks and drags pass through untouched.
                false
            }
        }

        // Top toolbar pill
        attachPassive(binding.readToolbarHolder, binding.readToolbarHolder) { topFrostedDrawable }
        attachPassive(binding.readToolbar, binding.readToolbarHolder) { topFrostedDrawable }
        attachPassive(binding.readTranslateToggle, binding.readToolbarHolder) { topFrostedDrawable }

        // Bottom action pill & its child action buttons
        val bottomPill = binding.readerBottomViewHolder
        attachPassive(bottomPill, bottomPill) { bottomFrostedDrawable }
        listOf(
            binding.readActionRotate,
            binding.readActionTts,
            binding.readActionChapters,
            binding.readActionSettings,
            binding.ttsActionBack,
            binding.ttsActionStop,
            binding.ttsActionPausePlay,
            binding.ttsActionForward,
        ).forEach { child ->
            attachPassive(child, bottomPill) { bottomFrostedDrawable }
        }

        // Floating resume / return pills
        attachPassive(binding.ttsResumeFollowButton, binding.ttsResumeFollowButton) { ttsFollowFrostedDrawable }
        attachPassive(binding.readerReturnParagraphHolder, binding.readerReturnParagraphHolder) { returnParagraphFrostedDrawable }
        attachPassive(binding.readerReturnParagraphButton, binding.readerReturnParagraphHolder) { returnParagraphFrostedDrawable }
        attachPassive(binding.readerReturnParagraphDismiss, binding.readerReturnParagraphHolder) { returnParagraphFrostedDrawable }
    }

    private fun refreshLiquidGlassBackdrops(force: Boolean = false) {
        if (!::binding.isInitialized || !binding.readNormalLayout.isVisible) {
            return
        }
        val anyReturnVisible = binding.readerReturnParagraphHolder.isVisible
        if (!isSystemUiVisible && !anyReturnVisible) {
            return
        }
        val now = SystemClock.uptimeMillis()
        if (!force && now - lastBackdropCaptureMs < 200L) {
            return
        }
        lastBackdropCaptureMs = now
        if (isSystemUiVisible) {
            topFrostedDrawable?.captureFrom(binding.realText, binding.readerLinContainer, binding.readToolbarHolder)
            bottomFrostedDrawable?.captureFrom(binding.realText, binding.readerLinContainer, binding.readerBottomViewHolder)
            if (binding.ttsResumeFollowButton.isVisible) {
                ttsFollowFrostedDrawable?.captureFrom(binding.realText, binding.readerLinContainer, binding.ttsResumeFollowButton)
            }
        }
        if (anyReturnVisible) {
            returnParagraphFrostedDrawable?.captureFrom(
                binding.realText,
                binding.readerLinContainer,
                binding.readerReturnParagraphHolder,
            )
        }
    }

    private fun applyLiquidGlassChrome(bgColor: Int = viewModel.backgroundColor) {
        val uiPrefs = com.lagradost.cloudstream4.AppSettings(this).ui
        val exp = com.lagradost.cloudstream4.compose.ExperimentalCrystalGlass.ENABLED
        val isLightPage = androidx.core.graphics.ColorUtils.calculateLuminance(bgColor) > 0.45
        val blurPercent = uiPrefs.glassBlurPercent.get().coerceIn(0, 100)
        val blurEnabled = !uiPrefs.performanceMode.get() && blurPercent > 0
        val opacityPercent = uiPrefs.glassOpacity.get().coerceIn(25, 95)
        val alphaFraction = if (exp && blurEnabled) {
            // Crisp clear wet-crystal tint without milky white smokescreen
            (0.24f + (opacityPercent / 100f) * 0.22f).coerceIn(0.26f, 0.46f)
        } else if (blurEnabled) {
            (0.48f + (opacityPercent / 100f) * 0.26f).coerceIn(0.50f, 0.74f)
        } else {
            (0.76f + (opacityPercent / 100f) * 0.18f).coerceIn(0.80f, 0.94f)
        }

        val pageAlignedSurface = if (exp) {
            if (isLightPage) {
                androidx.core.graphics.ColorUtils.blendARGB(bgColor, 0xFFF4F4F2.toInt(), 0.24f)
            } else {
                androidx.core.graphics.ColorUtils.blendARGB(bgColor, 0xFF0E0E10.toInt(), 0.34f)
            }
        } else if (isLightPage) {
            androidx.core.graphics.ColorUtils.blendARGB(bgColor, 0xFFF5F5F4.toInt(), 0.32f)
        } else {
            androidx.core.graphics.ColorUtils.blendARGB(bgColor, 0xFF121214.toInt(), 0.40f)
        }
        val baseSurface = if (uiPrefs.customSurfaceEnabled.get()) {
            androidx.core.graphics.ColorUtils.blendARGB(pageAlignedSurface, uiPrefs.customSurfaceColor.get(), 0.62f)
        } else {
            pageAlignedSurface
        }
        val isSurfaceLight = androidx.core.graphics.ColorUtils.calculateLuminance(baseSurface) > 0.42
        val glassFill = androidx.core.graphics.ColorUtils.setAlphaComponent(
            baseSurface,
            (alphaFraction * 255f).roundToInt().coerceIn(if (exp && blurEnabled) 66 else 128, 240),
        )
        val topHighlightColor = if (exp) {
            if (isSurfaceLight) 0x36FFFFFF else 0x22FFFFFF
        } else {
            if (isSurfaceLight) 0x28FFFFFF else 0x1AFFFFFF
        }
        val bottomTintColor = if (isSurfaceLight) 0x10000000 else 0x1C000000

        val borderStyle = uiPrefs.cardBorderStyle.get()
        val borderAlpha = (uiPrefs.glassBorderIntensity.get().coerceIn(0, 45) / 100f)
        val accentTint = if (uiPrefs.customAccentEnabled.get()) {
            uiPrefs.customAccentColor.get()
        } else {
            colorFromAttribute(R.attr.colorPrimary)
        }
        val baseStrokeColor = if (
            uiPrefs.glassAccentGlow.get() ||
            borderStyle == "glow" ||
            borderStyle == "neon" ||
            borderStyle == "gradient"
        ) {
            androidx.core.graphics.ColorUtils.setAlphaComponent(
                accentTint,
                (maxOf(borderAlpha, 0.30f) * 255f).roundToInt().coerceIn(48, 220),
            )
        } else {
            val neutralBorder = if (isSurfaceLight) 0xFF18181B.toInt() else Color.WHITE
            androidx.core.graphics.ColorUtils.setAlphaComponent(
                neutralBorder,
                (maxOf(borderAlpha, 0.18f) * 255f).roundToInt().coerceIn(32, 165),
            )
        }
        val strokeWidthPx = if (borderStyle == "none") 0 else 1.toPx
        val cornerRadiusPx = if (exp) {
            maxOf(uiPrefs.glassCornerRadius.get(), 24).coerceIn(20, 32).toPx.toFloat()
        } else {
            uiPrefs.glassCornerRadius.get().coerceIn(8, 28).toPx.toFloat()
        }
        val blurRadiusSteps = if (exp) {
            ((blurPercent / 100f) * 6f).roundToInt().coerceIn(2, 6)
        } else {
            ((blurPercent / 100f) * 5f).roundToInt().coerceIn(2, 5)
        }

        val topDrawable = (topFrostedDrawable ?: FrostedPanelDrawable(
            glassFill = glassFill,
            topHighlightColor = topHighlightColor,
            bottomTintColor = bottomTintColor,
            borderColor = baseStrokeColor,
            strokeWidthPx = strokeWidthPx,
            cornerRadiusPx = cornerRadiusPx,
            bgColor = bgColor,
            blurRadius = blurRadiusSteps,
            blurEnabled = blurEnabled,
            accentColor = accentTint,
            isSurfaceLight = isSurfaceLight,
        ).also { topFrostedDrawable = it })
        topDrawable.updateStyle(
            glassFill = glassFill,
            topHighlightColor = topHighlightColor,
            bottomTintColor = bottomTintColor,
            borderColor = baseStrokeColor,
            strokeWidthPx = strokeWidthPx,
            cornerRadiusPx = cornerRadiusPx,
            bgColor = bgColor,
            blurRadius = blurRadiusSteps,
            blurEnabled = blurEnabled,
            accentColor = accentTint,
            isSurfaceLight = isSurfaceLight,
        )

        val bottomDrawable = (bottomFrostedDrawable ?: FrostedPanelDrawable(
            glassFill = glassFill,
            topHighlightColor = topHighlightColor,
            bottomTintColor = bottomTintColor,
            borderColor = baseStrokeColor,
            strokeWidthPx = strokeWidthPx,
            cornerRadiusPx = cornerRadiusPx,
            bgColor = bgColor,
            blurRadius = blurRadiusSteps,
            blurEnabled = blurEnabled,
            accentColor = accentTint,
            isSurfaceLight = isSurfaceLight,
        ).also { bottomFrostedDrawable = it })
        bottomDrawable.updateStyle(
            glassFill = glassFill,
            topHighlightColor = topHighlightColor,
            bottomTintColor = bottomTintColor,
            borderColor = baseStrokeColor,
            strokeWidthPx = strokeWidthPx,
            cornerRadiusPx = cornerRadiusPx,
            bgColor = bgColor,
            blurRadius = blurRadiusSteps,
            blurEnabled = blurEnabled,
            accentColor = accentTint,
            isSurfaceLight = isSurfaceLight,
        )

        val ttsFollowDrawable = (ttsFollowFrostedDrawable ?: FrostedPanelDrawable(
            glassFill = glassFill,
            topHighlightColor = topHighlightColor,
            bottomTintColor = bottomTintColor,
            borderColor = baseStrokeColor,
            strokeWidthPx = strokeWidthPx,
            cornerRadiusPx = 22.toPx.toFloat(),
            bgColor = bgColor,
            blurRadius = blurRadiusSteps,
            blurEnabled = blurEnabled,
            accentColor = accentTint,
            isSurfaceLight = isSurfaceLight,
        ).also { ttsFollowFrostedDrawable = it })
        ttsFollowDrawable.updateStyle(
            glassFill = glassFill,
            topHighlightColor = topHighlightColor,
            bottomTintColor = bottomTintColor,
            borderColor = baseStrokeColor,
            strokeWidthPx = strokeWidthPx,
            cornerRadiusPx = 22.toPx.toFloat(),
            bgColor = bgColor,
            blurRadius = blurRadiusSteps,
            blurEnabled = blurEnabled,
            accentColor = accentTint,
            isSurfaceLight = isSurfaceLight,
        )

        val returnParagraphDrawable = (returnParagraphFrostedDrawable ?: FrostedPanelDrawable(
            glassFill = glassFill,
            topHighlightColor = topHighlightColor,
            bottomTintColor = bottomTintColor,
            borderColor = baseStrokeColor,
            strokeWidthPx = strokeWidthPx,
            cornerRadiusPx = 22.toPx.toFloat(),
            bgColor = bgColor,
            blurRadius = blurRadiusSteps,
            blurEnabled = blurEnabled,
            accentColor = accentTint,
            isSurfaceLight = isSurfaceLight,
        ).also { returnParagraphFrostedDrawable = it })
        returnParagraphDrawable.updateStyle(
            glassFill = glassFill,
            topHighlightColor = topHighlightColor,
            bottomTintColor = bottomTintColor,
            borderColor = baseStrokeColor,
            strokeWidthPx = strokeWidthPx,
            cornerRadiusPx = 22.toPx.toFloat(),
            bgColor = bgColor,
            blurRadius = blurRadiusSteps,
            blurEnabled = blurEnabled,
            accentColor = accentTint,
            isSurfaceLight = isSurfaceLight,
        )

        installReaderGlassTouchLenses()

        binding.readToolbarHolder.apply {
            background = topDrawable
            elevation = 0f
            clipToOutline = true
        }
        binding.readToolbar.setBackgroundColor(Color.TRANSPARENT)

        binding.readerBottomViewHolder.apply {
            background = bottomDrawable
            elevation = 0f
            clipToOutline = true
        }

        binding.ttsResumeFollowButton.apply {
            background = ttsFollowDrawable
            elevation = 0f
            clipToOutline = true
            setTextColor(if (isSurfaceLight) 0xFF18181B.toInt() else Color.WHITE)
            iconTint = ColorStateList.valueOf(accentTint)
        }

        binding.readerReturnParagraphHolder.apply {
            background = returnParagraphDrawable
            elevation = 0f
            clipToOutline = true
        }
        val returnTextColor = if (isSurfaceLight) 0xFF18181B.toInt() else Color.WHITE
        binding.readerReturnParagraphButton.apply {
            setBackgroundColor(Color.TRANSPARENT)
            setTextColor(returnTextColor)
            iconTint = ColorStateList.valueOf(accentTint)
        }
        binding.readerReturnParagraphDivider.setBackgroundColor(
            if (isSurfaceLight) 0x2618181B else 0x33FFFFFF
        )
        binding.readerReturnParagraphDismiss.imageTintList = ColorStateList.valueOf(
            if (isSurfaceLight) 0xB318181B.toInt() else 0xCCFFFFFF.toInt()
        )

        val foregroundTint = if (isSurfaceLight) 0xFF18181B.toInt() else Color.WHITE
        val subtitleTint = if (isSurfaceLight) 0xFF52525B.toInt() else 0xCCFFFFFF.toInt()
        binding.readToolbar.apply {
            setTitleTextColor(foregroundTint)
            setSubtitleTextColor(subtitleTint)
            setNavigationIconTint(foregroundTint)
        }
        binding.readTranslateToggle.imageTintList = ColorStateList.valueOf(foregroundTint)
        binding.ttsStopTime.setTextColor(foregroundTint)
        val tintList = ColorStateList.valueOf(foregroundTint)
        listOf(
            binding.readActionRotate,
            binding.readActionTts,
            binding.readActionChapters,
            binding.readActionSettings,
            binding.ttsActionBack,
            binding.ttsActionStop,
            binding.ttsActionPausePlay,
            binding.ttsActionForward,
        ).forEach { button ->
            button.imageTintList = tintList
        }
        if (isSystemUiVisible || binding.readerReturnParagraphHolder.isVisible) {
            binding.readToolbarHolder.post { refreshLiquidGlassBackdrops(force = true) }
        }
    }

    override fun onPause() {
        if (sessionStartMs > 0L) {
            val elapsed = (System.currentTimeMillis() - sessionStartMs).coerceIn(0L, 43_200_000L)
            sessionStartMs = 0L
            if (elapsed > 0L) {
                val previous = getKey<Long>(TOTAL_READING_TIME_MS, 0L) ?: 0L
                setKey(TOTAL_READING_TIME_MS, previous + elapsed)
            }
        }
        viewModel.leftApp()
        super.onPause()
    }

    /*private fun pendingPost() {
        binding.readToolbarHolder.post {
            val height = binding.readToolbarHolder.height
            // height cant be 0
            if(height == 0) {
                pendingPost()
                return@post
            }

            if(textAdapter.changeHeight(binding.readToolbarHolder.height + getStatusBarHeight())) {
                updateTextAdapterConfig()
            }
        }
    }*/

    private data class ReaderDialogPalette(
        val surfaceColor: Int,
        val cardFillColor: Int,
        val borderColor: Int,
        val subtleDividerColor: Int,
        val accentColor: Int,
        val activeRowColor: Int,
        val activeRowBorderColor: Int,
        val textColor: Int,
        val mutedTextColor: Int,
        val cornerRadiusPx: Float,
        val isLight: Boolean,
    )

    private fun buildReaderDialogPalette(): ReaderDialogPalette {
        val uiPrefs = com.lagradost.cloudstream4.AppSettings(this).ui
        val bgColor = viewModel.backgroundColor
        val isLightPage = androidx.core.graphics.ColorUtils.calculateLuminance(bgColor) > 0.45
        val baseSurface = if (isLightPage) {
            androidx.core.graphics.ColorUtils.blendARGB(bgColor, 0xFFFAF9F7.toInt(), 0.45f)
        } else {
            androidx.core.graphics.ColorUtils.blendARGB(bgColor, 0xFF141416.toInt(), 0.50f)
        }
        val finalBase = if (uiPrefs.customSurfaceEnabled.get()) {
            androidx.core.graphics.ColorUtils.blendARGB(baseSurface, uiPrefs.customSurfaceColor.get(), 0.45f)
        } else {
            baseSurface
        }
        val isSurfaceLight = androidx.core.graphics.ColorUtils.calculateLuminance(finalBase) > 0.45
        val accent = if (uiPrefs.customAccentEnabled.get()) {
            uiPrefs.customAccentColor.get()
        } else {
            colorFromAttribute(R.attr.colorPrimary)
        }
        val textCol = if (isSurfaceLight) 0xFF18181B.toInt() else 0xFFF4F4F5.toInt()
        val mutedCol = androidx.core.graphics.ColorUtils.setAlphaComponent(textCol, 168)
        val borderAlpha = (maxOf(uiPrefs.glassBorderIntensity.get(), 22).coerceIn(18, 52) / 100f)
        val borderCol = if (uiPrefs.glassAccentGlow.get() || uiPrefs.cardBorderStyle.get() == "glow") {
            androidx.core.graphics.ColorUtils.setAlphaComponent(accent, (borderAlpha * 255f).roundToInt().coerceIn(72, 210))
        } else {
            val neutral = if (isSurfaceLight) 0xFF18181B.toInt() else Color.WHITE
            androidx.core.graphics.ColorUtils.setAlphaComponent(neutral, (borderAlpha * 255f).roundToInt().coerceIn(48, 130))
        }
        val surface = androidx.core.graphics.ColorUtils.setAlphaComponent(finalBase, if (isSurfaceLight) 248 else 242)
        val cardFill = if (isSurfaceLight) {
            androidx.core.graphics.ColorUtils.setAlphaComponent(0xFF18181B.toInt(), 12)
        } else {
            androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 16)
        }
        val divider = if (isSurfaceLight) {
            androidx.core.graphics.ColorUtils.setAlphaComponent(0xFF18181B.toInt(), 20)
        } else {
            androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 24)
        }
        val activeRow = androidx.core.graphics.ColorUtils.setAlphaComponent(accent, if (isSurfaceLight) 38 else 52)
        val activeBorder = androidx.core.graphics.ColorUtils.setAlphaComponent(accent, if (isSurfaceLight) 96 else 128)
        val cornerPx = uiPrefs.glassCornerRadius.get().coerceIn(16, 26).toPx.toFloat()

        return ReaderDialogPalette(
            surfaceColor = surface,
            cardFillColor = cardFill,
            borderColor = borderCol,
            subtleDividerColor = divider,
            accentColor = accent,
            activeRowColor = activeRow,
            activeRowBorderColor = activeBorder,
            textColor = textCol,
            mutedTextColor = mutedCol,
            cornerRadiusPx = cornerPx,
            isLight = isSurfaceLight,
        )
    }

    private fun styleCrystalGlassDialog(dialog: AlertDialog, palette: ReaderDialogPalette) {
        val window = dialog.window ?: return
        val exp = com.lagradost.cloudstream4.compose.ExperimentalCrystalGlass.ENABLED
        val uiPrefs = com.lagradost.cloudstream4.AppSettings(this).ui
        val blurPercent = uiPrefs.glassBlurPercent.get().coerceIn(0, 100)
        val blurEnabled = !uiPrefs.performanceMode.get() && blurPercent > 0
        val insetH = 16.toPx
        val insetV = 28.toPx
        val panelDrawable: android.graphics.drawable.Drawable = if (exp) {
            val baseAlpha = if (blurEnabled) {
                if (palette.isLight) 208 else 196
            } else {
                if (palette.isLight) 244 else 238
            }
            val glassFill = androidx.core.graphics.ColorUtils.setAlphaComponent(palette.surfaceColor, baseAlpha)
            val baseLayer = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = palette.cornerRadiusPx
                setColor(glassFill)
            }
            val sheenLayer = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, if (palette.isLight) 34 else 18),
                    androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, if (palette.isLight) 12 else 8),
                    Color.TRANSPARENT,
                    androidx.core.graphics.ColorUtils.setAlphaComponent(palette.accentColor, 14),
                ),
            ).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = palette.cornerRadiusPx
            }
            val rimLayer = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = palette.cornerRadiusPx
                setColor(Color.TRANSPARENT)
                setStroke(
                    1.toPx,
                    androidx.core.graphics.ColorUtils.setAlphaComponent(
                        Color.WHITE,
                        if (palette.isLight) 112 else 78,
                    ),
                )
            }
            android.graphics.drawable.LayerDrawable(arrayOf(baseLayer, sheenLayer, rimLayer))
        } else {
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = palette.cornerRadiusPx
                setColor(palette.surfaceColor)
                setStroke(1.toPx, palette.borderColor)
            }
        }
        window.setBackgroundDrawable(
            android.graphics.drawable.InsetDrawable(panelDrawable, insetH, insetV, insetH, insetV)
        )
        window.setDimAmount(0.30f)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.setBackgroundBlurRadius(0)
            }
        }
        window.setLayout(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
        )

        dialog.findViewById<android.widget.TextView>(androidx.appcompat.R.id.alertTitle)?.apply {
            setTextColor(palette.textColor)
            textSize = 18f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(paddingLeft, 8.toPx, paddingRight, 6.toPx)
        }

        val btnPadH = 16.toPx
        val btnPadV = 8.toPx
        val btnRadius = 14.toPx.toFloat()

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.apply {
            isAllCaps = false
            setTextColor(
                if (androidx.core.graphics.ColorUtils.calculateLuminance(palette.accentColor) > 0.55) {
                    0xFF18181B.toInt()
                } else {
                    Color.WHITE
                }
            )
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = btnRadius
                setColor(palette.accentColor)
            }
            setPadding(btnPadH, btnPadV, btnPadH, btnPadV)
            (layoutParams as? LinearLayout.LayoutParams)?.apply {
                marginStart = 8.toPx
                layoutParams = this
            }
        }
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.apply {
            isAllCaps = false
            setTextColor(palette.textColor)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = btnRadius
                setColor(palette.cardFillColor)
                setStroke(1.toPx, palette.borderColor)
            }
            setPadding(btnPadH, btnPadV, btnPadH, btnPadV)
        }
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL)?.apply {
            isAllCaps = false
            setTextColor(0xFFF87171.toInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = btnRadius
                setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(0xFFEF4444.toInt(), 28))
                setStroke(1.toPx, androidx.core.graphics.ColorUtils.setAlphaComponent(0xFFEF4444.toInt(), 92))
            }
            setPadding(btnPadH, btnPadV, btnPadH, btnPadV)
        }
        dialog.findViewById<android.widget.TextView>(android.R.id.message)?.setTextColor(palette.textColor)
    }

    private fun styleGlassInput(input: EditText, palette: ReaderDialogPalette) {
        input.setTextColor(palette.textColor)
        input.setHintTextColor(palette.mutedTextColor)
        input.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 12.toPx.toFloat()
            setColor(palette.cardFillColor)
            setStroke(1.toPx, palette.borderColor)
        }
        input.setPadding(14.toPx, 10.toPx, 14.toPx, 10.toPx)
    }

    private fun showGlassAlertDialog(
        builder: AlertDialog.Builder,
        palette: ReaderDialogPalette = buildReaderDialogPalette(),
    ): AlertDialog {
        val dialog = builder.create()
        dialog.show()
        styleCrystalGlassDialog(dialog, palette)
        return dialog
    }

    private fun applyReaderSettingsSheetPalette(
        sheetBinding: ReadBottomSettingsBinding,
        palette: ReaderDialogPalette,
        blurEnabled: Boolean,
    ) {
        val sheetCorner = 28.toPx.toFloat()
        val sheetFill = androidx.core.graphics.ColorUtils.setAlphaComponent(
            palette.surfaceColor,
            if (blurEnabled) 232 else 248,
        )
        sheetBinding.readSettingsRoot.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadii = floatArrayOf(sheetCorner, sheetCorner, sheetCorner, sheetCorner, 0f, 0f, 0f, 0f)
            setColor(sheetFill)
            setStroke(1.toPx, palette.borderColor)
        }
        sheetBinding.readSettingsDragHandle.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 2.toPx.toFloat()
            setColor(
                androidx.core.graphics.ColorUtils.setAlphaComponent(
                    palette.textColor,
                    if (palette.isLight) 68 else 88,
                )
            )
        }

        val readableAccent = when {
            palette.isLight && androidx.core.graphics.ColorUtils.calculateLuminance(palette.accentColor) > 0.42 ->
                androidx.core.graphics.ColorUtils.blendARGB(palette.accentColor, 0xFF18181B.toInt(), 0.45f)
            !palette.isLight && androidx.core.graphics.ColorUtils.calculateLuminance(palette.accentColor) < 0.22 ->
                androidx.core.graphics.ColorUtils.blendARGB(palette.accentColor, Color.WHITE, 0.45f)
            else -> palette.accentColor
        }
        val onAccentColor = if (androidx.core.graphics.ColorUtils.calculateLuminance(palette.accentColor) > 0.55) {
            0xFF18181B.toInt()
        } else {
            Color.WHITE
        }
        val onReadableAccent = if (androidx.core.graphics.ColorUtils.calculateLuminance(readableAccent) > 0.55) {
            0xFF18181B.toInt()
        } else {
            Color.WHITE
        }

        sheetBinding.readSettingsTabs.setSelectedTabIndicatorColor(palette.accentColor)
        sheetBinding.readSettingsTabs.setTabTextColors(palette.mutedTextColor, onAccentColor)

        val checkboxStates = arrayOf(
            intArrayOf(android.R.attr.state_checked),
            intArrayOf(),
        )
        val checkboxColors = intArrayOf(readableAccent, palette.mutedTextColor)
        val checkboxTint = ColorStateList(checkboxStates, checkboxColors)
        val buttonBgTint = ColorStateList.valueOf(palette.cardFillColor)
        val buttonStrokeTint = ColorStateList.valueOf(palette.borderColor)
        val textTint = ColorStateList.valueOf(palette.textColor)
        val primaryBtnBg = ColorStateList.valueOf(palette.accentColor)
        val onPrimaryTint = ColorStateList.valueOf(onAccentColor)
        val accentTint = ColorStateList.valueOf(readableAccent)
        val inactiveTrackTint = ColorStateList.valueOf(
            androidx.core.graphics.ColorUtils.setAlphaComponent(
                palette.textColor,
                if (palette.isLight) 42 else 52,
            )
        )
        val activeTickTint = ColorStateList.valueOf(palette.surfaceColor)
        val inactiveTickTint = ColorStateList.valueOf(palette.mutedTextColor)

        fun tintViewTree(view: View) {
            if (view.id == R.id.read_settings_colors) {
                return
            }
            when (view) {
                is com.google.android.material.checkbox.MaterialCheckBox -> {
                    view.setTextColor(palette.textColor)
                    view.buttonTintList = checkboxTint
                    view.buttonIconTintList = ColorStateList.valueOf(onReadableAccent)
                }
                is com.google.android.material.button.MaterialButton -> {
                    if (view.id == R.id.read_apply_translation) {
                        view.backgroundTintList = primaryBtnBg
                        view.strokeWidth = 0
                        view.setTextColor(onAccentColor)
                        view.iconTint = onPrimaryTint
                    } else {
                        view.backgroundTintList = buttonBgTint
                        view.strokeColor = buttonStrokeTint
                        view.strokeWidth = 1.toPx
                        view.setTextColor(palette.textColor)
                        view.iconTint = textTint
                    }
                    view.rippleColor = ColorStateList.valueOf(
                        androidx.core.graphics.ColorUtils.setAlphaComponent(palette.textColor, 34)
                    )
                }
                is com.google.android.material.slider.Slider -> {
                    view.trackActiveTintList = accentTint
                    view.thumbTintList = accentTint
                    view.trackInactiveTintList = inactiveTrackTint
                    view.tickActiveTintList = activeTickTint
                    view.tickInactiveTintList = inactiveTickTint
                }
                is android.widget.ImageView -> {
                    view.imageTintList = textTint
                }
                is android.widget.TextView -> {
                    val label = view.text?.toString().orEmpty()
                    val isSectionHeader = label.isNotEmpty() &&
                        label == label.uppercase(Locale.ROOT) &&
                        label.any { it.isLetter() } &&
                        view.textSize <= 12.5f * resources.displayMetrics.scaledDensity
                    when {
                        view.id == R.id.read_settings_reading_time ||
                            view.id == R.id.read_translation_engine_label -> view.setTextColor(palette.mutedTextColor)
                        isSectionHeader -> view.setTextColor(readableAccent)
                        else -> view.setTextColor(palette.textColor)
                    }
                }
                is android.view.ViewGroup -> {
                    for (i in 0 until view.childCount) {
                        tintViewTree(view.getChildAt(i))
                    }
                }
                else -> {
                    val lp = view.layoutParams
                    if (lp != null && lp.height in 1..2.toPx) {
                        view.alpha = 1f
                        view.setBackgroundColor(palette.subtleDividerColor)
                    }
                }
            }
        }

        tintViewTree(sheetBinding.tabSettingsContainer)
        tintViewTree(sheetBinding.tabTranslationContainer)
        tintViewTree(sheetBinding.tabVoiceContainer)
        tintViewTree(sheetBinding.tabTextContainer)
    }

    private fun showTextReplacements() {
        val currentBookKey = viewModel.getCurrentBookReplacementKey()
        val palette = buildReaderDialogPalette()

        fun makeGlassInput(hintText: String, initialValue: String): EditText {
            return EditText(this).apply {
                hint = hintText
                setTextColor(palette.textColor)
                setHintTextColor(palette.mutedTextColor)
                setSingleLine(false)
                minLines = 1
                textSize = 15f
                setText(initialValue)
                setPadding(14.toPx, 12.toPx, 14.toPx, 12.toPx)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 14.toPx.toFloat()
                    setColor(palette.cardFillColor)
                    setStroke(1.toPx, palette.borderColor)
                }
            }
        }

        fun editRule(existingRule: TextReplacementRule? = null, existingIndexInAll: Int? = null) {
            val allRules = viewModel.getTextReplacements()
            val findInput = makeGlassInput("Word or phrase to find", existingRule?.find.orEmpty())
            val replaceInput = makeGlassInput("Replace it with", existingRule?.replace.orEmpty())

            val scopeLabel = android.widget.TextView(this).apply {
                text = "APPLY SCOPE"
                textSize = 11.5f
                setTextColor(palette.accentColor)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding(2.toPx, 14.toPx, 0, 4.toPx)
            }
            val scopeGlobalId = View.generateViewId()
            val scopeNovelId = View.generateViewId()
            val radioTint = ColorStateList(
                arrayOf(
                    intArrayOf(android.R.attr.state_checked),
                    intArrayOf(-android.R.attr.state_checked),
                ),
                intArrayOf(palette.accentColor, palette.mutedTextColor),
            )
            val scopeGroup = RadioGroup(this).apply {
                orientation = RadioGroup.VERTICAL
                addView(RadioButton(this@ReadActivity2).apply {
                    id = scopeGlobalId
                    text = "All novels (global)"
                    setTextColor(palette.textColor)
                    buttonTintList = radioTint
                    setPadding(6.toPx, 6.toPx, 6.toPx, 6.toPx)
                })
                if (currentBookKey != null) {
                    addView(RadioButton(this@ReadActivity2).apply {
                        id = scopeNovelId
                        text = "This novel only"
                        setTextColor(palette.textColor)
                        buttonTintList = radioTint
                        setPadding(6.toPx, 6.toPx, 6.toPx, 6.toPx)
                    })
                }
                val isCurrentlyNovelScoped = existingRule?.scopeBookKey != null && currentBookKey != null
                check(if (isCurrentlyNovelScoped) scopeNovelId else scopeGlobalId)
            }
            val container = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                val side = 20.toPx
                setPadding(side, 8.toPx, side, 6.toPx)
                addView(findInput, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ))
                addView(replaceInput, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = 10.toPx })
                addView(scopeLabel, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ))
                addView(scopeGroup, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ))
            }
            val dialog = AlertDialog.Builder(this, R.style.AlertDialogCustom)
                .setTitle(if (existingRule == null) "Add text replacement" else "Edit text replacement")
                .setView(container)
                .setPositiveButton(if (existingRule == null) "Add" else "Save", null)
                .setNegativeButton("Cancel", null)
                .apply {
                    if (existingRule != null) setNeutralButton("Delete", null)
                }
                .create()
            dialog.setOnShowListener {
                styleCrystalGlassDialog(dialog, palette)
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                    val find = findInput.text?.toString().orEmpty()
                    val replacement = replaceInput.text?.toString().orEmpty()
                    if (find.isBlank()) {
                        findInput.error = "Enter a word or phrase"
                        return@setOnClickListener
                    }
                    val chosenScope = if (currentBookKey != null && scopeGroup.checkedRadioButtonId == scopeNovelId) {
                        currentBookKey
                    } else {
                        null
                    }
                    val newRule = TextReplacementRule(find, replacement, chosenScope)
                    val updated = allRules.toMutableList()
                    if (existingIndexInAll == null || existingIndexInAll !in updated.indices) {
                        updated.add(newRule)
                    } else {
                        updated[existingIndexInAll] = newRule
                    }
                    viewModel.saveTextReplacements(updated)
                    dialog.dismiss()
                }
                if (existingRule != null && existingIndexInAll != null) {
                    dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                        viewModel.saveTextReplacements(
                            allRules.filterIndexed { index, _ -> index != existingIndexInAll }
                        )
                        dialog.dismiss()
                    }
                }
            }
            dialog.show()
        }

        val allRules = viewModel.getTextReplacements()
        val visibleIndexed = allRules.withIndex().filter { (_, rule) ->
            rule.scopeBookKey == null ||
                (currentBookKey != null && rule.scopeBookKey.equals(currentBookKey, ignoreCase = true))
        }
        val adapter = object : ArrayAdapter<IndexedValue<TextReplacementRule>>(
            this,
            android.R.layout.simple_list_item_1,
            visibleIndexed,
        ) {
            override fun getView(
                position: Int,
                convertView: View?,
                parent: android.view.ViewGroup,
            ): View {
                val entry = getItem(position)
                val row = (convertView as? LinearLayout) ?: LinearLayout(this@ReadActivity2).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(18.toPx, 8.toPx, 18.toPx, 8.toPx)
                    layoutParams = AbsListView.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                    )
                }
                row.removeAllViews()
                if (entry != null) {
                    val card = LinearLayout(this@ReadActivity2).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(14.toPx, 10.toPx, 14.toPx, 10.toPx)
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = 14.toPx.toFloat()
                            setColor(palette.cardFillColor)
                            setStroke(1.toPx, palette.subtleDividerColor)
                        }
                        val badgeText = if (entry.value.scopeBookKey != null) "This novel" else "Global"
                        addView(android.widget.TextView(this@ReadActivity2).apply {
                            text = badgeText.uppercase(Locale.ROOT)
                            textSize = 10.5f
                            setTypeface(typeface, android.graphics.Typeface.BOLD)
                            setTextColor(palette.accentColor)
                        })
                        addView(android.widget.TextView(this@ReadActivity2).apply {
                            text = "${entry.value.find}  →  ${entry.value.replace}"
                            textSize = 14.5f
                            setTextColor(palette.textColor)
                            setPadding(0, 3.toPx, 0, 0)
                        })
                    }
                    row.addView(card, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ))
                }
                return row
            }
        }
        val listDialogBuilder = AlertDialog.Builder(this, R.style.AlertDialogCustom)
            .setTitle("Custom text replacements")
            .setPositiveButton("Add new") { _, _ -> editRule() }
            .setNegativeButton("Close", null)
        if (visibleIndexed.isEmpty()) {
            listDialogBuilder.setMessage("No rules yet. Tap Add new to fix recurring words instantly without restarting.")
        } else {
            listDialogBuilder.setAdapter(adapter) { _, which ->
                val target = visibleIndexed.getOrNull(which) ?: return@setAdapter
                editRule(target.value, target.index)
            }
        }
        val listDialog = listDialogBuilder.create()
        listDialog.setOnShowListener {
            styleCrystalGlassDialog(listDialog, palette)
            listDialog.listView?.apply {
                divider = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
                dividerHeight = 0
                setPadding(0, 4.toPx, 0, 8.toPx)
                clipToPadding = false
            }
        }
        listDialog.show()
    }

    private fun showFonts() {
        val builder =
            AlertDialog.Builder(this, R.style.AlertDialogCustom).setView(R.layout.font_bottom_sheet)

        val dialog = builder.create()
        dialog.show()

        val res = dialog.findViewById<RecyclerView>(R.id.sort_click)!!

        val customFonts = File(filesDir, "reader-fonts").listFiles()
            ?.filter { it.isFile && it.extension.lowercase(Locale.ROOT) in setOf("ttf", "otf", "ttc", "otc") }
            .orEmpty()
        val fonts = systemFonts.toList() + customFonts
        val items = listOf(FontFile(null)) + fonts.map { FontFile(it) }

        val currentName = getKey(EPUB_FONT) ?: ""
        val storingIndex = items.indexOfFirst { (it.file?.name ?: "") == currentName }

        val adapter = FontAdapter(this, storingIndex) { file ->
            viewModel.textFont = file.file?.name ?: ""
            dialog.dismiss()
        }
        res.adapter = adapter
        adapter.submitIncomparableList(items)
        res.scrollToPosition(storingIndex)
    }

    /*  private fun updateTimeText() {
          val string = if (viewModel.time12H) "hh:mm a" else "HH:mm"

          val currentTime: String = SimpleDateFormat(string, Locale.getDefault()).format(Date())

          binding.readTime.text = currentTime
          binding.readTime.postDelayed({ -> updateTimeText() }, 1000)
      }*/
    private var topBarHeight by Delegates.notNull<Int>()


    private var currentOverScrollValue = 0.0f

    private fun setProgressOfOverscroll(index: Int, progress: Float) {
        val id = generateId(5, index, 0, 0)
        ((binding.realText.findViewHolderForItemId(id) as? ViewHolderState<*>)?.view as? SingleOverscrollChapterBinding)?.let {
            it.progress.max = 10000
            it.progress.progress = (progress.absoluteValue * 10000.0f).toInt()
            it.progress.alpha = if (progress.absoluteValue > 0.05f) 1.0f else 0.0f
        }
    }

    private var currentOverScroll: Float
        get() = currentOverScrollValue
        set(value) {
            currentOverScrollValue = if (
                viewModel.readerType != ReadingType.OVERSCROLL_SCROLL ||
                viewModel.shouldLockChapterDuringTts()
            ) {
                0.0f
            } else {
                val setTo = value.coerceIn(-1.0f, 1.0f)
                if (setTo == 0.0f) {
                    setProgressOfOverscroll(viewModel.currentIndex + 1, setTo)
                    setProgressOfOverscroll(viewModel.currentIndex - 1, setTo)
                    if (currentOverScrollValue > 0.9) {
                        viewModel.seekToChapter(viewModel.currentIndex - 1)
                    } else if (currentOverScrollValue < -0.9) {
                        viewModel.seekToChapter(viewModel.currentIndex + 1)
                    }
                } else {
                    setProgressOfOverscroll(
                        viewModel.currentIndex + if (setTo < 0.0f) 1 else -1,
                        setTo
                    )
                }
                setTo
            }
            // binding.realText.alpha = (1.0f - currentOverScrollValue.absoluteValue)


            //  val nextId = generateId(5, viewModel.currentIndex+1,0,0)
            //  val prevId = generateId(5, viewModel.currentIndex-1,0,0)


            // binding.realText.translationY =
            //     overscrollMaxTranslation * currentOverScrollValue //alpha = (1.0f - currentOverScrollValue.absoluteValue)
        }

    override fun onDestroy() {
        viewModel.stopTTS()
        if (isFinishing) {
            QuickStreamSessionStore.release(
                intent?.getStringExtra(QUICK_STREAM_SESSION_EXTRA),
                applicationContext
            )
        }
        topFrostedDrawable?.release()
        topFrostedDrawable = null
        bottomFrostedDrawable?.release()
        bottomFrostedDrawable = null
        ttsFollowFrostedDrawable?.release()
        ttsFollowFrostedDrawable = null
        returnParagraphFrostedDrawable?.release()
        returnParagraphFrostedDrawable = null
        dictionaryTts?.stop()
        dictionaryTts?.shutdown()
        dictionaryTts = null
        dictionaryTtsReady = false
        if (isBatteryReceiverRegistered) {
            runCatching { this.unregisterReceiver(mBatInfoReceiver) }
            isBatteryReceiverRegistered = false
        }
        super.onDestroy()
    }

    fun Slider.setValueRounded(value: Float) {
        this.value = (value.coerceIn(this.valueFrom, this.valueTo) / this.stepSize).roundToInt()
            .toFloat() * this.stepSize
    }


    @SuppressLint("ClickableViewAccessibility", "SetTextI18n")
    override fun onCreate(savedInstanceState: Bundle?) {
        CommonActivity.loadThemes(this)
        super.onCreate(savedInstanceState)
        readActivity = this
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = ReadMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    kill()
                }
            },
        )

        val baseOverlayHorizontalPadding = 20.toPx
        ViewCompat.setOnApplyWindowInsetsListener(binding.readerContainer) { _, insets ->
            val topCutout = insets.getInsetsIgnoringVisibility(
                WindowInsetsCompat.Type.displayCutout()
            ).top
            binding.readTopItem.layoutParams?.let { topParams ->
                if (topParams.height != topCutout) {
                    topParams.height = topCutout
                    binding.readTopItem.layoutParams = topParams
                }
            }

            val bottomAndSideInsets = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            lastOverlayBottomInset = bottomAndSideInsets.bottom
            lastOverlayLeftInset = bottomAndSideInsets.left
            lastOverlayRightInset = bottomAndSideInsets.right
            syncBottomReaderInset()
            insets
        }
        binding.readToolbarHolder.clipToOutline = true
        binding.readerBottomViewHolder.clipToOutline = true
        applyLiquidGlassChrome(viewModel.backgroundColor)
        binding.readOverlay.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            syncBottomReaderInset()
        }
        binding.readerProgressContainer.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            syncBottomReaderInset()
        }

        ViewCompat.setOnApplyWindowInsetsListener(binding.readToolbarHolder) { v, insets ->
            val barInsets = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val params = v.layoutParams as android.view.ViewGroup.MarginLayoutParams
            val targetTop = barInsets.top + 12.toPx
            val targetLeft = 16.toPx + barInsets.left
            val targetRight = 16.toPx + barInsets.right
            if (params.topMargin != targetTop ||
                params.leftMargin != targetLeft ||
                params.rightMargin != targetRight
            ) {
                params.topMargin = targetTop
                params.leftMargin = targetLeft
                params.rightMargin = targetRight
                v.layoutParams = params
            }
            insets
        }

        ViewCompat.setOnApplyWindowInsetsListener(binding.readerBottomViewHolder) { v, insets ->
            val barInsets = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val params = v.layoutParams as android.view.ViewGroup.MarginLayoutParams
            val targetBottom = 24.toPx + barInsets.bottom
            val targetLeft = 24.toPx + barInsets.left
            val targetRight = 24.toPx + barInsets.right
            if (params.bottomMargin != targetBottom ||
                params.leftMargin != targetLeft ||
                params.rightMargin != targetRight
            ) {
                params.bottomMargin = targetBottom
                params.leftMargin = targetLeft
                params.rightMargin = targetRight
                v.layoutParams = params
            }
            insets
        }

        ViewCompat.requestApplyInsets(binding.root)

        binding.readOverflowProgress.apply {
            isIndeterminate = false
            isVisible = false
            max = 1000
            progress = 0
        }

        registerBattery()
        binding.readBattery.isVisible = viewModel.showBattery
        binding.readTimeClock.isVisible = viewModel.showTime

        // Reader loading is started after all views, adapters, layout managers and
        // observers have been installed. Previously a very fast cached chapter could
        // finish while onCreate was still assembling the RecyclerView.
        topBarHeight = 64.toPx + getStatusBarHeight() + 12.toPx
        textAdapter = TextAdapter(
            viewModel,
            TextConfig(
                toolbarHeight = topBarHeight,
                defaultFont = binding.readText.typeface,
                textColor = viewModel.textColor,
                textSize = viewModel.textSize,
                textFont = viewModel.textFont,
                customFontsDirectory = File(filesDir, "reader-fonts"),
                backgroundColor = viewModel.backgroundColor,
                bionicReading = viewModel.bionicReading,
                isTextSelectable = viewModel.isTextSelectable,
                verticalPadding = viewModel.textVerticalPadding,
            ).also { config ->
                updateOtherTextConfig(config)
            }
        ).apply {
            setHasStableIds(true)
            selectionCallbacks = TextAdapter.SelectionActionCallbacks(
                onDefineWord = { selected ->
                    showDictionaryDialog(selected)
                },
                onBookmarkPassage = { selected, chIdx, charOffset ->
                    val title = viewModel.getCurrentBookTitle()
                    val novelKey = viewModel.getCurrentBookNovelKey()
                    val chTitle = viewModel.getCurrentChapterTitleString(this@ReadActivity2, chIdx)
                    ReaderIntelligenceStore.addOrUpdateBookmark(
                        context = this@ReadActivity2,
                        novelKey = novelKey,
                        novelTitle = title,
                        chapterIndex = chIdx,
                        chapterTitle = chTitle,
                        charOffset = charOffset,
                        snippet = selected,
                    )
                    showToast("Passage bookmarked")
                },
                onTranslate = { selected ->
                    showTranslateSelectionDialog(selected)
                },
            )
        }

        // List diffs can finish after the loading observer's first visibility update.
        // Recalculate once the RecyclerView has applied the new chapter rows.
        textAdapter.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
            private fun refreshProgressAfterLayout() {
                binding.realText.post { updateChapterReadingProgress() }
            }

            override fun onChanged() = refreshProgressAfterLayout()
            override fun onItemRangeChanged(positionStart: Int, itemCount: Int) =
                refreshProgressAfterLayout()
            override fun onItemRangeInserted(positionStart: Int, itemCount: Int) =
                refreshProgressAfterLayout()
            override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) =
                refreshProgressAfterLayout()
        })

        binding.readToolbar.apply {
            setNavigationIcon(R.drawable.ic_baseline_arrow_back_24)
            setNavigationOnClickListener {
                this@ReadActivity2.onBackPressed()
            }
        }

        observe(viewModel.paddingHorizontalLive) {
            updatePadding()
        }

        observe(viewModel.paddingVerticalLive) {
            updatePadding()
        }


        //observe(viewModel.time12HLive) { time12H ->
        //    binding.readTimeClock.is24HourModeEnabled = !time12H
        //}

        observe(viewModel.backgroundColorLive) { color ->
            binding.root.setBackgroundColor(color)
            binding.readOverlay.setBackgroundColor(color)
            applyLiquidGlassChrome(color)
            if (textAdapter.changeBackgroundColor(color)) {
                updateTextAdapterConfig()
            }
        }

        observe(viewModel.textVerticalPaddingLive) { padding ->
            if (textAdapter.changeTextVerticalPadding(padding)) {
                updateTextAdapterConfig()
            }
        }


        observe(viewModel.bionicReadingLive) { color ->
            if (textAdapter.changeBionicReading(color)) {
                updateTextAdapterConfig()
            }
        }
        observe(viewModel.isTextSelectableLive) { isTextSelectable ->
            if (textAdapter.changeTextSelectable(isTextSelectable)) {
                updateTextAdapterConfig()
            }
        }

        observe(viewModel.showBatteryLive) { show ->
            binding.readBattery.isVisible = show
            if (show) {
                refreshBatteryDisplay()
            }
            updateBottomOverlayVisibility()
        }

        observe(viewModel.showTimeLive) { show ->
            binding.readTimeClock.isVisible = show
            updateBottomOverlayVisibility()
        }

        observe(viewModel.showReaderProgressLive) {
            updateBottomOverlayVisibility()
        }

        observe(viewModel.progressWholeBookLive) {
            updateChapterReadingProgress()
        }

        observe(viewModel.progressHeightDpLive) {
            syncBottomReaderInset()
            if (::textAdapter.isInitialized) {
                updateOtherTextConfig(textAdapter.config)
            }
        }

        observe(viewModel.progressRoundedLive) {
            if (::textAdapter.isInitialized) {
                updateOtherTextConfig(textAdapter.config)
            }
        }

        observe(viewModel.progressColorLive) {
            if (::textAdapter.isInitialized) {
                updateOtherTextConfig(textAdapter.config)
            }
        }

        observe(viewModel.autoScrollEnabledLive) {
            updateAutoScrollLoop()
        }

        observe(viewModel.isTranslationActiveLive) { active ->
            binding.readTranslateToggle.isVisible = active == true
        }

        observe(viewModel.isShowingOriginalLive) { isOriginal ->
            binding.readTranslateToggle.alpha = if (isOriginal == true) 0.55f else 1.0f
        }

        binding.readTranslateToggle.setOnClickListener {
            viewModel.toggleShowOriginal()
        }

        observe(viewModel.screenAwakeLive) { awake ->
            if (awake)
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        observe(viewModel.textSizeLive) { size ->
            if (textAdapter.changeSize(size)) {
                updateTextAdapterConfig()
                postDesired(binding.realText)
            }
        }

        observe(viewModel.textColorLive) { color ->
            if (textAdapter.changeColor(color)) {
                updateTextAdapterConfig()
            }
        }

        observe(viewModel.textFontLive) { font ->
            if (textAdapter.changeFont(font)) {
                updateTextAdapterConfig()
            }
        }

        textLayoutManager = object : LinearLayoutManager(binding.realText.context) {
            override fun scrollVerticallyBy(
                dy: Int,
                recycler: RecyclerView.Recycler?,
                state: RecyclerView.State?,
            ): Int {
                val clampedDy = clampTtsPreScrollDy(dy)
                if (clampedDy == 0) return 0
                return super.scrollVerticallyBy(clampedDy, recycler, state)
            }
        }

        binding.ttsResumeFollowButton.isVisible = false
        binding.readerReturnParagraphHolder.isVisible = false
        binding.readerReturnParagraphButton.setOnClickListener {
            returnAnchorDismissed = true
            binding.readerReturnParagraphHolder.isVisible = false
            viewModel.returnToSavedParagraph()
        }
        binding.readerReturnParagraphDismiss.setOnClickListener {
            returnAnchorDismissed = true
            binding.readerReturnParagraphHolder.isVisible = false
        }

        binding.ttsActionPausePlay.setOnClickListener {
            viewModel.pausePlayTTS()
            if (viewModel.isTtsPauseLockMatchActive()) {
                binding.realText.post {
                    if (!isFinishing && !isDestroyed) {
                        updateTTSLine(viewModel.ttsLine.value)
                    }
                }
            } else {
                lockTop = null
                lockBottom = null
            }
        }

        binding.ttsActionStop.setOnClickListener {
            lockTop = null
            lockBottom = null
            viewModel.stopTTS()
        }

        binding.readActionTts.setOnClickListener {
            lockTop = null
            lockBottom = null
            viewModel.startTTS()
        }

        binding.ttsActionForward.setOnClickListener {
            lockTop = null
            lockBottom = null
            viewModel.forwardsTTS()
        }

        binding.ttsActionBack.setOnClickListener {
            lockTop = null
            lockBottom = null
            viewModel.backwardsTTS()
        }

        observe(viewModel.orientationLive) { position ->
            val org = OrientationType.fromSpinner(position)
            requestedOrientation = org.flag
            binding.readActionRotate.setImageResource(org.iconRes)

            binding.readActionRotate.apply {
                setOnClickListener {
                    popupMenu(
                        items = OrientationType.entries.map { it.prefValue to it.stringRes },
                        selectedItemId = org.prefValue
                    ) {
                        viewModel.orientation = itemId
                    }
                }
            }
        }

        observeNullable(viewModel.ttsLine) { line ->
            updateTTSLine(line)
        }

        observe(viewModel.title) { title ->
            binding.readToolbar.title = title
        }

        observe(viewModel.chapterTile) { title ->
            binding.readToolbar.subtitle = title.asString(binding.readToolbar.context)
        }

        observe(viewModel.chaptersTitles) { titles ->
            binding.readActionChapters.setOnClickListener {
                val palette = buildReaderDialogPalette()
                val rawCurrent = viewModel.desiredIndex?.index ?: viewModel.currentIndex
                val currentChapter = rawCurrent.takeIf { it in titles.indices }
                val validChapter = currentChapter != null

                val headerView = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(20.toPx, 18.toPx, 20.toPx, 12.toPx)
                    addView(android.widget.TextView(this@ReadActivity2).apply {
                        text = if (currentChapter != null) {
                            titles[currentChapter].asString(this@ReadActivity2)
                        } else {
                            getString(R.string.select_chapter)
                        }
                        setTextColor(palette.textColor)
                        textSize = 17.5f
                        setTypeface(typeface, android.graphics.Typeface.BOLD)
                        maxLines = 2
                        ellipsize = android.text.TextUtils.TruncateAt.END
                    })
                    addView(android.widget.TextView(this@ReadActivity2).apply {
                        text = if (currentChapter != null) {
                            "Chapter ${currentChapter + 1} of ${titles.size}"
                        } else {
                            "${titles.size} chapters"
                        }
                        setTextColor(palette.accentColor)
                        textSize = 12.5f
                        setTypeface(typeface, android.graphics.Typeface.BOLD)
                        setPadding(0, 3.toPx, 0, 0)
                    })
                    addView(View(this@ReadActivity2).apply {
                        setBackgroundColor(palette.subtleDividerColor)
                    }, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        1.toPx,
                    ).apply { topMargin = 12.toPx })
                }

                val chapterLabels = titles.map { it.asString(this) }
                val arrayAdapter = object : ArrayAdapter<String>(
                    this,
                    R.layout.chapter_select_dialog,
                    chapterLabels,
                ) {
                    override fun getView(
                        position: Int,
                        convertView: View?,
                        parent: android.view.ViewGroup,
                    ): View {
                        val row = super.getView(position, convertView, parent) as android.widget.TextView
                        val isCurrent = currentChapter != null && position == currentChapter
                        row.setTextColor(if (isCurrent) palette.accentColor else palette.textColor)
                        row.setTypeface(
                            null,
                            if (isCurrent) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL,
                        )
                        row.background = if (isCurrent) {
                            GradientDrawable().apply {
                                shape = GradientDrawable.RECTANGLE
                                cornerRadius = 14.toPx.toFloat()
                                setColor(palette.activeRowColor)
                                setStroke(1.toPx, palette.activeRowBorderColor)
                            }
                        } else {
                            GradientDrawable().apply {
                                shape = GradientDrawable.RECTANGLE
                                cornerRadius = 14.toPx.toFloat()
                                setColor(Color.TRANSPARENT)
                            }
                        }
                        val sidePad = 14.toPx
                        row.setPadding(sidePad, 12.toPx, sidePad, 12.toPx)
                        return row
                    }
                }

                val container = FrameLayout(this)
                val maxListHeight = (resources.displayMetrics.heightPixels * 0.62f).roundToInt()

                val listView = android.widget.ListView(this).apply {
                    adapter = arrayAdapter
                    choiceMode = AbsListView.CHOICE_MODE_SINGLE
                    divider = android.graphics.drawable.ColorDrawable(palette.subtleDividerColor)
                    dividerHeight = 1.toPx
                    setPadding(12.toPx, 4.toPx, 32.toPx, 8.toPx)
                    clipToPadding = false
                    isVerticalScrollBarEnabled = false
                    isFastScrollEnabled = false
                }
                container.addView(
                    listView,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        maxListHeight,
                    ),
                )

                val trackMarginV = 10.toPx
                val railWidth = 34.toPx
                val thumbIdleWidth = 7.toPx
                val thumbActiveWidth = 11.toPx
                val thumbHeight = 46.toPx

                val trackView = View(this).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 4.toPx.toFloat()
                        setColor(palette.subtleDividerColor)
                    }
                }

                val thumbDrawable = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 12.toPx.toFloat()
                    setColor(palette.accentColor)
                    setStroke(1.toPx, palette.activeRowBorderColor)
                }

                val thumbView = View(this).apply {
                    background = thumbDrawable
                    alpha = 0.88f
                }

                val rail = FrameLayout(this).apply {
                    visibility = if (chapterLabels.size > 1) View.VISIBLE else View.GONE
                    isClickable = true
                    isFocusable = true
                    contentDescription = "Scroll chapters"
                    addView(
                        trackView,
                        FrameLayout.LayoutParams(
                            3.toPx,
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            android.view.Gravity.CENTER_HORIZONTAL,
                        ),
                    )
                    addView(
                        thumbView,
                        FrameLayout.LayoutParams(
                            thumbIdleWidth,
                            thumbHeight,
                            android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.TOP,
                        ),
                    )
                }
                container.addView(
                    rail,
                    FrameLayout.LayoutParams(
                        railWidth,
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        android.view.Gravity.END,
                    ).apply {
                        topMargin = trackMarginV
                        bottomMargin = trackMarginV
                        marginEnd = 4.toPx
                    },
                )

                val bubbleView = android.widget.TextView(this).apply {
                    visibility = View.GONE
                    alpha = 0f
                    setTextColor(palette.textColor)
                    textSize = 12.5f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    maxWidth = 220.toPx
                    setPadding(12.toPx, 7.toPx, 12.toPx, 7.toPx)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 14.toPx.toFloat()
                        setColor(palette.surfaceColor)
                        setStroke(1.toPx, palette.accentColor)
                    }
                    elevation = 6.toPx.toFloat()
                }
                container.addView(
                    bubbleView,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        android.view.Gravity.END or android.view.Gravity.TOP,
                    ).apply {
                        topMargin = trackMarginV
                        marginEnd = railWidth + 10.toPx
                    },
                )

                var isDraggingThumb = false

                fun updateThumbAndBubble(targetFraction: Float, showBubbleForIndex: Int? = null) {
                    val usableHeight = (rail.height - thumbHeight).coerceAtLeast(1)
                    val thumbTop = (targetFraction.coerceIn(0f, 1f) * usableHeight)
                    thumbView.translationY = thumbTop
                    if (showBubbleForIndex != null && chapterLabels.isNotEmpty()) {
                        val safeIdx = showBubbleForIndex.coerceIn(0, chapterLabels.lastIndex)
                        val titleSnippet = chapterLabels[safeIdx].take(26)
                        bubbleView.text = "${safeIdx + 1}/${chapterLabels.size} · $titleSnippet"
                        val measuredBubbleH = bubbleView.height.takeIf { it > 0 } ?: 32.toPx
                        val bubbleTop = (thumbTop + (thumbHeight - measuredBubbleH) / 2f)
                            .coerceIn(0f, (rail.height - measuredBubbleH).coerceAtLeast(0).toFloat())
                        bubbleView.translationY = bubbleTop
                        if (bubbleView.visibility != View.VISIBLE) {
                            bubbleView.visibility = View.VISIBLE
                            bubbleView.animate().alpha(1f).setDuration(90L).start()
                        }
                    }
                }

                fun syncThumbFromList() {
                    if (isDraggingThumb || chapterLabels.size <= 1 || rail.height <= 0) return
                    val first = listView.firstVisiblePosition
                    val visible = listView.childCount
                    val maxFirst = (chapterLabels.size - visible).coerceAtLeast(1)
                    val frac = (first.toFloat() / maxFirst.toFloat()).coerceIn(0f, 1f)
                    updateThumbAndBubble(frac)
                }

                listView.setOnScrollListener(object : AbsListView.OnScrollListener {
                    override fun onScrollStateChanged(view: AbsListView?, scrollState: Int) {}
                    override fun onScroll(
                        view: AbsListView?,
                        firstVisibleItem: Int,
                        visibleItemCount: Int,
                        totalItemCount: Int,
                    ) {
                        syncThumbFromList()
                    }
                })

                rail.setOnTouchListener { view, event ->
                    if (chapterLabels.size <= 1) return@setOnTouchListener false
                    val usableHeight = (view.height - thumbHeight).coerceAtLeast(1).toFloat()
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                            view.parent?.requestDisallowInterceptTouchEvent(true)
                            isDraggingThumb = true
                            val clampedY = (event.y - thumbHeight / 2f).coerceIn(0f, usableHeight)
                            val frac = (clampedY / usableHeight).coerceIn(0f, 1f)
                            val targetIdx = mapScrubYToChapterIndex(clampedY, usableHeight, chapterLabels.size)
                            val lp = thumbView.layoutParams as FrameLayout.LayoutParams
                            if (lp.width != thumbActiveWidth) {
                                lp.width = thumbActiveWidth
                                thumbView.layoutParams = lp
                                thumbView.alpha = 1f
                            }
                            listView.setSelectionFromTop(targetIdx, 0)
                            updateThumbAndBubble(frac, showBubbleForIndex = targetIdx)
                            true
                        }

                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            isDraggingThumb = false
                            val lp = thumbView.layoutParams as FrameLayout.LayoutParams
                            if (lp.width != thumbIdleWidth) {
                                lp.width = thumbIdleWidth
                                thumbView.layoutParams = lp
                                thumbView.alpha = 0.88f
                            }
                            bubbleView.animate()
                                .alpha(0f)
                                .setDuration(180L)
                                .withEndAction { bubbleView.visibility = View.GONE }
                                .start()
                            view.performClick()
                            true
                        }

                        else -> false
                    }
                }

                val dialog = AlertDialog.Builder(this, R.style.AlertDialogCustom)
                    .setCustomTitle(headerView)
                    .setView(container)
                    .setNegativeButton(R.string.cancel) { d, _ -> d.dismiss() }
                    .create()

                listView.setOnItemClickListener { _, _, which, _ ->
                    dialog.dismiss()
                    viewModel.seekToChapter(which)
                }

                fun centerOnCurrentChapter() {
                    if (currentChapter == null) {
                        syncThumbFromList()
                        return
                    }
                    val offset = resolveChapterPickerScrollOffset(
                        listHeightPx = listView.height,
                        rowHeightPx = 56.toPx,
                    )
                    listView.setItemChecked(currentChapter, true)
                    listView.setSelectionFromTop(currentChapter, offset)
                    listView.post { syncThumbFromList() }
                }

                dialog.setOnShowListener {
                    styleCrystalGlassDialog(dialog, palette)
                    if (currentChapter != null) {
                        listView.setItemChecked(currentChapter, true)
                    }
                    // Wait until ListView has real measured height so AlertDialog layout never resets to index 0.
                    var didScrollInitial = false
                    val layoutListener = object : android.view.ViewTreeObserver.OnGlobalLayoutListener {
                        override fun onGlobalLayout() {
                            if (listView.height > 0 && !didScrollInitial) {
                                didScrollInitial = true
                                listView.viewTreeObserver.removeOnGlobalLayoutListener(this)
                                centerOnCurrentChapter()
                            }
                        }
                    }
                    listView.viewTreeObserver.addOnGlobalLayoutListener(layoutListener)
                    listView.post {
                        if (listView.height > 0 && !didScrollInitial) {
                            didScrollInitial = true
                            listView.viewTreeObserver.removeOnGlobalLayoutListener(layoutListener)
                            centerOnCurrentChapter()
                        }
                    }
                }
                dialog.show()
            }
        }

        /*binding.readToolbar.setOnMenuItemClickListener {
            TimePickerDialog(
                binding.readToolbar.context,
                { _, hourOfDay, minute -> println("TIME PICKED: $hourOfDay , $minute") },
                Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
                Calendar.getInstance().get(Calendar.MINUTE),
                true
            )
            true
        }*/

        observe(viewModel.ttsStatus) { status ->
            val isTTSRunning = status != TTSHelper.TTSStatus.IsStopped

            /*if (isTTSRunning) {
                binding.readToolbar.inflateMenu(R.menu.sleep_timer)
            } else {
                binding.readToolbar.menu.clear()
            }*/

            binding.readerBottomView.isGone = isTTSRunning
            binding.readerBottomViewTts.isVisible = isTTSRunning
            binding.ttsActionPausePlay.setImageResource(
                when (status) {
                    TTSHelper.TTSStatus.IsPaused -> R.drawable.ic_baseline_play_arrow_24
                    TTSHelper.TTSStatus.IsRunning -> R.drawable.ic_baseline_pause_24
                    TTSHelper.TTSStatus.IsStopped -> R.drawable.ic_baseline_play_arrow_24
                }
            )
            if (viewModel.isTtsPauseLockMatchActive() &&
                viewModel.effectiveTtsScrollModeNow() != TtsScrollMode.MANUAL
            ) {
                binding.realText.post {
                    if (!isFinishing && !isDestroyed) {
                        updateTTSLine(viewModel.ttsLine.value)
                    }
                }
            } else {
                lockTop = null
                lockBottom = null
            }
            if (isSystemUiVisible || binding.readerReturnParagraphHolder.isVisible) {
                binding.readerBottomViewHolder.post { refreshLiquidGlassBackdrops(force = true) }
            }
            updateReturnParagraphButtonVisibility()
        }

        binding.apply {
            realText.setOnClickListener {
                viewModel.switchVisibility()
            }
            readToolbar.setOnClickListener {
                viewModel.switchVisibility()
            }
            readerLinContainer.setOnClickListener {
                viewModel.switchVisibility()
            }
        }

        observe(viewModel.bottomVisibility) { visibility ->
            if (visibility) {
                showSystemUI()
                // here we actually do not want to fix the tts bug, as it will cause a bad behavior
                // when the text is very low
            } else {
                hideSystemUI()
                // otherwise we have a shitty bug with tts locking range
                binding.root.post {
                    if (viewModel.ttsLock) {
                        updateTTSLine(viewModel.ttsLine.value)
                    }
                }
            }
        }

        var last: Resource<Boolean> = Resource.Loading() // very dirty
        observe(viewModel.loadingStatus) { loading ->
            val different = last != loading
            last = loading
            when (loading) {
                is Resource.Success -> {
                    binding.readLoading.isVisible = false
                    binding.readFail.isVisible = false

                    binding.readNormalLayout.isVisible = true
                    // Show the progress indicator immediately on a successful chapter load;
                    // the first progress calculation may return early while the adapter
                    // or layout manager is still initializing.
                    isProgressVisibleInOverlay = true
                    updateBottomOverlayVisibility()
                    // The reader can become visible without another RecyclerView scroll
                    // event (initial chapter load, restore, or retry). Initialize the
                    // position indicator after layout has measured the first visible item.
                    binding.realText.post {
                        updateChapterReadingProgress()
                        updateReturnParagraphButtonVisibility()
                    }

                    if (different) {
                        binding.readNormalLayout.alpha = 0.01f

                        ObjectAnimator.ofFloat(binding.readNormalLayout, "alpha", 1f).apply {
                            duration = 300
                            start()
                        }
                    } else {
                        binding.readNormalLayout.alpha = 1.0f
                    }
                }

                is Resource.Loading -> {
                    isProgressVisibleInOverlay = false
                    binding.readNormalLayout.isVisible = false
                    updateBottomOverlayVisibility()
                    binding.readFail.isVisible = false
                    binding.readLoading.isVisible = true
                    binding.loadingText.apply {
                        isGone = loading.url.isNullOrBlank()
                        text = loading.url ?: ""
                    }
                }

                is Resource.Failure -> {
                    isProgressVisibleInOverlay = false
                    binding.readNormalLayout.isVisible = false
                    updateBottomOverlayVisibility()
                    binding.readLoading.isVisible = false
                    binding.readFail.isVisible = true
                    binding.failText.text = loading.errorString

                    val cfChallenge = com.lagradost.quicknovel.network.CloudflareChallengeManager
                        .findCloudflareChallenge(loading.cause)
                    val chapterUrl = viewModel.getCurrentChapterUrl()
                    val verifyUrl = cfChallenge?.url?.takeIf { it.isNotBlank() }

                    binding.readFailRetry.setOnClickListener {
                        viewModel.retryCurrentOrReinit(intent, this@ReadActivity2)
                    }
                    binding.readFailVerify.apply {
                        isVisible = cfChallenge != null && !verifyUrl.isNullOrBlank()
                        setOnClickListener {
                            val target = verifyUrl ?: return@setOnClickListener
                            lifecycleScope.launch {
                                com.lagradost.quicknovel.network.CloudflareChallengeManager.verify(
                                    this@ReadActivity2,
                                    target,
                                )
                                viewModel.retryCurrentOrReinit(intent, this@ReadActivity2)
                            }
                        }
                    }
                    binding.readFailOpenBrowser.apply {
                        isVisible = cfChallenge == null && !chapterUrl.isNullOrBlank()
                        setOnClickListener {
                            chapterUrl?.let { com.lagradost.quicknovel.util.AppUtils.openInBrowser(it) }
                        }
                    }
                }
            }
        }

        fun applyTtsClampDelta(recyclerView: RecyclerView): Int {
            val clampDelta = computeUpstreamTtsClampDelta(
                currentScroll = currentScroll,
                dy = 0,
                lockTop = lockTop,
                lockBottom = lockBottom,
            )
            if (clampDelta == 0) return 0
            if (recyclerView.scrollState == RecyclerView.SCROLL_STATE_SETTLING) {
                recyclerView.stopScroll()
            }
            if (!recyclerView.isComputingLayout) {
                isApplyingTtsClamp = true
                try {
                    recyclerView.scrollBy(0, clampDelta)
                } finally {
                    isApplyingTtsClamp = false
                }
            } else {
                recyclerView.post {
                    val liveDelta = computeUpstreamTtsClampDelta(
                        currentScroll = currentScroll,
                        dy = 0,
                        lockTop = lockTop,
                        lockBottom = lockBottom,
                    )
                    if (liveDelta != 0 && !isFinishing && !isDestroyed) {
                        isApplyingTtsClamp = true
                        try {
                            recyclerView.scrollBy(0, liveDelta)
                        } finally {
                            isApplyingTtsClamp = false
                        }
                    }
                }
            }
            return clampDelta
        }

        binding.realText.apply {
            layoutManager = textLayoutManager
            adapter = textAdapter
            itemAnimator = null
            setItemViewCacheSize(16)

            // Monitor raw touch lifecycle before selectable TextView children can intercept it,
            // so isUserTouchingReader never gets stuck or drops fast drag releases.
            addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
                override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                    when (e.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            isUserTouchingReader = true
                            if (isTtsAutoScrolling) {
                                rv.stopScroll()
                                isTtsAutoScrolling = false
                            }
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            isUserTouchingReader = false
                            lastUserDragReleaseUptimeMs = SystemClock.uptimeMillis()
                        }
                    }
                    return false
                }
            })

            // Block high-velocity flings and outward flings when Top-Anchored Lock is active
            // so flicking down cannot shoot across the chapter past lockTop.
            onFlingListener = object : RecyclerView.OnFlingListener() {
                override fun onFling(velocityX: Int, velocityY: Int): Boolean {
                    val lockActive = viewModel.isTtsPauseLockMatchActive()
                    val effMode = viewModel.effectiveTtsScrollModeNow()
                    val effClamp = viewModel.effectiveTtsDragClampNow()
                    if (lockActive &&
                        !isTtsAutoScrolling &&
                        velocityY != 0 &&
                        (shouldClampTtsDrag(effMode, effClamp) || viewModel.shouldLockChapterDuringTts())
                    ) {
                        val activeLine = viewModel.ttsLine.value
                        if (activeLine != null) {
                            val clamped = clampTtsPreScrollDy(velocityY)
                            if (clamped == 0) {
                                stopScroll()
                                return true
                            }
                        }
                    }
                    if (shouldBlockFlingDuringTtsClamp(
                            scrollMode = effMode,
                            isTtsRunning = lockActive,
                            isTtsAutoScrolling = isTtsAutoScrolling,
                            lockTop = lockTop,
                            lockBottom = lockBottom,
                            currentScroll = currentScroll,
                            velocityY = velocityY,
                            dragClampEnabled = effClamp,
                        )
                    ) {
                        stopScroll()
                        applyTtsClampDelta(this@apply)
                        return true
                    }
                    return false
                }
            }

            // testing overscroll
            setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        isUserTouchingReader = true
                        if (isTtsAutoScrolling) {
                            stopScroll()
                            isTtsAutoScrolling = false
                        }
                    }

                    MotionEvent.ACTION_MOVE -> {
                        isUserTouchingReader = true
                        if (event.historySize <= 1) return@setOnTouchListener false
                        val start = event.getHistoricalY(0, event.historySize - 1)
                        val end = event.getY(0)
                        val dy = (end - start).div(Resources.getSystem().displayMetrics.density)
                            .coerceIn(-1.5f, 1.5f)
                        if (dy > 0.2f && !canScrollVertically(-1) && !userScrolledUpInReader) {
                            userScrolledUpInReader = true
                            onScroll()
                        }
                        // if cant scroll in the direction then translate Y with the dy
                        val translated = !canScrollVertically(-1) || !canScrollVertically(1)
                        if (translated) {
                            currentOverScroll += dy * 0.1f
                        }

                        // if we can scroll down then we cant translate down
                        if (canScrollVertically(1) && currentOverScroll < 0.0f) {
                            currentOverScroll = 0.0f
                            return@setOnTouchListener false
                        }

                        // if we can scroll up then we cant translate up
                        if (canScrollVertically(-1) && currentOverScroll > 0.0f) {
                            currentOverScroll = 0.0f
                            return@setOnTouchListener false
                        }

                        return@setOnTouchListener false
                    }

                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        isUserTouchingReader = false
                        lastUserDragReleaseUptimeMs = SystemClock.uptimeMillis()
                        currentOverScroll = 0.0f
                    }

                    else -> {}
                }
                return@setOnTouchListener false
            }


            addOnScrollListener(object :
                RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    if (dy < 0) {
                        userScrolledUpInReader = true
                    }
                    currentScroll += dy

                    // Update chapter progress indicator smoothly on every scroll frame
                    updateChapterReadingProgress()
                    if (isSystemUiVisible || binding.readerReturnParagraphHolder.isVisible) {
                        refreshLiquidGlassBackdrops(force = false)
                    }

                    val currentTime = SystemClock.uptimeMillis()
                    if (dy == 0 || currentTime - lastScrollUpdate > 100L) {
                        lastScrollUpdate = currentTime
                        onScroll()
                    }

                    super.onScrolled(recyclerView, dx, dy)
                }

                // this is to reduce heavy postLines calls while still finalizing at idle
                override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                    super.onScrollStateChanged(recyclerView, newState)
                    when (newState) {
                        RecyclerView.SCROLL_STATE_DRAGGING -> {
                            isUserTouchingReader = true
                            isTtsAutoScrolling = false
                        }
                        RecyclerView.SCROLL_STATE_IDLE -> {
                            isUserTouchingReader = false
                            isTtsAutoScrolling = false
                        }
                    }
                    if (newState == RecyclerView.SCROLL_STATE_SETTLING || newState == RecyclerView.SCROLL_STATE_IDLE) {
                        lastScrollUpdate = SystemClock.uptimeMillis()
                        onScroll(forceFlush = (newState == RecyclerView.SCROLL_STATE_IDLE))
                        if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                            if (isSystemUiVisible || binding.readerReturnParagraphHolder.isVisible) {
                                refreshLiquidGlassBackdrops(force = true)
                            }
                            if (shouldClampTtsDrag(
                                    viewModel.effectiveTtsScrollModeNow(),
                                    viewModel.effectiveTtsDragClampNow(),
                                ) &&
                                viewModel.isTtsPauseLockMatchActive() &&
                                viewModel.ttsLine.value != null
                            ) {
                                updateTTSLine(viewModel.ttsLine.value)
                            }
                        }
                    }
                }
            })

        }

        //here inserted novel chapter text into recyclerview
        observe(viewModel.chapter) { chapter ->
            val previousList = cachedChapter
            val firstVisiblePosBefore = textLayoutManager.findFirstVisibleItemPosition()
            val anchorDataIdxBefore = if (firstVisiblePosBefore != RecyclerView.NO_POSITION) {
                (firstVisiblePosBefore - textAdapter.headers).takeIf { it in previousList.indices }
            } else null
            val anchorId = anchorDataIdxBefore?.let { previousList[it].id }
            val anchorTop = if (firstVisiblePosBefore != RecyclerView.NO_POSITION) {
                textLayoutManager.findViewByPosition(firstVisiblePosBefore)?.top ?: 0
            } else 0

            cachedChapter = chapter.data

            if (chapter.seekToDesired || chapter.forceRefresh) {
                if (chapter.seekToDesired) {
                    userScrolledUpInReader = false
                }
                textAdapter.submitIncomparableList(chapter.data) {
                    viewModel._loadingStatus.postValue(Resource.Success(true))
                    if (chapter.seekToDesired) {
                        scrollToDesired(markSettledWhenDone = true)
                    } else {
                        onScroll(forceFlush = true)
                        if (isSystemUiVisible || binding.readerReturnParagraphHolder.isVisible) {
                            binding.realText.post { refreshLiquidGlassBackdrops(force = true) }
                        }
                    }
                }
            } else {
                textAdapter.submitList(chapter.data) {
                    viewModel._loadingStatus.postValue(Resource.Success(true))
                    // Keep the visible line locked in place if a previous chapter was inserted above it.
                    if (anchorId != null && anchorDataIdxBefore != null) {
                        val newDataIdx = chapter.data.indexOfFirst { it.id == anchorId }
                        if (newDataIdx != -1 && newDataIdx != anchorDataIdxBefore) {
                            textLayoutManager.scrollToPositionWithOffset(
                                newDataIdx + textAdapter.headers,
                                anchorTop,
                            )
                        }
                    }
                    binding.realText.post {
                        if (!viewModel.hasPendingSeek()) {
                            onScroll()
                        }
                        if (isSystemUiVisible || binding.readerReturnParagraphHolder.isVisible) {
                            refreshLiquidGlassBackdrops(force = true)
                        }
                    }
                }
            }
        }

        observeNullable(viewModel.savedParagraphAnchor) { anchor ->
            if (anchor != lastSeenSavedAnchor) {
                lastSeenSavedAnchor = anchor
                returnAnchorDismissed = false
            }
            updateReturnParagraphButtonVisibility()
        }

        observeNullable(viewModel.ttsTimeRemaining) { time ->
            if (time == null) {
                binding.ttsStopTime.isVisible = false
            } else {
                binding.ttsStopTime.isVisible = true
                binding.ttsStopTime.text =
                    binding.ttsStopTime.context.getString(R.string.sleep_format_stop)
                        .format(time.divCeil(60_000L))
            }
        }

        binding.readActionSettings.setOnClickListener {
            val bottomSheetDialog = BottomSheetDialog(this)
            val uiPrefs = com.lagradost.cloudstream4.AppSettings(this).ui
            val blurPercent = uiPrefs.glassBlurPercent.get().coerceIn(0, 100)
            val blurEnabled = !uiPrefs.performanceMode.get() && blurPercent > 0
            val sheetPalette = buildReaderDialogPalette()

            bottomSheetDialog.window?.apply {
                setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
                setDimAmount(0.24f)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    runCatching {
                        clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                        setBackgroundBlurRadius(0)
                    }
                }
            }

            val binding = ReadBottomSettingsBinding.inflate(layoutInflater, null, false)
            bottomSheetDialog.setContentView(binding.root)
            (binding.root.parent as? View)?.setBackgroundColor(Color.TRANSPARENT)

            activeReaderSettingsSheet = binding to blurEnabled
            bottomSheetDialog.setOnDismissListener {
                activeReaderSettingsSheet = null
            }
            applyReaderSettingsSheetPalette(binding, sheetPalette, blurEnabled)

            //Create and Order tabs
            val tabsToViews = listOf(
                R.string.read_display_settings to binding.tabSettingsContainer,     // Tab 0 — Settings
                R.string.tab_translation to binding.tabTranslationContainer,  // Tab 1 — Translation
                R.string.tts_voice to binding.tabVoiceContainer,        // Tab 2 — Voice
                R.string.read_text_size to binding.tabTextContainer,         // Tab 3 — Text
            )
            tabsToViews.forEachIndexed { index, (resId, view) ->
                binding.readSettingsTabs.addTab(binding.readSettingsTabs.newTab().setText(resId))
                view.isVisible = index == 0
            }

            // Show specific tab
            binding.readSettingsTabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
                override fun onTabSelected(tab: TabLayout.Tab) {
                    tabsToViews.forEachIndexed { index, (_, view) ->
                        view.isVisible = index == tab.position
                    }
                }
                override fun onTabUnselected(tab: TabLayout.Tab) {}
                override fun onTabReselected(tab: TabLayout.Tab) {}
            })

            binding.readReadingType.setText(viewModel.readerType.stringRes)
            binding.readReadingType.setOnLongClickListener {
                it.popupMenu(items = listOf(1 to R.string.reset_value), selectedItemId = null) {
                    if (itemId == 1) {
                        binding.readReadingType.setText(ReadingType.DEFAULT.stringRes)
                        viewModel.readerType = ReadingType.DEFAULT
                    }
                }
                return@setOnLongClickListener true
            }
            binding.readReadingType.setOnClickListener {
                it.popupMenu(
                    items = ReadingType.entries.map { v -> v.prefValue to v.stringRes },
                    selectedItemId = viewModel.readerType.prefValue
                ) {
                    val set = ReadingType.fromSpinner(itemId)
                    binding.readReadingType.setText(set.stringRes)
                    viewModel.readerType = set
                }
            }

            binding.readSettingsTextSizeText.setOnClickListener {
                it.popupMenu(items = listOf(1 to R.string.reset_value), selectedItemId = null) {
                    if (itemId == 1) {
                        viewModel.textSize = DEF_FONT_SIZE
                        binding.readSettingsTextSize.setValueRounded(
                            DEF_FONT_SIZE.toFloat()
                        )
                    }
                }
            }

            binding.readSettingsTextSize.apply {
                valueTo = 30.0f
                valueFrom = 10.0f
                setValueRounded((viewModel.textSize).toFloat())
                addOnChangeListener { slider, value, fromUser ->
                    viewModel.textSize = value.roundToInt()
                }
            }

            binding.readSettingsTtsPitchText.setOnClickListener {
                it.popupMenu(
                    items = listOf(1 to R.string.reset_value),
                    selectedItemId = null
                ) {
                    if (itemId == 1) {
                        viewModel.ttsPitch = 1.0f
                        binding.readSettingsTtsPitch.setValueRounded(viewModel.ttsPitch)
                    }
                }
            }

            fun refreshEdgeGapLabel() {
                val enabled = viewModel.edgeTtsSentenceGapEnabled
                val baseMs = viewModel.edgeTtsSentenceGapMs
                val autoScale = viewModel.edgeTtsGapAutoScaleSpeed
                val refSpeed = viewModel.edgeTtsGapRefSpeed
                val currentSpeed = viewModel.ttsSpeed
                val effectiveMs = viewModel.effectiveEdgeGapMs()
                val title = getString(R.string.edge_tts_sentence_gap)
                binding.readSettingsEdgeGapText.text = when {
                    !enabled || baseMs == 0 -> "$title: Off (0 ms)"
                    autoScale -> {
                        val curStr = String.format(Locale.US, "%.1f", currentSpeed).removeSuffix(".0")
                        val refStr = String.format(Locale.US, "%.1f", refSpeed).removeSuffix(".0")
                        if (kotlin.math.abs(currentSpeed - refSpeed) >= 0.05f) {
                            "$title: $baseMs ms (${effectiveMs} ms at ${curStr}x • ref ${refStr}x)"
                        } else {
                            "$title: $baseMs ms (Auto at ${refStr}x)"
                        }
                    }
                    else -> "$title: $baseMs ms (Fixed)"
                }

                binding.readSettingsEdgeGap.isEnabled = enabled
                binding.readSettingsEdgeGap.alpha = if (enabled) 1.0f else 0.45f
                binding.readSettingsEdgeGapAutoScale.isEnabled = enabled
                binding.readSettingsEdgeGapAutoScale.alpha = if (enabled) 1.0f else 0.45f
                binding.readSettingsEdgeGapCalibrate.isEnabled = enabled
                binding.readSettingsEdgeGapCalibrate.alpha = if (enabled) 1.0f else 0.45f
                binding.readSettingsEdgeGapCalibrate.text = if (autoScale) {
                    val refStr = String.format(Locale.US, "%.1f", refSpeed).removeSuffix(".0")
                    "${getString(R.string.edge_tts_sentence_gap_calibrate)} (Locked at ${refStr}x)"
                } else {
                    getString(R.string.edge_tts_sentence_gap_calibrate)
                }
            }

            binding.readSettingsTtsSpeedText.setOnClickListener {
                it.popupMenu(
                    items = listOf(1 to R.string.reset_value),
                    selectedItemId = null
                ) {
                    if (itemId == 1) {
                        viewModel.ttsSpeed = 1.0f
                        binding.readSettingsTtsSpeed.setValueRounded(viewModel.ttsSpeed)
                        refreshEdgeGapLabel()
                    }
                }
            }

            binding.readSettingsEdgeGapText.setOnClickListener {
                it.popupMenu(
                    items = listOf(1 to R.string.reset_value),
                    selectedItemId = null
                ) {
                    if (itemId == 1) {
                        val defaultGap = EdgeTtsProtocol.DEFAULT_SENTENCE_GAP_MS.toInt()
                        viewModel.edgeTtsSentenceGapEnabled = true
                        viewModel.edgeTtsSentenceGapMs = defaultGap
                        binding.readSettingsEdgeGapEnabled.isChecked = true
                        binding.readSettingsEdgeGap.setValueRounded(defaultGap.toFloat())
                        refreshEdgeGapLabel()
                    }
                }
            }

            binding.readSettingsTextVerticalPaddingText.setOnClickListener {
                it.popupMenu(
                    items = listOf(1 to R.string.reset_value),
                    selectedItemId = null
                ) {
                    if (itemId == 1) {
                        viewModel.textVerticalPadding = 7.5f
                        binding.readSettingsTextVerticalPadding.setValueRounded(viewModel.textVerticalPadding)
                    }
                }
            }

            binding.readSettingsTtsPitch.apply {
                setValueRounded(viewModel.ttsPitch)
                addOnChangeListener { slider, value, fromUser ->
                    viewModel.ttsPitch = value
                }
            }

            binding.readSettingsTtsSpeed.apply {
                setValueRounded(viewModel.ttsSpeed)
                addOnChangeListener { slider, value, fromUser ->
                    viewModel.ttsSpeed = value
                    refreshEdgeGapLabel()
                }
            }

            binding.readSettingsEdgeGapEnabled.apply {
                isChecked = viewModel.edgeTtsSentenceGapEnabled
                setOnCheckedChangeListener { _, isChecked ->
                    viewModel.edgeTtsSentenceGapEnabled = isChecked
                    refreshEdgeGapLabel()
                }
            }

            binding.readSettingsEdgeGapAutoScale.apply {
                isChecked = viewModel.edgeTtsGapAutoScaleSpeed
                setOnCheckedChangeListener { _, isChecked ->
                    viewModel.edgeTtsGapAutoScaleSpeed = isChecked
                    refreshEdgeGapLabel()
                }
            }

            binding.readSettingsEdgeGapCalibrate.setOnClickListener {
                viewModel.calibrateEdgeGapToCurrentSpeed()
                binding.readSettingsEdgeGapEnabled.isChecked = true
                binding.readSettingsEdgeGapAutoScale.isChecked = true
                val speedStr = String.format(Locale.US, "%.1f", viewModel.ttsSpeed).removeSuffix(".0")
                showToast("Delay ${viewModel.edgeTtsSentenceGapMs} ms calibrated at ${speedStr}x")
                refreshEdgeGapLabel()
            }

            binding.readSettingsEdgeGap.apply {
                val snappedGap = ((viewModel.edgeTtsSentenceGapMs / 25f).roundToInt() * 25f)
                    .coerceIn(0f, EdgeTtsProtocol.MAX_SENTENCE_GAP_MS.toFloat())
                setValueRounded(snappedGap)
                refreshEdgeGapLabel()
                addOnChangeListener { _, value, fromUser ->
                    if (fromUser) {
                        viewModel.edgeTtsSentenceGapMs = value.roundToInt()
                    }
                    refreshEdgeGapLabel()
                }
            }

            binding.readSettingsTextPaddingText.setOnClickListener {
                it.popupMenu(
                    items = listOf(1 to R.string.reset_value),
                    selectedItemId = null
                ) {
                    if (itemId == 1) {
                        viewModel.paddingHorizontal = DEF_HORIZONTAL_PAD
                        binding.readSettingsTextPadding.setValueRounded(DEF_HORIZONTAL_PAD.toFloat())
                    }
                }
            }

            binding.readSettingsTextPaddingTextTop.setOnClickListener {
                it.popupMenu(
                    items = listOf(1 to R.string.reset_value),
                    selectedItemId = null
                ) {
                    if (itemId == 1) {
                        viewModel.paddingVertical = DEF_VERTICAL_PAD
                        binding.readSettingsTextPaddingTop.setValueRounded(DEF_VERTICAL_PAD.toFloat())
                    }
                }
            }

            binding.readSettingsTextPadding.apply {
                valueTo = 50.0f
                setValueRounded(viewModel.paddingHorizontal.toFloat())
                addOnChangeListener { slider, value, fromUser ->
                    viewModel.paddingHorizontal = value.roundToInt()
                }
            }

            binding.readSettingsTextPaddingTop.apply {
                valueTo = 50.0f
                setValueRounded(viewModel.paddingVertical.toFloat())
                addOnChangeListener { slider, value, fromUser ->
                    viewModel.paddingVertical = value.roundToInt()
                }
            }

            binding.readSettingsTextVerticalPadding.apply {
                setValueRounded(viewModel.textVerticalPadding)
                addOnChangeListener { slider, value, fromUser ->
                    viewModel.textVerticalPadding = value
                }
            }


            binding.readShowFonts.apply {
                //text = UIHelper.parseFontFileName(getKey(EPUB_FONT))
                setOnClickListener {
                    showFonts()
                }
            }

            binding.readImportFont.setOnClickListener {
                importFontLauncher.launch(arrayOf("font/ttf", "font/otf", "application/octet-stream", "*/*"))
            }

            binding.readTextReplacements.setOnClickListener {
                showTextReplacements()
            }

            binding.readSettingsTextFontText.setOnClickListener {
                it.popupMenu(items = listOf(1 to R.string.reset_value), selectedItemId = null) {
                    if (itemId == 1) {
                        viewModel.textFont = ""
                    }
                }
            }

            binding.readMlTo.setOnClickListener { view ->
                if (view == null) return@setOnClickListener
                val context = view.context

                val items = ReadActivityViewModel.MLSettings.mapList

                context.showDialog(
                    items.map { (key,value) ->
                        "${SubtitleHelper.getFlagFromIso(key)} $value"
                    },
                    items.map { it.first }.indexOf(viewModel.mlToLanguage),
                    context.getString(R.string.translate_to), false, {}
                ) { index ->
                    viewModel.mlToLanguage = items[index].first
                    binding.readMlTo.text =
                        ReadActivityViewModel.MLSettings.fromShortToDisplay(viewModel.mlToLanguage)
                }
            }

            fun refreshEngineModeUi() {
                val isOnline = viewModel.currentAgent != TranslatorAgents.OFFLINE
                val mode = viewModel.currentTranslationEngineMode
                binding.readTranslationEngineLabel.visibility = if (isOnline) View.VISIBLE else View.GONE
                binding.readTranslationEngineMode.visibility = if (isOnline) View.VISIBLE else View.GONE
                binding.readTranslationEngineMode.text = when (mode) {
                    TranslationEngineMode.ORIGINAL -> getString(R.string.translation_engine_original)
                    TranslationEngineMode.IMPROVED -> getString(R.string.translation_engine_improved)
                }
            }

            refreshEngineModeUi()

            binding.readTranslationEngineMode.setOnClickListener { view ->
                val context = view?.context ?: return@setOnClickListener
                val modes = listOf(TranslationEngineMode.ORIGINAL, TranslationEngineMode.IMPROVED)
                val labels = listOf(
                    context.getString(R.string.translation_engine_original),
                    context.getString(R.string.translation_engine_improved),
                )
                context.showDialog(
                    labels,
                    modes.indexOf(viewModel.currentTranslationEngineMode).coerceAtLeast(0),
                    context.getString(R.string.translation_engine_mode),
                    false,
                    {}
                ) { index ->
                    val selected = modes.getOrNull(index) ?: TranslationEngineMode.ORIGINAL
                    viewModel.currentTranslationEngineMode = selected
                    refreshEngineModeUi()
                }
            }

            binding.readOnlineTranslationSwitch.isChecked = viewModel.currentAgent != TranslatorAgents.OFFLINE
            binding.readOnlineTranslationSwitch.setOnCheckedChangeListener { _, isChecked ->
                viewModel.mlTranslationAgent = if (isChecked) TranslatorAgents.ONLINE.name
                else TranslatorAgents.OFFLINE.name
                refreshEngineModeUi()

                //Do not allow automatic detection of the target language; the user should know that themselves (they should know the name of their own language).
                //It could probably be automated, but I have no idea.
                if (!isChecked && viewModel.mlFromLanguage == AUTO_LANG) {
                    viewModel.mlFromLanguage = "en"
                    binding.readMlFrom.text = ReadActivityViewModel.MLSettings.fromShortToDisplay("en")
                }
            }

            binding.readMlFrom.setOnClickListener { view ->
                if (view == null) return@setOnClickListener
                val context = view.context

                val items = if (viewModel.currentAgent != TranslatorAgents.OFFLINE) {
                    ReadActivityViewModel.MLSettings.mapOnlineList
                } else {
                    ReadActivityViewModel.MLSettings.mapList
                }


                context.showDialog(
                    items.map { (key,value) ->
                        "${SubtitleHelper.getFlagFromIso(key)} $value"
                    },
                    items.map { item -> item.first }.indexOf(viewModel.mlFromLanguage),
                    context.getString(R.string.translate_from), false, {}
                ) { index ->
                    viewModel.mlFromLanguage = items[index].first
                    binding.readMlFrom.text =
                        ReadActivityViewModel.MLSettings.fromShortToDisplay(viewModel.mlFromLanguage)
                }
            }

            binding.readApplyTranslation.setOnClickListener { view ->
                if (view == null) return@setOnClickListener
                ioSafe {
                    try {
                        if (!viewModel.requireMLDownload()) {
                            viewModel.applyMLSettings(false)
                            runOnUiThread { bottomSheetDialog.dismiss() }
                        } else {
                            runOnUiThread {
                                AlertDialog.Builder(view.context, R.style.AlertDialogCustom)
                                    .setTitle(R.string.download_ml)
                                    .setMessage(R.string.download_ml_long)
                                    .setPositiveButton(R.string.download) { _, _ ->
                                        viewModel.applyMLSettings(true)
                                        bottomSheetDialog.dismiss()
                                    }
                                    .setNegativeButton(R.string.cancel, null)
                                    .show()
                            }
                        }
                    } catch (t: Throwable) {
                        showToast(t.message ?: t.toString())
                    }
                }
            }

            binding.readMlTo.text =
                ReadActivityViewModel.MLSettings.fromShortToDisplay(viewModel.mlToLanguage)
            binding.readMlFrom.text =
                ReadActivityViewModel.MLSettings.fromShortToDisplay(viewModel.mlFromLanguage)

            val mlSettings = viewModel.mlSettings

            if (mlSettings.isInvalid()) {
                binding.readMlTitle.setText(R.string.google_translate)
            } else {
                val engineNote = if (mlSettings.agent == TranslatorAgents.ONLINE) {
                    val modeLabel = if (viewModel.currentTranslationEngineMode == TranslationEngineMode.IMPROVED) {
                        "Improved"
                    } else {
                        "Original"
                    }
                    " • $modeLabel"
                } else {
                    " • Offline"
                }
                binding.readMlTitle.text =
                    "${binding.readMlTitle.context.getString(R.string.google_translate)} (${mlSettings.fromDisplay} -> ${mlSettings.toDisplay}$engineNote)"
            }

            binding.readLanguage.setOnClickListener { _ ->
                if (viewModel.isEdgeTTSEngine()) {
                    openEdgeLanguagePicker(this@ReadActivity2)
                } else {
                    openSystemLanguagePicker(this@ReadActivity2)
                }
            }

            binding.readLanguage.setOnLongClickListener {
                it.popupMenu(items = listOf(1 to R.string.reset_value), selectedItemId = null) {
                    if (itemId == 1) {
                        viewModel.setTTSLanguage(null)
                    }
                }

                return@setOnLongClickListener true
            }

            binding.readVoice.setOnLongClickListener {
                it.popupMenu(items = listOf(1 to R.string.reset_value), selectedItemId = null) {
                    if (itemId == 1) {
                        viewModel.setTTSVoice(null)
                    }
                }

                return@setOnLongClickListener true
            }

            binding.readSleepTimer.setOnClickListener { view ->
                if (view == null) return@setOnClickListener
                val context = view.context

                val items = mutableListOf<Pair<String, Pair<TtsSleepTimerMode, Long>>>(
                    "Off" to (TtsSleepTimerMode.OFF to 0L),
                    "End of chapter" to (TtsSleepTimerMode.END_OF_CHAPTER to 0L),
                )

                for (i in 1L..120L) {
                    items.add(
                        context.getString(R.string.sleep_format).format(i.toInt()) to
                            (TtsSleepTimerMode.DURATION to (i * 60000L))
                    )
                }

                val selectedIdx = when (viewModel.ttsSleepMode) {
                    TtsSleepTimerMode.OFF -> 0
                    TtsSleepTimerMode.END_OF_CHAPTER -> 1
                    TtsSleepTimerMode.DURATION -> items.indexOfFirst {
                        it.second.first == TtsSleepTimerMode.DURATION && it.second.second == viewModel.ttsTimer
                    }.coerceAtLeast(0)
                }

                context.showDialog(
                    items.map { it.first },
                    selectedIdx,
                    context.getString(R.string.sleep_timer),
                    false,
                    {}
                ) { index ->
                    val (mode, durationMs) = items[index].second
                    viewModel.ttsSleepMode = mode
                    viewModel.ttsTimer = durationMs
                    if (mode != TtsSleepTimerMode.DURATION) {
                        viewModel.ttsTimeRemaining.postValue(null)
                    }
                    showToast(
                        when (mode) {
                            TtsSleepTimerMode.OFF -> "Sleep timer off"
                            TtsSleepTimerMode.END_OF_CHAPTER -> "TTS will stop at end of chapter"
                            TtsSleepTimerMode.DURATION -> "Sleep timer: ${durationMs / 60000L} min"
                        }
                    )
                }
            }

            binding.readVoice.setOnClickListener {
                openUnifiedVoicePicker(this@ReadActivity2)
            }

            binding.apply {
                hardResetStream.isVisible = viewModel.canReload()
                hardResetStream.setOnClickListener {
                    showToast(getString(R.string.reload_chapter_format).format(""))
                    viewModel.reloadChapter()
                }

                readToolSearch.setOnClickListener {
                    bottomSheetDialog.dismiss()
                    showInChapterSearchDialog()
                }
                readToolBookmarks.setOnClickListener {
                    bottomSheetDialog.dismiss()
                    showReaderBookmarksDialog()
                }
                readAdvancedTts.setOnClickListener {
                    bottomSheetDialog.dismiss()
                    showAdvancedTtsDialog()
                }

                readSettingsScrollVol.isChecked = viewModel.scrollWithVolume
                readSettingsScrollVol.setOnCheckedChangeListener { _, isChecked ->
                    viewModel.scrollWithVolume = isChecked
                }

                readSettingsExactResume.isChecked = viewModel.exactParagraphResume
                readSettingsExactResume.setOnCheckedChangeListener { _, isChecked ->
                    viewModel.exactParagraphResume = isChecked
                }

                val savedAnchor = viewModel.savedParagraphAnchor.value
                readSettingsReturnParagraph.isEnabled = savedAnchor != null
                readSettingsReturnParagraph.alpha = if (savedAnchor != null) 1.0f else 0.45f
                readSettingsReturnParagraph.text = if (savedAnchor != null) {
                    "${getString(R.string.return_to_saved_paragraph)} (Ch ${savedAnchor.index + 1})"
                } else {
                    getString(R.string.return_to_saved_paragraph)
                }
                readSettingsReturnParagraph.setOnClickListener {
                    bottomSheetDialog.dismiss()
                    returnAnchorDismissed = false
                    if (!viewModel.returnToSavedParagraph()) {
                        showToast("No saved paragraph position for this book yet")
                    }
                }

                val appSettings = com.lagradost.cloudstream4.AppSettings(this@ReadActivity2)
                readSettingsAuthorNotes.isChecked = appSettings.reader.authorNotes.get()
                readSettingsAuthorNotes.setOnCheckedChangeListener { _, isChecked ->
                    appSettings.reader.authorNotes.set(isChecked)
                    viewModel.refreshChapters()
                }

                readSettingsShowBionic.isChecked = viewModel.bionicReading
                readSettingsShowBionic.setOnCheckedChangeListener { _, isChecked ->
                    viewModel.bionicReading = isChecked
                }

                readSettingsIsTextSelectable.isChecked = viewModel.isTextSelectable
                readSettingsIsTextSelectable.setOnCheckedChangeListener { _, isChecked ->
                    viewModel.isTextSelectable = isChecked
                }

                fun refreshTtsModeControls(mode: TtsScrollMode) {
                    val followEnabled = mode != TtsScrollMode.MANUAL
                    if (readSettingsLockTts.isChecked != followEnabled) {
                        readSettingsLockTts.setOnCheckedChangeListener(null)
                        readSettingsLockTts.isChecked = followEnabled
                        readSettingsLockTts.setOnCheckedChangeListener { _, isChecked ->
                            viewModel.setTtsFollowEnabled(isChecked)
                            lockTop = null
                            lockBottom = null
                            refreshTtsModeControls(viewModel.ttsScrollMode)
                            if (isChecked) {
                                updateTTSLine(viewModel.ttsLine.value)
                            }
                        }
                    }
                    val modeLabel = "${getString(R.string.tts_scroll_mode)}: ${getString(mode.stringRes)}"
                    readSettingsTtsScrollMode.text = modeLabel
                    val showDragClamp = mode == TtsScrollMode.CLASSIC_TOP
                    readSettingsTtsDragClamp.isVisible = showDragClamp
                    readSettingsTtsDragClamp.setOnCheckedChangeListener(null)
                    readSettingsTtsDragClamp.isChecked = viewModel.ttsDragClamp
                    readSettingsTtsDragClamp.setOnCheckedChangeListener { _, isChecked ->
                        viewModel.ttsDragClamp = isChecked
                        if (!isChecked) {
                            lockTop = null
                            lockBottom = null
                        } else if (viewModel.isTTSRunning() && viewModel.ttsLine.value != null) {
                            updateTTSLine(viewModel.ttsLine.value)
                        }
                    }
                }

                fun openTtsScrollModeDialog(anchorView: View?) {
                    val ctx = anchorView?.context ?: return
                    val modes = TtsScrollMode.entries
                    val labels = modes.map { getString(it.stringRes) }
                    val selectedIdx = modes.indexOf(viewModel.ttsScrollMode).coerceAtLeast(0)
                    ctx.showDialog(
                        labels,
                        selectedIdx,
                        getString(R.string.tts_scroll_mode),
                        false,
                        {},
                    ) { which ->
                        val picked = modes.getOrNull(which) ?: return@showDialog
                        viewModel.ttsScrollMode = picked
                        lockTop = null
                        lockBottom = null
                        refreshTtsModeControls(picked)
                        if (picked != TtsScrollMode.MANUAL) {
                            updateTTSLine(viewModel.ttsLine.value)
                        }
                    }
                }

                readSettingsLockTts.setOnCheckedChangeListener(null)
                readSettingsLockTts.isChecked = viewModel.ttsScrollMode != TtsScrollMode.MANUAL
                readSettingsLockTts.setOnCheckedChangeListener { _, isChecked ->
                    viewModel.setTtsFollowEnabled(isChecked)
                    lockTop = null
                    lockBottom = null
                    refreshTtsModeControls(viewModel.ttsScrollMode)
                    if (isChecked) {
                        updateTTSLine(viewModel.ttsLine.value)
                    }
                }
                readSettingsTtsScrollMode.isVisible = true
                refreshTtsModeControls(viewModel.ttsScrollMode)
                readSettingsTtsScrollMode.setOnClickListener { openTtsScrollModeDialog(it) }

                readSettingsShowTime.isChecked = viewModel.showTime
                readSettingsShowTime.setOnCheckedChangeListener { _, isChecked ->
                    viewModel.showTime = isChecked
                }

                //readSettingsTwelveHourTime.isChecked = viewModel.time12H
                //readSettingsTwelveHourTime.setOnCheckedChangeListener { _, isChecked ->
                //    viewModel.time12H = isChecked
                //}

                readSettingsShowBattery.isChecked = viewModel.showBattery
                readSettingsShowBattery.setOnCheckedChangeListener { _, isChecked ->
                    viewModel.showBattery = isChecked
                }

                readSettingsShowProgress.isChecked = viewModel.showReaderProgress
                readProgressOptionsContainer.isVisible = viewModel.showReaderProgress
                readSettingsShowProgress.setOnCheckedChangeListener { _, isChecked ->
                    viewModel.showReaderProgress = isChecked
                    readProgressOptionsContainer.isVisible = isChecked
                }

                readSettingsProgressWholeBook.isChecked = viewModel.progressWholeBook
                readSettingsProgressWholeBook.setOnCheckedChangeListener { _, isChecked ->
                    viewModel.progressWholeBook = isChecked
                }

                readSettingsProgressRounded.isChecked = viewModel.progressRounded
                readSettingsProgressRounded.setOnCheckedChangeListener { _, isChecked ->
                    viewModel.progressRounded = isChecked
                }

                readSettingsProgressHeight.apply {
                    setValueRounded(viewModel.progressHeightDp.toFloat())
                    addOnChangeListener { _, value, _ ->
                        viewModel.progressHeightDp = value.roundToInt()
                    }
                }

                readSettingsProgressColor.setOnClickListener { view ->
                    val ctx = view?.context ?: return@setOnClickListener
                    val choices = listOf(
                        getString(R.string.theme_accent),
                        getString(R.string.reader_text_color),
                        getString(R.string.custom_color),
                    )
                    val selectedIndex = when (viewModel.progressColor) {
                        0 -> 0
                        1 -> 1
                        else -> 2
                    }
                    ctx.showDialog(
                        choices,
                        selectedIndex,
                        getString(R.string.progress_bar_color),
                        false,
                        {},
                    ) { which ->
                        when (which) {
                            0 -> viewModel.progressColor = 0
                            1 -> viewModel.progressColor = 1
                            2 -> {
                                val initial = viewModel.progressColor.takeIf { it != 0 && it != 1 }
                                    ?: ContextCompat.getColor(ctx, R.color.colorPrimary)
                                ColorPickerDialog.newBuilder()
                                    .setDialogId(2)
                                    .setColor(initial)
                                    .show(readActivity ?: return@showDialog)
                            }
                        }
                    }
                }

                readSettingsKeepScreenActive.isChecked = viewModel.screenAwake
                readSettingsKeepScreenActive.setOnCheckedChangeListener { _, isChecked ->
                    viewModel.screenAwake = isChecked
                }

                readSettingsAutoScroll.isChecked = viewModel.autoScrollEnabledLive.value == true
                readSettingsAutoScroll.setOnCheckedChangeListener { _, isChecked ->
                    viewModel.autoScrollEnabledLive.postValue(isChecked)
                    if (isChecked) {
                        bottomSheetDialog.dismiss()
                        if (viewModel.bottomVisibility.value == true) {
                            viewModel.switchVisibility()
                        }
                    }
                }

                readSettingsAutoScrollSpeed.apply {
                    setValueRounded(viewModel.autoScrollSpeed)
                    addOnChangeListener { _, value, _ ->
                        viewModel.autoScrollSpeed = value
                    }
                }

                val savedTime = getKey<Long>(TOTAL_READING_TIME_MS, 0L) ?: 0L
                val activeTime = if (sessionStartMs > 0L) {
                    (System.currentTimeMillis() - sessionStartMs).coerceIn(0L, 43_200_000L)
                } else 0L
                readSettingsReadingTime.text =
                    getString(R.string.reading_timer_format, formatReadingDuration(savedTime + activeTime))

            }

            fun openCustomColorPicker(anchorContext: Context) {
                val pickerPalette = buildReaderDialogPalette()
                val builder: AlertDialog.Builder = AlertDialog.Builder(anchorContext, R.style.AlertDialogCustom)
                builder.setTitle(getString(R.string.reading_color))

                val colorAdapter =
                    ArrayAdapter<String>(anchorContext, R.layout.chapter_select_dialog)
                colorAdapter.addAll(
                    arrayListOf(
                        getString(R.string.background_color),
                        getString(R.string.text_color),
                    )
                )

                builder.setPositiveButton(R.string.ok) { dialog, _ ->
                    dialog.dismiss()
                    applyReaderSettingsSheetPalette(binding, buildReaderDialogPalette(), blurEnabled)
                    updateImages()
                }

                builder.setAdapter(colorAdapter) { _, which ->
                    ColorPickerDialog.newBuilder()
                        .setDialogId(which)
                        .setColor(
                            when (which) {
                                0 -> viewModel.backgroundColor
                                1 -> viewModel.textColor
                                else -> 0
                            }
                        )
                        .show(readActivity ?: return@setAdapter)
                }

                showGlassAlertDialog(builder, pickerPalette)
                updateImages()
            }

            binding.readBrowseThemes.setOnClickListener {
                showReaderThemesDialog(binding, blurEnabled) {
                    openCustomColorPicker(this@ReadActivity2)
                }
            }

            val presets = ReaderThemePresets.all
            imageHolder = binding.readSettingsColors
            for (preset in presets) {
                ColorRoundCheckmarkBinding.inflate(
                    layoutInflater,
                    binding.readSettingsColors,
                    true
                ).image1.apply {
                    contentDescription = preset.name
                    setOnClickListener {
                        viewModel.backgroundColor = preset.backgroundColor
                        viewModel.textColor = preset.textColor
                        applyReaderSettingsSheetPalette(binding, buildReaderDialogPalette(), blurEnabled)
                        updateImages()
                    }
                }
            }

            ColorRoundCheckmarkBinding.inflate(
                layoutInflater,
                binding.readSettingsColors,
                true
            ).image1.apply {
                contentDescription = "Custom color"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    foreground =
                        ContextCompat.getDrawable(this.context, R.drawable.ic_baseline_add_24)
                }

                setOnClickListener {
                    openCustomColorPicker(this.context)
                }
            }
            updateImages()

            bottomSheetDialog.show()
        }
        // Start asynchronous book loading only after the complete reader UI is ready.
        viewModel.init(intent, this)
    }

    private fun showReaderThemesDialog(
        sheetBinding: ReadBottomSettingsBinding,
        blurEnabled: Boolean,
        onOpenCustomPicker: () -> Unit,
    ) {
        var selectedTone = ReaderThemeTone.ALL
        var dialogRef: AlertDialog? = null

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18.toPx, 8.toPx, 18.toPx, 6.toPx)
        }

        val filterScroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, 0, 0, 10.toPx)
        }
        val filterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        filterScroll.addView(filterRow)
        root.addView(filterScroll)

        val gridScroll = android.widget.ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (resources.displayMetrics.heightPixels * 0.50f).roundToInt(),
            )
        }
        val gridContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        gridScroll.addView(gridContainer)
        root.addView(gridScroll)

        val chipViews = ArrayList<Pair<ReaderThemeTone, android.widget.TextView>>()

        fun renderGallery() {
            val palette = buildReaderDialogPalette()
            val onAccentColor = if (androidx.core.graphics.ColorUtils.calculateLuminance(palette.accentColor) > 0.55) {
                0xFF18181B.toInt()
            } else {
                Color.WHITE
            }
            dialogRef?.let { dlg ->
                styleCrystalGlassDialog(dlg, palette)
                dlg.getButton(AlertDialog.BUTTON_NEUTRAL)?.apply {
                    setTextColor(palette.textColor)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 14.toPx.toFloat()
                        setColor(palette.cardFillColor)
                        setStroke(1.toPx, palette.borderColor)
                    }
                }
            }

            chipViews.forEach { (tone, tv) ->
                val active = tone == selectedTone
                tv.setTextColor(if (active) onAccentColor else palette.textColor)
                tv.setTypeface(null, if (active) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
                tv.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 16.toPx.toFloat()
                    setColor(if (active) palette.accentColor else palette.cardFillColor)
                    if (!active) setStroke(1.toPx, palette.borderColor)
                }
            }

            gridContainer.removeAllViews()
            val filtered = ReaderThemePresets.filterByTone(selectedTone)
            val rows = filtered.chunked(2)

            rows.forEachIndexed { rIdx, pair ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, 0, 0, if (rIdx == rows.lastIndex) 2.toPx else 10.toPx)
                }
                pair.forEachIndexed { cIdx, preset ->
                    val isSelected = viewModel.backgroundColor == preset.backgroundColor &&
                        viewModel.textColor == preset.textColor
                    val isPresetLight = androidx.core.graphics.ColorUtils.calculateLuminance(preset.backgroundColor) > 0.5
                    val strokeColor = if (isSelected) {
                        palette.accentColor
                    } else if (isPresetLight) {
                        0x3318181B
                    } else {
                        0x2FFFFFFF
                    }
                    val strokeWidthPx = if (isSelected) 2.5f.toPx.roundToInt().coerceAtLeast(2) else 1.toPx
                    val mutedPreviewColor = androidx.core.graphics.ColorUtils.setAlphaComponent(preset.textColor, 195)
                    val toneChipBg = androidx.core.graphics.ColorUtils.setAlphaComponent(
                        preset.textColor,
                        if (isPresetLight) 20 else 28,
                    )

                    val card = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = 16.toPx.toFloat()
                            setColor(preset.backgroundColor)
                            setStroke(strokeWidthPx, strokeColor)
                        }
                        setPadding(12.toPx, 12.toPx, 12.toPx, 12.toPx)
                        isClickable = true
                        isFocusable = true
                        setOnClickListener {
                            viewModel.backgroundColor = preset.backgroundColor
                            viewModel.textColor = preset.textColor
                            applyReaderSettingsSheetPalette(sheetBinding, buildReaderDialogPalette(), blurEnabled)
                            updateImages()
                            renderGallery()
                        }
                    }

                    val headerRow = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = android.view.Gravity.CENTER_VERTICAL
                    }
                    val titleTv = android.widget.TextView(this).apply {
                        text = preset.name
                        textSize = 14f
                        setTypeface(typeface, android.graphics.Typeface.BOLD)
                        setTextColor(preset.textColor)
                        maxLines = 1
                        ellipsize = android.text.TextUtils.TruncateAt.END
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    }
                    headerRow.addView(titleTv)
                    if (isSelected) {
                        headerRow.addView(android.widget.TextView(this).apply {
                            text = "✓"
                            textSize = 13f
                            setTypeface(typeface, android.graphics.Typeface.BOLD)
                            setTextColor(palette.accentColor)
                            setPadding(6.toPx, 0, 0, 0)
                        })
                    }
                    card.addView(headerRow)

                    card.addView(android.widget.TextView(this).apply {
                        text = "Sample Reading Text"
                        textSize = 12.5f
                        setTextColor(mutedPreviewColor)
                        maxLines = 2
                        setPadding(0, 8.toPx, 0, 10.toPx)
                    })

                    val footerRow = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = android.view.Gravity.CENTER_VERTICAL
                    }
                    footerRow.addView(android.widget.TextView(this).apply {
                        text = preset.subtitle
                        textSize = 11f
                        setTextColor(mutedPreviewColor)
                        maxLines = 1
                        ellipsize = android.text.TextUtils.TruncateAt.END
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    })
                    footerRow.addView(android.widget.TextView(this).apply {
                        text = preset.tone.label
                        textSize = 10f
                        setTypeface(typeface, android.graphics.Typeface.BOLD)
                        setTextColor(preset.textColor)
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = 8.toPx.toFloat()
                            setColor(toneChipBg)
                        }
                        setPadding(6.toPx, 2.toPx, 6.toPx, 2.toPx)
                    })
                    card.addView(footerRow)

                    row.addView(
                        card,
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                            if (cIdx == 0) marginEnd = 5.toPx else marginStart = 5.toPx
                        },
                    )
                }
                if (pair.size == 1) {
                    row.addView(
                        View(this),
                        LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = 5.toPx },
                    )
                }
                gridContainer.addView(row)
            }
        }

        ReaderThemeTone.entries.forEach { tone ->
            val chip = android.widget.TextView(this).apply {
                text = tone.label
                textSize = 13f
                setPadding(14.toPx, 7.toPx, 14.toPx, 7.toPx)
                setOnClickListener {
                    selectedTone = tone
                    renderGallery()
                }
            }
            chipViews.add(tone to chip)
            filterRow.addView(
                chip,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { marginEnd = 6.toPx },
            )
        }

        dialogRef = showGlassAlertDialog(
            AlertDialog.Builder(this, R.style.AlertDialogCustom)
                .setTitle("Reader Themes")
                .setView(root)
                .setPositiveButton("Done", null)
                .setNeutralButton("Custom") { _, _ ->
                    onOpenCustomPicker()
                },
            buildReaderDialogPalette(),
        )
        // Restyle neutral button cleanly as outlined card button instead of destructive red.
        val initPalette = buildReaderDialogPalette()
        dialogRef?.getButton(AlertDialog.BUTTON_NEUTRAL)?.apply {
            setTextColor(initPalette.textColor)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 14.toPx.toFloat()
                setColor(initPalette.cardFillColor)
                setStroke(1.toPx, initPalette.borderColor)
            }
        }
        renderGallery()
    }

    private fun pronounceWord(word: String) {
        val clean = DictionaryLookupParser.normalizeLookupWord(word).ifBlank { word.trim() }
        if (clean.isEmpty()) return
        val existing = dictionaryTts
        if (existing != null && dictionaryTtsReady) {
            existing.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "dict_word_${System.currentTimeMillis()}")
            return
        }
        dictionaryTts = TextToSpeech(applicationContext) { status ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (status == TextToSpeech.SUCCESS) {
                    dictionaryTts?.language = Locale.US
                    dictionaryTtsReady = true
                    dictionaryTts?.speak(
                        clean,
                        TextToSpeech.QUEUE_FLUSH,
                        null,
                        "dict_word_${System.currentTimeMillis()}",
                    )
                } else {
                    showToast("Pronunciation unavailable on this device")
                }
            }
        }
    }

    private fun showDictionaryDialog(rawText: String) {
        val palette = buildReaderDialogPalette()
        val displayQuery = DictionaryLookupParser.normalizeLookupWord(rawText).ifBlank { rawText.trim() }
        if (displayQuery.isEmpty()) {
            showToast("Select a word to define")
            return
        }

        val readableAccent = when {
            palette.isLight && androidx.core.graphics.ColorUtils.calculateLuminance(palette.accentColor) > 0.42 ->
                androidx.core.graphics.ColorUtils.blendARGB(palette.accentColor, 0xFF18181B.toInt(), 0.45f)
            !palette.isLight && androidx.core.graphics.ColorUtils.calculateLuminance(palette.accentColor) < 0.22 ->
                androidx.core.graphics.ColorUtils.blendARGB(palette.accentColor, Color.WHITE, 0.45f)
            else -> palette.accentColor
        }
        val onAccentText = if (androidx.core.graphics.ColorUtils.calculateLuminance(palette.accentColor) > 0.55) {
            0xFF18181B.toInt()
        } else {
            Color.WHITE
        }

        val loadingDialog = showGlassAlertDialog(
            AlertDialog.Builder(this, R.style.AlertDialogCustom)
                .setTitle(displayQuery.replaceFirstChar { it.titlecase(Locale.ROOT) })
                .setMessage("Looking up definition…")
                .setNegativeButton("Close", null),
            palette,
        )

        lifecycleScope.launch(Dispatchers.IO) {
            val lookupResult = DictionaryRepository.lookup(displayQuery)
            withContext(Dispatchers.Main) {
                if (isFinishing || isDestroyed || !loadingDialog.isShowing) return@withContext
                runCatching { loadingDialog.dismiss() }

                when (lookupResult) {
                    is DictionaryLookupResult.Success -> {
                        val entry = lookupResult.entry
                        val scrollView = android.widget.ScrollView(this@ReadActivity2)
                        val root = LinearLayout(this@ReadActivity2).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding(20.toPx, 8.toPx, 20.toPx, 10.toPx)
                        }
                        scrollView.addView(root)

                        var currentDialog: AlertDialog? = null

                        // Phonetic + Listen row
                        val headerRow = LinearLayout(this@ReadActivity2).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = android.view.Gravity.CENTER_VERTICAL
                            setPadding(0, 0, 0, 10.toPx)
                        }
                        val phoneticTv = android.widget.TextView(this@ReadActivity2).apply {
                            text = entry.phonetic?.takeIf { it.isNotBlank() } ?: "English Dictionary"
                            setTextColor(palette.mutedTextColor)
                            textSize = 14f
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        }
                        val listenBtn = com.google.android.material.button.MaterialButton(this@ReadActivity2).apply {
                            text = "Listen"
                            isAllCaps = false
                            textSize = 12.5f
                            setTextColor(palette.textColor)
                            backgroundTintList = ColorStateList.valueOf(palette.cardFillColor)
                            strokeColor = ColorStateList.valueOf(palette.borderColor)
                            strokeWidth = 1.toPx
                            cornerRadius = 18.toPx
                            setPadding(12.toPx, 4.toPx, 12.toPx, 4.toPx)
                            minHeight = 32.toPx
                            setOnClickListener { pronounceWord(entry.word) }
                        }
                        headerRow.addView(phoneticTv)
                        headerRow.addView(listenBtn)
                        root.addView(headerRow)

                        fun addChipRow(label: String, words: List<String>) {
                            if (words.isEmpty()) return
                            val cap = android.widget.TextView(this@ReadActivity2).apply {
                                text = label
                                textSize = 11.5f
                                setTypeface(typeface, android.graphics.Typeface.BOLD)
                                setTextColor(palette.mutedTextColor)
                                setPadding(0, 6.toPx, 0, 4.toPx)
                            }
                            root.addView(cap)
                            val hsv = android.widget.HorizontalScrollView(this@ReadActivity2).apply {
                                isHorizontalScrollBarEnabled = false
                            }
                            val chipRow = LinearLayout(this@ReadActivity2).apply {
                                orientation = LinearLayout.HORIZONTAL
                            }
                            words.forEach { w ->
                                val chip = android.widget.TextView(this@ReadActivity2).apply {
                                    text = w
                                    textSize = 12.5f
                                    setTextColor(palette.textColor)
                                    background = GradientDrawable().apply {
                                        shape = GradientDrawable.RECTANGLE
                                        cornerRadius = 14.toPx.toFloat()
                                        setColor(palette.cardFillColor)
                                        setStroke(1.toPx, palette.borderColor)
                                    }
                                    setPadding(10.toPx, 5.toPx, 10.toPx, 5.toPx)
                                    setOnClickListener {
                                        currentDialog?.dismiss()
                                        showDictionaryDialog(w)
                                    }
                                }
                                chipRow.addView(
                                    chip,
                                    LinearLayout.LayoutParams(
                                        LinearLayout.LayoutParams.WRAP_CONTENT,
                                        LinearLayout.LayoutParams.WRAP_CONTENT,
                                    ).apply { marginEnd = 6.toPx },
                                )
                            }
                            hsv.addView(chipRow)
                            root.addView(hsv)
                        }

                        entry.meanings.forEachIndexed { mIdx, meaning ->
                            val posBadge = android.widget.TextView(this@ReadActivity2).apply {
                                text = meaning.partOfSpeech.uppercase(Locale.ROOT)
                                textSize = 11f
                                letterSpacing = 0.08f
                                setTypeface(typeface, android.graphics.Typeface.BOLD)
                                setTextColor(readableAccent)
                                setPadding(0, if (mIdx == 0) 2.toPx else 12.toPx, 0, 4.toPx)
                            }
                            root.addView(posBadge)

                            meaning.definitions.forEachIndexed { dIdx, def ->
                                val defTv = android.widget.TextView(this@ReadActivity2).apply {
                                    text = "${dIdx + 1}. ${def.definition}"
                                    textSize = 14.5f
                                    setLineSpacing(2.toPx.toFloat(), 1.0f)
                                    setTextColor(palette.textColor)
                                    setPadding(0, 2.toPx, 0, 2.toPx)
                                }
                                root.addView(defTv)

                                if (!def.example.isNullOrBlank()) {
                                    val exTv = android.widget.TextView(this@ReadActivity2).apply {
                                        text = "“${def.example}”"
                                        textSize = 13.5f
                                        setTypeface(typeface, android.graphics.Typeface.ITALIC)
                                        setTextColor(palette.mutedTextColor)
                                        setPadding(12.toPx, 1.toPx, 0, 4.toPx)
                                    }
                                    root.addView(exTv)
                                }
                            }

                            addChipRow("SYNONYMS", meaning.synonyms)
                            addChipRow("ANTONYMS", meaning.antonyms)
                        }

                        // Copy summary text helper
                        val summary = buildString {
                            append(entry.word)
                            if (!entry.phonetic.isNullOrBlank()) append(" (${entry.phonetic})")
                            entry.meanings.forEach { m ->
                                append("\n\n[${m.partOfSpeech}]")
                                m.definitions.forEachIndexed { i, d ->
                                    append("\n${i + 1}. ${d.definition}")
                                    if (!d.example.isNullOrBlank()) append("\n   e.g. \"${d.example}\"")
                                }
                                if (m.synonyms.isNotEmpty()) append("\nSynonyms: ${m.synonyms.joinToString(", ")}")
                            }
                        }

                        currentDialog = showGlassAlertDialog(
                            AlertDialog.Builder(this@ReadActivity2, R.style.AlertDialogCustom)
                                .setTitle(entry.word.replaceFirstChar { it.titlecase(Locale.ROOT) })
                                .setView(scrollView)
                                .setPositiveButton("Translate") { _, _ ->
                                    showTranslateSelectionDialog(entry.word)
                                }
                                .setNeutralButton("Copy") { _, _ ->
                                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                    cm.setPrimaryClip(android.content.ClipData.newPlainText("Definition", summary))
                                    showToast("Definition copied")
                                }
                                .setNegativeButton("Close", null),
                            palette,
                        )
                        // Ensure positive button text stays legible if accent color is bright.
                        currentDialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(onAccentText)
                    }
                    is DictionaryLookupResult.NotFound -> {
                        showGlassAlertDialog(
                            AlertDialog.Builder(this@ReadActivity2, R.style.AlertDialogCustom)
                                .setTitle("Not found")
                                .setMessage("No dictionary entry found for \"${lookupResult.word}\". It may be a name, phrase, or fantasy term — want to translate it instead?")
                                .setPositiveButton("Translate") { _, _ ->
                                    showTranslateSelectionDialog(rawText)
                                }
                                .setNegativeButton("Close", null),
                            palette,
                        )
                    }
                    is DictionaryLookupResult.NetworkError -> {
                        showGlassAlertDialog(
                            AlertDialog.Builder(this@ReadActivity2, R.style.AlertDialogCustom)
                                .setTitle("Dictionary unavailable")
                                .setMessage("Could not look up \"${lookupResult.word}\" right now. Check your connection or try translating.\n\n(${lookupResult.message})")
                                .setPositiveButton("Translate") { _, _ ->
                                    showTranslateSelectionDialog(rawText)
                                }
                                .setNegativeButton("Close", null),
                            palette,
                        )
                    }
                }
            }
        }
    }

    private fun showEdgeVoicePicker(
        ctx: Context,
        filterLocale: String? = null,
        onSelected: (() -> Unit)? = null,
    ) {
        val currentEdgeVoice = viewModel.getSelectedEdgeTTSVoiceName()
        val isEdgeActive = viewModel.isEdgeTTSEngine()
        ioSafe {
            val allVoices = EdgeTtsVoiceCatalog.fetchVoices()
            val filtered = if (!filterLocale.isNullOrBlank()) {
                allVoices.filter { it.locale.equals(filterLocale, ignoreCase = true) }
                    .ifEmpty { allVoices }
            } else {
                allVoices
            }
            val sorted = EdgeTtsVoiceCatalog.sortedVoices(
                filtered,
                preferredLocale = filterLocale ?: Locale.getDefault().toLanguageTag(),
            )
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val labels = sorted.map { it.displayLabel() }
                val selectedIdx = if (isEdgeActive) {
                    sorted.indexOfFirst { it.shortName.equals(currentEdgeVoice, ignoreCase = true) }
                } else {
                    -1
                }
                val title = if (!filterLocale.isNullOrBlank()) {
                    "Edge TTS Voices ($filterLocale)"
                } else {
                    "Edge TTS (Neural Voices)"
                }
                ctx.showDialog(labels, selectedIdx, title, false, {}) { index ->
                    val chosen = sorted.getOrNull(index) ?: return@showDialog
                    viewModel.setEdgeTTSVoice(chosen)
                    showToast("Edge TTS: ${chosen.compactLabel()}")
                    onSelected?.invoke()
                }
            }
        }
    }

    private fun showSystemVoicePicker(
        ctx: Context,
        onSelected: (() -> Unit)? = null,
    ) {
        ioSafe {
            val tts = viewModel.ttsSession?.requireTTS() ?: return@ioSafe

            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val matchAgainst = tts.voice.locale
                val voices =
                    mutableListOf<Pair<String, Voice?>>(ctx.getString(R.string.default_text) to null).apply {
                        val systemVoices =
                            tts.voices.filter { it != null && it.locale == matchAgainst }
                                .map {
                                    ("${it.name} ${
                                        if (it.isNetworkConnectionRequired) {
                                            "(☁)"
                                        } else {
                                            ""
                                        }
                                    }") to it
                                }

                        addAll(systemVoices.sortedBy { (name, _) -> name })
                    }

                val selectedIdx = if (!viewModel.isEdgeTTSEngine()) {
                    voices.map { it.second }.indexOf(tts.voice)
                } else {
                    -1
                }

                ctx.showDialog(
                    voices.map { it.first },
                    selectedIdx,
                    ctx.getString(R.string.tts_locale), false, {}
                ) { index ->
                    val voice = voices.getOrNull(index)?.second
                    viewModel.setTTSVoice(voice)
                    onSelected?.invoke()
                }
            }
        }
    }

    private fun openSystemLanguagePicker(
        ctx: Context,
        onSelected: (() -> Unit)? = null,
    ) {
        ioSafe {
            val tts = viewModel.ttsSession?.requireTTS() ?: return@ioSafe

            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val languages = mutableListOf<Locale?>(null).apply {
                    addAll(tts.availableLanguages?.filterNotNull() ?: emptySet())
                }
                ctx.showDialog(
                    languages.map {
                        it?.displayName ?: ctx.getString(R.string.default_text)
                    },
                    languages.indexOf(tts.voice?.locale),
                    ctx.getString(R.string.tts_locale), false, {}
                ) { index ->
                    viewModel.setTTSLanguage(languages.getOrNull(index))
                    onSelected?.invoke()
                }
            }
        }
    }

    private fun openEdgeLanguagePicker(
        ctx: Context,
        onSelected: (() -> Unit)? = null,
    ) {
        ioSafe {
            val voices = EdgeTtsVoiceCatalog.fetchVoices()
            val locales = voices
                .map { it.locale to it.localeName.ifBlank { it.locale } }
                .distinctBy { it.first }
                .sortedWith(
                    compareBy<Pair<String, String>>(
                        {
                            when {
                                it.first.equals("en-US", ignoreCase = true) -> 0
                                it.first.startsWith("en-", ignoreCase = true) -> 1
                                else -> 2
                            }
                        },
                        { it.second },
                    )
                )
            val currentLocale = EdgeTtsVoiceCatalog
                .findVoice(viewModel.getSelectedEdgeTTSVoiceName())
                ?.locale
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val options = mutableListOf("All Edge TTS Voices").apply {
                    addAll(locales.map { (code, name) -> "$name ($code)" })
                    add("System TTS Languages")
                }
                val selectedIdx = if (currentLocale != null) {
                    locales.indexOfFirst { it.first.equals(currentLocale, ignoreCase = true) }
                        .let { if (it >= 0) it + 1 else 0 }
                } else {
                    0
                }
                ctx.showDialog(
                    options,
                    selectedIdx,
                    "Edge TTS Language",
                    false,
                    {}
                ) { index ->
                    when {
                        index == 0 -> showEdgeVoicePicker(ctx, null, onSelected)
                        index == options.lastIndex -> openSystemLanguagePicker(ctx, onSelected)
                        else -> locales.getOrNull(index - 1)?.first?.let {
                            showEdgeVoicePicker(ctx, it, onSelected)
                        }
                    }
                }
            }
        }
    }

    private fun openUnifiedVoicePicker(
        ctx: Context,
        onSelected: (() -> Unit)? = null,
    ) {
        val isEdgeActive = viewModel.isEdgeTTSEngine()
        val activeEdgeLabel = EdgeTtsVoiceCatalog
            .findVoice(viewModel.getSelectedEdgeTTSVoiceName())
            ?.compactLabel()
            ?: viewModel.getSelectedEdgeTTSVoiceName()
        val edgeOption = if (isEdgeActive) {
            "★ Edge TTS • $activeEdgeLabel"
        } else {
            "★ Edge TTS (Neural Voices)"
        }
        val options = listOf(
            edgeOption,
            "System TTS Voices",
            "${ctx.getString(R.string.default_text)} (System)",
        )
        ctx.showDialog(
            options,
            if (isEdgeActive) 0 else 1,
            ctx.getString(R.string.tts_locale),
            false,
            {}
        ) { index ->
            when (index) {
                0 -> showEdgeVoicePicker(ctx, null, onSelected)
                1 -> showSystemVoicePicker(ctx, onSelected)
                2 -> {
                    viewModel.setTTSVoice(null)
                    onSelected?.invoke()
                }
            }
        }
    }

    private fun showAdvancedTtsDialog() {
        val palette = buildReaderDialogPalette()
        val resume = viewModel.getLastSpokenSentenceResume()
        val savedNovelPrefs = viewModel.getNovelTtsPrefs()

        val readableAccent = when {
            palette.isLight && androidx.core.graphics.ColorUtils.calculateLuminance(palette.accentColor) > 0.42 ->
                androidx.core.graphics.ColorUtils.blendARGB(palette.accentColor, 0xFF18181B.toInt(), 0.45f)
            !palette.isLight && androidx.core.graphics.ColorUtils.calculateLuminance(palette.accentColor) < 0.22 ->
                androidx.core.graphics.ColorUtils.blendARGB(palette.accentColor, Color.WHITE, 0.45f)
            else -> palette.accentColor
        }
        val onAccentColor = if (androidx.core.graphics.ColorUtils.calculateLuminance(palette.accentColor) > 0.55) {
            0xFF18181B.toInt()
        } else {
            Color.WHITE
        }
        val onReadableAccent = if (androidx.core.graphics.ColorUtils.calculateLuminance(readableAccent) > 0.55) {
            0xFF18181B.toInt()
        } else {
            Color.WHITE
        }
        val checkboxTint = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(readableAccent, palette.mutedTextColor),
        )

        val scrollView = android.widget.ScrollView(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20.toPx, 8.toPx, 20.toPx, 10.toPx)
        }
        scrollView.addView(root)

        var dialogRef: AlertDialog? = null

        fun makeSectionLabel(text: String, topDp: Int = 14): android.widget.TextView {
            return android.widget.TextView(this).apply {
                this.text = text
                textSize = 11f
                letterSpacing = 0.09f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(readableAccent)
                setPadding(0, topDp.toPx, 0, 6.toPx)
            }
        }

        fun makeCard(): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 14.toPx.toFloat()
                    setColor(palette.cardFillColor)
                    setStroke(1.toPx, palette.borderColor)
                }
                setPadding(12.toPx, 10.toPx, 12.toPx, 10.toPx)
            }
        }

        fun styleChip(tv: android.widget.TextView, isSelected: Boolean) {
            tv.setTextColor(if (isSelected) onAccentColor else palette.textColor)
            tv.setTypeface(null, if (isSelected) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
            tv.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 16.toPx.toFloat()
                setColor(if (isSelected) palette.accentColor else palette.cardFillColor)
                if (!isSelected) setStroke(1.toPx, palette.borderColor)
            }
        }

        fun reapplyTtsLockIfActive() {
            if (viewModel.isTtsPauseLockMatchActive()) {
                if (viewModel.effectiveTtsScrollModeNow() == TtsScrollMode.MANUAL) {
                    lockTop = null
                    lockBottom = null
                } else {
                    binding.realText.post {
                        if (!isFinishing && !isDestroyed) {
                            updateTTSLine(viewModel.ttsLine.value)
                        }
                    }
                }
            }
        }

        // 1. ENGINE & VOICE
        lateinit var refreshNovelPresetUi: () -> Unit
        root.addView(makeSectionLabel("ENGINE & VOICE", topDp = 2))
        val engineCard = makeCard()
        val engineRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val edgeChip = android.widget.TextView(this).apply {
            text = "Edge Neural TTS"
            textSize = 13f
            gravity = android.view.Gravity.CENTER
            setPadding(12.toPx, 8.toPx, 12.toPx, 8.toPx)
        }
        val systemChip = android.widget.TextView(this).apply {
            text = "System TTS"
            textSize = 13f
            gravity = android.view.Gravity.CENTER
            setPadding(12.toPx, 8.toPx, 12.toPx, 8.toPx)
        }
        engineRow.addView(
            edgeChip,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 6.toPx },
        )
        engineRow.addView(
            systemChip,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        val activeVoiceSummary = android.widget.TextView(this).apply {
            textSize = 13f
            setTextColor(palette.mutedTextColor)
            setPadding(0, 8.toPx, 0, 8.toPx)
        }
        val voiceActionsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val chooseVoiceBtn = com.google.android.material.button.MaterialButton(this).apply {
            text = "Choose Voice"
            isAllCaps = false
            setTextColor(palette.textColor)
            backgroundTintList = ColorStateList.valueOf(palette.cardFillColor)
            strokeColor = ColorStateList.valueOf(palette.borderColor)
            strokeWidth = 1.toPx
            cornerRadius = 18.toPx
        }
        val chooseLangBtn = com.google.android.material.button.MaterialButton(this).apply {
            text = "Language"
            isAllCaps = false
            setTextColor(palette.textColor)
            backgroundTintList = ColorStateList.valueOf(palette.cardFillColor)
            strokeColor = ColorStateList.valueOf(palette.borderColor)
            strokeWidth = 1.toPx
            cornerRadius = 18.toPx
        }
        voiceActionsRow.addView(
            chooseVoiceBtn,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 6.toPx },
        )
        voiceActionsRow.addView(
            chooseLangBtn,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT),
        )

        lateinit var refreshEdgeSectionVisibility: () -> Unit
        fun refreshEngineUi() {
            val isEdge = viewModel.isEdgeTTSEngine()
            styleChip(edgeChip, isEdge)
            styleChip(systemChip, !isEdge)
            activeVoiceSummary.text = if (isEdge) {
                val raw = viewModel.getSelectedEdgeTTSVoiceName()
                val label = EdgeTtsVoiceCatalog.findVoice(raw)?.displayLabel() ?: raw
                "Active: $label"
            } else {
                val savedSys = BaseApplication.getKey<String>(EPUB_VOICE)
                if (!savedSys.isNullOrBlank()) {
                    "Active System Voice: $savedSys"
                } else {
                    "Active System Voice: Device Default"
                }
            }
            chooseLangBtn.text = if (isEdge) "Region" else "Language"
            refreshEdgeSectionVisibility()
            refreshNovelPresetUi()
        }

        edgeChip.setOnClickListener {
            if (!viewModel.isEdgeTTSEngine()) {
                viewModel.setEngineToEdge(true)
                refreshEngineUi()
            }
        }
        systemChip.setOnClickListener {
            if (viewModel.isEdgeTTSEngine()) {
                viewModel.setEngineToEdge(false)
                refreshEngineUi()
            }
        }
        chooseVoiceBtn.setOnClickListener {
            if (viewModel.isEdgeTTSEngine()) {
                showEdgeVoicePicker(this, null) { refreshEngineUi() }
            } else {
                showSystemVoicePicker(this) { refreshEngineUi() }
            }
        }
        chooseLangBtn.setOnClickListener {
            if (viewModel.isEdgeTTSEngine()) {
                openEdgeLanguagePicker(this) { refreshEngineUi() }
            } else {
                openSystemLanguagePicker(this) { refreshEngineUi() }
            }
        }
        engineCard.addView(engineRow)
        engineCard.addView(activeVoiceSummary)
        engineCard.addView(voiceActionsRow)
        root.addView(engineCard)

        // 2. SPEED & PITCH
        root.addView(makeSectionLabel("SPEED & PITCH"))
        val audioCard = makeCard()
        val speedHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        val speedLabel = android.widget.TextView(this).apply {
            textSize = 13.5f
            setTextColor(palette.textColor)
        }
        val speedReset = android.widget.TextView(this).apply {
            text = "Reset"
            textSize = 12f
            setTextColor(readableAccent)
            setPadding(8.toPx, 4.toPx, 4.toPx, 4.toPx)
        }
        speedHeader.addView(speedLabel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        speedHeader.addView(speedReset)

        val speedSlider = Slider(this).apply {
            valueFrom = 0.5f
            valueTo = 3.0f
            stepSize = 0.1f
            setValueRounded(viewModel.ttsSpeed)
            thumbTintList = ColorStateList.valueOf(palette.accentColor)
            trackActiveTintList = ColorStateList.valueOf(palette.accentColor)
        }

        val pitchHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(0, 6.toPx, 0, 0)
        }
        val pitchLabel = android.widget.TextView(this).apply {
            textSize = 13.5f
            setTextColor(palette.textColor)
        }
        val pitchReset = android.widget.TextView(this).apply {
            text = "Reset"
            textSize = 12f
            setTextColor(readableAccent)
            setPadding(8.toPx, 4.toPx, 4.toPx, 4.toPx)
        }
        pitchHeader.addView(pitchLabel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        pitchHeader.addView(pitchReset)

        val pitchSlider = Slider(this).apply {
            valueFrom = 0.5f
            valueTo = 2.0f
            stepSize = 0.1f
            setValueRounded(viewModel.ttsPitch)
            thumbTintList = ColorStateList.valueOf(palette.accentColor)
            trackActiveTintList = ColorStateList.valueOf(palette.accentColor)
        }

        lateinit var refreshEdgeGapControlUi: () -> Unit
        fun refreshSpeedPitchLabels() {
            speedLabel.text = "Speaking Speed: ${String.format(Locale.US, "%.1fx", viewModel.ttsSpeed)}"
            pitchLabel.text = "Voice Pitch: ${String.format(Locale.US, "%.1f", viewModel.ttsPitch)}"
            refreshEdgeGapControlUi()
            refreshNovelPresetUi()
        }
        speedSlider.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                viewModel.ttsSpeed = value
                refreshSpeedPitchLabels()
            }
        }
        speedReset.setOnClickListener {
            viewModel.ttsSpeed = 1.0f
            speedSlider.setValueRounded(1.0f)
            refreshSpeedPitchLabels()
        }
        pitchSlider.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                viewModel.ttsPitch = value
                refreshSpeedPitchLabels()
            }
        }
        pitchReset.setOnClickListener {
            viewModel.ttsPitch = 1.0f
            pitchSlider.setValueRounded(1.0f)
            refreshSpeedPitchLabels()
        }

        audioCard.addView(speedHeader)
        audioCard.addView(speedSlider)
        audioCard.addView(pitchHeader)
        audioCard.addView(pitchSlider)
        root.addView(audioCard)

        // 3. SCROLL & PAUSE LOCK
        root.addView(makeSectionLabel("SCROLL & PAUSE LOCK"))
        val scrollLockCard = makeCard()
        val followModeTitle = android.widget.TextView(this).apply {
            text = "Active Follow Mode"
            textSize = 13f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(palette.textColor)
        }
        val followModeDesc = android.widget.TextView(this).apply {
            textSize = 12f
            setTextColor(palette.mutedTextColor)
            setPadding(0, 2.toPx, 0, 8.toPx)
        }
        val followModeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val followModes = listOf(
            "Top Lock" to TtsScrollMode.CLASSIC_TOP,
            "Free Drag" to TtsScrollMode.STICKY_LOCK,
            "Manual" to TtsScrollMode.MANUAL,
        )
        val followModeChips = ArrayList<android.widget.TextView>()

        val pauseModeTitle = android.widget.TextView(this).apply {
            text = "When TTS is Paused"
            textSize = 13f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(palette.textColor)
            setPadding(0, 12.toPx, 0, 0)
        }
        val pauseModeDesc = android.widget.TextView(this).apply {
            textSize = 12f
            setTextColor(palette.mutedTextColor)
            setPadding(0, 2.toPx, 0, 8.toPx)
        }
        val pauseModeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val pauseModes = TtsPauseScrollMode.entries
        val pauseModeChips = ArrayList<android.widget.TextView>()

        val dragClampCheck = com.google.android.material.checkbox.MaterialCheckBox(this).apply {
            text = "Keep active sentence inside screen while dragging"
            textSize = 13.5f
            isChecked = viewModel.ttsDragClamp
            setTextColor(palette.textColor)
            buttonTintList = checkboxTint
            buttonIconTintList = ColorStateList.valueOf(onReadableAccent)
            setOnCheckedChangeListener { _, isChecked ->
                viewModel.ttsDragClamp = isChecked
                if (!isChecked) {
                    lockTop = null
                    lockBottom = null
                }
                reapplyTtsLockIfActive()
            }
        }
        val chapterLockCheck = com.google.android.material.checkbox.MaterialCheckBox(this).apply {
            text = "Lock scrolling within current chapter during TTS"
            textSize = 13.5f
            isChecked = viewModel.ttsChapterLock
            setTextColor(palette.textColor)
            buttonTintList = checkboxTint
            buttonIconTintList = ColorStateList.valueOf(onReadableAccent)
            setOnCheckedChangeListener { _, isChecked ->
                viewModel.ttsChapterLock = isChecked
            }
        }

        fun refreshScrollLockUi() {
            val activeFollow = viewModel.ttsScrollMode
            followModeDesc.text = when (activeFollow) {
                TtsScrollMode.CLASSIC_TOP -> "Anchors spoken sentences to top and prevents scrolling past them."
                TtsScrollMode.STICKY_LOCK -> "Smoothly follows sentences; lets you peek around with a cooldown."
                TtsScrollMode.MANUAL -> "TTS reads aloud without moving or locking your scroll position."
            }
            followModes.forEachIndexed { idx, (_, mode) ->
                followModeChips.getOrNull(idx)?.let { styleChip(it, activeFollow == mode) }
            }
            dragClampCheck.isEnabled = activeFollow == TtsScrollMode.CLASSIC_TOP ||
                viewModel.ttsPauseScrollMode == TtsPauseScrollMode.STRICT_LOCK
            dragClampCheck.alpha = if (dragClampCheck.isEnabled) 1.0f else 0.48f

            val activePause = viewModel.ttsPauseScrollMode
            pauseModeDesc.text = activePause.description
            pauseModes.forEachIndexed { idx, mode ->
                pauseModeChips.getOrNull(idx)?.let { styleChip(it, activePause == mode) }
            }
        }

        followModes.forEachIndexed { idx, (label, mode) ->
            val chip = android.widget.TextView(this).apply {
                text = label
                textSize = 12.5f
                gravity = android.view.Gravity.CENTER
                setPadding(8.toPx, 7.toPx, 8.toPx, 7.toPx)
                setOnClickListener {
                    viewModel.ttsScrollMode = mode
                    lockTop = null
                    lockBottom = null
                    refreshScrollLockUi()
                    reapplyTtsLockIfActive()
                }
            }
            followModeChips.add(chip)
            followModeRow.addView(
                chip,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < followModes.lastIndex) marginEnd = 6.toPx
                },
            )
        }

        pauseModes.forEachIndexed { idx, mode ->
            val chip = android.widget.TextView(this).apply {
                text = mode.label
                textSize = 12f
                gravity = android.view.Gravity.CENTER
                setPadding(6.toPx, 7.toPx, 6.toPx, 7.toPx)
                setOnClickListener {
                    viewModel.ttsPauseScrollMode = mode
                    lockTop = null
                    lockBottom = null
                    refreshScrollLockUi()
                    reapplyTtsLockIfActive()
                }
            }
            pauseModeChips.add(chip)
            pauseModeRow.addView(
                chip,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < pauseModes.lastIndex) marginEnd = 6.toPx
                },
            )
        }

        scrollLockCard.addView(followModeTitle)
        scrollLockCard.addView(followModeDesc)
        scrollLockCard.addView(followModeRow)
        scrollLockCard.addView(pauseModeTitle)
        scrollLockCard.addView(pauseModeDesc)
        scrollLockCard.addView(pauseModeRow)
        scrollLockCard.addView(dragClampCheck, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 6.toPx })
        scrollLockCard.addView(chapterLockCheck)
        root.addView(scrollLockCard)
        refreshScrollLockUi()

        // 4. EDGE TTS TIMING
        val edgeSectionLabel = makeSectionLabel("EDGE TTS SENTENCE TIMING")
        root.addView(edgeSectionLabel)
        val edgeTimingCard = makeCard()
        val edgeGapEnabledCheck = com.google.android.material.checkbox.MaterialCheckBox(this).apply {
            text = "Pause slightly between sentences"
            textSize = 13.5f
            isChecked = viewModel.edgeTtsSentenceGapEnabled
            setTextColor(palette.textColor)
            buttonTintList = checkboxTint
            buttonIconTintList = ColorStateList.valueOf(onReadableAccent)
        }
        val edgeGapStatus = android.widget.TextView(this).apply {
            textSize = 12.5f
            setTextColor(palette.mutedTextColor)
            setPadding(0, 2.toPx, 0, 2.toPx)
        }
        val edgeGapSlider = Slider(this).apply {
            valueFrom = 0f
            valueTo = EdgeTtsProtocol.MAX_SENTENCE_GAP_MS.toFloat()
            stepSize = 25f
            val snappedGap = ((viewModel.edgeTtsSentenceGapMs / 25f).roundToInt() * 25f)
                .coerceIn(0f, EdgeTtsProtocol.MAX_SENTENCE_GAP_MS.toFloat())
            setValueRounded(snappedGap)
            thumbTintList = ColorStateList.valueOf(palette.accentColor)
            trackActiveTintList = ColorStateList.valueOf(palette.accentColor)
        }
        val edgeAutoScaleCheck = com.google.android.material.checkbox.MaterialCheckBox(this).apply {
            text = "Auto-scale sentence pause with speed"
            textSize = 13.5f
            isChecked = viewModel.edgeTtsGapAutoScaleSpeed
            setTextColor(palette.textColor)
            buttonTintList = checkboxTint
            buttonIconTintList = ColorStateList.valueOf(onReadableAccent)
        }
        val edgeCalibrateBtn = com.google.android.material.button.MaterialButton(this).apply {
            isAllCaps = false
            setTextColor(palette.textColor)
            backgroundTintList = ColorStateList.valueOf(palette.cardFillColor)
            strokeColor = ColorStateList.valueOf(palette.borderColor)
            strokeWidth = 1.toPx
            cornerRadius = 18.toPx
        }

        refreshEdgeGapControlUi = {
            val enabled = viewModel.edgeTtsSentenceGapEnabled
            val baseMs = viewModel.edgeTtsSentenceGapMs
            val autoScale = viewModel.edgeTtsGapAutoScaleSpeed
            val effectiveMs = viewModel.effectiveEdgeGapMs()
            val refStr = String.format(Locale.US, "%.1fx", viewModel.edgeTtsGapRefSpeed)
            val curStr = String.format(Locale.US, "%.1fx", viewModel.ttsSpeed)
            edgeGapStatus.text = when {
                !enabled || baseMs == 0 -> "Off (0 ms continuous)"
                autoScale -> "$baseMs ms base • $effectiveMs ms at $curStr (ref $refStr)"
                else -> "$baseMs ms fixed gap between sentences"
            }
            edgeGapSlider.isEnabled = enabled
            edgeGapSlider.alpha = if (enabled) 1.0f else 0.45f
            edgeAutoScaleCheck.isEnabled = enabled
            edgeAutoScaleCheck.alpha = if (enabled) 1.0f else 0.45f
            edgeCalibrateBtn.isEnabled = enabled
            edgeCalibrateBtn.alpha = if (enabled) 1.0f else 0.45f
            edgeCalibrateBtn.text = if (autoScale) {
                "Lock pause feel at $curStr (ref $refStr)"
            } else {
                "Match pause feel to current speed ($curStr)"
            }
        }
        refreshEdgeSectionVisibility = {
            val isEdge = viewModel.isEdgeTTSEngine()
            edgeSectionLabel.isVisible = isEdge
            edgeTimingCard.isVisible = isEdge
        }
        edgeGapEnabledCheck.setOnCheckedChangeListener { _, isChecked ->
            viewModel.edgeTtsSentenceGapEnabled = isChecked
            refreshEdgeGapControlUi()
        }
        edgeGapSlider.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                viewModel.edgeTtsSentenceGapMs = value.roundToInt()
            }
            refreshEdgeGapControlUi()
        }
        edgeAutoScaleCheck.setOnCheckedChangeListener { _, isChecked ->
            viewModel.edgeTtsGapAutoScaleSpeed = isChecked
            refreshEdgeGapControlUi()
        }
        edgeCalibrateBtn.setOnClickListener {
            viewModel.calibrateEdgeGapToCurrentSpeed()
            edgeGapEnabledCheck.isChecked = true
            edgeAutoScaleCheck.isChecked = true
            val speedStr = String.format(Locale.US, "%.1fx", viewModel.ttsSpeed)
            showToast("Edge TTS gap calibrated to $speedStr")
            refreshEdgeGapControlUi()
        }

        edgeTimingCard.addView(edgeGapEnabledCheck)
        edgeTimingCard.addView(edgeGapStatus)
        edgeTimingCard.addView(edgeGapSlider)
        edgeTimingCard.addView(edgeAutoScaleCheck)
        edgeTimingCard.addView(edgeCalibrateBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 4.toPx })
        root.addView(edgeTimingCard)

        // 5. SLEEP TIMER
        root.addView(makeSectionLabel("SLEEP TIMER"))
        val sleepStatus = android.widget.TextView(this).apply {
            textSize = 13f
            setTextColor(palette.mutedTextColor)
            setPadding(0, 0, 0, 6.toPx)
        }
        root.addView(sleepStatus)

        val presets = listOf(
            Triple("Off", TtsSleepTimerMode.OFF, 0L),
            Triple("15m", TtsSleepTimerMode.DURATION, 15L * 60_000L),
            Triple("30m", TtsSleepTimerMode.DURATION, 30L * 60_000L),
            Triple("45m", TtsSleepTimerMode.DURATION, 45L * 60_000L),
            Triple("60m", TtsSleepTimerMode.DURATION, 60L * 60_000L),
            Triple("Ch. end", TtsSleepTimerMode.END_OF_CHAPTER, 0L),
        )
        val chipViews = ArrayList<android.widget.TextView>()

        fun refreshSleepUi() {
            val activeMode = viewModel.ttsSleepMode
            val activeDuration = viewModel.ttsTimer
            sleepStatus.text = when (activeMode) {
                TtsSleepTimerMode.OFF -> "Off — keeps reading until you stop"
                TtsSleepTimerMode.END_OF_CHAPTER -> "Stops automatically at the end of this chapter"
                TtsSleepTimerMode.DURATION -> {
                    val mins = (activeDuration / 60_000L).coerceAtLeast(1L)
                    "Stops after $mins min of listening"
                }
            }
            presets.forEachIndexed { idx, (_, mode, ms) ->
                val isSelected = activeMode == mode && (mode != TtsSleepTimerMode.DURATION || activeDuration == ms)
                chipViews.getOrNull(idx)?.let { styleChip(it, isSelected) }
            }
        }

        val timerScroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        val timerRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        presets.forEach { (label, mode, ms) ->
            val chip = android.widget.TextView(this).apply {
                text = label
                textSize = 13f
                setPadding(13.toPx, 7.toPx, 13.toPx, 7.toPx)
                setOnClickListener {
                    viewModel.ttsSleepMode = mode
                    viewModel.ttsTimer = ms
                    if (mode != TtsSleepTimerMode.DURATION) {
                        viewModel.ttsTimeRemaining.postValue(null)
                    }
                    refreshSleepUi()
                }
            }
            chipViews.add(chip)
            timerRow.addView(
                chip,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { marginEnd = 6.toPx },
            )
        }
        timerScroll.addView(timerRow)
        root.addView(timerScroll)
        refreshSleepUi()

        // 6. PLAYBACK & RESUME
        root.addView(makeSectionLabel("PLAYBACK & RESUME"))
        val autoNextCheck = com.google.android.material.checkbox.MaterialCheckBox(this).apply {
            text = "Continue to next chapter automatically"
            textSize = 14f
            isChecked = viewModel.ttsAutoNextChapter
            setTextColor(palette.textColor)
            buttonTintList = checkboxTint
            buttonIconTintList = ColorStateList.valueOf(onReadableAccent)
            setOnCheckedChangeListener { _, isChecked ->
                viewModel.ttsAutoNextChapter = isChecked
            }
        }
        root.addView(autoNextCheck)

        val resumeCard = makeCard()
        if (resume != null) {
            val info = android.widget.TextView(this).apply {
                text = "Last spoken: Ch. ${resume.chapterIndex + 1} • “${resume.sentencePreview.take(72)}”"
                textSize = 13.5f
                setTextColor(palette.textColor)
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
            }
            val resumeBtn = com.google.android.material.button.MaterialButton(this).apply {
                text = "Resume from saved sentence"
                isAllCaps = false
                setTextColor(onAccentColor)
                backgroundTintList = ColorStateList.valueOf(palette.accentColor)
                cornerRadius = 18.toPx
                setOnClickListener {
                    dialogRef?.dismiss()
                    if (!viewModel.resumeFromLastSpokenSentence()) {
                        showToast("Could not resume saved sentence")
                    }
                }
            }
            resumeCard.addView(info)
            resumeCard.addView(
                resumeBtn,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = 8.toPx },
            )
        } else {
            resumeCard.addView(android.widget.TextView(this).apply {
                text = "Start TTS reading once and your exact sentence will be saved here."
                textSize = 13f
                setTextColor(palette.mutedTextColor)
            })
        }
        root.addView(resumeCard)

        // 7. PER-NOVEL PRESET
        root.addView(makeSectionLabel("THIS NOVEL"))
        val novelCard = makeCard()
        val presetSummary = android.widget.TextView(this).apply {
            textSize = 13f
            setTextColor(if (savedNovelPrefs != null) palette.textColor else palette.mutedTextColor)
        }
        val novelBtns = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 8.toPx, 0, 0)
        }
        val savePresetBtn = com.google.android.material.button.MaterialButton(this).apply {
            isAllCaps = false
            setTextColor(palette.textColor)
            backgroundTintList = ColorStateList.valueOf(palette.cardFillColor)
            strokeColor = ColorStateList.valueOf(palette.borderColor)
            strokeWidth = 1.toPx
            cornerRadius = 18.toPx
        }
        val resetPresetBtn = com.google.android.material.button.MaterialButton(this).apply {
            text = "Reset"
            isAllCaps = false
            setTextColor(0xFFF87171.toInt())
            backgroundTintList = ColorStateList.valueOf(
                androidx.core.graphics.ColorUtils.setAlphaComponent(0xFFEF4444.toInt(), 26)
            )
            strokeColor = ColorStateList.valueOf(
                androidx.core.graphics.ColorUtils.setAlphaComponent(0xFFEF4444.toInt(), 90)
            )
            strokeWidth = 1.toPx
            cornerRadius = 18.toPx
        }

        refreshNovelPresetUi = {
            val current = viewModel.getNovelTtsPrefs()
            if (current != null) {
                presetSummary.text = "Saved for this novel:\n${viewModel.getTtsPresetSummary(current)}"
                presetSummary.setTextColor(palette.textColor)
                savePresetBtn.text = "Update preset"
                resetPresetBtn.isVisible = true
            } else {
                presetSummary.text = "Using global voice & speed:\n${viewModel.getTtsPresetSummary(null)}"
                presetSummary.setTextColor(palette.mutedTextColor)
                savePresetBtn.text = "Save for this novel"
                resetPresetBtn.isVisible = false
            }
        }

        savePresetBtn.setOnClickListener {
            if (viewModel.saveCurrentTtsAsNovelDefault()) {
                refreshNovelPresetUi()
                showToast("Saved TTS preset for this novel")
            }
        }
        resetPresetBtn.setOnClickListener {
            viewModel.clearNovelTtsOverride()
            refreshNovelPresetUi()
            showToast("Cleared per-novel TTS preset")
        }

        novelBtns.addView(
            savePresetBtn,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = 6.toPx
            },
        )
        novelBtns.addView(
            resetPresetBtn,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ),
        )
        novelCard.addView(presetSummary)
        novelCard.addView(novelBtns)
        root.addView(novelCard)

        refreshEngineUi()
        refreshSpeedPitchLabels()

        dialogRef = showGlassAlertDialog(
            AlertDialog.Builder(this, R.style.AlertDialogCustom)
                .setTitle("TTS Controls")
                .setView(scrollView)
                .setPositiveButton("Done", null),
            palette,
        )
    }

    private fun showTranslateSelectionDialog(selectedText: String) {
        val palette = buildReaderDialogPalette()
        val fromLang = viewModel.mlFromLanguage
        val toLang = viewModel.mlToLanguage
        val progressDialog = showGlassAlertDialog(
            AlertDialog.Builder(this, R.style.AlertDialogCustom)
                .setTitle("Translating…")
                .setMessage("$fromLang → $toLang")
                .setCancelable(true),
            palette,
        )

        lifecycleScope.launch(Dispatchers.IO) {
            val result = runCatching {
                com.lagradost.quicknovel.util.translation.GoogleTranslateOnline.onlineTranslate(
                    textList = listOf(selectedText),
                    from = fromLang,
                    to = toLang,
                    progress = { _, _ -> },
                ).firstOrNull().orEmpty()
            }
            withContext(Dispatchers.Main) {
                if (isFinishing || isDestroyed) return@withContext
                runCatching { progressDialog.dismiss() }
                result.onSuccess { translated ->
                    val display = translated.ifBlank { selectedText }
                    showGlassAlertDialog(
                        AlertDialog.Builder(this@ReadActivity2, R.style.AlertDialogCustom)
                            .setTitle("Translation ($fromLang → $toLang)")
                            .setMessage(display)
                            .setPositiveButton("Copy") { _, _ ->
                                val cm = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                cm.setPrimaryClip(android.content.ClipData.newPlainText("Translation", display))
                                showToast("Copied translation")
                            }
                            .setNegativeButton("Close", null),
                        palette,
                    )
                }.onFailure { err ->
                    showGlassAlertDialog(
                        AlertDialog.Builder(this@ReadActivity2, R.style.AlertDialogCustom)
                            .setTitle("Translation unavailable")
                            .setMessage("Could not translate offline or right now: ${err.message ?: err.javaClass.simpleName}")
                            .setPositiveButton(R.string.ok, null),
                        palette,
                    )
                }
            }
        }
    }

    private fun showInChapterSearchDialog() {
        val palette = buildReaderDialogPalette()
        val originalScroll = viewModel.getCurrentScrollPosition()
        var matches: List<InChapterSearchMatch> = emptyList()
        var matchIndex = -1
        var currentQuery = ""

        val container = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(20.toPx, 12.toPx, 20.toPx, 6.toPx)
        }
        val queryInput = android.widget.EditText(this).apply {
            hint = "Search loaded chapter text…"
            isSingleLine = true
        }.also { styleGlassInput(it, palette) }
        val statusText = android.widget.TextView(this).apply {
            text = "Enter a word or phrase"
            setTextColor(palette.mutedTextColor)
            setPadding(0, 12.toPx, 0, 8.toPx)
        }
        val previewText = android.widget.TextView(this).apply {
            text = ""
            setTextColor(palette.textColor)
            maxLines = 3
        }
        val navRow = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            setPadding(0, 12.toPx, 0, 0)
        }
        val makeNavBtn: (String) -> com.google.android.material.button.MaterialButton = { label ->
            com.google.android.material.button.MaterialButton(this).apply {
                text = label
                isAllCaps = false
                setTextColor(palette.textColor)
                backgroundTintList = ColorStateList.valueOf(palette.cardFillColor)
                strokeColor = ColorStateList.valueOf(palette.borderColor)
                strokeWidth = 1.toPx
                cornerRadius = 14.toPx
            }
        }
        val prevBtn = makeNavBtn("Prev")
        val nextBtn = makeNavBtn("Next")
        navRow.addView(
            prevBtn,
            android.widget.LinearLayout.LayoutParams(0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = 6.toPx
            },
        )
        navRow.addView(
            nextBtn,
            android.widget.LinearLayout.LayoutParams(0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = 6.toPx
            },
        )

        container.addView(queryInput)
        container.addView(statusText)
        container.addView(previewText)
        container.addView(navRow)

        fun jumpToMatch(idx: Int) {
            if (matches.isEmpty()) return
            matchIndex = ((idx % matches.size) + matches.size) % matches.size
            val m = matches[matchIndex]
            statusText.text = "${matchIndex + 1} / ${matches.size} matches"
            previewText.text = m.snippet
            textAdapter.setSearchHighlight(currentQuery, m)
            viewModel.scrollToDesired(ScrollIndex(m.chapterIndex, 0, m.charOffsetInChapter))
        }

        queryInput.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                currentQuery = s?.toString().orEmpty().trim()
                if (currentQuery.isEmpty()) {
                    matches = emptyList()
                    matchIndex = -1
                    statusText.text = "Enter a word or phrase"
                    previewText.text = ""
                    textAdapter.setSearchHighlight("", null)
                    return
                }
                matches = ReaderIntelligenceEngine.searchChapterBlocks(
                    blocks = viewModel.getCurrentChapterTextBlocks(),
                    query = currentQuery,
                )
                if (matches.isEmpty()) {
                    matchIndex = -1
                    statusText.text = "No matches found"
                    previewText.text = ""
                    textAdapter.setSearchHighlight(currentQuery, null)
                } else {
                    jumpToMatch(0)
                }
            }
        })

        prevBtn.setOnClickListener { jumpToMatch(matchIndex - 1) }
        nextBtn.setOnClickListener { jumpToMatch(matchIndex + 1) }

        showGlassAlertDialog(
            AlertDialog.Builder(this, R.style.AlertDialogCustom)
                .setTitle("Search in Chapter")
                .setView(container)
                .setPositiveButton("Stay here") { _, _ ->
                    textAdapter.setSearchHighlight("", null)
                }
                .setNegativeButton("Restore") { _, _ ->
                    textAdapter.setSearchHighlight("", null)
                    originalScroll?.let { viewModel.scrollToDesired(it) }
                }
                .setOnCancelListener {
                    textAdapter.setSearchHighlight("", null)
                    originalScroll?.let { viewModel.scrollToDesired(it) }
                },
            palette,
        )
    }

    private fun showReaderBookmarksDialog() {
        val novelKey = viewModel.getCurrentBookNovelKey()
        val novelTitle = viewModel.getCurrentBookTitle()
        val bookmarks = ReaderIntelligenceStore.getBookmarksForNovel(this, novelKey)

        val options = mutableListOf("+ Bookmark current position")
        bookmarks.forEach { bm ->
            val noteSuffix = if (bm.note.isNotBlank()) " — ${bm.note}" else ""
            val chLabel = bm.chapterTitle.ifBlank { "Ch. ${bm.chapterIndex + 1}" }
            options.add("$chLabel$noteSuffix\n${bm.snippet.take(64)}")
        }

        showDialog(
            options,
            -1,
            "Bookmarks",
            false,
            {},
        ) { which ->
            val palette = buildReaderDialogPalette()
            if (which == 0) {
                val pos = viewModel.getCurrentScrollPosition() ?: ScrollIndex(0, 0, 0)
                val chTitle = viewModel.getCurrentChapterTitleString(this, pos.index)
                val firstSnippet = ReaderIntelligenceEngine.snippetNearOffset(
                    blocks = viewModel.getCurrentChapterTextBlocks(),
                    chapterIndex = pos.index,
                    targetCharOffset = pos.char,
                    fallback = chTitle,
                )
                val noteInput = android.widget.EditText(this).apply {
                    hint = "Optional title or note"
                }.also { styleGlassInput(it, palette) }
                val holder = android.widget.FrameLayout(this).apply {
                    setPadding(20.toPx, 12.toPx, 20.toPx, 4.toPx)
                    addView(noteInput)
                }
                showGlassAlertDialog(
                    AlertDialog.Builder(this, R.style.AlertDialogCustom)
                        .setTitle("Add Bookmark")
                        .setMessage(chTitle)
                        .setView(holder)
                        .setPositiveButton("Save") { _, _ ->
                            ReaderIntelligenceStore.addOrUpdateBookmark(
                                context = this,
                                novelKey = novelKey,
                                novelTitle = novelTitle,
                                chapterIndex = pos.index,
                                chapterTitle = chTitle,
                                charOffset = pos.char,
                                snippet = firstSnippet,
                                note = noteInput.text?.toString().orEmpty(),
                            )
                            showToast("Bookmark saved")
                        }
                        .setNegativeButton(R.string.cancel, null),
                    palette,
                )
            } else {
                val bm = bookmarks.getOrNull(which - 1) ?: return@showDialog
                showGlassAlertDialog(
                    AlertDialog.Builder(this, R.style.AlertDialogCustom)
                        .setTitle(bm.chapterTitle.ifBlank { "Chapter ${bm.chapterIndex + 1}" })
                        .setMessage(buildString {
                            if (bm.note.isNotBlank()) {
                                append(bm.note)
                                append("\n\n")
                            }
                            append(bm.snippet)
                        })
                        .setPositiveButton("Jump") { _, _ ->
                            val target = ReaderIntelligenceEngine.resolvePassagePosition(
                                targetChapterIndex = bm.chapterIndex,
                                targetCharOffset = bm.charOffset,
                                totalChapters = viewModel.getCurrentChapterCount(),
                            )
                            if (target == null) {
                                showToast("Chapter no longer available")
                            } else {
                                viewModel.seekToChapterAndChar(target.first, target.second)
                            }
                        }
                        .setNeutralButton("Delete") { _, _ ->
                            ReaderIntelligenceStore.removeBookmark(this, bm.id)
                            showToast("Bookmark deleted")
                        }
                        .setNegativeButton("Close", null),
                    palette,
                )
            }
        }
    }

    fun openCloudflareVerification(chapterIndex: Int, url: String) {
        lifecycleScope.launch {
            com.lagradost.quicknovel.network.CloudflareChallengeManager.verify(this@ReadActivity2, url)
            viewModel.reloadChapter(chapterIndex)
        }
    }
}