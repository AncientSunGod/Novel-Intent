package com.lagradost.quicknovel.ui

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.text.Spannable
import android.text.SpannableString
import android.text.method.LinkMovementMethod
import android.text.style.BackgroundColorSpan
import android.util.TypedValue
import android.view.ActionMode
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.text.getSpans
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import androidx.viewbinding.ViewBinding
import com.lagradost.quicknovel.ChapterLoadSpanned
import com.lagradost.quicknovel.ChapterOverscrollSpanned
import com.lagradost.quicknovel.ChapterStartSpanned
import com.lagradost.quicknovel.CommonActivity.showToast
import com.lagradost.quicknovel.FailedSpanned
import com.lagradost.quicknovel.LoadingSpanned
import com.lagradost.quicknovel.MLException
import com.lagradost.quicknovel.QuickBook
import com.lagradost.quicknovel.R
import com.lagradost.quicknovel.ReadActivityViewModel
import com.lagradost.quicknovel.SpanDisplay
import com.lagradost.quicknovel.TTSHelper
import com.lagradost.quicknovel.TextSpan
import com.lagradost.quicknovel.databinding.SingleFailedBinding
import com.lagradost.quicknovel.databinding.SingleFinishedChapterBinding
import com.lagradost.quicknovel.databinding.SingleImageBinding
import com.lagradost.quicknovel.databinding.SingleLoadBinding
import com.lagradost.quicknovel.databinding.SingleLoadingBinding
import com.lagradost.quicknovel.databinding.SingleOverscrollChapterBinding
import com.lagradost.quicknovel.databinding.SingleSeparatorBinding
import com.lagradost.quicknovel.databinding.SingleTextBinding
import com.lagradost.quicknovel.mvvm.logError
import com.lagradost.quicknovel.util.Apis
import com.lagradost.quicknovel.util.UIHelper
import com.lagradost.quicknovel.util.UIHelper.popupMenu
import com.lagradost.quicknovel.util.UIHelper.showImage
import com.lagradost.quicknovel.util.UIHelper.systemFonts
import com.lagradost.quicknovel.util.toPx
import io.noties.markwon.image.AsyncDrawable
import io.noties.markwon.image.AsyncDrawableSpan
import java.io.File


const val DRAW_DRAWABLE = 1
const val DRAW_TEXT = 0
const val DRAW_LOADING = 2
const val DRAW_FAILED = 3
const val DRAW_CHAPTER = 4
const val DRAW_LOAD = 5
const val DRAW_OVERSCROLL = 6
const val DRAW_SEPARATOR = 7


data class ScrollVisibilityItem(
    val adapterPosition: Int,
    val viewHolder: RecyclerView.ViewHolder?,
)

/*
data class ScrollVisibility(
    val firstVisible: ScrollVisibilityItem,
    val firstFullyVisible: ScrollVisibilityItem,
    val lastVisible: ScrollVisibilityItem,
    val lastFullyVisible: ScrollVisibilityItem,

    val screenTop: Int,
    val screenBottom: Int,
    val screenTopBar: Int,
)*/

/** a scroll index specifies exactly where you are inside a book SHOULD NOT BE SAVED
 * as ScrollIndex innerIndex should be derived from char
 *
 * index = chapter index
 * innerIndex = what text block, innerIndex *can* be derived from char
 * char = what character in index, not local
 */
data class ScrollIndex(
    val index: Int,
    val innerIndex: Int,
    val char: Int,
)

data class ScrollVisibilityIndex(
    // first in the recyclerview
    val firstInMemory: TextVisualLine,
    // last in the recyclerview
    val lastInMemory: TextVisualLine,

    // first line you can clearly see
    val firstFullyVisible: TextVisualLine?,
    // first line you can't clearly see
    val lastHalfVisible: TextVisualLine?,

    // first line after the bottom bar you can see clearly
    val firstFullyVisibleUnderLine: TextVisualLine?
)

/** this represents a single text line split by the layout, NOT newlines,
 * SHOULD not be stored in any way as layout change or scroll with invalidate the values */
data class TextVisualLine(
    // chars are in relation to index, not span
    val startChar: Int,
    val endChar: Int,

    val index: Int,
    val innerIndex: Int,

    val top: Int,
    val bottom: Int,
)

fun TextVisualLine.toScroll(): ScrollIndex {
    return ScrollIndex(index = this.index, innerIndex = this.innerIndex, char = this.startChar)
}

fun removeHighLightedText(tv: TextView) {
    (tv as? com.lagradost.quicknovel.ui.roundedbg.RoundedBgTextView)?.clearHighlightRange()
    val existing = tv.text as? Spannable
    if (existing != null) {
        val spans = existing.getSpans<android.text.Annotation>(0, existing.length)
        var removed = false
        for (s in spans) {
            if (s.value == "rounded") {
                existing.removeSpan(s)
                removed = true
            }
        }
        if (removed) {
            tv.postInvalidateOnAnimation()
        }
        return
    }

    val rawSpanned = tv.text as? android.text.Spanned ?: return
    val hasRounded = rawSpanned.getSpans<android.text.Annotation>(0, rawSpanned.length)
        .any { it.value == "rounded" }
    if (!hasRounded) return

    val wordToSpan: Spannable = SpannableString(tv.text)
    for (s in wordToSpan.getSpans<android.text.Annotation>(0, wordToSpan.length)) {
        if (s.value == "rounded") {
            wordToSpan.removeSpan(s)
        }
    }
    tv.setText(wordToSpan, TextView.BufferType.SPANNABLE)
    tv.postInvalidateOnAnimation()
}

fun setHighLightedText(tv: TextView, start: Int, end: Int) {
    try {
        val length = tv.text.length
        val safeStart = minOf(maxOf(start, 0), length)
        val safeEnd = minOf(maxOf(end, safeStart), length)
        val roundedView = tv as? com.lagradost.quicknovel.ui.roundedbg.RoundedBgTextView
        if (safeEnd > safeStart) {
            roundedView?.setHighlightRange(safeStart, safeEnd)
        } else {
            roundedView?.clearHighlightRange()
        }

        val existingSpanned = tv.text as? android.text.Spanned
        val allAnnotations = existingSpanned?.getSpans<android.text.Annotation>(0, length)
        var roundedCount = 0
        var singleRounded: android.text.Annotation? = null
        if (allAnnotations != null) {
            for (s in allAnnotations) {
                if (s.value == "rounded") {
                    roundedCount++
                    if (roundedCount == 1) singleRounded = s
                }
            }
        }
        if (safeEnd > safeStart && roundedCount == 1 && singleRounded != null && existingSpanned != null) {
            if (existingSpanned.getSpanStart(singleRounded) == safeStart &&
                existingSpanned.getSpanEnd(singleRounded) == safeEnd
            ) {
                return
            }
        } else if (safeEnd <= safeStart && roundedCount == 0) {
            return
        }

        val currentSpannable = tv.text as? Spannable
        if (currentSpannable != null) {
            if (allAnnotations != null && roundedCount > 0) {
                for (s in allAnnotations) {
                    if (s.value == "rounded") {
                        currentSpannable.removeSpan(s)
                    }
                }
            }
            if (safeEnd > safeStart) {
                currentSpannable.setSpan(
                    android.text.Annotation("", "rounded"),
                    safeStart,
                    safeEnd,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
            tv.postInvalidateOnAnimation()
            return
        }

        val wordToSpan: Spannable = SpannableString(tv.text)
        for (s in wordToSpan.getSpans<android.text.Annotation>(0, length)) {
            if (s.value == "rounded") {
                wordToSpan.removeSpan(s)
            }
        }
        if (safeEnd > safeStart) {
            wordToSpan.setSpan(
                android.text.Annotation("", "rounded"),
                safeStart,
                safeEnd,
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        tv.setText(wordToSpan, TextView.BufferType.SPANNABLE)
        tv.postInvalidateOnAnimation()
    } catch (t: Throwable) {
        logError(t)
    }
}

const val CONFIG_COLOR = 1 shl 0
const val CONFIG_FONT = 1 shl 1
const val CONFIG_SIZE = 1 shl 2
const val CONFIG_FONT_BOLD = 1 shl 3
const val CONFIG_FONT_ITALIC = 1 shl 4
const val CONFIG_BG_COLOR = 1 shl 5
const val CONFIG_PADDING = 1 shl 6

internal object ReaderFontCache {
    private val typefaces = java.util.concurrent.ConcurrentHashMap<String, Typeface>()

    fun getTypeface(file: File): Typeface {
        val key = file.absolutePath
        return typefaces[key] ?: Typeface.createFromFile(file).also { loaded ->
            typefaces[key] = loaded
        }
    }
}

// this uses val to make it explicit copy because of lazy properties
data class TextConfig(
    val toolbarHeight: Int,
    val textColor: Int,
    val textSize: Int,
    val textFont: String,
    val defaultFont: Typeface,
    val backgroundColor: Int,
    val bionicReading: Boolean,
    val isTextSelectable: Boolean,
    /** Vertical text padding in dp */
    val verticalPadding: Float,
    val customFontsDirectory: File? = null,
) {
    private val fontFile: File? by lazy {
        if (textFont == "") null else {
            systemFonts.firstOrNull { it.name == textFont }
                ?: customFontsDirectory?.let { dir ->
                    val direct = File(dir, textFont)
                    if (direct.isFile) direct else dir.listFiles()?.firstOrNull { it.isFile && it.name == textFont }
                }
        }
    }

    private val cachedFont: Typeface by lazy {
        fontFile?.let { file -> ReaderFontCache.getTypeface(file) } ?: defaultFont
    }

    private fun setTextFont(textView: TextView, flags: Int) {
        textView.setTypeface(cachedFont, flags)
    }
    /*private fun setTextFont(textView: TextView) {
        if (cachedFont != null) textView.typeface = cachedFont

        val file = fontFile
        cachedFont = if (file == null) {
            defaultFont
            // ResourcesCompat.getFont(textView.context, R.font.google_sans)
        } else {
            Typeface.createFromFile(file)
        }
        textView.typeface = cachedFont
    }*/

    private fun setTextSize(textView: TextView) {
        textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize.toFloat())
    }

    private fun setTextPadding(textView: TextView) {
        val padding = this.verticalPadding.toPx.toInt()
        textView.setPadding(0, padding, 0, padding)
    }

    private fun setTextColor(textView: TextView) {
        textView.setTextColor(textColor)
    }

    private fun setBgTextColor(textView: TextView) {
        textView.setTextColor(backgroundColor)
    }

    fun setArgs(progressBar: ProgressBar) {
        progressBar.progressTintList = ColorStateList.valueOf(textColor)
        progressBar.indeterminateTintList = ColorStateList.valueOf(textColor)
    }

    fun setArgs(textView: TextView, args: Int) {
        if ((args and CONFIG_COLOR) != 0) {
            setTextColor(textView)
        }
        if ((args and CONFIG_BG_COLOR) != 0) {
            setBgTextColor(textView)
        }
        if ((args and CONFIG_FONT) != 0) {
            val bold = (args and CONFIG_FONT_BOLD) != 0
            val italic = (args and CONFIG_FONT_ITALIC) != 0
            val textType = when (bold to italic) {
                false to false -> Typeface.NORMAL
                true to false -> Typeface.BOLD
                false to true -> Typeface.ITALIC
                true to true -> Typeface.BOLD_ITALIC
                else -> throw NotImplementedError()
            }
            setTextFont(
                textView, textType
            )
        }
        if ((args and CONFIG_SIZE) != 0) {
            setTextSize(textView)
        }
        if ((args and CONFIG_PADDING) != 0) {
            setTextPadding(textView)
        }
    }
}

class TextAdapter(
    private val viewModel: ReadActivityViewModel,
    var config: TextConfig
) :
    NoStateAdapter<SpanDisplay>(DiffCallback()) {
    companion object {
        const val TTS_HIGHLIGHT_PAYLOAD = "TTS_HIGHLIGHT"
    }

    private var currentTTSLine: TTSHelper.TTSLine? = null
    private val highlightedSpanIds: HashSet<Long> = hashSetOf()
    private val locationScratch = IntArray(2)

    data class SelectionActionCallbacks(
        val onDefineWord: (text: String) -> Unit,
        val onBookmarkPassage: (text: String, chapterIndex: Int, charOffset: Int) -> Unit,
        val onTranslate: (text: String) -> Unit,
    )

    var selectionCallbacks: SelectionActionCallbacks? = null
    var searchHighlightQuery: String = ""
        private set
    var activeSearchMatch: com.lagradost.quicknovel.InChapterSearchMatch? = null
        private set

    fun setSearchHighlight(
        query: String,
        activeMatch: com.lagradost.quicknovel.InChapterSearchMatch? = null,
    ) {
        val clean = query.trim()
        val changed = searchHighlightQuery != clean || activeSearchMatch != activeMatch
        searchHighlightQuery = clean
        activeSearchMatch = activeMatch
        if (changed) {
            notifyDataSetChanged()
        }
    }

    fun getHighlightedSpanIds(): Set<Long> = highlightedSpanIds.toSet()

    fun changeHeight(height: Int): Boolean {
        if (config.toolbarHeight == height) return false
        config = config.copy(toolbarHeight = height)
        return true
    }

    fun changeBionicReading(to: Boolean): Boolean {
        if (config.bionicReading == to) return false
        config = config.copy(bionicReading = to)
        return true
    }

    fun changeColor(color: Int): Boolean {
        if (config.textColor == color) return false
        config = config.copy(textColor = color)
        return true
    }

    fun changeSize(size: Int): Boolean {
        if (config.textSize == size) return false
        config = config.copy(textSize = size)
        return true
    }

    fun changeTextVerticalPadding(padding: Float): Boolean {
        if (config.verticalPadding == padding) return false
        config = config.copy(verticalPadding = padding)
        return true
    }

    fun changeFont(font: String): Boolean {
        if (config.textFont == font) return false
        config = config.copy(textFont = font)
        return true
    }

    fun changeBackgroundColor(color: Int): Boolean {
        if (config.backgroundColor == color) return false
        config = config.copy(backgroundColor = color)
        return true
    }

    fun changeTextSelectable(isTextSelectable: Boolean): Boolean {
        if (config.isTextSelectable == isTextSelectable) return false
        config = config.copy(isTextSelectable = isTextSelectable)
        return true
    }

    override fun onCreateCustomContent(
        parent: ViewGroup,
        viewType: Int
    ): ViewHolderState<Any> {
        val inflater = LayoutInflater.from(parent.context)
        val binding: ViewBinding = when (viewType) {
            DRAW_TEXT -> SingleTextBinding.inflate(inflater, parent, false)
            DRAW_DRAWABLE -> SingleImageBinding.inflate(inflater, parent, false)
            DRAW_LOADING -> SingleLoadingBinding.inflate(inflater, parent, false)
            DRAW_FAILED -> SingleFailedBinding.inflate(inflater, parent, false)
            DRAW_CHAPTER -> SingleFinishedChapterBinding.inflate(inflater, parent, false)
            DRAW_LOAD -> SingleLoadBinding.inflate(inflater, parent, false)
            DRAW_OVERSCROLL -> SingleOverscrollChapterBinding.inflate(inflater, parent, false)
            DRAW_SEPARATOR -> SingleSeparatorBinding.inflate(inflater, parent, false)
            else -> throw NotImplementedError()
        }

        return ViewHolderState(binding)
    }

    /** updates new onbind calls, but not current */
    fun updateTTSLine(line: TTSHelper.TTSLine?) {
        currentTTSLine = line
    }

    /*fun getViewOffset(scrollVisibility: ScrollVisibilityItem, char: Int): Int? {
        try {
            if (scrollVisibility.adapterPosition < 0 || scrollVisibility.adapterPosition >= itemCount) return null
            //val item = getItem(scrollVisibility.index)
            val viewHolder = scrollVisibility.viewHolder
            if (viewHolder !is TextAdapterHolder) return null
            val binding = viewHolder.binding
            if (binding !is SingleTextBinding) return null
            val outLocation = IntArray(2)
            binding.root.getLocationInWindow(outLocation)
            binding.root.layout.apply {
                for (i in 0 until lineCount) {
                    if (getLineEnd(i) >= char) {
                        //binding.root.getLocationInWindow(outLocation)
                        //val (_, y) = outLocation

                        return getLineTop(i)
                    }
                }
            }
        } catch (_ : Throwable) { }
        return null
    }*/

    /* private fun transformIndexToScrollIndex(
         scrollVisibility: ScrollVisibilityItem,
         screenTop: Int,
         screenBottom: Int
     ): ScrollIndex? {
         try {
             if (scrollVisibility.adapterPosition < 0 || scrollVisibility.adapterPosition >= itemCount) return null
             val item = getItem(scrollVisibility.adapterPosition)
             val viewHolder = scrollVisibility.viewHolder

             var firstVisibleChar: Int? = null
             var firstInvisibleChar: Int? = null
             if (viewHolder is TextAdapterHolder) {
                 val binding = viewHolder.binding
                 if (binding is SingleTextBinding) {
                     val outLocation = IntArray(2)
                     binding.root.getLocationInWindow(outLocation)
                     val (_, y) = outLocation
                     binding.root.layout.apply {
                         for (i in 0 until lineCount) {
                             val top = y + getLineTop(i)
                             val bottom = y + getLineBottom(i)
                             if (top < screenBottom && top > screenTop && bottom < screenBottom && bottom > screenTop) {
                                 if (firstVisibleChar == null) firstVisibleChar = getLineStart(i)
                                 if (firstInvisibleChar != null) break
                             } else {
                                 if (firstInvisibleChar == null) firstInvisibleChar = getLineStart(i)
                                 if (firstVisibleChar != null) break
                             }
                         }
                     }
                 }
             }

             return ScrollIndex(
                 index = item.index,
                 innerIndex = item.innerIndex,
                 firstVisibleChar = firstVisibleChar,
                 firstInvisibleChar = firstInvisibleChar
             )
         } catch (_ : Throwable) {
             return null
         }
     }*/


    fun getLines(scrollVisibility: ScrollVisibilityItem): List<TextVisualLine> {
        try {
            if (scrollVisibility.adapterPosition < 0 || scrollVisibility.adapterPosition >= itemCount) return emptyList()
            val viewHolder = scrollVisibility.viewHolder
            if (viewHolder !is ViewHolderState<*>) return emptyList()

            val binding = viewHolder.view
            val item = getItem(scrollVisibility.adapterPosition)

            // Case 1: Image
            if (binding is SingleImageBinding && item is TextSpan) {
                binding.root.getLocationInWindow(locationScratch)
                val y = locationScratch[1]

                return listOf(
                    TextVisualLine(
                        startChar = item.start,
                        endChar = item.start + 1,
                        innerIndex = item.innerIndex,
                        index = item.index,
                        top = y,
                        bottom = y + binding.root.height
                    )
                )
            }

            // Case 2: Text
            if (binding is SingleTextBinding && item is TextSpan) {
                binding.root.getLocationInWindow(locationScratch)
                val y = locationScratch[1] + binding.root.paddingTop

                val layout = binding.root.layout ?: return emptyList()
                val list = ArrayList<TextVisualLine>(layout.lineCount)
                layout.apply {
                    for (i in 0 until lineCount) {
                        list.add(
                            TextVisualLine(
                                startChar = item.start + getLineStart(i),
                                endChar = item.start + getLineEnd(i),
                                innerIndex = item.innerIndex,
                                index = item.index,
                                top = getLineTop(i) + y,
                                bottom = getLineBottom(i) + y
                            )
                        )
                    }
                }
                return list
            }

            /* Other cases (Loading, Separators, etc.) */
            return emptyList()
        } catch (t: Throwable) {
            return emptyList()
        }
    }

    /*fun getIndex(data: ScrollVisibility): ScrollVisibilityIndex? {
        return ScrollVisibilityIndex(
            firstVisible = transformIndexToScrollIndex(
                data.firstVisible,
                data.screenTop,
                data.screenBottom
            ) ?: return null,
            firstFullyVisible = transformIndexToScrollIndex(
                data.firstFullyVisible,
                data.screenTop,
                data.screenBottom
            ) ?: return null,
            lastFullyVisible = transformIndexToScrollIndex(
                data.lastFullyVisible,
                data.screenTop,
                data.screenBottom
            ) ?: return null,
            lastVisible = transformIndexToScrollIndex(
                data.lastVisible,
                data.screenTop,
                data.screenBottom
            ) ?: return null,
        )
    }*/

    override fun onBindViewHolder(
        holder: ViewHolderState<Any>,
        position: Int,
        payloads: MutableList<Any>
    ) {
        if (payloads.any { it == TTS_HIGHLIGHT_PAYLOAD }) {
            val realPosition = position - headers
            if (realPosition in 0 until immutableCurrentList.size) {
                val item = getItem(realPosition)
                if (item is TextSpan) {
                    updateTTSLine(holder.view, item, currentTTSLine)
                    return
                }
            }
        }
        super.onBindViewHolder(holder, position, payloads)
    }

    override fun onBindContent(holder: ViewHolderState<Any>, item: SpanDisplay, position: Int) {
        val binding = holder.view

        when (item) {
            is TextSpan -> {
                this.bindText(binding, item, config)
                this.updateTTSLine(binding, item, currentTTSLine)
            }

            is LoadingSpanned -> {
                this.bindLoading(binding, item)
            }

            is FailedSpanned -> {
                this.bindFailed(binding, item)
            }

            is ChapterStartSpanned -> {
                this.bindChapter(binding, item)
            }

            is ChapterLoadSpanned -> {
                this.bindLoadChapter(binding, item)
            }

            is ChapterOverscrollSpanned -> {
                this.bindOverscrollChapter(binding, item)
            }

            else -> throw NotImplementedError()
        }
        setConfig(binding, config)
    }

    override fun onViewAttachedToWindow(holder: ViewHolderState<Any>) {
        super.onViewAttachedToWindow(holder)
        val pos = holder.bindingAdapterPosition
        val realPos = pos - headers
        if (pos != RecyclerView.NO_POSITION && realPos in 0 until immutableCurrentList.size) {
            val item = getItem(realPos)
            if (item is TextSpan) {
                updateTTSLine(holder.view, item, currentTTSLine)
            }
        }
    }

    override fun onViewDetachedFromWindow(holder: ViewHolderState<Any>) {
        val binding = holder.view
        if (binding is SingleTextBinding) {
            removeHighLightedText(binding.root)
        }
        super.onViewDetachedFromWindow(holder)
    }

    override fun onClearView(holder: ViewHolderState<Any>) {
        val binding = holder.view
        if (binding is SingleTextBinding) {
            removeHighLightedText(binding.root)
        }
        super.onClearView(holder)
    }

    // a full line of these characters is often used as a SEPARATOR
    val separatorRegex = Regex("[=\\-_\\s━*]*")

    override fun customContentViewType(item: SpanDisplay): Int {
        return when (item) {
            is TextSpan -> {
                if (item.text.matches(separatorRegex)) {
                    DRAW_SEPARATOR
                } else if (item.text.getSpans<AsyncDrawableSpan>(0, item.text.length)
                        .isNotEmpty()
                ) {
                    DRAW_DRAWABLE
                } else {
                    DRAW_TEXT
                }
            }

            is LoadingSpanned -> {
                DRAW_LOADING
            }

            is FailedSpanned -> {
                DRAW_FAILED
            }

            is ChapterStartSpanned -> {
                DRAW_CHAPTER
            }

            is ChapterLoadSpanned -> {
                DRAW_LOAD
            }

            is ChapterOverscrollSpanned -> {
                DRAW_OVERSCROLL
            }

            else -> throw NotImplementedError()
        }
    }

    override fun getItemId(position: Int): Long {
        return getItem(position).id
    }

    private fun bindLoading(binding: ViewBinding, obj: LoadingSpanned) {
        if (binding !is SingleLoadingBinding) return
        binding.text.setText(obj.text)
        binding.root.setOnClickListener {
            viewModel.switchVisibility()
        }
    }

    private fun bindFailed(binding: ViewBinding, obj: FailedSpanned) {
        if (binding !is SingleFailedBinding) return

        val cfChallenge = com.lagradost.quicknovel.network.CloudflareChallengeManager
            .findCloudflareChallenge(obj.cause)
        val rawReason = obj.reason.asString(binding.root.context)
            .lineSequence()
            .takeWhile { line -> line.isNotBlank() }
            .joinToString("\n")
            .ifBlank { obj.reason.asString(binding.root.context) }
        binding.failedMessage.text = rawReason

        val triggerRetry = {
            if (obj.cause == null) {
                viewModel.switchVisibility()
            } else {
                showToast(txt(R.string.reload_chapter_format, (obj.index + 1).toString()))
                if (obj.cause is MLException) {
                    viewModel.reTranslateChapter(obj.index)
                } else {
                    viewModel.reloadChapter(obj.index)
                }
            }
        }

        val triggerVerify = {
            val challenge = cfChallenge
            if (challenge != null) {
                val readerActivity = binding.root.context as? com.lagradost.quicknovel.ReadActivity2
                if (readerActivity != null) {
                    readerActivity.openCloudflareVerification(obj.index, challenge.url)
                } else {
                    com.lagradost.quicknovel.network.CloudflareChallengeManager.launchVerification(
                        binding.root.context,
                        challenge.url,
                    ) {
                        viewModel.reloadChapter(obj.index)
                    }
                }
            }
        }

        binding.failedVerifyButton.isVisible = cfChallenge != null
        binding.failedVerifyButton.setOnClickListener { triggerVerify() }

        binding.failedRetryButton.isVisible = obj.cause != null
        binding.failedRetryButton.setOnClickListener { triggerRetry() }

        binding.root.setOnClickListener {
            if (obj.cause == null) {
                viewModel.switchVisibility()
            } else if (cfChallenge != null) {
                triggerVerify()
            } else {
                triggerRetry()
            }
        }
    }

    private fun bindImage(binding: ViewBinding, img: AsyncDrawable, requireCloudFlare:Boolean) {
        if (binding !is SingleImageBinding) return
        val url = img.destination
        if (binding.root.url == url) return
        binding.root.url = url // don't reload if already set
        UIHelper.bindImage(binding.root, img, requireCloudFlare)
    }

    private fun bindText(binding: ViewBinding, obj: TextSpan, config: TextConfig) {
        when (binding) {
            is SingleSeparatorBinding -> {

            }

            is SingleImageBinding -> {
                val img = obj.text.getSpans<AsyncDrawableSpan>(0, obj.text.length)[0]
                val book = viewModel.book
                val requireCloudFlare = if (book is QuickBook) {
                    Apis.getApiFromNameNull(book.data.meta.apiName)?.usesCloudFlareKiller == true
                } else {
                    false
                }

                bindImage(binding, img.drawable, requireCloudFlare)

                binding.root.setOnClickListener { root ->
                    if (root !is TextImageView) {
                        return@setOnClickListener
                    }
                    showImage(root.context, img.drawable, requireCloudFlare)
                }

                /*val size = 300.toPx

                binding.root.layoutParams = binding.root.layoutParams.apply {
                    height = size
                }

                binding.root.setOnClickListener { root ->
                    if (root !is TextImageView) {
                        return@setOnClickListener
                    }
                    root.layoutParams = root.layoutParams.apply {
                        height = if (height == ViewGroup.LayoutParams.WRAP_CONTENT) {
                            size
                        } else {
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        }
                    }
                    root.requestLayout()
                }
                bindImage(binding,img)*/
            }

            is SingleTextBinding -> {
                binding.root.apply {
                    // this is set to fix the nonclick https://stackoverflow.com/questions/8641343/android-clickablespan-not-calling-onclick
                    val baseText = if (config.bionicReading) {
                        obj.bionicText
                    } else {
                        obj.text
                    }
                    val displayText = applySearchHighlights(baseText, obj, searchHighlightQuery, activeSearchMatch)
                    val cleanText = if (
                        displayText is android.text.Spanned &&
                        displayText.getSpans<android.text.Annotation>(0, displayText.length).any { it.value == "rounded" }
                    ) {
                        SpannableString(displayText).apply {
                            for (s in getSpans<android.text.Annotation>(0, length)) {
                                if (s.value == "rounded") {
                                    removeSpan(s)
                                }
                            }
                        }
                    } else {
                        displayText
                    }
                    clearHighlightRange()
                    setText(cleanText, TextView.BufferType.SPANNABLE)

                    setTextIsSelectable(false) // this is so retarded
                    customSelectionActionModeCallback = null
                    tag = obj

                    // https://stackoverflow.com/questions/36801486/androidtextisselectable-true-not-working-for-textview-in-recyclerview
                    if (config.isTextSelectable) {
                        setOnTouchListener(null)
                        setOnLongClickListener(null)
                        post {
                            if (!isAttachedToWindow || tag !== obj) return@post
                            setTextIsSelectable(true)
                            // Do NOT overwrite ArrowKeyMovementMethod with LinkMovementMethod here,
                            // otherwise long-press selection handles stop working on many Android versions.
                            customSelectionActionModeCallback = buildSelectionCallback(this, obj)
                            setOnClickListener {
                                viewModel.switchVisibility()
                            }
                            updateTTSLine(binding, obj, currentTTSLine)
                        }
                    } else {
                        movementMethod = LinkMovementMethod.getInstance()
                        var lastTouchX = -1f
                        var lastTouchY = -1f
                        setOnTouchListener { _, event ->
                            if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
                                lastTouchX = event.x
                                lastTouchY = event.y
                            }
                            false
                        }
                        isLongClickable = true
                        setOnLongClickListener {
                            val cb = selectionCallbacks ?: return@setOnLongClickListener false
                            if (lastTouchX < 0f || lastTouchY < 0f || text.isNullOrBlank()) {
                                return@setOnLongClickListener false
                            }
                            val offset = getOffsetForPosition(lastTouchX, lastTouchY)
                            val word = extractWordAtOffset(text, offset)
                            if (word.isNotEmpty()) {
                                cb.onDefineWord(word)
                                true
                            } else {
                                false
                            }
                        }
                        setOnClickListener {
                            viewModel.switchVisibility()
                        }
                    }
                }
            }

            else -> {}
        }
    }

    private fun extractWordAtOffset(source: CharSequence, rawOffset: Int): String {
        if (source.isEmpty()) return ""
        val len = source.length
        var idx = rawOffset.coerceIn(0, len - 1)
        if (!source[idx].isLetterOrDigit()) {
            if (idx > 0 && source[idx - 1].isLetterOrDigit()) {
                idx -= 1
            } else if (idx + 1 < len && source[idx + 1].isLetterOrDigit()) {
                idx += 1
            } else {
                return ""
            }
        }
        fun isWordChar(c: Char): Boolean = c.isLetterOrDigit() || c == '\'' || c == '-' || c == '\u2019'
        var start = idx
        while (start > 0 && isWordChar(source[start - 1])) start--
        var end = idx + 1
        while (end < len && isWordChar(source[end])) end++
        return source.subSequence(start, end).toString().trim('\'', '-', '\u2019', ' ')
    }

    private fun applySearchHighlights(
        baseText: CharSequence,
        obj: TextSpan,
        query: String,
        activeMatch: com.lagradost.quicknovel.InChapterSearchMatch?,
    ): CharSequence {
        if (query.isEmpty() || baseText.isEmpty()) return baseText
        val raw = baseText.toString()
        val lower = raw.lowercase()
        val needle = query.lowercase()
        var found = lower.indexOf(needle, 0)
        if (found < 0) return baseText
        val spannable = SpannableString(baseText)
        val passiveColor = Color.argb(95, 255, 214, 79)
        val activeColor = Color.argb(185, 255, 179, 0)
        while (found >= 0) {
            val end = (found + needle.length).coerceAtMost(raw.length)
            val isActive = activeMatch != null &&
                activeMatch.chapterIndex == obj.index &&
                activeMatch.charOffsetInChapter == obj.start + found
            spannable.setSpan(
                BackgroundColorSpan(if (isActive) activeColor else passiveColor),
                found,
                end,
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
            found = lower.indexOf(needle, (found + needle.length).coerceAtLeast(found + 1))
        }
        return spannable
    }

    private fun buildSelectionCallback(tv: TextView, obj: TextSpan): ActionMode.Callback {
        val idDefine = 99100
        val idBookmark = 99102
        val idTranslate = 99104

        fun ensureDictionaryItems(menu: Menu): Boolean {
            if (selectionCallbacks == null) return false
            var changed = false
            if (menu.findItem(idDefine) == null) {
                menu.add(Menu.NONE, idDefine, 0, "Define")
                    .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS or MenuItem.SHOW_AS_ACTION_WITH_TEXT)
                changed = true
            }
            if (menu.findItem(idBookmark) == null) {
                menu.add(Menu.NONE, idBookmark, 1, "Bookmark")
                    .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
                changed = true
            }
            if (menu.findItem(idTranslate) == null) {
                menu.add(Menu.NONE, idTranslate, 2, "Translate")
                    .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
                changed = true
            }
            return changed
        }

        return object : ActionMode.Callback {
            override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
                ensureDictionaryItems(menu)
                return true
            }

            override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
                return ensureDictionaryItems(menu)
            }

            override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
                val cb = selectionCallbacks ?: return false
                val start = tv.selectionStart.coerceAtLeast(0)
                val end = tv.selectionEnd.coerceAtLeast(0)
                val lo = minOf(start, end).coerceIn(0, tv.text.length)
                val hi = maxOf(start, end).coerceIn(lo, tv.text.length)
                val selected = tv.text.subSequence(lo, hi).toString().trim()
                if (selected.isEmpty()) {
                    mode.finish()
                    return false
                }
                val charOffset = obj.start + lo
                return when (item.itemId) {
                    idDefine -> {
                        cb.onDefineWord(selected)
                        mode.finish()
                        true
                    }
                    idBookmark -> {
                        cb.onBookmarkPassage(selected, obj.index, charOffset)
                        mode.finish()
                        true
                    }
                    idTranslate -> {
                        cb.onTranslate(selected)
                        mode.finish()
                        true
                    }
                    else -> false
                }
            }

            override fun onDestroyActionMode(mode: ActionMode) {}
        }
    }

    fun updateTTSLine(binding: ViewBinding, span: TextSpan, line: TTSHelper.TTSLine?) {
        if (binding !is SingleTextBinding) return
        // if the line does not apply
        if (line == null || line.index != span.index ||
            line.endChar <= span.start || line.startChar >= span.end
        ) {
            highlightedSpanIds.remove(span.id)
            removeHighLightedText(binding.root)
            return
        }

        val length = binding.root.length()
        val start = minOf(maxOf(line.startChar - span.start, 0), length)
        val end = minOf(maxOf(line.endChar - span.start, 0), length)

        if (end > start) {
            highlightedSpanIds.add(span.id)
            setHighLightedText(
                binding.root,
                start,
                end
            )
        } else {
            highlightedSpanIds.remove(span.id)
            removeHighLightedText(binding.root)
        }
    }

    private fun setConfig(binding: ViewBinding, config: TextConfig) {
        when (binding) {
            is SingleTextBinding -> {
                config.setArgs(
                    binding.root,
                    CONFIG_SIZE or CONFIG_COLOR or CONFIG_FONT or CONFIG_PADDING
                )
            }

            is SingleSeparatorBinding -> {
                binding.root.setBackgroundColor(config.textColor)
            }

            is SingleLoadingBinding -> {
                config.setArgs(binding.text, CONFIG_COLOR or CONFIG_FONT or CONFIG_FONT_BOLD)
                config.setArgs(binding.loadingBar)
                binding.root.minimumHeight = config.toolbarHeight
            }

            is SingleFailedBinding -> {
                config.setArgs(binding.failedMessage, CONFIG_COLOR or CONFIG_FONT or CONFIG_FONT_BOLD)
                binding.failedRetryButton.setTextColor(config.textColor)
                binding.failedRetryButton.strokeColor = ColorStateList.valueOf(config.textColor)
                binding.root.minimumHeight = config.toolbarHeight
            }

            is SingleFinishedChapterBinding -> {
                config.setArgs(binding.root, CONFIG_COLOR or CONFIG_FONT or CONFIG_FONT_BOLD)
                binding.root.minHeight = config.toolbarHeight
            }

            is SingleLoadBinding -> {
                config.setArgs(binding.root, CONFIG_BG_COLOR or CONFIG_FONT or CONFIG_FONT_BOLD)
                binding.root.backgroundTintList = ColorStateList.valueOf(config.textColor)
            }

            is SingleOverscrollChapterBinding -> {
                config.setArgs(binding.text, CONFIG_COLOR or CONFIG_FONT or CONFIG_FONT_BOLD)
                binding.progress.progressTintList = ColorStateList.valueOf(config.textColor)
            }

            else -> {}
        }
    }

    private fun bindLoadChapter(binding: ViewBinding, obj: ChapterLoadSpanned) {
        if (binding !is SingleLoadBinding) return
        binding.root.setText(obj.name)
        binding.root.setOnClickListener {
            viewModel.seekToChapter(obj.loadIndex)
        }
    }

    private fun bindOverscrollChapter(
        binding: ViewBinding,
        obj: ChapterOverscrollSpanned
    ) {
        if (binding !is SingleOverscrollChapterBinding) return

        //binding.text.setText(obj.name)
        binding.text.isVisible = false
        binding.progress.progress = 0
        //binding.root.setOnClickListener {
        //    viewModel.seekToChapter(obj.loadIndex)
        //}
    }

    private fun bindChapter(binding: ViewBinding, obj: ChapterStartSpanned) {
        if (binding !is SingleFinishedChapterBinding) return

        binding.root.setText(obj.name)
        binding.root.setOnClickListener {
            viewModel.switchVisibility()
        }
        binding.root.setOnLongClickListener {
            if (!obj.canReload) {
                return@setOnLongClickListener true
            }
            it?.popupMenu(
                items = listOf(1 to R.string.reload_chapter),
                selectedItemId = -1
            ) {
                if (itemId == 1) {
                    showToast(
                        txt(R.string.reload_chapter_format, (obj.index + 1).toString())
                    )
                    viewModel.reloadChapter(obj.index)
                }
            }
            return@setOnLongClickListener true
        }
    }

    class DiffCallback : DiffUtil.ItemCallback<SpanDisplay>() {
        override fun areItemsTheSame(oldItem: SpanDisplay, newItem: SpanDisplay): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: SpanDisplay, newItem: SpanDisplay): Boolean {
            return when (oldItem) {
                is TextSpan -> {
                    if (newItem !is TextSpan) return false
                    return newItem.end == oldItem.end &&
                        newItem.start == oldItem.start &&
                        newItem.index == oldItem.index &&
                        newItem.text.toString() == oldItem.text.toString()
                }

                is LoadingSpanned -> {
                    if (newItem !is LoadingSpanned) return false

                    newItem.id == oldItem.id && newItem.url == oldItem.url
                }

                is FailedSpanned -> {
                    if (newItem !is FailedSpanned) return false

                    newItem.id == oldItem.id && newItem.reason == oldItem.reason
                }

                is ChapterStartSpanned -> {
                    if (newItem !is ChapterStartSpanned) return false

                    newItem.id == oldItem.id && oldItem.name == newItem.name
                }

                is ChapterLoadSpanned -> {
                    if (newItem !is ChapterLoadSpanned) return false
                    newItem.id == oldItem.id && oldItem.name == newItem.name
                }

                is ChapterOverscrollSpanned -> {
                    if (newItem !is ChapterOverscrollSpanned) return false
                    newItem.id == oldItem.id && oldItem.name == newItem.name
                }

                else -> throw NotImplementedError()
            }
        }
    }
}