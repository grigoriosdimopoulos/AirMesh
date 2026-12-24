package com.airmesh.ui

import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.airmesh.bluetooth.RadioEnvironment
import com.airmesh.data.UserSettings
import com.airmesh.ui.hermes.Glide
import com.airmesh.ui.hermes.Intro
import com.airmesh.ui.hermes.Landing
import com.airmesh.ui.hermes.LocalCalm
import com.airmesh.ui.hermes.LocalTilt
import com.airmesh.ui.hermes.LocalTouch
import com.airmesh.ui.hermes.Touch
import com.airmesh.ui.model.AppViewModel
import com.airmesh.ui.model.ConversationViewModel
import com.airmesh.ui.screens.Arrival
import com.airmesh.ui.screens.ConversationActions
import com.airmesh.ui.screens.ConversationScreen
import com.airmesh.ui.screens.LocalScreenScope
import com.airmesh.ui.screens.LocalSharedScope
import com.airmesh.ui.screens.LocalStageScope
import com.airmesh.ui.screens.MainScreen
import com.airmesh.ui.screens.WelcomeScreen
import com.airmesh.ui.theme.HermesTheme
import com.airmesh.ui.theme.Palette

/** [chatToOpen] is the chat of a notification that was tapped, reported once through [onChatOpened]. */
@Composable
fun AirMeshRoot(chatToOpen: Long?, onChatOpened: () -> Unit, app: AppViewModel = hiltViewModel()) {
    val settings by app.settings.collectAsStateWithLifecycle()
    HermesTheme {
        Box(Modifier.fillMaxSize().background(Palette.Night)) {
            settings?.let { Senses(it) { Stage(it, app, chatToOpen, onChatOpened) } }
        }
    }
}

@Composable
private fun Senses(settings: UserSettings, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val touch = remember(settings.vibration) { if (settings.vibration) PhoneTouch(context) else object : Touch {} }
    val now by rememberNow()
    // With animations switched off in Android, half of them would jump and the endless ones would go on.
    val still = remember(now) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val calm = settings.calm || still
    CompositionLocalProvider(
        LocalCalm provides calm,
        LocalTilt provides rememberTilt(!calm),
        LocalTouch provides touch,
        LocalNow provides now,
        content = content,
    )
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun Stage(settings: UserSettings, app: AppViewModel, chatToOpen: Long?, onChatOpened: () -> Unit) {
    val landing = remember { Landing() }
    val isNew = rememberSaveable { settings.name == null }
    // Whoever taps a notification wants to read the message right away.
    var arrival by rememberSaveable { mutableStateOf(if (chatToOpen == null) Arrival.WAITING else Arrival.LANDED) }
    val touch = LocalTouch.current
    LaunchedEffect(app, touch) { app.landings.collect { touch.flutter() } }

    SharedTransitionLayout(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalSharedScope provides this) {
            AnimatedContent(settings.name != null, transitionSpec = { Rise }, label = "stage") { introduced ->
                CompositionLocalProvider(LocalStageScope provides this) {
                    if (introduced) Screens(app, landing, arrival, chatToOpen, onChatOpened) else Welcome(app, landing, arrival)
                }
            }
        }
    }
    if (arrival != Arrival.LANDED) {
        Intro(
            firstTime = isNew,
            landing = landing,
            onLanding = { if (arrival == Arrival.WAITING) arrival = Arrival.LANDING },
            onEnd = { arrival = Arrival.LANDED },
        )
    }
}

/** The view follows the coin that took off: what was there sinks, what is above comes down. */
private val Rise: ContentTransform
    get() = (slideInVertically(tween(820, easing = Glide)) { -it / 4 } + fadeIn(tween(420, 200))) togetherWith
        (slideOutVertically(tween(620, easing = Glide)) { it / 3 } + fadeOut(tween(240)))

@Composable
private fun Welcome(app: AppViewModel, landing: Landing, arrival: Arrival) {
    val allowed by app.allowed.collectAsStateWithLifecycle()
    val repairs = rememberRepairs(app::refresh)
    WelcomeScreen(
        landing = landing,
        arrival = arrival,
        needsPermissions = !allowed,
        needsLocation = RadioEnvironment.needsLocation,
        denied = repairs.denied,
        onAllow = repairs.askPermissions,
        onOpenSettings = repairs.openAppSettings,
        onDone = app::introduce,
    )
}

private const val MAIN = "main"
private const val CHAT = "chat"

/** The [name] is only there to show the right coin while the chat is still being read. */
private fun NavHostController.openChat(id: Long, name: String = "") = navigate("$CHAT/$id?name=${Uri.encode(name)}") {
    // One chat at a time, so that "back" always leads to the list.
    popUpTo(MAIN)
    launchSingleTop = true
}

@Composable
private fun Screens(app: AppViewModel, landing: Landing, arrival: Arrival, chatToOpen: Long?, onChatOpened: () -> Unit) {
    val navigation = rememberNavController()
    LaunchedEffect(chatToOpen) {
        if (chatToOpen == null) return@LaunchedEffect
        navigation.openChat(chatToOpen)
        onChatOpened()
    }
    NavHost(navigation, startDestination = MAIN, Modifier.fillMaxSize()) {
        composable(MAIN, exitTransition = { StepBack }, popEnterTransition = { ComeForward }) {
            CompositionLocalProvider(LocalScreenScope provides this) {
                MainScreen(app, landing, arrival, onOpenChat = { id, name -> navigation.openChat(id, name) })
            }
        }
        composable(
            "$CHAT/{${ConversationViewModel.ARG_CHAT}}?name={${ConversationViewModel.ARG_NAME}}",
            arguments = listOf(
                navArgument(ConversationViewModel.ARG_CHAT) { type = NavType.LongType },
                navArgument(ConversationViewModel.ARG_NAME) { defaultValue = "" },
            ),
            enterTransition = { SlideIn },
            popExitTransition = { SlideOut },
        ) {
            CompositionLocalProvider(LocalScreenScope provides this) {
                Conversation(onBack = { navigation.popBackStack(MAIN, inclusive = false) })
            }
        }
    }
}

private const val MOVE_MS = 460

private val StepBack = scaleOut(tween(MOVE_MS, easing = Glide), 0.94f) + fadeOut(tween(MOVE_MS))
private val ComeForward = scaleIn(tween(MOVE_MS, easing = Glide), 0.94f) + fadeIn(tween(MOVE_MS))
private val SlideIn = slideInHorizontally(tween(MOVE_MS, easing = Glide)) { it } + fadeIn(tween(160))
private val SlideOut = slideOutHorizontally(tween(MOVE_MS, easing = Glide)) { it } + fadeOut(tween(MOVE_MS))

@Composable
private fun Conversation(onBack: () -> Unit, model: ConversationViewModel = hiltViewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    val repairs = rememberRepairs {}
    LifecycleResumeEffect(model) {
        model.setVisible(true)
        onPauseOrDispose { model.setVisible(false) }
    }
    val current = state
    if (current == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val actions = remember(model, onBack) {
        ConversationActions(
            onBack = onBack,
            onInput = model::onInput,
            onSend = model::send,
            onDeleteMessage = model::delete,
            onDeleteChat = model::deleteChat,
            onSamePerson = model::samePerson,
            onFix = { repairs.fix(it) },
        )
    }
    ConversationScreen(model.chatId, current, model.input, actions)
}
