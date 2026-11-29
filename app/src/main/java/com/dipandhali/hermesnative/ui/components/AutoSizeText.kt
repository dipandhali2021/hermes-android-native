package com.dipandhali.hermesnative.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * A single [Text] that shrinks its font until the string fits in [maxLines].
 *
 * Compose has no "fit to width" text, and ellipsising an identifier like a
 * project name destroys the only information the label carries. This steps the
 * size down from the style's own size to [minTextSize] until the laid-out text
 * reports no overflow, so the label stays whole.
 *
 * Measurement runs in a `drawWithContent` guard rather than on every
 * recomposition: the first pass draws nothing, then the correct size is chosen
 * once the constraints are known, which keeps the common case (text that already
 * fits) at a single measure.
 */
@Composable
fun AutoSizeText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    minTextSize: TextUnit = 10.sp,
    maxLines: Int = Int.MAX_VALUE,
    textAlign: TextAlign? = null,
) {
    val density = LocalDensity.current
    var readyToDraw by remember(text, style, maxLines) { mutableStateOf(false) }
    var textStyle by remember(text, style, maxLines) { mutableStateOf(style) }

    val resolvedColor = if (color == Color.Unspecified) {
        style.color.takeIf { it != Color.Unspecified } ?: LocalContentColor.current
    } else {
        color
    }

    BoxWithConstraints(modifier) {
        val maxWidthPx = with(density) { maxWidth.toPx() }

        Text(
            text = text,
            modifier = Modifier
                .fillMaxWidth()
                .drawWithContent {
                    if (readyToDraw) drawContent()
                },
            color = resolvedColor,
            fontSize = textStyle.fontSize,
            fontStyle = textStyle.fontStyle,
            fontWeight = textStyle.fontWeight,
            letterSpacing = textStyle.letterSpacing,
            textAlign = textAlign ?: style.textAlign,
            lineHeight = textStyle.lineHeight,
            overflow = TextOverflow.Clip,
            softWrap = true,
            maxLines = maxLines,
            onTextLayout = { result ->
                if (!readyToDraw && maxWidthPx.isFinite() && maxWidthPx > 0f) {
                    if (result.hasVisualOverflow) {
                        val next = (textStyle.fontSize.value - 1f).sp
                        if (next.value > minTextSize.value) {
                            textStyle = textStyle.copy(fontSize = next)
                            return@Text
                        }
                    }
                    readyToDraw = true
                }
            },
        )
    }
}
