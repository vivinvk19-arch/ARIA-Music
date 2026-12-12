
package com.devxrohan.smusic.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.devxrohan.smusic.R
import kotlinx.coroutines.launch

private data class OnboardingPage(
    val isWelcome: Boolean = false,
    val icon: Int = 0,
    val titleRes: Int,
    val descRes: Int
)

private val onboardingPages = listOf(
    OnboardingPage(
        isWelcome = true,
        titleRes = R.string.onboarding_welcome_title,
        descRes = R.string.onboarding_welcome_desc
    ),
    OnboardingPage(
        icon = R.drawable.download,
        titleRes = R.string.onboarding_downloads_title,
        descRes = R.string.onboarding_downloads_desc
    ),
    OnboardingPage(
        icon = R.drawable.lyrics,
        titleRes = R.string.onboarding_lyrics_title,
        descRes = R.string.onboarding_lyrics_desc
    ),
    OnboardingPage(
        icon = R.drawable.palette,
        titleRes = R.string.onboarding_themes_title,
        descRes = R.string.onboarding_themes_desc
    )
)

private val Sage = Color(0xFFA6B8A0)
private val Ivory = Color(0xFFF2F2F0)
private val MutedText = Color(0xFFB4B5B0)

@Composable
fun OnboardingScreen(onFinished: () -> Unit) {
    val pagerState = rememberPagerState(
        pageCount = { onboardingPages.size }
    )
    val scope = rememberCoroutineScope()

    val isLastPage by remember {
        derivedStateOf {
            pagerState.currentPage == onboardingPages.lastIndex
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF101114)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF101114),
                            Color(0xFF171A18),
                            Color(0xFF101114)
                        )
                    )
                )
        ) {
            if (!isLastPage) {
                TextButton(
                    onClick = onFinished,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(end = 20.dp, top = 8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.skip),
                        color = MutedText,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.weight(0.8f))

                Text(
                    text = "A R I A",
                    color = Sage,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(22.dp))

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(3.5f)
                ) { page ->
                    OnboardingPageContent(onboardingPages[page])
                }

                Spacer(modifier = Modifier.height(28.dp))

                PageIndicator(pagerState)

                Spacer(modifier = Modifier.height(38.dp))

                Button(
                    onClick = {
                        if (isLastPage) {
                            onFinished()
                        } else {
                            scope.launch {
                                pagerState.animateScrollToPage(
                                    pagerState.currentPage + 1
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Sage,
                        contentColor = Color(0xFF101114)
                    )
                ) {
                    Text(
                        text = stringResource(
                            if (isLastPage) R.string.get_started
                            else R.string.next
                        ),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                Spacer(modifier = Modifier.weight(0.7f))
            }
        }
    }
}

@Composable
private fun OnboardingPageContent(page: OnboardingPage) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (page.isWelcome) {
            Box(
                modifier = Modifier
                    .size(190.dp)
                    .clip(RoundedCornerShape(46.dp))
                    .background(Color(0xFF22242A)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(R.mipmap.ic_launcher_foreground),
                    contentDescription = "ARIA Music logo",
                    modifier = Modifier
                        .size(142.dp)
                        .clip(RoundedCornerShape(32.dp))
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .size(184.dp)
                    .clip(RoundedCornerShape(46.dp))
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Sage.copy(alpha = 0.20f),
                                Color(0xFF22242A),
                                Color(0xFF17191D)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .clip(RoundedCornerShape(32.dp))
                        .background(Sage),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(page.icon),
                        contentDescription = null,
                        tint = Color(0xFF101114),
                        modifier = Modifier.size(46.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(46.dp))

        Text(
            text = stringResource(page.titleRes),
            color = Ivory,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = stringResource(page.descRes),
            color = MutedText,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            lineHeight = MaterialTheme.typography.bodyLarge.lineHeight
        )
    }
}

@Composable
private fun PageIndicator(pagerState: PagerState) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(onboardingPages.size) { index ->
            val selected = pagerState.currentPage == index

            val width by animateDpAsState(
                targetValue = if (selected) 26.dp else 7.dp,
                animationSpec = tween(250),
                label = "ariaIndicator"
            )

            Box(
                modifier = Modifier
                    .height(7.dp)
                    .width(width)
                    .clip(CircleShape)
                    .background(
                        if (selected) Sage
                        else Color(0xFF51534F)
                    )
            )
        }
    }
}
