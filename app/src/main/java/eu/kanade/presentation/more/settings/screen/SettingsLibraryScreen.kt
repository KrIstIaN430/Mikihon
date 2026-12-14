package eu.kanade.presentation.more.settings.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.util.fastMap
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import eu.kanade.presentation.category.visualName
import eu.kanade.presentation.library.components.HiddenLibraryChangePinDialog
import eu.kanade.presentation.library.components.HiddenLibraryConfirmPinDialog
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.widget.TriStateListDialog
import eu.kanade.tachiyomi.data.library.LibraryUpdateWorker
import eu.kanade.tachiyomi.ui.library.HiddenLibraryBiometricOutcome
import eu.kanade.tachiyomi.ui.library.authenticateHiddenLibraryBiometric
import eu.kanade.tachiyomi.ui.library.hiddenLibraryDisableNeedsPin
import eu.kanade.tachiyomi.ui.library.hiddenLibraryPinMatches
import eu.kanade.tachiyomi.ui.library.isHiddenLibraryBiometricSupported
import eu.kanade.tachiyomi.ui.library.saveHiddenLibraryPin
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import mihon.app.di.appGraph
import mihon.core.navigation.CategoryRoute
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.SortTagRoute
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.model.GroupLibraryMode
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.library.service.LibraryPreferences.Companion.DEVICE_CHARGING
import tachiyomi.domain.library.service.LibraryPreferences.Companion.DEVICE_NETWORK_NOT_METERED
import tachiyomi.domain.library.service.LibraryPreferences.Companion.DEVICE_ONLY_ON_WIFI
import tachiyomi.domain.library.service.LibraryPreferences.Companion.MANGA_HAS_UNREAD
import tachiyomi.domain.library.service.LibraryPreferences.Companion.MANGA_NON_COMPLETED
import tachiyomi.domain.library.service.LibraryPreferences.Companion.MANGA_NON_READ
import tachiyomi.domain.library.service.LibraryPreferences.Companion.MANGA_OUTSIDE_RELEASE_PERIOD
import tachiyomi.domain.library.service.LibraryPreferences.Companion.MARK_DUPLICATE_CHAPTER_READ_EXISTING
import tachiyomi.domain.library.service.LibraryPreferences.Companion.MARK_DUPLICATE_CHAPTER_READ_NEW
import tachiyomi.i18n.MR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

@Serializable
data object SettingsLibraryScreen : SearchableSettings {

    @Composable
    @ReadOnlyComposable
    override fun getTitleRes() = MR.strings.pref_category_library

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val getCategories = remember { context.appGraph.getCategories }
        val libraryPreferences = remember { context.appGraph.libraryPreferences }
        val allCategories by getCategories.subscribe().collectAsState(initial = emptyList())

        return listOf(
            getCategoriesGroup(allCategories, libraryPreferences),
            getGlobalUpdateGroup(allCategories, libraryPreferences),
            getBehaviorGroup(libraryPreferences),
            // SY -->
            getSortingCategory(libraryPreferences),
            getHiddenLibraryGroup(libraryPreferences),
            // SY <--
        )
    }

    @Composable
    private fun getCategoriesGroup(
        allCategories: List<Category>,
        libraryPreferences: LibraryPreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current
        val navigator = LocalNavigator.current
        val scope = rememberCoroutineScope()
        // SY -->
        val userCategoriesCount = allCategories.size
        val setDefaultCategory = remember { context.appGraph.setDefaultCategory }
        // SY <--

        // For default category
        val ids = listOf(libraryPreferences.defaultCategory.defaultValue()) +
            allCategories.fastMap { it.id.toInt() }
        val labels = listOf(stringResource(MR.strings.default_category_summary)) +
            allCategories.fastMap { it.visualName }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.categories),
            preferenceItems = listOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.action_edit_categories),
                    subtitle = pluralStringResource(
                        MR.plurals.num_categories,
                        count = userCategoriesCount,
                        userCategoriesCount,
                    ),
                    onClick = { navigator.push(CategoryRoute) },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = libraryPreferences.defaultCategory,
                    entries = ids.zip(labels).toMap(),
                    title = stringResource(MR.strings.default_category),
                    // SY -->
                    onValueChanged = { value ->
                        scope.launch {
                            val categoryId = if (value < 0) {
                                Category.UNCATEGORIZED_ID
                            } else {
                                value.toLong()
                            }
                            setDefaultCategory.pin(categoryId)
                        }
                        true
                    },
                    // SY <--
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.categorizedDisplaySettings,
                    title = stringResource(MR.strings.categorized_display_settings),
                    onValueChanged = {
                        if (!it) {
                            scope.launch {
                                context.appGraph.resetCategoryFlags.await()
                            }
                        }
                        true
                    },
                ),
            ),
        )
    }

    @Composable
    private fun getGlobalUpdateGroup(
        allCategories: List<Category>,
        libraryPreferences: LibraryPreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current

        val autoUpdateIntervalPref = libraryPreferences.autoUpdateInterval
        val autoUpdateCategoriesPref = libraryPreferences.updateCategories
        val autoUpdateCategoriesExcludePref = libraryPreferences.updateCategoriesExclude

        val autoUpdateInterval by autoUpdateIntervalPref.collectAsState()

        val included by autoUpdateCategoriesPref.collectAsState()
        val excluded by autoUpdateCategoriesExcludePref.collectAsState()
        var showCategoriesDialog by rememberSaveable { mutableStateOf(false) }
        if (showCategoriesDialog) {
            TriStateListDialog(
                title = stringResource(MR.strings.categories),
                message = stringResource(MR.strings.pref_library_update_categories_details),
                items = allCategories,
                initialChecked = included.mapNotNull { id -> allCategories.find { it.id.toString() == id } },
                initialInversed = excluded.mapNotNull { id -> allCategories.find { it.id.toString() == id } },
                itemLabel = { it.visualName },
                onDismissRequest = { showCategoriesDialog = false },
                onValueChanged = { newIncluded, newExcluded ->
                    autoUpdateCategoriesPref.set(newIncluded.map { it.id.toString() }.toSet())
                    autoUpdateCategoriesExcludePref.set(newExcluded.map { it.id.toString() }.toSet())
                    showCategoriesDialog = false
                },
            )
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_library_update),
            preferenceItems = listOf(
                Preference.PreferenceItem.ListPreference(
                    preference = autoUpdateIntervalPref,
                    entries = mapOf(
                        0 to stringResource(MR.strings.update_never),
                        // SY -->
                        3 to stringResource(SYMR.strings.update_3hour),
                        6 to stringResource(MR.strings.update_6hour),
                        // SY <--
                        12 to stringResource(MR.strings.update_12hour),
                        24 to stringResource(MR.strings.update_24hour),
                        48 to stringResource(MR.strings.update_48hour),
                        72 to stringResource(MR.strings.update_72hour),
                        168 to stringResource(MR.strings.update_weekly),
                    ),
                    title = stringResource(MR.strings.pref_library_update_interval),
                    onValueChanged = {
                        LibraryUpdateWorker.setupTask(context, it)
                        true
                    },
                ),
                Preference.PreferenceItem.MultiSelectListPreference(
                    preference = libraryPreferences.autoUpdateDeviceRestrictions,
                    entries = mapOf(
                        DEVICE_ONLY_ON_WIFI to stringResource(MR.strings.connected_to_wifi),
                        DEVICE_NETWORK_NOT_METERED to stringResource(MR.strings.network_not_metered),
                        DEVICE_CHARGING to stringResource(MR.strings.charging),
                    ),
                    title = stringResource(MR.strings.pref_library_update_restriction),
                    subtitle = stringResource(MR.strings.restrictions),
                    visible = autoUpdateInterval > 0,
                    onValueChanged = {
                        // Post to event looper to allow the preference to be updated.
                        ContextCompat.getMainExecutor(context).execute {
                            LibraryUpdateWorker.setupTask(context)
                        }
                        true
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.categories),
                    subtitle = getCategoriesLabel(
                        allCategories = allCategories,
                        included = included,
                        excluded = excluded,
                    ),
                    onClick = { showCategoriesDialog = true },
                ),
                // SY -->
                Preference.PreferenceItem.ListPreference(
                    preference = libraryPreferences.groupLibraryUpdateType,
                    title = stringResource(SYMR.strings.library_group_updates),
                    entries = mapOf(
                        GroupLibraryMode.GLOBAL to stringResource(SYMR.strings.library_group_updates_global),
                        GroupLibraryMode.ALL_BUT_UNGROUPED to
                            stringResource(SYMR.strings.library_group_updates_all_but_ungrouped),
                        GroupLibraryMode.ALL to stringResource(SYMR.strings.library_group_updates_all),
                    ),
                ),
                // SY <--
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.autoUpdateMetadata,
                    title = stringResource(MR.strings.pref_library_update_refresh_metadata),
                    subtitle = stringResource(MR.strings.pref_library_update_refresh_metadata_summary),
                ),
                Preference.PreferenceItem.MultiSelectListPreference(
                    preference = libraryPreferences.autoUpdateMangaRestrictions,
                    entries = mapOf(
                        MANGA_HAS_UNREAD to stringResource(MR.strings.pref_update_only_completely_read),
                        MANGA_NON_READ to stringResource(MR.strings.pref_update_only_started),
                        MANGA_NON_COMPLETED to stringResource(MR.strings.pref_update_only_non_completed),
                        MANGA_OUTSIDE_RELEASE_PERIOD to stringResource(MR.strings.pref_update_only_in_release_period),
                    ),
                    title = stringResource(MR.strings.pref_library_update_smart_update),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.newShowUpdatesCount,
                    title = stringResource(MR.strings.pref_library_update_show_tab_badge),
                ),
            ),
        )
    }

    @Composable
    private fun getBehaviorGroup(
        libraryPreferences: LibraryPreferences,
    ): Preference.PreferenceGroup {
        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_behavior),
            preferenceItems = listOf(
                Preference.PreferenceItem.ListPreference(
                    preference = libraryPreferences.swipeToStartAction,
                    entries = mapOf(
                        LibraryPreferences.ChapterSwipeAction.Disabled to
                            stringResource(MR.strings.disabled),
                        LibraryPreferences.ChapterSwipeAction.ToggleBookmark to
                            stringResource(MR.strings.action_bookmark),
                        LibraryPreferences.ChapterSwipeAction.ToggleRead to
                            stringResource(MR.strings.action_mark_as_read),
                        LibraryPreferences.ChapterSwipeAction.Download to
                            stringResource(MR.strings.action_download),
                    ),
                    title = stringResource(MR.strings.pref_chapter_swipe_start),
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = libraryPreferences.swipeToEndAction,
                    entries = mapOf(
                        LibraryPreferences.ChapterSwipeAction.Disabled to
                            stringResource(MR.strings.disabled),
                        LibraryPreferences.ChapterSwipeAction.ToggleBookmark to
                            stringResource(MR.strings.action_bookmark),
                        LibraryPreferences.ChapterSwipeAction.ToggleRead to
                            stringResource(MR.strings.action_mark_as_read),
                        LibraryPreferences.ChapterSwipeAction.Download to
                            stringResource(MR.strings.action_download),
                    ),
                    title = stringResource(MR.strings.pref_chapter_swipe_end),
                ),
                Preference.PreferenceItem.MultiSelectListPreference(
                    preference = libraryPreferences.markDuplicateReadChapterAsRead,
                    entries = mapOf(
                        MARK_DUPLICATE_CHAPTER_READ_EXISTING to
                            stringResource(MR.strings.pref_mark_duplicate_read_chapter_read_existing),
                        MARK_DUPLICATE_CHAPTER_READ_NEW to
                            stringResource(MR.strings.pref_mark_duplicate_read_chapter_read_new),
                    ),
                    title = stringResource(MR.strings.pref_mark_duplicate_read_chapter_read),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.hideMissingChapters,
                    title = stringResource(MR.strings.pref_hide_missing_chapter_indicators),
                ),
            ),
        )
    }

    // SY -->
    @Composable
    fun getSortingCategory(libraryPreferences: LibraryPreferences): Preference.PreferenceGroup {
        val navigator = LocalNavigator.current
        val tagCount by libraryPreferences.sortTagsForLibrary.collectAsState()
        return Preference.PreferenceGroup(
            stringResource(SYMR.strings.pref_sorting_settings),
            preferenceItems = listOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(SYMR.strings.pref_tag_sorting),
                    subtitle = pluralStringResource(SYMR.plurals.pref_tag_sorting_desc, tagCount.size, tagCount.size),
                    onClick = {
                        navigator.push(SortTagRoute)
                    },
                ),
            ),
        )
    }

    @Composable
    private fun getHiddenLibraryGroup(libraryPreferences: LibraryPreferences): Preference.PreferenceGroup {
        val context = LocalContext.current
        val enabled by libraryPreferences.hiddenLibraryEnabled.collectAsState()
        val updateHidden by libraryPreferences.hiddenLibraryIncludeInUpdate.collectAsState()
        val pinHash by libraryPreferences.hiddenLibraryPinHash.collectAsState()
        val biometricUnlock by libraryPreferences.hiddenLibraryBiometricUnlock.collectAsState()
        val biometricSupported = remember { context.isHiddenLibraryBiometricSupported() }
        var changingPin by rememberSaveable { mutableStateOf(false) }
        var confirmDisable by remember { mutableStateOf<CompletableDeferred<Boolean>?>(null) }
        val pendingDisable = confirmDisable
        if (changingPin) {
            HiddenLibraryChangePinDialog(
                onDismiss = { changingPin = false },
                matchesCurrent = libraryPreferences::hiddenLibraryPinMatches,
                onSave = libraryPreferences::saveHiddenLibraryPin,
            )
        }
        if (pendingDisable != null) {
            HiddenLibraryConfirmPinDialog(
                onDismiss = {
                    if (!pendingDisable.isCompleted) pendingDisable.complete(false)
                    if (confirmDisable === pendingDisable) confirmDisable = null
                },
                matchesCurrent = libraryPreferences::hiddenLibraryPinMatches,
                onConfirmed = {
                    if (!pendingDisable.isCompleted) pendingDisable.complete(true)
                    if (confirmDisable === pendingDisable) confirmDisable = null
                },
            )
        }
        DisposableEffect(pendingDisable) {
            onDispose {
                if (pendingDisable != null && !pendingDisable.isCompleted) {
                    pendingDisable.complete(false)
                }
            }
        }
        return Preference.PreferenceGroup(
            title = stringResource(SYMR.strings.hidden_library),
            preferenceItems = listOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.hiddenLibraryEnabled,
                    title = stringResource(SYMR.strings.hidden_library),
                    onValueChanged = { turnOn ->
                        val pinSet = libraryPreferences.hiddenLibraryPinHash.get().isNotEmpty()
                        val hiddenCount = if (turnOn || !pinSet) {
                            0
                        } else {
                            context.appGraph.getLibraryManga.awaitHidden().size
                        }
                        if (!hiddenLibraryDisableNeedsPin(pinSet, hiddenCount)) {
                            true
                        } else {
                            val pending = CompletableDeferred<Boolean>()
                            confirmDisable = pending
                            pending.await()
                        }
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.hiddenLibraryIncludeInUpdate,
                    title = stringResource(SYMR.strings.hidden_library_include_in_update),
                    visible = enabled,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.hiddenLibrarySkipHistory,
                    title = stringResource(SYMR.strings.hidden_library_skip_history),
                    subtitle = stringResource(SYMR.strings.hidden_library_skip_history_summary),
                    visible = enabled,
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(SYMR.strings.hidden_library_change_pin),
                    visible = enabled && pinHash.isNotEmpty(),
                    onClick = { changingPin = true },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.hiddenLibraryBiometricUnlock,
                    title = stringResource(SYMR.strings.hidden_library_unlock_biometrics),
                    subtitle = stringResource(SYMR.strings.hidden_library_unlock_biometrics_summary),
                    visible = enabled && pinHash.isNotEmpty() && (biometricSupported || biometricUnlock),
                    onValueChanged = { turnOn ->
                        if (!turnOn) {
                            true
                        } else {
                            (context as FragmentActivity).authenticateHiddenLibraryBiometric(
                                title = context.stringResource(SYMR.strings.hidden_library),
                                negativeButtonText = context.stringResource(MR.strings.action_cancel),
                                confirmationRequired = true,
                            ) == HiddenLibraryBiometricOutcome.Unlocked
                        }
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.hiddenLibraryUpdateNotification,
                    title = stringResource(SYMR.strings.hidden_library_show_notification),
                    visible = enabled && updateHidden,
                ),
            ),
        )
    }
    // SY <--
}
