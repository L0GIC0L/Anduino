package com.l0gic0l.anduino.ui.serial

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.l0gic0l.anduino.ui.adaptive.HingeSplit
import com.l0gic0l.anduino.ui.adaptive.currentFold
import com.l0gic0l.anduino.ui.expressive.TabPages

/** Full-screen Serial Monitor + Plotter. Wide windows show both at once, and a foldable half open one on each side of its hinge. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SerialScreen(vm: SerialViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Serial", fontWeight = FontWeight.Bold) })
        SerialToolbar(vm, wrap = true)
        BoxWithConstraints(Modifier.weight(1f)) {
            val fold = currentFold()
            if (fold.halfOpen) {
                HingeSplit(
                    fold.book, fold.hinge,
                    first = { MonitorPanel(vm, it) },
                    second = { m -> Surface(m, color = MaterialTheme.colorScheme.surfaceContainerLow) { PlotterPanel(vm, Modifier.fillMaxSize()) } },
                )
            } else if (maxWidth >= 840.dp || (maxWidth >= 600.dp && maxWidth > maxHeight)) {
                Row(Modifier.fillMaxSize()) {
                    MonitorPanel(vm, Modifier.weight(1f).fillMaxHeight())
                    VerticalDivider()
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.weight(1f).fillMaxHeight()) {
                        PlotterPanel(vm, Modifier.fillMaxSize())
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    PrimaryTabRow(selectedTabIndex = tab) {
                        Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Monitor") })
                        Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Plotter") })
                    }
                    TabPages(tab, Modifier.weight(1f)) { if (it == 0) MonitorPanel(vm, Modifier.fillMaxSize()) else PlotterPanel(vm, Modifier.fillMaxSize()) }
                }
            }
        }
    }
}
