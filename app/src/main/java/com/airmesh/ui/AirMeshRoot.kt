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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.airmesh.agents.Offer
import com.airmesh.bluetooth.RadioEnvironment
import com.airmesh.data.UserSettings
import com.airmesh.language.Language
import com.airmesh.language.language
import com.airmesh.mesh.Login
import com.airmesh.mesh.MeshEvent
import com.airmesh.notification.AgentsLink
import com.airmesh.notification.ChatLink
import com.airmesh.ui.kit.Glide
import com.airmesh.ui.kit.Intro
import com.airmesh.ui.kit.Landing
import com.airmesh.ui.kit.LocalCalm
import com.airmesh.ui.kit.LocalSky
import com.airmesh.ui.kit.LocalTilt
import com.airmesh.ui.kit.LocalTouch
import com.airmesh.ui.kit.Touch
import com.airmesh.ui.kit.nightSky
import com.airmesh.ui.kit.rememberSky
import com.airmesh.ui.model.AppViewModel
import com.airmesh.ui.model.ConversationViewModel
import com.airmesh.ui.model.EntryViewModel
import com.airmesh.ui.model.TaskViewModel
import com.airmesh.ui.screens.Arrival
import com.airmesh.ui.screens.ConversationActions
import com.airmesh.ui.screens.ConversationScreen
import com.airmesh.ui.screens.EntryActions
import com.airmesh.ui.screens.EntryScreen
import com.airmesh.ui.screens.EntryState
import com.airmesh.ui.screens.LocalScreenScope
import com.airmesh.ui.screens.LocalSharedScope
import com.airmesh.ui.screens.LocalStageScope
import com.airmesh.ui.screens.MainScreen
import com.airmesh.ui.screens.Offers
import com.airmesh.ui.screens.Tab
import com.airmesh.ui.screens.TaskActions
import com.airmesh.ui.screens.TaskScreen
import com.airmesh.ui.theme.AirMeshTheme
import com.airmesh.ui.theme.Palette

/** What a notification that was tapped wants to see, each reported once it is open. */
class Links(
    val chat: ChatLink? = null, val onChatOpened: () -> Unit = {},
    val agents: AgentsLink? = null, val onAgentsOpened: () -> Unit = {},
)

@Composable
fun AirMeshRoot(links: Links, app: AppViewModel) {
    val settings by app.settings.collectAsStateWithLifecycle()
    val login by app.login.collectAsStateWithLifecycle()
    val wanted by app.language.collectAsStateWithLifecycle()
    // Lags behind until the curtain is closed.
    var spoken by remember { mutableStateOf(wanted) }
    Speaking(spoken) {
        AirMeshTheme {
            Box(Modifier.fillMaxSize().background(Palette.Night)) {
                val current = settings
                if (current != null && login != Login.Unknown) Senses(current) {
                    Stage(login as? Login.Session, app, links)
                    LanguageVeil(wanted, spoken) { spoken = wanted }
                }
            }
        }
    }
}

/** What the user has picked, or what the app speaks because of the phone. */
@Composable
fun chosenLanguage(app: AppViewModel): Language {
    val wanted by app.language.collectAsStateWithLifecycle()
    return wanted ?: LocalConfiguration.current.language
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
    ) {
        CompositionLocalProvider(LocalSky provides rememberSky(), content = content)
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun Stage(session: Login.Session?, app: AppViewModel, links: Links) {
    val landing = remember { Landing() }
    val isNew = rememberSaveable { session == null }
    // Whoever taps a notification wants to read the message right away.
    var arrival by rememberSaveable {
        mutableStateOf(if (links.chat == null && links.agents == null) Arrival.WAITING else Arrival.LANDED)
    }
    SharedTransitionLayout(Modifier.fillMaxSize().nightSky()) {
        CompositionLocalProvider(LocalSharedScope provides this) {
            AnimatedContent(
                session,
                transitionSpec = { if (targetState != null) Rise else Sink },
                contentKey = { it?.account?.code?.digits },
                label = "stage",
            ) { shown ->
                CompositionLocalProvider(LocalStageScope provides this) {
                    if (shown == null) Entry(app, landing, arrival)
                    else key(shown) { Inside(shown, app, landing, arrival, links) }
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

/** And back down to the ground. */
private val Sink: ContentTransform
    get() = (slideInVertically(tween(820, easing = Glide)) { it / 4 } + fadeIn(tween(420, 200))) togetherWith
        (slideOutVertically(tween(620, easing = Glide)) { -it / 3 } + fadeOut(tween(240)))

@Composable
private fun Entry(app: AppViewModel, landing: Landing, arrival: Arrival, model: EntryViewModel = hiltViewModel()) {
    val accounts by model.accounts.collectAsStateWithLifecycle()
    val forging by model.forging.collectAsStateWithLifecycle()
    val allowed by app.allowed.collectAsStateWithLifecycle()
    val repairs = rememberRepairs(app::refresh)
    val known = accounts ?: return
    EntryScreen(
        landing = landing,
        arrival = arrival,
        state = EntryState(
            accounts = known,
            language = chosenLanguage(app),
            password = model.password,
            repeated = model.repeated,
            forging = forging,
            needsPermissions = !allowed,
            needsLocation = RadioEnvironment.needsLocation,
            denied = repairs.denied,
        ),
        actions = EntryActions(
            onLanguage = app::speak,
            onPassword = { model.password = it },
            onRepeated = { model.repeated = it },
            onCreate = model::create,
            onLogIn = model::logIn,
            onAccept = model::accept,
            onReset = model::reset,
            onAllow = repairs.askEverything,
            onOpenSettings = repairs.openAppSettings,
        ),
    )
}

/** All that belongs to one account. */
@Composable
private fun Inside(session: Login.Session, app: AppViewModel, landing: Landing, arrival: Arrival, links: Links) {
    val touch = LocalTouch.current
    LaunchedEffect(touch) {
        session.messenger.events.collect { if (it is MeshEvent.Received && it.seen) touch.flutter() }
    }
    DisposableEffect(Unit) { onDispose { app.release(session) } }
    CompositionLocalProvider(LocalViewModelStoreOwner provides remember { app.ownerFor(session) }) {
        Screens(session, app, landing, arrival, links)
    }
}

private const val MAIN = "main"
private const val CHAT = "chat"
private const val TASK = "task"

/** The [name] is only there to show the right coin while the chat is still being read. */
private fun NavHostController.openChat(id: Long, name: String = "") = navigate("$CHAT/$id?name=${Uri.encode(name)}") {
    // One chat at a time, so that "back" always leads to the list.
    popUpTo(MAIN)
    launchSingleTop = true
}

/** One task at a time as well. */
private fun NavHostController.openTask(id: String) = navigate("$TASK/$id") {
    popUpTo(MAIN)
    launchSingleTop = true
}

@Composable
private fun Screens(session: Login.Session, app: AppViewModel, landing: Landing, arrival: Arrival, links: Links) {
    val navigation = rememberNavController()
    // The tab that "back" is to lead to after a notification.
    var tab by remember { mutableStateOf<Tab?>(null) }
    LaunchedEffect(links.chat) {
        val chat = links.chat ?: return@LaunchedEffect
        // Whoever uses the phone now has no business in the chats of somebody else.
        session.chatOf(chat)?.let { navigation.openChat(it) }
        links.onChatOpened()
    }
    LaunchedEffect(links.agents) {
        val agents = links.agents ?: return@LaunchedEffect
        if (session.owns(agents)) {
            tab = Tab.AGENTS
            if (agents.task != null) navigation.openTask(agents.task) else navigation.popBackStack(MAIN, inclusive = false)
        }
        links.onAgentsOpened()
    }
    NavHost(navigation, startDestination = MAIN, Modifier.fillMaxSize()) {
        composable(MAIN, exitTransition = { StepBack }, popEnterTransition = { ComeForward }) {
            CompositionLocalProvider(LocalScreenScope provides this) {
                MainScreen(
                    session, app, landing, arrival,
                    onOpenChat = { id, name -> navigation.openChat(id, name) },
                    onOpenTask = { navigation.openTask(it) },
                    wanted = tab, onShown = { tab = null },
                )
            }
        }
        composable(
            "$TASK/{${TaskViewModel.ARG_TASK}}",
            enterTransition = { SlideIn },
            popExitTransition = { SlideOut },
        ) {
            CompositionLocalProvider(LocalScreenScope provides this) {
                TaskPage(
                    session,
                    onBack = { navigation.popBackStack(MAIN, inclusive = false) },
                    onOpenChat = { id, name -> navigation.openChat(id, name) },
                )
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
                Conversation(session, onBack = { navigation.popBackStack(MAIN, inclusive = false) })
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
private fun TaskPage(session: Login.Session, onBack: () -> Unit, onOpenChat: (Long, String) -> Unit) {
    val model = hiltViewModel<TaskViewModel, TaskViewModel.Factory> { it.create(session) }
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleResumeEffect(model) {
        model.setVisible(true)
        onPauseOrDispose { model.setVisible(false) }
    }
    val current = state
    if (current == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val actions = remember(model, onBack, onOpenChat, context) {
        TaskActions(
            onBack, onHurry = model::hurry, onCancel = model::cancel, onDelete = model::delete,
            onOffer = { offer ->
                // A message in AirMesh is written where the user writes to that chat. Everything else the phone takes over.
                if (offer.kind == Offer.Kind.MESSAGE) model.write(offer) { chat -> onOpenChat(chat, offer.name) }
                else model.took(offer, Offers.start(context, offer))
            },
        )
    }
    TaskScreen(current, actions)
}

@Composable
private fun Conversation(session: Login.Session, onBack: () -> Unit) {
    val model = hiltViewModel<ConversationViewModel, ConversationViewModel.Factory> { it.create(session) }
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
            onCheck = model::check,
            onUnlock = model::unlock,
            onConfirmKey = model::confirmKey,
            onFix = { repairs.fix(it) },
        )
    }
    ConversationScreen(model.chatId, current, model.input, actions)
}
