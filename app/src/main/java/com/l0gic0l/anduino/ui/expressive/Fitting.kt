package com.l0gic0l.anduino.ui.expressive

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp

/** A line that rather gets smaller than loses letters: a number without its last digit is worse than none. */
@Composable
internal fun Fitting(text: AnnotatedString, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current, color: Color = Color.Unspecified) =
    Text(text, modifier, color, autoSize = TextAutoSize.StepBased(8.sp, style.fontSize, 0.25.sp), style = style, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)

@Composable
internal fun Fitting(text: String, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current, color: Color = Color.Unspecified) = Fitting(AnnotatedString(text), modifier, style, color)
