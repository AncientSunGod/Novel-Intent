/*
 * Copyright (C) 2018 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
*/
package com.lagradost.quicknovel.ui.roundedbg

import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.text.Annotation
import android.text.Layout
import android.text.Spanned

/**
 * Helper class to draw multi-line rounded background to certain parts of a text. The start/end
 * positions of the backgrounds are annotated with [android.text.Annotation] class. Each annotation
 * should have the annotation key set to **rounded**.
 *
 * i.e.:
 * ```
 *    <!--without the quotes at the begining and end Android strips the whitespace and also starts
 *        the annotation at the wrong position-->
 *    <string name="ltr">"this is <annotation key="rounded">a regular</annotation> paragraph."</string>
 * ```
 *
 * **Note:** BiDi text is not supported.
 *
 * @param horizontalPadding the padding to be applied to left & right of the background
 * @param verticalPadding the padding to be applied to top & bottom of the background
 * @param drawable the drawable used to draw the background
 * @param drawableLeft the drawable used to draw left edge of the background
 * @param drawableMid the drawable used to draw for whole line
 * @param drawableRight the drawable used to draw right edge of the background
 */
class TextRoundedBgHelper(
    val horizontalPadding: Int,
    verticalPadding: Int,
    drawable: Drawable,
    drawableLeft: Drawable,
    drawableMid: Drawable,
    drawableRight: Drawable
) {

    private val singleLineRenderer: TextRoundedBgRenderer by lazy {
        SingleLineRenderer(
            horizontalPadding = horizontalPadding,
            verticalPadding = verticalPadding,
            drawable = drawable
        )
    }

    private val multiLineRenderer: TextRoundedBgRenderer by lazy {
        MultiLineRenderer(
            horizontalPadding = horizontalPadding,
            verticalPadding = verticalPadding,
            drawableLeft = drawableLeft,
            drawableMid = drawableMid,
            drawableRight = drawableRight
        )
    }

    /**
     * Call this function during onDraw of another widget such as TextView.
     *
     * @param canvas Canvas to draw onto
     * @param text
     * @param layout Layout that contains the text
     */
    private fun isInvisibleHighlightChar(c: Char): Boolean {
        return c.isWhitespace() || c == '\u00A0' || c == '\u200B' || c == '\uFEFF' || c == '\u200C'
    }

    private fun hasOnlyInvisibleChars(text: CharSequence, start: Int, end: Int): Boolean {
        if (end <= start) return true
        for (i in start until end) {
            if (!isInvisibleHighlightChar(text[i])) return false
        }
        return true
    }

    fun draw(canvas: Canvas, text: Spanned, layout: Layout) {
        val activeSpan = text.getSpans(0, text.length, Annotation::class.java)
            .lastOrNull { it.value == "rounded" }
            ?: return
        val rawStart = text.getSpanStart(activeSpan)
        val rawEnd = text.getSpanEnd(activeSpan)
        drawRange(canvas, text, layout, rawStart, rawEnd)
    }

    fun drawRange(canvas: Canvas, text: CharSequence, layout: Layout, rawStart: Int, rawEnd: Int) {
        val lineCount = layout.lineCount
        if (lineCount <= 0 || text.isEmpty()) return

        val safeStart = rawStart.coerceIn(0, text.length)
        val safeEnd = rawEnd.coerceIn(0, text.length)
        if (safeEnd <= safeStart) return

        val initialStartLine = layout.getLineForOffset(safeStart).coerceIn(0, lineCount - 1)
        val initialEndLine = layout.getLineForOffset(safeEnd).coerceIn(initialStartLine, lineCount - 1)
        var startLine = initialStartLine
        var endLine = initialEndLine

        while (startLine < endLine) {
            val lineEnd = layout.getLineEnd(startLine)
            val lineVisibleEnd = layout.getLineVisibleEnd(startLine).coerceAtMost(safeEnd)
            val onLineOnlyInvisible = safeStart >= lineEnd ||
                safeStart >= lineVisibleEnd ||
                hasOnlyInvisibleChars(text, safeStart, lineVisibleEnd)
            if (onLineOnlyInvisible) {
                startLine++
            } else if (startLine == initialStartLine) {
                val startX = layout.getPrimaryHorizontal(safeStart)
                val isRtl = layout.getParagraphDirection(startLine) == Layout.DIR_RIGHT_TO_LEFT
                val atWrappedEdge = if (isRtl) {
                    startX <= layout.getLineLeft(startLine) + 1.5f
                } else {
                    startX >= layout.getLineRight(startLine) - 1.5f
                }
                if (atWrappedEdge) {
                    startLine++
                } else {
                    break
                }
            } else {
                break
            }
        }

        while (endLine > startLine) {
            val lineStart = layout.getLineStart(endLine)
            val beforeEndOnlyInvisible = safeEnd <= lineStart ||
                hasOnlyInvisibleChars(text, lineStart, safeEnd)
            if (beforeEndOnlyInvisible) {
                endLine--
            } else if (endLine == initialEndLine) {
                val endX = layout.getPrimaryHorizontal(safeEnd)
                val isRtl = layout.getParagraphDirection(endLine) == Layout.DIR_RIGHT_TO_LEFT
                val atWrappedEdge = if (isRtl) {
                    endX >= layout.getLineRight(endLine) - 1.5f
                } else {
                    endX <= layout.getLineLeft(endLine) + 1.5f
                }
                if (atWrappedEdge) {
                    endLine--
                } else {
                    break
                }
            } else {
                break
            }
        }

        val startMinX = (layout.getLineLeft(startLine) - horizontalPadding).toInt()
        val startMaxX = (layout.getLineRight(startLine) + horizontalPadding).toInt()
        val rawStartOffset = if (startLine > initialStartLine) {
            if (layout.getParagraphDirection(startLine) == Layout.DIR_RIGHT_TO_LEFT) {
                (layout.getLineRight(startLine) + horizontalPadding).toInt()
            } else {
                (layout.getLineLeft(startLine) - horizontalPadding).toInt()
            }
        } else {
            (layout.getPrimaryHorizontal(safeStart) +
                -1 * layout.getParagraphDirection(startLine) * horizontalPadding).toInt()
        }
        val startOffset = rawStartOffset.coerceIn(startMinX, startMaxX)

        val endMinX = (layout.getLineLeft(endLine) - horizontalPadding).toInt()
        val endMaxX = (layout.getLineRight(endLine) + horizontalPadding).toInt()
        val rawEndOffset = if (endLine < initialEndLine) {
            if (layout.getParagraphDirection(endLine) == Layout.DIR_RIGHT_TO_LEFT) {
                (layout.getLineLeft(endLine) - horizontalPadding).toInt()
            } else {
                (layout.getLineRight(endLine) + horizontalPadding).toInt()
            }
        } else {
            (layout.getPrimaryHorizontal(safeEnd) +
                layout.getParagraphDirection(endLine) * horizontalPadding).toInt()
        }
        val endOffset = rawEndOffset.coerceIn(endMinX, endMaxX)

        val renderer = if (startLine == endLine) singleLineRenderer else multiLineRenderer
        renderer.draw(canvas, layout, startLine, endLine, startOffset, endOffset)
    }
}