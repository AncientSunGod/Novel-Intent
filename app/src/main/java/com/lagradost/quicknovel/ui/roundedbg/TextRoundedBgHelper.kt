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
    fun draw(canvas: Canvas, text: Spanned, layout: Layout) {
        val spans = text.getSpans(0, text.length, Annotation::class.java)
        spans.forEach { span ->
            if (span.value == "rounded") {
                val rawStart = text.getSpanStart(span)
                val rawEnd = text.getSpanEnd(span)
                if (rawStart < 0 || rawEnd <= rawStart || rawEnd > text.length) {
                    return@forEach
                }

                val initialStartLine = layout.getLineForOffset(rawStart)
                val initialEndLine = layout.getLineForOffset(rawEnd)
                var startLine = initialStartLine
                var endLine = initialEndLine

                while (startLine < endLine && rawStart >= layout.getLineVisibleEnd(startLine)) {
                    startLine++
                }
                while (endLine > startLine && rawEnd <= layout.getLineStart(endLine)) {
                    endLine--
                }

                val startOffset = if (startLine > initialStartLine) {
                    if (layout.getParagraphDirection(startLine) == Layout.DIR_RIGHT_TO_LEFT) {
                        (layout.getLineRight(startLine) + horizontalPadding).toInt()
                    } else {
                        (layout.getLineLeft(startLine) - horizontalPadding).toInt()
                    }
                } else {
                    (layout.getPrimaryHorizontal(rawStart) +
                        -1 * layout.getParagraphDirection(startLine) * horizontalPadding).toInt()
                }

                val endOffset = if (endLine < initialEndLine) {
                    if (layout.getParagraphDirection(endLine) == Layout.DIR_RIGHT_TO_LEFT) {
                        (layout.getLineLeft(endLine) - horizontalPadding).toInt()
                    } else {
                        (layout.getLineRight(endLine) + horizontalPadding).toInt()
                    }
                } else {
                    (layout.getPrimaryHorizontal(rawEnd) +
                        layout.getParagraphDirection(endLine) * horizontalPadding).toInt()
                }

                val renderer = if (startLine == endLine) singleLineRenderer else multiLineRenderer
                renderer.draw(canvas, layout, startLine, endLine, startOffset, endOffset)
            }
        }
    }
}