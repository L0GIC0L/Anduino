package com.l0gic0l.anduino.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection

/** App bar insets that also keep clear of display cutouts in landscape. */
val appBarInsets: WindowInsets
    @Composable get() = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)

/** What the phone draws along the bottom. A page scrolls on under the navigation bar and ends above it. */
val bottomInsets: WindowInsets
    @Composable get() = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)

/** Keeps a page clear of a Scaffold's bars and of Android's keyboard, but lets it run on under the navigation bar. */
@Composable
fun Modifier.pagePadding(scaffold: PaddingValues): Modifier {
    val direction = LocalLayoutDirection.current
    val room = PaddingValues(start = scaffold.calculateStartPadding(direction), top = scaffold.calculateTopPadding(), end = scaffold.calculateEndPadding(direction))
    return padding(room).consumeWindowInsets(room).imePadding()
}
