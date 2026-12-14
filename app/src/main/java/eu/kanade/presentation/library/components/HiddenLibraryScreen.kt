package eu.kanade.presentation.library.components

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import eu.kanade.presentation.components.AppBar
import eu.kanade.tachiyomi.core.security.SecurityPreferences
import eu.kanade.tachiyomi.ui.library.HiddenLibraryBiometricAutoShow
import eu.kanade.tachiyomi.ui.library.HiddenLibraryBiometricOutcome
import eu.kanade.tachiyomi.ui.library.HiddenLibrarySession
import eu.kanade.tachiyomi.ui.library.LibraryItem
import eu.kanade.tachiyomi.ui.library.authenticateHiddenLibraryBiometric
import eu.kanade.tachiyomi.ui.library.awaitAtLeast
import eu.kanade.tachiyomi.ui.library.awaitBelow
import eu.kanade.tachiyomi.ui.library.awaitHiddenLibraryPromptGone
import eu.kanade.tachiyomi.ui.library.bindHiddenLibraryBiometricSession
import eu.kanade.tachiyomi.ui.library.dismissHiddenLibraryPromptBeforeLeaving
import eu.kanade.tachiyomi.ui.library.findDialogWindow
import eu.kanade.tachiyomi.ui.library.hiddenLibraryBiometricPromptSuppressed
import eu.kanade.tachiyomi.ui.library.isHiddenLibraryBiometricSupported
import eu.kanade.tachiyomi.ui.library.suppressHiddenLibraryBiometricPrompt
import eu.kanade.tachiyomi.ui.library.unbindHiddenLibraryBiometricSession
import eu.kanade.tachiyomi.util.view.setSecureScreen
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import mihon.app.di.appGraph
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredroundedfilled.ViewList
import mihon.icons.materialsymbols.rounded.Add
import mihon.icons.materialsymbols.roundedfilled.ViewCompact
import mihon.icons.materialsymbols.roundedfilled.Visibility
import mihon.icons.materialsymbols.roundedfilled.VisibilityOff
import mihon.icons.sy.materialsymbols.SYMaterialSymbols
import mihon.icons.sy.materialsymbols.rounded.Fingerprint
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

/**
 * SY-specific file
 */
private var secureScreenCount = 0

@Composable
fun HiddenLibrarySecureScreen() {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        secureScreenCount++
        window?.setSecureScreen(true)
        onDispose {
            secureScreenCount = (secureScreenCount - 1).coerceAtLeast(0)
            val mode = context.appGraph.securityPreferences.secureScreen.get()
            val incognito = context.appGraph.basePreferences.incognitoMode.get()
            val keepSecure = secureScreenCount > 0 ||
                mode == SecurityPreferences.SecureScreenMode.ALWAYS ||
                (mode == SecurityPreferences.SecureScreenMode.INCOGNITO && incognito)
            if (!keepSecure) {
                window?.setSecureScreen(false)
            }
        }
    }
}

@Composable
fun HiddenLibraryLockScreen(
    onUnlock: (String) -> Boolean,
    onLeave: () -> Unit,
) {
    HiddenLibrarySecureScreen()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val leave: () -> Unit = {
        // Before the coroutine runs, so the PIN page cannot start another prompt on the way out.
        suppressHiddenLibraryBiometricPrompt()
        scope.launch {
            (context as? FragmentActivity)?.dismissHiddenLibraryPromptBeforeLeaving()
            onLeave()
        }
    }
    BackHandler(onBack = leave)
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(1f),
    ) {
        PinChrome(leave) {
            PinEntry(
                prompt = stringResource(SYMR.strings.hidden_library_pin_enter),
                onUnlock = onUnlock,
                offerBiometric = true,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HiddenLibraryScreen(
    items: List<LibraryItem>,
    availableToHide: List<LibraryItem>,
    unlocked: Boolean,
    pinSet: Boolean,
    onUnlock: (String) -> Boolean,
    onSavePin: (String) -> Unit,
    onClose: () -> Unit,
    onOpenManga: (Long) -> Unit,
    onHide: (Set<Long>) -> Unit,
    onUnhide: (Set<Long>) -> Unit,
) {
    HiddenLibrarySecureScreen()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val close: () -> Unit = {
        suppressHiddenLibraryBiometricPrompt()
        scope.launch {
            (context as? FragmentActivity)?.dismissHiddenLibraryPromptBeforeLeaving()
            onClose()
        }
    }

    BackHandler(onBack = close)

    val page = when {
        !pinSet -> HiddenPage.Setup
        !unlocked -> HiddenPage.Entry
        else -> HiddenPage.Shelf
    }
    Surface(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                val direction = if (targetState.ordinal > initialState.ordinal) 1 else -1
                (
                    fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                        slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 4 * direction }
                    ).togetherWith(
                    fadeOut(tween(140, easing = FastOutSlowInEasing)) +
                        slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { -it / 4 * direction },
                )
            },
            label = "hidden-library-page",
        ) { destination ->
            when (destination) {
                HiddenPage.Setup -> PinChrome(close) { PinSetup(onSave = onSavePin) }
                HiddenPage.Entry -> PinChrome(close) {
                    PinEntry(
                        prompt = stringResource(SYMR.strings.hidden_library_pin_enter),
                        onUnlock = onUnlock,
                        offerBiometric = true,
                    )
                }
                HiddenPage.Shelf -> {
                    HiddenShelf(
                        items = items,
                        availableToHide = availableToHide,
                        onClose = close,
                        onOpenManga = onOpenManga,
                        onHide = onHide,
                        onUnhide = onUnhide,
                    )
                }
            }
        }
    }
}

private enum class HiddenPage {
    Setup,
    Entry,
    Shelf,
}

@Composable
private fun PinSetup(
    onSave: (String) -> Unit,
) {
    var first by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    val mismatch = stringResource(SYMR.strings.hidden_library_pin_mismatch)
    PinScreen {
        PinPad(
            prompt = stringResource(
                if (first == null) {
                    SYMR.strings.hidden_library_pin_set
                } else {
                    SYMR.strings.hidden_library_pin_confirm
                },
            ),
            error = error,
            resetKey = attempt,
            onInput = { error = null },
            onFilled = { pin ->
                val chosen = first
                if (chosen == null) {
                    first = pin
                    error = null
                    attempt++
                } else if (chosen == pin) {
                    onSave(pin)
                } else {
                    first = null
                    error = mismatch
                    attempt++
                }
            },
        )
    }
}

@Composable
private fun PinEntry(
    prompt: String,
    onUnlock: (String) -> Boolean,
    offerBiometric: Boolean = false,
) {
    var attempt by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    val wrong = stringResource(SYMR.strings.hidden_library_pin_wrong)
    val context = LocalContext.current
    val preferences = remember { context.appGraph.libraryPreferences }
    val biometricEnabled by preferences.hiddenLibraryBiometricUnlock.collectAsState()
    val biometricSupported = remember(context) { context.isHiddenLibraryBiometricSupported() }
    val useBiometric = offerBiometric && biometricEnabled && biometricSupported
    val scope = rememberCoroutineScope()
    val biometricTitle = stringResource(SYMR.strings.hidden_library)
    val biometricCancel = stringResource(MR.strings.action_cancel)
    val view = LocalView.current
    val promptLock = remember { Mutex() }
    val staying = remember { AtomicBoolean(true) }
    val autoShow = remember { HiddenLibraryBiometricAutoShow() }
    DisposableEffect(staying) {
        bindHiddenLibraryBiometricSession(staying)
        onDispose {
            staying.set(false)
            unbindHiddenLibraryBiometricSession(staying)
        }
    }
    LaunchedEffect(useBiometric) {
        if (!useBiometric) return@LaunchedEffect
        val activity = context as? FragmentActivity ?: return@LaunchedEffect
        val process = ProcessLifecycleOwner.get().lifecycle
        val dialogWindow = view.findDialogWindow()
        while (isActive && staying.get() && !hiddenLibraryBiometricPromptSuppressed()) {
            activity.lifecycle.awaitAtLeast(Lifecycle.State.RESUMED)
            if (!staying.get() || !isActive || hiddenLibraryBiometricPromptSuppressed()) return@LaunchedEffect
            val inForeground = process.currentState.isAtLeast(Lifecycle.State.STARTED)
            if (!autoShow.shouldShow(inForeground)) {
                process.awaitBelow(Lifecycle.State.STARTED)
                autoShow.onBackground()
                continue
            }
            val outcome = promptLock.withLock {
                if (!staying.get()) {
                    HiddenLibraryBiometricOutcome.Left
                } else {
                    activity.authenticateHiddenLibraryBiometric(
                        title = biometricTitle,
                        negativeButtonText = biometricCancel,
                        dialogWindow = dialogWindow,
                    )
                }
            }
            if (!staying.get() || !isActive) return@LaunchedEffect
            if (outcome == HiddenLibraryBiometricOutcome.Left) {
                if (!staying.get()) return@LaunchedEffect
                autoShow.onDismissedInForeground()
                continue
            }
            if (
                outcome == HiddenLibraryBiometricOutcome.Unlocked &&
                preferences.hiddenLibraryBiometricUnlock.get()
            ) {
                activity.awaitHiddenLibraryPromptGone()
                if (staying.get()) HiddenLibrarySession.unlockWithBiometric(true)
                return@LaunchedEffect
            }
            if (outcome == HiddenLibraryBiometricOutcome.Dismissed) {
                if (process.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    autoShow.onDismissedInForeground()
                } else {
                    autoShow.onBackground()
                }
            } else if (outcome == HiddenLibraryBiometricOutcome.Unavailable) {
                kotlinx.coroutines.yield()
            }
        }
    }
    PinScreen {
        PinPad(
            prompt = prompt,
            error = error,
            resetKey = attempt,
            onInput = { error = null },
            onBiometric = if (useBiometric) {
                {
                    val activity = context as? FragmentActivity
                    if (activity != null) {
                        scope.launch {
                            if (!promptLock.tryLock()) return@launch
                            try {
                                activity.lifecycle.awaitAtLeast(Lifecycle.State.RESUMED)
                                if (!staying.get()) return@launch
                                val outcome = activity.authenticateHiddenLibraryBiometric(
                                    title = biometricTitle,
                                    negativeButtonText = biometricCancel,
                                    dialogWindow = view.findDialogWindow(),
                                )
                                if (!staying.get() || outcome == HiddenLibraryBiometricOutcome.Left) {
                                    return@launch
                                }
                                if (
                                    outcome == HiddenLibraryBiometricOutcome.Unlocked &&
                                    preferences.hiddenLibraryBiometricUnlock.get()
                                ) {
                                    activity.awaitHiddenLibraryPromptGone()
                                    if (staying.get()) HiddenLibrarySession.unlockWithBiometric(true)
                                } else if (outcome == HiddenLibraryBiometricOutcome.Dismissed) {
                                    if (ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                                        autoShow.onDismissedInForeground()
                                    } else {
                                        autoShow.onBackground()
                                    }
                                }
                            } finally {
                                promptLock.unlock()
                            }
                        }
                    }
                }
            } else {
                null
            },
            onFilled = { pin ->
                if (!onUnlock(pin)) {
                    error = wrong
                    attempt++
                }
            },
        )
    }
}

@Composable
private fun PinChrome(
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        AppBar(title = null, navigateUp = onClose)
        Box(modifier = Modifier.weight(1f), content = { content() })
    }
}

@Composable
private fun PinScreen(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom,
        content = { content() },
    )
}

@Composable
private fun PinPad(
    prompt: String,
    error: String?,
    resetKey: Int,
    onInput: () -> Unit,
    onFilled: (String) -> Unit,
    onBiometric: (() -> Unit)? = null,
) {
    var digits by remember { mutableStateOf("") }
    LaunchedEffect(resetKey) {
        digits = ""
    }
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = PinSectionGap + KeypadTopGap + KeypadHeight),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(PinSectionGap),
        ) {
            Text(
                text = prompt,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp),
            )
            PinDots(filledCount = digits.length, error = error, resetKey = resetKey)
            Box(
                modifier = Modifier.height(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (error != null) {
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = KeypadLift),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("123", "456", "789").forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { digit ->
                        DigitKey(digit.toString()) {
                            if (digits.length >= 6) {
                                return@DigitKey
                            }
                            onInput()
                            val next = digits + digit
                            digits = next
                            if (next.length == 6) {
                                onFilled(next)
                            }
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onBiometric != null) {
                    BiometricKey(onClick = onBiometric)
                } else {
                    Box(modifier = Modifier.size(72.dp))
                }
                DigitKey("0") {
                    if (digits.length >= 6) {
                        return@DigitKey
                    }
                    onInput()
                    val next = digits + "0"
                    digits = next
                    if (next.length == 6) {
                        onFilled(next)
                    }
                }
                DigitKey(
                    label = "⌫",
                    filled = onBiometric == null,
                ) {
                    digits = digits.dropLast(1)
                }
            }
        }
    }
}

private val KeypadHeight = 312.dp
private val KeypadTopGap = 36.dp
private val PinSectionGap = 20.dp

// Closes the gap under the dots. The dots keep the inset the keypad used to occupy.
private val KeypadLift = KeypadTopGap + PinSectionGap - 8.dp

@Composable
private fun PinDots(
    filledCount: Int,
    error: String?,
    resetKey: Int,
) {
    val shake = remember { Animatable(0f) }
    LaunchedEffect(resetKey) {
        if (resetKey == 0 || error == null) {
            shake.snapTo(0f)
            return@LaunchedEffect
        }
        shake.snapTo(0f)
        listOf(-12f, 12f, -8f, 8f, -4f, 0f).forEach { target ->
            shake.animateTo(target, tween(durationMillis = 40))
        }
        shake.snapTo(0f)
    }
    Row(
        modifier = Modifier.graphicsLayer { translationX = shake.value },
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(6) { index ->
            val filled = index < filledCount
            val scale by animateFloatAsState(
                targetValue = if (filled) 1f else 0.7f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
                label = "pin-dot-scale",
            )
            val color by animateColorAsState(
                targetValue = when {
                    error != null -> MaterialTheme.colorScheme.error
                    filled -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.outlineVariant
                },
                animationSpec = tween(140),
                label = "pin-dot-color",
            )
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .background(color, CircleShape),
            )
        }
    }
}

@Composable
private fun BiometricKey(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = SYMaterialSymbols.Rounded.Fingerprint,
            contentDescription = stringResource(SYMR.strings.hidden_library_unlock_biometrics),
            modifier = Modifier.size(28.dp),
        )
    }
}

@Composable
private fun DigitKey(
    label: String,
    filled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .then(
                if (filled) {
                    Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = label, style = MaterialTheme.typography.titleLarge)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HiddenShelf(
    items: List<LibraryItem>,
    availableToHide: List<LibraryItem>,
    onClose: () -> Unit,
    onOpenManga: (Long) -> Unit,
    onHide: (Set<Long>) -> Unit,
    onUnhide: (Set<Long>) -> Unit,
) {
    val preferences = LocalContext.current.appGraph.libraryPreferences
    val displayMode by preferences.hiddenLibraryDisplayMode.collectAsState()
    val columns by preferences.hiddenLibraryColumns.collectAsState()
    var selection by remember { mutableStateOf(emptySet<Long>()) }
    var showAdd by remember { mutableStateOf(false) }
    var showDisplay by remember { mutableStateOf(false) }
    BackHandler(enabled = selection.isNotEmpty()) {
        selection = emptySet()
    }
    Column(modifier = Modifier.fillMaxSize()) {
        AppBar(
            title = stringResource(SYMR.strings.hidden_library),
            navigateUp = onClose,
            actionModeCounter = selection.size,
            onCancelActionMode = { selection = emptySet() },
            actions = {
                IconButton(onClick = { showAdd = true }) {
                    Icon(
                        imageVector = MaterialSymbols.Rounded.Add,
                        contentDescription = stringResource(SYMR.strings.hidden_library_add),
                    )
                }
                IconButton(onClick = { showDisplay = true }) {
                    Icon(
                        imageVector = if (displayMode == LibraryDisplayMode.List) {
                            MaterialSymbols.AutoMirroredRoundedFilled.ViewList
                        } else {
                            MaterialSymbols.RoundedFilled.ViewCompact
                        },
                        contentDescription = stringResource(MR.strings.action_display_mode),
                    )
                }
            },
            actionModeActions = {
                IconButton(
                    onClick = {
                        onUnhide(selection)
                        selection = emptySet()
                    },
                ) {
                    Icon(
                        imageVector = MaterialSymbols.RoundedFilled.Visibility,
                        contentDescription = stringResource(SYMR.strings.action_unhide),
                    )
                }
            },
        )
        if (items.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = MaterialSymbols.RoundedFilled.VisibilityOff,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(SYMR.strings.hidden_library_empty),
                    modifier = Modifier.padding(top = 12.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        } else if (displayMode == LibraryDisplayMode.List) {
            LibraryList(
                items = items,
                contentPadding = PaddingValues(vertical = 8.dp),
                selection = selection,
                onClick = { manga ->
                    if (selection.isEmpty()) {
                        onOpenManga(manga.id)
                    } else {
                        selection = selection.toggle(manga.id)
                    }
                },
                onLongClick = { manga -> selection = selection.toggle(manga.id) },
                onClickContinueReading = null,
                searchQuery = null,
                onGlobalSearchClicked = {},
            )
        } else {
            LibraryCompactGrid(
                items = items,
                showTitle = true,
                columns = columns,
                contentPadding = PaddingValues(vertical = 8.dp),
                selection = selection,
                onClick = { manga ->
                    if (selection.isEmpty()) {
                        onOpenManga(manga.id)
                    } else {
                        selection = selection.toggle(manga.id)
                    }
                },
                onLongClick = { manga -> selection = selection.toggle(manga.id) },
                onClickContinueReading = null,
                searchQuery = null,
                onGlobalSearchClicked = {},
            )
        }
    }
    if (showDisplay) {
        HiddenDisplayDialog(
            preferences = preferences,
            onDismiss = { showDisplay = false },
        )
    }
    if (showAdd) {
        AddHiddenDialog(
            available = availableToHide,
            onDismiss = { showAdd = false },
            onConfirm = { ids ->
                onHide(ids)
                showAdd = false
            },
        )
    }
}

private enum class PinChangeStep {
    Current,
    New,
}

@Composable
fun HiddenLibraryConfirmPinDialog(
    onDismiss: () -> Unit,
    matchesCurrent: (String) -> Boolean,
    onConfirmed: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
            PinChrome(onDismiss) {
                PinEntry(
                    prompt = stringResource(SYMR.strings.hidden_library_pin_current),
                    onUnlock = { pin ->
                        val matches = matchesCurrent(pin)
                        if (matches) {
                            onConfirmed()
                        }
                        matches
                    },
                    offerBiometric = false,
                )
            }
        }
    }
}

@Composable
fun HiddenLibraryChangePinDialog(
    onDismiss: () -> Unit,
    matchesCurrent: (String) -> Boolean,
    onSave: (String) -> Unit,
) {
    var step by rememberSaveable { mutableStateOf(PinChangeStep.Current) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
            when (step) {
                PinChangeStep.Current -> PinChrome(onDismiss) {
                    PinEntry(
                        prompt = stringResource(SYMR.strings.hidden_library_pin_current),
                        onUnlock = { pin ->
                            val matches = matchesCurrent(pin)
                            if (matches) {
                                step = PinChangeStep.New
                            }
                            matches
                        },
                        offerBiometric = false,
                    )
                }
                PinChangeStep.New -> PinChrome(onDismiss) {
                    PinSetup(
                        onSave = { pin ->
                            onSave(pin)
                            onDismiss()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun HiddenDisplayDialog(
    preferences: LibraryPreferences,
    onDismiss: () -> Unit,
) {
    val displayMode by preferences.hiddenLibraryDisplayMode.collectAsState()
    val columns by preferences.hiddenLibraryColumns.collectAsState()
    val grid = displayMode != LibraryDisplayMode.List
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(MR.strings.action_display_mode)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !grid,
                        onClick = { preferences.hiddenLibraryDisplayMode.set(LibraryDisplayMode.List) },
                        label = { Text(text = stringResource(MR.strings.action_display_list)) },
                    )
                    FilterChip(
                        selected = grid,
                        onClick = { preferences.hiddenLibraryDisplayMode.set(LibraryDisplayMode.CompactGrid) },
                        label = { Text(text = stringResource(MR.strings.action_display_grid)) },
                    )
                }
                if (grid) {
                    Text(
                        text = stringResource(MR.strings.pref_library_columns) + ": " + if (columns > 0) {
                            columns.toString()
                        } else {
                            stringResource(MR.strings.label_auto)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Slider(
                        value = columns.toFloat(),
                        onValueChange = { preferences.hiddenLibraryColumns.set(it.roundToInt()) },
                        valueRange = 0f..10f,
                        steps = 9,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(MR.strings.action_ok))
            }
        },
    )
}

@Composable
private fun AddHiddenDialog(
    available: List<LibraryItem>,
    onDismiss: () -> Unit,
    onConfirm: (Set<Long>) -> Unit,
) {
    var selected by remember { mutableStateOf(emptySet<Long>()) }
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(available, query) {
        val needle = query.trim()
        if (needle.isEmpty()) {
            available
        } else {
            available.filter { it.libraryManga.manga.title.contains(needle, ignoreCase = true) }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(SYMR.strings.hidden_library_add)) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text(text = stringResource(MR.strings.action_search_hint)) },
                )
                LazyColumn(
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .height(320.dp),
                ) {
                    items(shown, key = { it.id }) { item ->
                        MangaListItem(
                            coverData = item.libraryManga.manga.asMangaCover(),
                            title = item.libraryManga.manga.title,
                            isSelected = item.id in selected,
                            onClick = { selected = selected.toggle(item.id) },
                            onLongClick = { selected = selected.toggle(item.id) },
                            badge = {},
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(selected) },
                enabled = selected.isNotEmpty(),
            ) {
                Text(text = stringResource(SYMR.strings.action_hide))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
    )
}

private fun Set<Long>.toggle(id: Long): Set<Long> {
    return if (id in this) this - id else this + id
}
