@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.account

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.core.rctvcontrol.RctvActivation
import com.nuvio.tv.core.rctvcontrol.RctvCodes
import com.nuvio.tv.ui.theme.RctvBackground
import com.nuvio.tv.ui.theme.RctvCornerLogo
import com.nuvio.tv.ui.theme.RctvDesign
import com.nuvio.tv.ui.theme.RctvPrimaryButton
import com.nuvio.tv.ui.theme.RctvStepDots
import com.nuvio.tv.ui.theme.rctvGlow
import kotlinx.coroutines.launch

/**
 * RCTV Control: the page a TV shows until it's activated with its account's 8-character code (the
 * code the owner gives from the website); the account's plan then decides the app's menus.
 *
 * RCTV redesign (owner, 25 Dec 2026, his design): step 1 of 2 (the profiles are step 2), "First,
 * enter your code", the Code box, Next, "Remember my code on this device" (ticked; unticked the code
 * is asked each time the app opens) and "Forgot your sign in info?" under it; the small white logo
 * at the top right, on his background. No "Admin login" any more (owner: "Quítalo").
 */
@Composable
fun RctvActivationScreen(
    onActivate: suspend (code: String, remember: Boolean) -> RctvActivation,
    onBackPress: () -> Unit
) {
    BackHandler { onBackPress() }

    var code by remember { mutableStateOf("") }
    var rememberCode by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var errorRes by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    val fieldFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { fieldFocus.requestFocus() } }

    val submit: () -> Unit = submit@{
        if (busy) return@submit
        if (!RctvCodes.isValid(code)) {
            errorRes = R.string.rctv_activation_wrong_code
            return@submit
        }
        busy = true
        errorRes = null
        scope.launch {
            val result = onActivate(code, rememberCode)
            errorRes = when (result) {
                is RctvActivation.Activated, RctvActivation.Unlocked -> null
                RctvActivation.WrongCode -> R.string.rctv_activation_wrong_code
                RctvActivation.TooManyTries -> R.string.rctv_activation_too_many
                RctvActivation.NoConnection -> R.string.rctv_activation_no_connection
            }
            busy = false
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        RctvBackground()
        RctvCornerLogo(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 50.dp, end = 60.dp)
        )

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 114.dp)
                .width(400.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            RctvStepDots(count = 2, current = 0)
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.rctv_activation_step_title),
                color = Color.White,
                fontFamily = RctvDesign.TitleFont,
                fontWeight = FontWeight.Bold,
                fontSize = 25.sp,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(38.dp))
            CodeField(
                value = code,
                onValueChange = {
                    code = RctvCodes.normalize(it)
                    errorRes = null
                },
                onDone = submit,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(fieldFocus)
            )
            // Where an error shows (the space stays, so nothing jumps).
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp),
                contentAlignment = Alignment.Center
            ) {
                errorRes?.let { res ->
                    // RCTV (owner: every error on screen goes to Sentry and his email): the message only, never the code typed.
                    com.nuvio.tv.ui.components.ReportShownError(where = "activation", text = stringResource(res))
                    Text(
                        text = stringResource(res),
                        color = RctvDesign.Error,
                        fontFamily = RctvDesign.BodyFont,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
            RctvPrimaryButton(
                text = stringResource(if (busy) R.string.rctv_activation_busy else R.string.rctv_activation_next),
                onClick = submit,
                modifier = Modifier
                    .widthIn(min = 90.dp)
                    .height(34.dp)
            )
            Spacer(modifier = Modifier.height(20.dp))
            RememberRow(checked = rememberCode, onToggle = { rememberCode = !rememberCode })
            Spacer(modifier = Modifier.height(36.dp))
            Text(
                text = stringResource(R.string.rctv_activation_forgot),
                color = RctvDesign.TextMuted,
                fontFamily = RctvDesign.BodyFont,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** The code box: OK starts typing (the TV's keyboard opens); Done is Next. Blue and glowing while on it. */
@Composable
private fun CodeField(
    value: String,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val textFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var editing by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(editing) {
        if (editing) {
            runCatching { textFocus.requestFocus() }
            keyboard?.show()
        }
    }
    val shape = RoundedCornerShape(8.dp)
    val lit = focused || editing
    Surface(
        onClick = { editing = true },
        colors = ClickableSurfaceDefaults.colors(
            containerColor = RctvDesign.Glass,
            focusedContainerColor = RctvDesign.Glass,
            pressedContainerColor = RctvDesign.Glass
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                border = BorderStroke(if (editing) 2.dp else 1.dp, if (editing) RctvDesign.Royal else RctvDesign.GlassBorder),
                shape = shape
            ),
            focusedBorder = Border(border = BorderStroke(2.dp, RctvDesign.Royal), shape = shape)
        ),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier
            .height(42.dp)
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .rctvGlow(lit, 8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = Color.White,
                    fontFamily = RctvDesign.BodyFont,
                    fontWeight = FontWeight.Medium,
                    fontSize = 17.sp,
                    letterSpacing = 2.sp
                ),
                cursorBrush = SolidColor(if (editing) Color.White else Color.Transparent),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = {
                    editing = false
                    keyboard?.hide()
                    onDone()
                }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(textFocus)
                    .onFocusChanged {
                        if (!it.isFocused && editing) {
                            editing = false
                            keyboard?.hide()
                        }
                    },
                decorationBox = { inner ->
                    if (value.isEmpty()) {
                        Text(
                            text = stringResource(R.string.rctv_activation_code_hint),
                            color = RctvDesign.TextMuted,
                            fontFamily = RctvDesign.BodyFont,
                            fontSize = 16.sp
                        )
                    }
                    inner()
                }
            )
        }
    }
}

/** "Remember my code on this device." with its tick (OK ticks or unticks it). */
@Composable
private fun RememberRow(checked: Boolean, onToggle: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Surface(
        onClick = onToggle,
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = RctvDesign.Glass,
            pressedContainerColor = RctvDesign.Glass,
            contentColor = Color.White,
            focusedContentColor = Color.White,
            pressedContentColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(border = BorderStroke(1.dp, RctvDesign.GlassBorder), shape = shape)
        ),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .background(if (checked) RctvDesign.Royal else Color.Transparent, RoundedCornerShape(4.dp))
                    .border(1.5.dp, if (checked) RctvDesign.Royal else RctvDesign.TextMuted, RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (checked) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Text(
                text = stringResource(R.string.rctv_activation_remember),
                fontFamily = RctvDesign.BodyFont,
                fontSize = 15.sp
            )
        }
    }
}

/**
 * The page's purple and pink glows and soft curves (as in the owner's design). Also behind
 * "Creating Your Experience" ([com.nuvio.tv.ui.components.RctvExperienceScreen]).
 */
@Composable
internal fun GlowBackground() {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRect(
            Brush.radialGradient(
                colors = listOf(Color(0xFF6D28D9).copy(alpha = 0.55f), Color(0xFF3B0F8C).copy(alpha = 0.18f), Color.Transparent),
                center = Offset(w * 0.05f, h * 0.02f),
                radius = w * 0.42f
            )
        )
        drawRect(
            Brush.radialGradient(
                colors = listOf(Color(0xFFE11D48).copy(alpha = 0.5f), Color(0xFF7C1D6F).copy(alpha = 0.2f), Color.Transparent),
                center = Offset(w * 0.98f, h * 1.0f),
                radius = w * 0.45f
            )
        )
        // Top-left curves.
        val topWave = Path().apply {
            moveTo(0f, h * 0.36f)
            cubicTo(w * 0.10f, h * 0.24f, w * 0.20f, h * 0.10f, w * 0.30f, 0f)
        }
        drawPath(
            topWave,
            Brush.linearGradient(listOf(Color(0xFF8B5CF6), Color(0xFF6D28D9).copy(alpha = 0f)), start = Offset(w * 0.3f, 0f), end = Offset(0f, h * 0.36f)),
            style = Stroke(width = 3f)
        )
        val topWave2 = Path().apply {
            moveTo(0f, h * 0.50f)
            cubicTo(w * 0.14f, h * 0.34f, w * 0.26f, h * 0.14f, w * 0.40f, 0f)
        }
        drawPath(
            topWave2,
            Brush.linearGradient(listOf(Color(0xFF7C3AED).copy(alpha = 0.6f), Color.Transparent), start = Offset(w * 0.4f, 0f), end = Offset(0f, h * 0.5f)),
            style = Stroke(width = 2f)
        )
        // Bottom-right curves.
        val bottomWave = Path().apply {
            moveTo(w * 0.58f, h)
            cubicTo(w * 0.74f, h * 0.90f, w * 0.88f, h * 0.76f, w, h * 0.64f)
        }
        drawPath(
            bottomWave,
            Brush.linearGradient(listOf(Color(0xFFF43F5E).copy(alpha = 0f), Color(0xFFF43F5E)), start = Offset(w * 0.58f, h), end = Offset(w, h * 0.64f)),
            style = Stroke(width = 3f)
        )
    }
}
