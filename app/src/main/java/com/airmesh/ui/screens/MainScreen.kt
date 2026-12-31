package com.airmesh.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.airmesh.mesh.Login
import com.airmesh.ui.chosenLanguage
import com.airmesh.ui.kit.Landing
import com.airmesh.ui.kit.SkyFollows
import com.airmesh.ui.model.AgentsViewModel
import com.airmesh.ui.model.AppViewModel
import com.airmesh.ui.model.KeyTarget
import com.airmesh.ui.model.MainViewModel
import com.airmesh.ui.model.Neighbour
import com.airmesh.ui.model.OwnCard
import com.airmesh.ui.model.SettingsViewModel
import com.airmesh.ui.model.StatsViewModel
import com.airmesh.ui.rememberRepairs
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.abs

/** As long as the pages move they swallow every tap, so this must not take long to come to a rest. */
private val Turn = tween<Float>(420, easing = CubicBezierEasing(0.25f, 0.85f, 0.3f, 1f))

/**
 * The tabs, one swipe apart. [wanted] is one that something outside asks for, such as a notification
 * of the agents; [onShown] says that it is there.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainScreen(
    session: Login.Session, app: AppViewModel, landing: Landing, arrival: Arrival,
    onOpenChat: (id: Long, name: String) -> Unit, onOpenTask: (id: String) -> Unit,
    wanted: Tab? = null, onShown: () -> Unit = {},
) {
    val model = hiltViewModel<MainViewModel, MainViewModel.Factory> { it.create(session) }
    val chats by model.chats.collectAsStateWithLifecycle()
    val agentNews by model.agentNews.collectAsStateWithLifecycle()
    val card = remember(session) { OwnCard(session.account.name, session.account.code.toString()) }
    val beats = remember(session) { session.messenger.events.map { } }
    val pages = rememberPagerState { Tab.entries.size }
    val scope = rememberCoroutineScope()
    val repairs = rememberRepairs(app::refresh)
    var showsKey by rememberSaveable { mutableStateOf(false) }
    fun show(tab: Tab) {
        scope.launch { pages.animateScrollToPage(tab.ordinal, animationSpec = Turn) }
    }
    fun open(neighbour: Neighbour) = model.open(neighbour) { onOpenChat(it, neighbour.name) }

    LaunchedEffect(wanted) {
        if (wanted == null) return@LaunchedEffect
        pages.scrollToPage(wanted.ordinal)
        onShown()
    }
    BackHandler(pages.currentPage != Tab.CHATS.ordinal) { show(Tab.CHATS) }
    val listOnScreen = pages.settledPage == Tab.CHATS.ordinal
    LifecycleResumeEffect(listOnScreen) {
        model.setListOnScreen(listOnScreen)
        onPauseOrDispose { model.setListOnScreen(false) }
    }
    SkyFollows { pages.currentPage + pages.currentPageOffsetFraction }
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
                        // The pages are the sides of a slowly turning column.
                        val away = (page - pages.currentPage - pages.currentPageOffsetFraction).coerceIn(-1f, 1f)
                        transformOrigin = TransformOrigin(if (away > 0) 0f else 1f, 0.5f)
                        rotationY = away * 26f
                        cameraDistance = 18f
                        alpha = 1 - 0.55f * abs(away)
                    },
                ) {
                    when (Tab.entries[page]) {
                        Tab.CHATS -> ChatsScreen(
                            chats, card, landing, arrival, beats, padding,
                            ChatsActions(
                                onOpen = { onOpenChat(it.id, it.name) },
                                onPerson = ::open,
                                onDelete = model::delete,
                                onWrite = { model.asking = KeyTarget.Anybody },
                                onOwnKey = { showsKey = true },
                                onRadar = { show(Tab.RADAR) },
                                onFix = repairs.fix,
                            ),
                        )
                        Tab.RADAR -> {
                            val state by model.radar.collectAsStateWithLifecycle()
                            RadarScreen(
                                state, model.pulses, beats, padding,
                                RadarActions(
                                    onOpen = ::open,
                                    onWrite = { model.asking = KeyTarget.Anybody },
                                    onOwnKey = { showsKey = true },
                                    onFix = repairs.fix,
                                ),
                            )
                        }
                        Tab.AGENTS -> AgentsPage(session, padding, pages.settledPage == page, onOpenTask)
                        Tab.STATS -> {
                            val stats = hiltViewModel<StatsViewModel, StatsViewModel.Factory> { it.create(session) }
                            val state by stats.state.collectAsStateWithLifecycle()
                            StatsScreen(state, padding)
                        }
                        Tab.SETTINGS -> SettingsPage(session, app, padding)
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
                unread = remember(chats.lines) { chats.lines.sumOf { it.unread } },
                news = agentNews,
                onTab = ::show,
            )
        }
    }
    model.asking?.let { target ->
        KeySheet(
            target, model::check,
            onOpen = { key, name -> model.enter(key, name) { onOpenChat(it, name) } },
            onDismiss = { model.asking = null },
        )
    }
    if (showsKey) MyKeySheet(card) { showsKey = false }
}

/** [onScreen] while it is the page that the pager has come to rest on. */
@Composable
private fun AgentsPage(session: Login.Session, padding: PaddingValues, onScreen: Boolean, onOpenTask: (String) -> Unit) {
    val model = hiltViewModel<AgentsViewModel, AgentsViewModel.Factory> { it.create(session) }
    val state by model.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(PickModel) { file -> if (file != null) model.import(file) }
    LifecycleResumeEffect(onScreen) {
        model.setOnScreen(onScreen)
        onPauseOrDispose { model.setOnScreen(false) }
    }
    val actions = remember(model, onOpenTask) {
        AgentsActions(
            onAddModel = { picker.launch(arrayOf("*/*")) },
            onCancelImport = model::cancelImport,
            onForgetImportError = model::forgetImportError,
            onChoose = model::choose,
            onDeleteModel = model::delete,
            onGift = model::onGift,
            onOpen = model::setOpen,
            onSharing = model::setSharing,
            onOnline = model::setOnline,
            onTools = model::setTools,
            onLooked = model::lookAgain,
            onInvite = model::invite,
            onDismiss = model::dismiss,
            onAnswer = model::answer,
            onLeave = model::leave,
            onStart = { wish -> model.start(wish, onOpenTask) },
            onTask = onOpenTask,
        )
    }
    AgentsScreen(state, model.gift, actions, padding)
}

/**
 * Lets the user pick the file of a model. A model has no kind of file that Android knows, so they get to
 * see everything, and the looking starts where a browser puts what it has downloaded.
 */
private object PickModel : ActivityResultContracts.OpenDocument() {
    private val downloads = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download")

    override fun createIntent(context: Context, input: Array<String>): Intent =
        super.createIntent(context, input).putExtra(DocumentsContract.EXTRA_INITIAL_URI, downloads)
}

@Composable
private fun SettingsPage(session: Login.Session, app: AppViewModel, padding: PaddingValues) {
    val model = hiltViewModel<SettingsViewModel, SettingsViewModel.Factory> { it.create(session) }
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
        onLanguage = app::speak,
        onVibration = model::setVibration,
        onCalm = model::setCalm,
        onPreviews = model::setPreviews,
        onLogOut = app::logOut,
        onFix = repairs.fix,
        onNotifications = repairs.askNotifications,
        onBattery = repairs.askBattery,
    )
    SettingsScreen(state, chosenLanguage(app), actions, padding)
}
