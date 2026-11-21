package com.jakld.bewerbstimer.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.jakld.bewerbstimer.ui.theme.Brand
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jakld.bewerbstimer.resources.Res
import com.jakld.bewerbstimer.resources.ic_settings
import com.jakld.bewerbstimer.resources.logo
import com.jakld.bewerbstimer.ui.theme.LocalAppColors
import org.jetbrains.compose.resources.painterResource

/**
 * App bar in the page colour (white / black — no coloured bar). Pads itself
 * below the status bar and past the display cutout while its background runs
 * edge to edge.
 */
@Composable
fun HeaderBar(
    horizontalPadding: Dp,
    bottomPadding: Dp,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bg)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(start = horizontalPadding, end = horizontalPadding, top = 8.dp, bottom = bottomPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        content = content,
    )
}

/** Red logo + "BewerbsTimer" — the red reads on both the white and the black theme. */
@Composable
fun Brand(modifier: Modifier = Modifier) {
    val colors = LocalAppColors.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Logo()
        BasicText(
            "BewerbsTimer",
            style = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = colors.ink, letterSpacing = 0.5.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The app logo. Its lower housing is black, which would vanish on the dark
 * theme's black background, so there it sits on a white rounded plaque.
 */
@Composable
private fun Logo() {
    val painter = painterResource(Res.drawable.logo)
    if (LocalAppColors.current.dark) {
        Box(
            Modifier.size(38.dp).clip(RoundedCornerShape(9.dp)).background(Brand.white).padding(4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Image(painter, contentDescription = null, modifier = Modifier.fillMaxSize())
        }
    } else {
        Image(painter, contentDescription = null, modifier = Modifier.size(34.dp))
    }
}

/** Round icon button that opens the settings screen. */
@Composable
fun GearButton(onClick: () -> Unit) {
    val colors = LocalAppColors.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(colors.ink.copy(alpha = if (pressed) 0.18f else 0.08f))
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Einstellungen" },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painterResource(Res.drawable.ic_settings),
            contentDescription = null,
            colorFilter = ColorFilter.tint(colors.ink),
            modifier = Modifier.size(26.dp),
        )
    }
}

/** "‹ Zurück" for the sub-screens' header. */
@Composable
fun BackButton(onBack: () -> Unit) {
    val ink = LocalAppColors.current.ink
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(
        Modifier
            .widthIn(min = 88.dp)
            .alpha(if (pressed) 0.5f else 1f)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onBack)
            .semantics { contentDescription = "Zurück" }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText("‹", Modifier.padding(end = 2.dp), style = TextStyle(fontSize = 30.sp, lineHeight = 30.sp, color = ink))
        BasicText("Zurück", style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = ink))
    }
}
