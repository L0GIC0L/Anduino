package com.l0gic0l.anduino.ui.expressive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * One choice out of a few, as Material's connected button group: the chosen button turns into a
 * pill and the others keep squarer corners. More than [perRow] options wrap onto further rows.
 */
@Composable
fun ConnectedChoice(
    options: List<String>,
    selected: Int,
    modifier: Modifier = Modifier,
    icons: List<ImageVector>? = null,
    perRow: Int = 4,
    onSelect: (Int) -> Unit,
) {
    // One step darker than the cards the buttons sit on, which have the default button's own colour.
    val colours = ToggleButtonDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest)
    // Five options read better as 3 + 2 than as 4 + 1.
    val columns = if (options.size > perRow) minOf(perRow, (options.size + 1) / 2) else options.size
    Column(modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (row in options.indices.chunked(columns)) {
            Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                for (i in row) {
                    val chosen = i == selected
                    ToggleButton(
                        checked = chosen,
                        onCheckedChange = { onSelect(i) },
                        shapes = when {
                            row.size == 1 -> ToggleButtonDefaults.shapesFor(ToggleButtonDefaults.size)
                            i == row.first() -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            i == row.last() -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        },
                        icon = icons?.let { { Icon(it[i], contentDescription = null, modifier = Modifier.size(18.dp)) } },
                        colors = colours,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f).semantics {
                            role = Role.RadioButton
                            this.selected = chosen
                        },
                    ) {
                        Fitting(options[i], style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
