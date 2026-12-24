@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.l0gic0l.anduino.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.l0gic0l.anduino.data.AccentColor
import com.l0gic0l.anduino.ui.expressive.Badge
import com.l0gic0l.anduino.ui.expressive.ConnectedChoice
import com.l0gic0l.anduino.ui.expressive.ShapeBadge
import com.l0gic0l.anduino.ui.expressive.rememberMorphingShape
import com.l0gic0l.anduino.ui.theme.Tint
import com.l0gic0l.anduino.ui.theme.tint
import com.l0gic0l.anduino.ui.theme.accentSwatch
import com.l0gic0l.anduino.ui.theme.corner
import kotlin.math.roundToInt

/** The colors of the page a row belongs to, for its badge. */
internal val LocalPageTint = compositionLocalOf<Tint?> { null }

/** A row's icon. When the row is switched on it changes shape and takes the page's strong color. */
@Composable
private fun RowBadge(icon: ImageVector, active: Boolean) {
    val c = LocalPageTint.current ?: tint(0f)
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Color>()
    val container by animateColorAsState(if (active) c.strong else c.container, effects, label = "badge")
    val content by animateColorAsState(if (active) c.onStrong else c.onContainer, effects, label = "badgeIcon")
    ShapeBadge(icon, Badge.COOKIE, container, content, size = 42.dp, active = active)
}

/** Badge, title, an explanation under it, and whatever the row ends with. */
@Composable
internal fun RowFrame(
    title: String,
    subtitle: String?,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 14.dp, vertical = 10.dp).alpha(if (enabled) 1f else 0.45f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowBadge(icon, active)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing?.invoke()
    }
}

/** An on-off setting. The whole row toggles, as in Android's Settings, so the label is a target too. */
@Composable
internal fun SwitchRow(title: String, subtitle: String?, icon: ImageVector, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val on = checked && enabled
    RowFrame(title, subtitle, icon, Modifier.toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = onChange), active = on, enabled = enabled) {
        Switch(
            checked = on,
            onCheckedChange = null,
            enabled = enabled,
            thumbContent = if (on) ({ Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize)) }) else null,
        )
    }
}

/** A choice of a few, all in view. */
@Composable
internal fun ChoiceRow(title: String, subtitle: String?, icon: ImageVector, options: List<String>, selected: Int, icons: List<ImageVector>? = null, onSelect: (Int) -> Unit) {
    Column {
        RowFrame(title, subtitle, icon)
        ConnectedChoice(options, selected, Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), icons = icons, onSelect = onSelect)
    }
}

/** Something that happens on a tap. */
@Composable
internal fun ActionRow(title: String, subtitle: String?, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) {
    RowFrame(title, subtitle, icon, Modifier.clickable(enabled, role = Role.Button, onClick = onClick), enabled = enabled)
}

/** Swatches for the accent color, and a color wheel for the custom one. With wallpaper colors on they are shown but dimmed. */
@Composable
internal fun AccentRow(selected: AccentColor, hue: Float, enabled: Boolean, onPick: (AccentColor) -> Unit, onHue: (Float) -> Unit) {
    Column {
        RowFrame("Accent color", if (enabled) selected.label else "Turn off Dynamic color to choose one", Icons.Default.Palette, enabled = enabled)
        FlowRow(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp).alpha(if (enabled) 1f else 0.38f).selectableGroup(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            maxItemsInEachRow = 6,
        ) {
            for (a in AccentColor.entries) {
                val chosen = a == selected && enabled
                val color: Brush = if (a == AccentColor.CUSTOM) rainbow { Brush.sweepGradient(it) } else SolidColor(accentSwatch(a.hueShift))
                Box(
                    Modifier
                        .size(48.dp)
                        .padding(3.dp)
                        .background(color, rememberMorphingShape(if (chosen) MaterialShapes.Cookie9Sided else MaterialShapes.Circle))
                        .clip(CircleShape)
                        .selectable(chosen, enabled = enabled, role = Role.RadioButton) { onPick(a) }
                        .semantics { contentDescription = a.label },
                    contentAlignment = Alignment.Center,
                ) {
                    if (chosen) Icon(Icons.Default.Check, contentDescription = null, tint = Color.White) else if (a == AccentColor.CUSTOM) Icon(Icons.Default.Colorize, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
        AnimatedVisibility(selected == AccentColor.CUSTOM && enabled) { HueSlider(hue, onHue) }
    }
}

/** The accent at every angle of the color wheel. */
@Composable
private fun rainbow(brush: (List<Color>) -> Brush): Brush = remember { brush((0..12).map { accentSwatch(it * 30f) }) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HueSlider(hue: Float, onChange: (Float) -> Unit) {
    val track = rainbow { Brush.horizontalGradient(it) }
    val value = ((hue % 360f) + 360f) % 360f
    Slider(
        value = value,
        onValueChange = onChange,
        valueRange = 0f..360f,
        colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.onSurface, activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent),
        modifier = Modifier
            .padding(start = 18.dp, end = 18.dp, bottom = 14.dp)
            .height(48.dp)
            .padding(vertical = 12.dp)
            .background(track, corner(12.dp))
            .semantics {
                contentDescription = "Custom color"
                stateDescription = "${value.roundToInt()} degrees"
            },
    )
}
