package com.forest.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Shared motion timings so every screen moves with the same rhythm. */
object Motion {
    const val ENTER_MS = 260
    const val EXIT_MS = 180
    const val QUICK_MS = 160
}

@Composable
fun AnimatedTabContent(
    selectedIndex: Int,
    modifier: Modifier = Modifier,
    content: @Composable (Int) -> Unit
) {
    AnimatedContent(
        targetState = selectedIndex,
        modifier = modifier,
        transitionSpec = {
            val forward = targetState > initialState
            val enter = slideInHorizontally(
                animationSpec = tween(Motion.ENTER_MS, easing = FastOutSlowInEasing),
                initialOffsetX = { width -> if (forward) width / 10 else -width / 10 }
            ) + fadeIn(tween(Motion.ENTER_MS - 40))
            val exit = slideOutHorizontally(
                animationSpec = tween(Motion.EXIT_MS, easing = FastOutLinearInEasing),
                targetOffsetX = { width -> if (forward) -width / 12 else width / 12 }
            ) + fadeOut(tween(Motion.QUICK_MS - 20))
            (enter togetherWith exit).using(SizeTransform(clip = false))
        },
        label = "tabContent"
    ) { index ->
        content(index)
    }
}

@Composable
fun AnimatedOverlay(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(220)) + slideInVertically(
            animationSpec = spring(dampingRatio = 0.9f, stiffness = 380f),
            initialOffsetY = { height -> height / 14 }
        ),
        exit = fadeOut(tween(Motion.QUICK_MS)) + slideOutVertically(
            animationSpec = tween(Motion.EXIT_MS, easing = FastOutLinearInEasing),
            targetOffsetY = { height -> height / 18 }
        )
    ) {
        content()
    }
}

@Composable
fun AnimatedFab(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(200)) + scaleIn(
            initialScale = 0.85f,
            animationSpec = spring(dampingRatio = 0.75f, stiffness = 380f)
        ) + slideInVertically(
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 380f),
            initialOffsetY = { height -> height / 4 }
        ),
        exit = fadeOut(tween(140)) + scaleOut(
            targetScale = 0.9f,
            animationSpec = tween(140)
        )
    ) {
        content()
    }
}
