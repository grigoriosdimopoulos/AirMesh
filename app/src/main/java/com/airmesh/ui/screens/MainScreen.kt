package com.airmesh.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.airmesh.bluetooth.Obstacle
import com.airmesh.ui.hermes.Landing
import com.airmesh.ui.model.AppViewModel
import com.airmesh.ui.model.ChatsViewModel
import com.airmesh.ui.model.RadarViewModel
import com.airmesh.ui.model.SettingsViewModel
import com.airmesh.ui.model.StatsViewModel
import com.airmesh.ui.rememberRepairs
import kotlinx.coroutines.launch
import kotlin.math.abs

/** As long as the pages move they swallow every tap, so this must not take long to come to a rest. */
private val Turn = tween<Float>(420, easing = CubicBezierEasing(0.25f, 0.85f, 0.3f, 1f))

/** The four tabs, one swipe apart. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainScreen(app: AppViewModel, landing: Landing, arrival: Arrival, onOpenChat: (id: Long, name: String) -> Unit) {
    val pages = rememberPagerState { Tab.entries.size }
    val scope = rememberCoroutineScope()
    val repairs = rememberRepairs(app::refresh)
    val chats: ChatsViewModel = hiltViewModel()
    val chatsState by chats.state.collectAsStateWithLifecycle()
    fun show(tab: Tab) {
        android.util.Log.v("AirMesh", "show $tab from ${pages.currentPage} ${pages.settledPage} ${pages.isScrollInProgress}")
        scope.launch {
            try {
                pages.animateScrollToPage(tab.ordinal, animationSpec = Turn)
            } finally {
                android.util.Log.v("AirMesh", "arrived at ${pages.currentPage} $coroutineContext")
            }
        }
    }

    BackHandler(pages.currentPage != Tab.CHATS.ordinal) { show(Tab.CHATS) }
    val listOnScreen = pages.settledPage == Tab.CHATS.ordinal
    LifecycleResumeEffect(listOnScreen) {
        app.setListOnScreen(listOnScreen)
        onPauseOrDispose { app.setListOnScreen(false) }
    }
    val padding = PaddingValues(
        top = 8.dp, bottom = 112.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
    )
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(
            pages,
            Modifier.fillMaxSize(),
            pageContent = { page ->
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        // Pages sink back a little on their way out.
                        val away = abs(pages.currentPage - page + pages.currentPageOffsetFraction).coerceAtMost(1f)
                        alpha = 1 - 0.5f * away
                        scaleX = 1 - 0.06f * away
                        scaleY = scaleX
                    },
                ) {
                    when (Tab.entries[page]) {
                        Tab.CHATS -> ChatsScreen(
                            chatsState, landing, arrival, app.beats, padding,
                            onOpen = { onOpenChat(it.id, it.name) },
                            onDelete = app::deleteChat,
                            onRadar = { show(Tab.RADAR) },
                            onFix = repairs.fix,
                        )
                        Tab.RADAR -> RadarPage(app, padding, repairs.fix, onOpenChat)
                        Tab.STATS -> {
                            val state by hiltViewModel<StatsViewModel>().state.collectAsStateWithLifecycle()
                            StatsScreen(state, padding)
                        }
                        Tab.SETTINGS -> SettingsPage(app, padding)
                    }
                }
            },
        )
        AnimatedVisibility(
            // Room is scarce while the keyboard is open, and the intro starts with an empty stage.
            arrival != Arrival.WAITING && !WindowInsets.isImeVisible,
            Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(spring(0.75f, 160f)) { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            BottomBar(
                position = { pages.currentPage + pages.currentPageOffsetFraction },
                current = Tab.entries[pages.targetPage],
                unread = remember(chatsState.lines) { chatsState.lines.sumOf { it.unread } },
                onTab = ::show,
            )
        }
    }
}

@Composable
private fun RadarPage(
    app: AppViewModel, padding: PaddingValues, onFix: (Obstacle) -> Unit, onOpenChat: (id: Long, name: String) -> Unit,
) {
    val model: RadarViewModel = hiltViewModel()
    val state by model.state.collectAsStateWithLifecycle()
    RadarScreen(
        state, model.pulses, app.beats, padding,
        onOpen = { neighbour -> app.chatWith(neighbour) { onOpenChat(it, neighbour.name) } },
        onOpenName = { name -> app.chatNamed(name) { onOpenChat(it, name.trim()) } },
        onFix = onFix,
    )
}

@Composable
private fun SettingsPage(app: AppViewModel, padding: PaddingValues) {
    val model: SettingsViewModel = hiltViewModel()
    val state by model.state.collectAsStateWithLifecycle()
    val repairs = rememberRepairs {
        app.refresh()
        model.refresh()
    }
    LifecycleResumeEffect(model) {
        model.refresh()
        onPauseOrDispose { }
    }
    val actions = SettingsActions(
        onRename = model::rename,
        onVibration = model::setVibration,
        onCalm = model::setCalm,
        onPreviews = model::setPreviews,
        onFix = repairs.fix,
        onNotifications = repairs.askNotifications,
        onBattery = repairs.askBattery,
    )
    SettingsScreen(state, actions, padding)
}
