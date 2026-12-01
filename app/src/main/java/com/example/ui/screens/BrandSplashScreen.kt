package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.WaterAqua
import com.example.ui.theme.WaterNavyPrimary
import com.example.util.SplashTypingSoundPlayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val BRAND_NAME_FULL = "AAB-E-BARAAN"
private val BrandNavyExact = Color(0xFF062E71)

/**
 * Branded 1.85-second animated launch splash screen:
 * 1) User's authentic AAB-E-BARAAN water-droplet & snow-mountain emblem scales & fades in.
 * 2) Brand name "AAB-E-BARAAN" types out letter-by-letter with live cursor & crisp typing sound.
 * 3) Immediately upon completion, "PURE • SAFE • REFRESHING" tagline fades & slides in.
 * 4) Finishes within ~1.85 seconds and seamlessly reveals the ready app underneath.
 */
@Composable
fun BrandSplashScreen(
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    val soundPlayer = remember { SplashTypingSoundPlayer(context) }

    DisposableEffect(Unit) {
        onDispose { soundPlayer.release() }
    }

    val logoAlpha = remember { Animatable(0f) }
    val logoScale = remember { Animatable(0.84f) }
    val waveAlpha = remember { Animatable(0f) }

    var typedCharCount by remember { mutableIntStateOf(0) }
    var isTypingActive by remember { mutableStateOf(false) }
    var showCursor by remember { mutableStateOf(true) }
    var showTagline by remember { mutableStateOf(false) }

    // Blinking cursor while typing is active
    LaunchedEffect(isTypingActive) {
        if (!isTypingActive) {
            showCursor = false
            return@LaunchedEffect
        }
        while (isTypingActive) {
            showCursor = true
            delay(180L)
            showCursor = false
            delay(150L)
        }
    }

    // Master 1.85-second choreography
    LaunchedEffect(Unit) {
        // Phase 1 (0ms - 240ms): Emblem & water wave animate in
        launch {
            logoAlpha.animateTo(1f, animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing))
        }
        launch {
            logoScale.animateTo(
                1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        launch {
            waveAlpha.animateTo(1f, animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing))
        }

        delay(210L)

        // Phase 2 (210ms - 1050ms): Letter-by-letter typing with crisp key-click sound (~70ms/char x 12 = 840ms)
        isTypingActive = true
        for (i in 1..BRAND_NAME_FULL.length) {
            typedCharCount = i
            soundPlayer.playKeyClick(i)
            delay(70L)
        }
        isTypingActive = false

        // Phase 3 (1050ms - 1850ms): Reveal "PURE • SAFE • REFRESHING" tagline with soft crystal chime
        showTagline = true
        soundPlayer.playTaglineRevealChime()

        delay(760L)
        onFinished()
    }

    val typedText = remember(typedCharCount) { BRAND_NAME_FULL.take(typedCharCount) }
    val typingDone = typedCharCount >= BRAND_NAME_FULL.length

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .testTag("brand_splash_screen")
    ) {
        // Bottom refreshing water splash wave anchored edge-to-edge
        Image(
            painter = painterResource(id = R.drawable.splash_water_wave),
            contentDescription = null,
            contentScale = ContentScale.FillWidth,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .alpha(waveAlpha.value)
        )

        // Centered Logo Emblem + Typed Brand Name + Tagline
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Authentic Uploaded Water Droplet & Snow-Capped Mountains Emblem
            Image(
                painter = painterResource(id = R.drawable.splash_logo_emblem),
                contentDescription = "Aab-e-Baraan Brand Logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .heightIn(max = 185.dp)
                    .scale(logoScale.value)
                    .alpha(logoAlpha.value)
                    .testTag("splash_logo_image")
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Typewriter Brand Name: A -> AA -> AAB -> ... -> AAB-E-BARAAN™
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(
                            SpanStyle(
                                color = BrandNavyExact,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 31.sp,
                                letterSpacing = 1.6.sp
                            )
                        ) {
                            append(typedText)
                        }
                        if (typingDone) {
                            withStyle(
                                SpanStyle(
                                    color = BrandNavyExact,
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    baselineShift = BaselineShift.Superscript
                                )
                            ) {
                                append(" TM")
                            }
                        } else if (isTypingActive) {
                            withStyle(
                                SpanStyle(
                                    color = if (showCursor) WaterAqua else Color.Transparent,
                                    fontWeight = FontWeight.Normal,
                                    fontSize = 31.sp
                                )
                            ) {
                                append("|")
                            }
                        }
                    },
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.testTag("splash_typed_brand_name")
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Tagline revealed right after typing finishes
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = showTagline,
                    enter = fadeIn(animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)) +
                        slideInVertically(
                            initialOffsetY = { it / 2 },
                            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
                        )
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(34.dp)
                                    .height(2.dp)
                                    .background(BrandNavyExact.copy(alpha = 0.85f))
                            )
                            Text(
                                text = "NATURAL PURITY",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = BrandNavyExact,
                                letterSpacing = 2.8.sp
                            )
                            Box(
                                modifier = Modifier
                                    .width(34.dp)
                                    .height(2.dp)
                                    .background(BrandNavyExact.copy(alpha = 0.85f))
                            )
                        }

                        Text(
                            text = "PURE  •  SAFE  •  REFRESHING",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = WaterNavyPrimary,
                            letterSpacing = 2.2.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("splash_tagline_text")
                        )
                    }
                }
            }
        }
    }
}
