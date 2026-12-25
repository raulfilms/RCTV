@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.nuvio.tv.R

/**
 * RCTV redesign (owner, 25 Dec 2026): his background, buttons and letters, for the screens redone
 * from his designs (one at a time, as he sends each): near-black with a soft blue glow, royal blue
 * #2563EB with a thin glowing border on what the remote is on, midnight glass tiles, titles in Plus
 * Jakarta Sans (Bold / ExtraBold) and the rest in Inter.
 */
object RctvDesign {
    val Black = Color(0xFF010207)
    val Royal = Color(0xFF2563EB)
    val RoyalDeep = Color(0xFF1D4ED8)
    val RoyalLight = Color(0xFF7FAEFF)
    val Midnight = Color(0xFF0B1120)
    val Glass = Color(0xFF1A263E)
    val GlassFocused = Color(0xFF223252)
    val GlassBorder = Color(0xFF2A3B5C)
    val MenuSelected = Color(0xFF2556D6)
    val SkipFill = Color(0xFF334462)
    val TextSoft = Color(0xFFC9D1DE)
    val TextMuted = Color(0xFF8A96AA)
    val DotOff = Color(0xFF4A5468)
    /** The "+" on the tile the remote is on. */
    val Cyan = Color(0xFF34B9F2)
    /** "WELCOME TO RCTV". */
    val Sky = Color(0xFF4CB8F0)
    val Error = Color(0xFFFF6B7A)

    /** Titles and navigation: Plus Jakarta Sans (SIL Open Font License, assets/licenses). */
    val TitleFont = FontFamily(
        Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold),
        Font(R.font.plus_jakarta_sans_extrabold, FontWeight.ExtraBold)
    )

    /** Descriptions, details, the guide and the buttons: Inter (already in the app). */
    val BodyFont = InterFamily
}

/** The owner's background: near black, with a soft dark-blue glow at the left and at the bottom. */
@Composable
fun RctvBackground(modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(RctvDesign.Black)
    ) {
        val w = size.width
        val h = size.height
        drawRect(
            Brush.radialGradient(
                colors = listOf(Color(0xFF06173A).copy(alpha = 0.85f), Color(0xFF041029).copy(alpha = 0.35f), Color.Transparent),
                center = Offset(0f, h * 0.47f),
                radius = w * 0.30f
            )
        )
        // The bottom one is wide and low: a circle squeezed into an oval.
        scale(scaleX = 1f, scaleY = 0.42f, pivot = Offset(w * 0.58f, h * 1.02f)) {
            drawRect(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF0A2456).copy(alpha = 0.9f), Color(0xFF061637).copy(alpha = 0.4f), Color.Transparent),
                    center = Offset(w * 0.58f, h * 1.02f),
                    radius = w * 0.42f
                ),
                topLeft = Offset(-w, -h),
                size = Size(w * 3f, h * 3f)
            )
        }
    }
}

/** The RCTV logo, small and white, at the top right of the owner's screens. */
@Composable
fun RctvCornerLogo(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.rctv_logo_white),
        contentDescription = "RCTV",
        modifier = modifier.width(58.dp)
    )
}

/** The little dots of the steps: the current one white. */
@Composable
fun RctvStepDots(count: Int, current: Int, modifier: Modifier = Modifier) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(count) { index ->
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(if (index == current) Color.White else RctvDesign.DotOff, CircleShape)
            )
        }
    }
}

/**
 * The soft blue glow around what the remote is on (drawn behind it, a little outside), as in the
 * owner's buttons: a few rounded rings that fade out.
 */
fun Modifier.rctvGlow(visible: Boolean, cornerRadius: Dp, color: Color = RctvDesign.Royal, spread: Dp = 9.dp): Modifier =
    if (!visible) this else drawBehind {
        val steps = 6
        val corner = cornerRadius.toPx()
        val reach = spread.toPx()
        for (i in steps downTo 1) {
            val grow = reach * i / steps
            drawRoundRect(
                color = color.copy(alpha = 0.075f),
                topLeft = Offset(-grow, -grow),
                size = Size(size.width + 2 * grow, size.height + 2 * grow),
                cornerRadius = CornerRadius(corner + grow)
            )
        }
    }

/** The owner's main button (Next, Choose Your Favorites): royal blue, brighter with a glow on focus. */
@Composable
fun RctvPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fontSize: Int = 15,
    horizontalPadding: Dp = 24.dp
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Surface(
        onClick = onClick,
        colors = ClickableSurfaceDefaults.colors(
            containerColor = RctvDesign.RoyalDeep,
            focusedContainerColor = RctvDesign.Royal,
            pressedContainerColor = RctvDesign.Royal,
            contentColor = Color.White,
            focusedContentColor = Color.White,
            pressedContentColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(border = BorderStroke(1.dp, RctvDesign.Royal), shape = shape),
            focusedBorder = Border(border = BorderStroke(1.5.dp, RctvDesign.RoyalLight), shape = shape)
        ),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
        modifier = modifier
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .rctvGlow(focused, 8.dp)
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = horizontalPadding)
                .fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                fontFamily = RctvDesign.BodyFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = fontSize.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Skip / Next at the top right of the picking screens: slate, royal with a glow on focus. */
@Composable
fun RctvTopButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(7.dp)
    Surface(
        onClick = onClick,
        colors = ClickableSurfaceDefaults.colors(
            containerColor = RctvDesign.SkipFill,
            focusedContainerColor = RctvDesign.Royal,
            pressedContainerColor = RctvDesign.Royal,
            contentColor = Color.White,
            focusedContentColor = Color.White,
            pressedContentColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(border = BorderStroke(1.dp, RctvDesign.GlassBorder), shape = shape),
            focusedBorder = Border(border = BorderStroke(1.5.dp, RctvDesign.RoyalLight), shape = shape)
        ),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
        modifier = modifier
            .width(112.dp)
            .height(32.dp)
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .rctvGlow(focused, 7.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = text,
                fontFamily = RctvDesign.BodyFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1
            )
        }
    }
}
