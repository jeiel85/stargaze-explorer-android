package io.stargaze.explorer.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.stargaze.explorer.R

/** Ink on the night. In red light every colour becomes a shade of red. */
class Ink(red: Boolean) {
    val night = if (red) Color(0xFF0A0000) else Color(0xFF070B18)
    val star = if (red) Color(0xFFFF6A5A) else Color(0xFFF3EFE4)
    val quiet = if (red) Color(0xFFC04338) else Color(0xFFB4BCD2)
    val faint = if (red) Color(0xFF7A241D) else Color(0xFF6F7A98)
    val gold = if (red) Color(0xFFFF8A70) else Color(0xFFF6D489)
    val rule = if (red) Color(0x40FF6A5A) else Color(0x33C9D3F0)
    val warn = if (red) Color(0xFFFF6A5A) else Color(0xFFFFB199)
}

val LocalInk = staticCompositionLocalOf { Ink(false) }

val Hahmlet = FontFamily(Font(R.font.hahmlet_regular, FontWeight.Normal))
val Sans = FontFamily(Font(R.font.sans_light, FontWeight.Light), Font(R.font.sans_regular, FontWeight.Normal))

/** Keeps Korean words in one piece at line ends where the system can (Android 13 and later). */
private val WHOLE_WORDS = LineBreak(LineBreak.Strategy.HighQuality, LineBreak.Strictness.Normal, LineBreak.WordBreak.Phrase)

object Type {
    val name = TextStyle(fontFamily = Hahmlet, fontSize = 34.sp, lineHeight = 42.sp)
    val title = TextStyle(fontFamily = Hahmlet, fontSize = 25.sp, lineHeight = 34.sp)
    val head = TextStyle(fontFamily = Hahmlet, fontSize = 18.sp, lineHeight = 26.sp)
    val body = TextStyle(fontFamily = Sans, fontSize = 15.sp, lineHeight = 24.sp, lineBreak = WHOLE_WORDS)
    val small = TextStyle(fontFamily = Sans, fontSize = 13.sp, lineHeight = 19.sp, lineBreak = WHOLE_WORDS)
    val action = TextStyle(fontFamily = Sans, fontSize = 15.sp, lineHeight = 20.sp)
}

@Composable
fun NightTheme(red: Boolean, content: @Composable () -> Unit) {
    val ink = remember(red) { Ink(red) }
    val scheme = darkColorScheme(
        primary = ink.gold, onPrimary = ink.night, secondary = ink.quiet, background = ink.night, surface = ink.night, onBackground = ink.star,
        onSurface = ink.star, onSurfaceVariant = ink.quiet, surfaceVariant = ink.night, outline = ink.faint, surfaceContainerHigh = ink.night,
        surfaceContainer = ink.night, surfaceContainerHighest = Color(0xFF141B30).takeIf { !red } ?: Color(0xFF200504), primaryContainer = ink.gold, onPrimaryContainer = ink.night,
    )
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalInk provides ink, LocalContentColor provides ink.star, LocalTextStyle provides Type.body, content = content)
    }
}

/** A word that does something. A gold word is the main step; a pale one is a side step. */
@Composable
fun Act(text: String, modifier: Modifier = Modifier, main: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val ink = LocalInk.current
    Box(
        modifier.defaultMinSize(48.dp, 48.dp)
            .clickable(remember { MutableInteractionSource() }, ripple(bounded = false, radius = 44.dp, color = ink.gold), enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (!enabled) ink.faint else if (main) ink.gold else ink.star, style = Type.action, textAlign = TextAlign.Center) }
}

/** One word out of a few; the chosen one carries a small star under it. */
@Composable
fun <T> Choices(options: List<Pair<T, String>>, chosen: T, modifier: Modifier = Modifier, spacing: Dp = 20.dp, onPick: (T) -> Unit) {
    val ink = LocalInk.current
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(spacing)) {
        for ((value, label) in options) {
            val on = value == chosen
            Box(
                Modifier.defaultMinSize(40.dp, 48.dp).clickable(role = Role.RadioButton) { onPick(value) }.semantics { selected = on }
                    .drawBehind { if (on) drawCircle(ink.gold, 2.2.dp.toPx(), Offset(size.width / 2, size.height - 6.dp.toPx())) },
                contentAlignment = Alignment.Center,
            ) { Text(label, style = Type.action, color = if (on) ink.gold else ink.quiet) }
        }
    }
}

@Composable
fun Head(text: String, modifier: Modifier = Modifier) = Text(text, modifier, style = Type.head, color = LocalInk.current.star)
