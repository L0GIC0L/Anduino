package com.l0gic0l.anduino.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** True where there is height to spare for a large title: not on a phone held sideways. */
@Composable
internal fun roomForLargeTitle(): Boolean = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } >= 600.dp

/** A screen with a back arrow, unless [onBack] is null, and a large title that shrinks into the bar as the page scrolls. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PageScaffold(title: String, onBack: (() -> Unit)?, content: @Composable (Modifier) -> Unit) {
    val large = roomForLargeTitle()
    val behaviour = if (large) TopAppBarDefaults.exitUntilCollapsedScrollBehavior() else TopAppBarDefaults.pinnedScrollBehavior()
    val back: @Composable () -> Unit = { if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } }
    Scaffold(
        modifier = Modifier.nestedScroll(behaviour.nestedScrollConnection),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            if (large) {
                MediumFlexibleTopAppBar(title = { Text(title, fontWeight = FontWeight.Bold) }, navigationIcon = back, windowInsets = appBarInsets, scrollBehavior = behaviour)
            } else {
                TopAppBar(title = { Text(title, fontWeight = FontWeight.Bold) }, navigationIcon = back, windowInsets = appBarInsets, scrollBehavior = behaviour)
            }
        },
    ) { padding -> content(Modifier.pagePadding(padding)) }
}

/** The scrolling column a page's cards sit in; centred and width-limited on big screens. */
@Composable
internal fun PageColumn(modifier: Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).windowInsetsPadding(bottomInsets), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) { content() }
    }
}
