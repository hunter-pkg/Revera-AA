package com.music.spotui.ui.screens

import com.music.spotui.ui.theme.tone
import com.music.spotui.ui.theme.AppText

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.myspoti.engine.R
import com.music.spotui.ui.components.pressable
import com.music.spotui.ui.theme.AppAccent
import com.music.spotui.ui.theme.AppBackground
import com.music.spotui.ui.theme.AppSans
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.border
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * First screen of an app with no account in place: what Myspoti is, then the music account to use
 * ([AccountChoiceScreen]; on a TV, Spotify's own login page, shown by the engine), once [onLogin] is tapped. The logo, the name, what the app adds and
 * the button rise into place one after the other, over a soft green light that drifts.
 */
@Composable
fun WelcomeScreen(onLogin: () -> Unit) {
    // One entrance per part, a beat apart: logo, name, features, button.
    val parts = remember { List(4) { Animatable(0f) } }
    LaunchedEffect(Unit) {
        parts.forEachIndexed { i, a -> launch { delay(150L + i * 180L); a.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) } }
    }
    fun Modifier.rise(i: Int) = graphicsLayer {
        val v = parts[i].value
        alpha = v
        translationY = (1f - v) * 24.dp.toPx()
    }
    Box(Modifier.fillMaxSize().background(com.music.spotui.ui.theme.PageFill)) {
        Glow(Modifier.fillMaxSize())
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val tv = remember { com.music.spotui.ui.tv.Tv.isTv(ctx) }
        Box(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 28.dp, vertical = if (tv) 16.dp else 24.dp)) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth().align(Alignment.Center).then(if (tv) Modifier.verticalScroll(rememberScrollState()) else Modifier),
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_ima_brand),
                    contentDescription = null,
                    modifier = Modifier
                        .size(if (tv) 84.dp else 120.dp)
                        .graphicsLayer {
                            val v = parts[0].value
                            alpha = v
                            val s = 0.85f + 0.15f * v
                            scaleX = s; scaleY = s
                        }
                        .clip(RoundedCornerShape(32.dp))
                        .background(Color.Black),
                )
                Spacer(Modifier.height(if (tv) 14.dp else 28.dp))
                Text(stringResource(R.string.brand_name), color = AppText, fontFamily = AppSans, fontWeight = FontWeight.ExtraBold, fontSize = if (tv) 32.sp else 40.sp,
                    modifier = Modifier.rise(1))
                Spacer(Modifier.height(if (tv) 8.dp else 12.dp))
                Box(Modifier.rise(2)) { Features() }
                Spacer(Modifier.height(if (tv) 26.dp else 52.dp))
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().rise(3),
                ) {
                // A TV remote: the button takes the focus at once and shows it (a white ring); a
                // focus with no look left nothing on screen to say what OK would do.
                val choosesAccount = Onboarding.welcomeChoosesAccount(tv)
                val focus = remember { androidx.compose.ui.focus.FocusRequester() }
                var focused by remember { mutableStateOf(false) }
                var passFocused by remember { mutableStateOf(false) }
                var showPassReceive by remember { mutableStateOf(false) }
                if (tv) LaunchedEffect(Unit) { delay(300); runCatching { focus.requestFocus() } }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.then(if (tv) Modifier.widthIn(max = 420.dp) else Modifier).fillMaxWidth().height(if (tv) 50.dp else 54.dp)
                        .then(if (tv) Modifier.focusRequester(focus).onFocusChanged { focused = it.isFocused } else Modifier)
                        .pressable(0.96f, onClick = onLogin).clip(RoundedCornerShape(50))
                        .then(if (focused) Modifier.border(3.dp, Color.White, RoundedCornerShape(50)) else Modifier)
                        .background(Brush.horizontalGradient(listOf(Color(0xFF9B2FFF), Color(0xFFFF3B6B), Color(0xFFFF8C1A)))),
                ) {
                    Text(stringResource(if (choosesAccount) R.string.welcome_start else R.string.welcome_login), color = Color.White, fontFamily = AppSans,
                        fontWeight = FontWeight.Bold, fontSize = 17.sp)
                }
                if (tv) {
                    Spacer(Modifier.height(10.dp))
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().height(46.dp)
                            .onFocusChanged { passFocused = it.isFocused }.pressable(0.96f, onClick = { showPassReceive = true })
                            .clip(RoundedCornerShape(50))
                            .then(if (passFocused) Modifier.border(3.dp, Color.White, RoundedCornerShape(50)) else Modifier)
                            .background(Color(0x2EFFFFFF)),
                    ) { Text(stringResource(R.string.pass_sign_in_with_device), color = Color.White, fontFamily = AppSans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp) }
                }
                if (showPassReceive) com.music.spotui.pass.PassReceiveDialog { showPassReceive = false }
                // Spotify's sign-in is the account choice's to explain when it is not the next page.
                if (!choosesAccount) Text(
                    stringResource(R.string.welcome_privacy),
                    color = AppText.copy(alpha = 0.5f), fontFamily = AppSans, fontSize = 13.sp, lineHeight = 18.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp),
                )
                }
            }
        }
    }
}

/** A soft green light behind the logo, drifting slowly. */
@Composable
internal fun Glow(modifier: Modifier = Modifier, alpha: Float = 0.30f) {
    // "Remove animations": the light stays where it starts.
    val reduce = com.music.spotui.ui.look.rememberReduceMotion()
    val phase = if (reduce) 0f else {
        val t = rememberInfiniteTransition(label = "glow")
        val p by t.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(16_000, easing = LinearEasing)), label = "phase")
        p
    }
    Canvas(modifier) {
        val c = Offset(size.width * (0.5f + 0.12f * sin(phase)), size.height * (0.30f + 0.05f * cos(phase)))
        val r = size.width * 1.05f
        drawCircle(Brush.radialGradient(listOf(Color(0xFF9B2FFF).copy(alpha = alpha), Color(0xFFFF3B6B).copy(alpha = alpha * 0.55f), Color(0xFFFF8C1A).copy(alpha = alpha * 0.25f), Color.Transparent), c, r), r, c)
    }
}

/** "Your music," then what Myspoti adds to it, one feature after the other. */
@Composable
private fun Features() {
    val features = listOf(
        // What the app is now: a player for the sources the user picks, not an ad blocker; music videos are gone.
        stringResource(R.string.welcome_rotate_sources),
        stringResource(R.string.welcome_rotate_lyrics),
        stringResource(R.string.welcome_rotate_mix),
        stringResource(R.string.welcome_rotate_offline),
    )
    var index by remember { mutableIntStateOf(0) }
    val reduce = com.music.spotui.ui.look.rememberReduceMotion()
    LaunchedEffect(Unit) {
        delay(1_200)
        while (true) { delay(2_400); index = (index + 1) % features.size }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.welcome_lead), color = AppText.copy(alpha = 0.7f), fontFamily = AppSans,
            fontSize = 17.sp, textAlign = TextAlign.Center)
        AnimatedContent(
            targetState = index,
            transitionSpec = {
                if (reduce) EnterTransition.None togetherWith ExitTransition.None
                else (slideInVertically(tween(400, easing = FastOutSlowInEasing)) { it / 2 } + fadeIn(tween(400))) togetherWith
                    (slideOutVertically(tween(400, easing = FastOutSlowInEasing)) { -it / 2 } + fadeOut(tween(250)))
            },
            label = "feature",
        ) { i ->
            Text(features[i], color = AppText, fontFamily = AppSans, fontWeight = FontWeight.Bold, fontSize = 19.sp,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 2.dp))
        }
    }
}
