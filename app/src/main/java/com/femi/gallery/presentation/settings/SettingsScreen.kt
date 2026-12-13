package com.femi.gallery.presentation.settings

import com.femi.gallery.presentation.common.GatedDropdownMenu
import android.net.Uri
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.Context
import android.content.ActivityNotFoundException
import android.content.IntentFilter
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.femi.gallery.core.haptics.HapticsGate
import com.femi.gallery.R
import com.femi.gallery.data.work.BackgroundScans
import com.femi.gallery.domain.mirror.AlbumSortOption
import com.femi.gallery.domain.player.ResumeMode
import com.femi.gallery.domain.scan.IndexingLiveState
import com.femi.gallery.domain.scan.IndexingPolicy
import com.femi.gallery.domain.scan.IndexingResumeMode
import com.femi.gallery.domain.scan.IndexingSchedule
import com.femi.gallery.presentation.common.HugeTopAppBar
import com.femi.gallery.presentation.common.ExpressiveAlertDialog
import com.femi.gallery.presentation.common.ExpressiveDialogButton
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.RoundedCornerShape
import com.femi.gallery.presentation.common.springyPress
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Date
import kotlin.time.Duration.Companion.seconds
import com.femi.gallery.presentation.common.ExpressiveToggleGroup

private data class LanguageOption(
    val tag: String,
    val nameRes: Int,
)

private val languageOptions = listOf(
    LanguageOption("", R.string.language_system),
    LanguageOption("en", R.string.language_en),
    LanguageOption("yo", R.string.language_yo),
    LanguageOption("ig", R.string.language_ig),
    LanguageOption("ha", R.string.language_ha),
    LanguageOption("pcm", R.string.language_pcm),
)

private data class ThemeOption(
    val mode: Int,
    val nameRes: Int,
)

private val themeOptions = listOf(
    ThemeOption(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, R.string.theme_system),
    ThemeOption(AppCompatDelegate.MODE_NIGHT_NO, R.string.theme_light),
    ThemeOption(AppCompatDelegate.MODE_NIGHT_YES, R.string.theme_dark),
)

private data class SortOption(
    val option: AlbumSortOption,
    val nameRes: Int,
)

private val sortOptions = listOf(
    SortOption(AlbumSortOption.Recency, R.string.settings_album_sort_recency),
    SortOption(AlbumSortOption.Name, R.string.settings_album_sort_name),
    SortOption(AlbumSortOption.Count, R.string.settings_album_sort_count),
)

/** The choices of the "Resume playback" setting, in the order they are shown. */
private val resumeOptions = listOf(
    ResumeMode.Ask to R.string.settings_resume_ask,
    ResumeMode.Continue to R.string.settings_resume_continue,
    ResumeMode.StartOver to R.string.settings_resume_start_over,
)

private data class IndexingScheduleOption(
    val schedule: IndexingSchedule,
    val nameRes: Int,
    val summaryRes: Int,
)

private val indexingScheduleOptions = listOf(
    IndexingScheduleOption(
        IndexingSchedule.Anytime,
        R.string.settings_indexing_anytime,
        R.string.settings_indexing_anytime_summary,
    ),
    IndexingScheduleOption(
        IndexingSchedule.WhileCharging,
        R.string.settings_indexing_charging,
        R.string.settings_indexing_charging_summary,
    ),
    IndexingScheduleOption(
        IndexingSchedule.AtNight,
        R.string.settings_indexing_night,
        R.string.settings_indexing_night_summary,
    ),
    IndexingScheduleOption(
        IndexingSchedule.AtNightWhileCharging,
        R.string.settings_indexing_night_charging,
        R.string.settings_indexing_night_charging_summary,
    ),
)

private data class IndexingResumeOption(
    val mode: IndexingResumeMode,
    val nameRes: Int,
    val summaryRes: Int,
)

private val indexingResumeOptions = listOf(
    IndexingResumeOption(
        IndexingResumeMode.UntilITurnItOn,
        R.string.settings_indexing_resume_manual,
        R.string.settings_indexing_resume_manual_summary,
    ),
    IndexingResumeOption(
        IndexingResumeMode.AtTenPm,
        R.string.settings_indexing_resume_ten_pm,
        R.string.settings_indexing_resume_ten_pm_summary,
    ),
    IndexingResumeOption(
        IndexingResumeMode.In24Hours,
        R.string.settings_indexing_resume_24h,
        R.string.settings_indexing_resume_24h_summary,
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val currentLocales = AppCompatDelegate.getApplicationLocales()
    val currentTag = if (currentLocales.isEmpty) "" else currentLocales.toLanguageTags()

    var selectedTag by remember(currentTag) { mutableStateOf(currentTag) }
    var languageExpanded by remember { mutableStateOf(false) }

    val currentThemeMode by viewModel.themeMode.collectAsStateWithLifecycle()

    val autoplayEnabled by viewModel.autoplayVideos.collectAsStateWithLifecycle()
    val muteEnabled by viewModel.muteVideos.collectAsStateWithLifecycle()
    val indexingPaused by viewModel.indexingPaused.collectAsStateWithLifecycle()
    val indexingSchedule by viewModel.indexingSchedule.collectAsStateWithLifecycle()
    val indexingResumeMode by viewModel.indexingResumeMode.collectAsStateWithLifecycle()
    val indexingResumeAtMillis by viewModel.indexingResumeAtMillis.collectAsStateWithLifecycle()
    val liveScanProgress by viewModel.liveScanProgress.collectAsStateWithLifecycle()
    var indexingScheduleExpanded by remember { mutableStateOf(false) }
    var indexingResumeExpanded by remember { mutableStateOf(false) }
    var isCharging by remember { mutableStateOf(BackgroundScans.isDeviceCharging(context)) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
                val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
                isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL ||
                    plugged != 0
            }
        }
        val sticky = ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        if (sticky != null) {
            val status = sticky.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val plugged = sticky.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
            isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL ||
                plugged != 0
        }
        onDispose { context.unregisterReceiver(receiver) }
    }

    LaunchedEffect(indexingPaused, indexingResumeAtMillis) {
        nowMillis = System.currentTimeMillis()
        viewModel.checkIndexingAutoResume()
        while (true) {
            val resumeAt = indexingResumeAtMillis
            val waitSeconds = if (indexingPaused && resumeAt != null && resumeAt > nowMillis) {
                val remainingMs = (resumeAt - nowMillis).coerceAtLeast(1_000L)
                minOf(15_000L, remainingMs)
            } else {
                15_000L
            }
            delay((waitSeconds / 1_000L).coerceAtLeast(1L).seconds)
            nowMillis = System.currentTimeMillis()
            if (indexingPaused && resumeAt != null && nowMillis >= resumeAt) {
                viewModel.checkIndexingAutoResume()
            }
        }
    }

    val faceRecognition by viewModel.faceRecognition.collectAsStateWithLifecycle()
    val privateSharing by viewModel.privateSharing.collectAsStateWithLifecycle()
    val expressiveHaptics by viewModel.expressiveHaptics.collectAsStateWithLifecycle()
    var showEraseFaces by remember { mutableStateOf(false) }

    val currentSortOption by viewModel.albumSortOption.collectAsStateWithLifecycle()
    val videoResumeMode by viewModel.videoResumeMode.collectAsStateWithLifecycle()

    val albums by viewModel.albums.collectAsStateWithLifecycle()
    var showHideAlbumsDialog by remember { mutableStateOf(false) }
    val hiddenAlbums by viewModel.hiddenAlbums.collectAsStateWithLifecycle()

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val haptic = LocalHapticFeedback.current
    val toggleIndexingPaused: (Boolean) -> Unit = { paused ->
        indexingScheduleExpanded = false
        indexingResumeExpanded = false
        haptic.performHapticFeedback(if (paused) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
        viewModel.setIndexingPaused(paused)
        if (!paused && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val selectedLanguageName = stringResource(
        languageOptions.find { it.tag == selectedTag }?.nameRes ?: R.string.language_system
    )

    val deletedCount by viewModel.deletedEmptyAlbumsCount.collectAsStateWithLifecycle()
    val deletedMessage = deletedCount?.let { count ->
        if (count > 0) {
            stringResource(R.string.settings_delete_empty_albums_deleted, count)
        } else {
            stringResource(R.string.settings_delete_empty_albums_none)
        }
    }

    LaunchedEffect(deletedMessage) {
        deletedMessage?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            viewModel.clearDeletedCount()
        }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    if (showEraseFaces) {
        ExpressiveAlertDialog(
            destructive = true,
            icon = Icons.Outlined.DeleteForever,
            onDismissRequest = { showEraseFaces = false },
            title = { Text(stringResource(R.string.settings_face_erase_title)) },
            text = { Text(stringResource(R.string.settings_face_erase_body)) },
            confirmButton = {
                ExpressiveDialogButton(onClick = {
                    showEraseFaces = false
                    viewModel.setFaceRecognition(false)
                }) { Text(stringResource(R.string.settings_face_erase_confirm)) }
            },
            dismissButton = { ExpressiveDialogButton(onClick = { showEraseFaces = false }) { Text(stringResource(R.string.picker_cancel)) } },
        )
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            HugeTopAppBar(
                title = stringResource(R.string.menu_settings),
                onBack = onBack,
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 840.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
            SettingsGroup(title = stringResource(R.string.settings_group_general)) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    // Language Setting Card
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            SettingCardHeader(
                                icon = Icons.Outlined.Language,
                                title = stringResource(R.string.settings_language),
                                summary = stringResource(R.string.settings_language_summary),
                            )
                            SettingDropdown(
                                selectedName = selectedLanguageName,
                                expanded = languageExpanded,
                                onExpandedChange = { languageExpanded = it },
                                items = languageOptions.map { stringResource(it.nameRes) },
                                onItemSelected = { index ->
                                    val option = languageOptions[index]
                                    selectedTag = option.tag
                                    languageExpanded = false
                                    val locales = if (option.tag.isEmpty()) {
                                        LocaleListCompat.getEmptyLocaleList()
                                    } else {
                                        LocaleListCompat.forLanguageTags(option.tag)
                                    }
                                    AppCompatDelegate.setApplicationLocales(locales)
                                },
                            )
                        }
                    }

                    // Theme Setting Card
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            SettingCardHeader(
                                icon = Icons.Outlined.Brightness6,
                                title = stringResource(R.string.settings_theme),
                                summary = stringResource(R.string.settings_theme_summary),
                            )
                            ExpressiveToggleGroup(
                                options = themeOptions.map { stringResource(it.nameRes) },
                                selectedIndex = themeOptions.indexOfFirst { it.mode == currentThemeMode }.coerceAtLeast(0),
                                onSelect = { index -> viewModel.setThemeMode(themeOptions[index].mode) },
                            )
                        }
                    }

                    // Little taps and ticks; off saves a little battery.
                    SettingSwitchCard(
                        icon = Icons.Outlined.Vibration,
                        title = stringResource(R.string.settings_expressive_haptics),
                        summary = stringResource(R.string.settings_expressive_haptics_summary),
                        checked = expressiveHaptics,
                        onCheckedChange = { enabled ->
                            // The gate moves at once, both ways: the tap that confirms "on" is felt and nothing
                            // after "off" is. (The repository sets it too, when it saves.)
                            HapticsGate.enabled = enabled
                            viewModel.setExpressiveHaptics(enabled)
                        },
                    )
                }
            }

            SettingsGroup(title = stringResource(R.string.settings_group_albums)) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    // Sort Setting Card
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            SettingCardHeader(
                                icon = Icons.AutoMirrored.Outlined.Sort,
                                title = stringResource(R.string.settings_album_sort),
                                summary = stringResource(R.string.settings_album_sort_summary),
                            )
                            ExpressiveToggleGroup(
                                options = sortOptions.map { stringResource(it.nameRes) },
                                selectedIndex = sortOptions.indexOfFirst { it.option == currentSortOption }.coerceAtLeast(0),
                                onSelect = { index -> viewModel.setAlbumSortOption(sortOptions[index].option) },
                            )
                        }
                    }

                    // Hide Albums Card
                    SettingActionCard(
                        icon = Icons.Outlined.FolderOff,
                        title = stringResource(R.string.settings_hide_albums),
                        summary = stringResource(R.string.settings_hide_albums_summary),
                        onClick = { showHideAlbumsDialog = true },
                    )

                    // Delete Empty Albums Card
                    SettingActionCard(
                        icon = Icons.Outlined.DeleteOutline,
                        title = stringResource(R.string.settings_delete_empty_albums),
                        summary = stringResource(R.string.settings_delete_empty_albums_summary),
                        onClick = { viewModel.deleteEmptyAlbums() },
                    )
                }
            }

            SettingsGroup(title = stringResource(R.string.settings_group_video)) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    // Auto-play Setting Card
                    SettingSwitchCard(
                        icon = Icons.Outlined.PlayArrow,
                        title = stringResource(R.string.settings_autoplay_videos),
                        summary = stringResource(R.string.settings_autoplay_videos_summary),
                        checked = autoplayEnabled,
                        onCheckedChange = { viewModel.setAutoplayVideos(it) },
                    )

                    // Mute by Default Setting Card
                    SettingSwitchCard(
                        icon = Icons.AutoMirrored.Outlined.VolumeOff,
                        title = stringResource(R.string.settings_mute_videos),
                        summary = stringResource(R.string.settings_mute_videos_summary),
                        checked = muteEnabled,
                        onCheckedChange = { viewModel.setMuteVideos(it) },
                    )

                    // Resume Playback Setting Card: what opening a video that was not finished does
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            SettingCardHeader(
                                icon = Icons.Outlined.History,
                                title = stringResource(R.string.settings_resume_title),
                                summary = stringResource(R.string.settings_resume_summary),
                            )
                            ExpressiveToggleGroup(
                                options = resumeOptions.map { stringResource(it.second) },
                                selectedIndex = resumeOptions.indexOfFirst { it.first == videoResumeMode }.coerceAtLeast(0),
                                onSelect = { index -> viewModel.setVideoResumeMode(resumeOptions[index].first) },
                            )
                        }
                    }
                }
            }

            SettingsGroup(title = stringResource(R.string.settings_group_indexing)) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    val selectedSchedule = indexingScheduleOptions.find { it.schedule == indexingSchedule }
                        ?: indexingScheduleOptions.last()
                    val selectedScheduleName = stringResource(selectedSchedule.nameRes)
                    val selectedResume = indexingResumeOptions.find { it.mode == indexingResumeMode }
                        ?: indexingResumeOptions.first()
                    val selectedResumeName = stringResource(selectedResume.nameRes)

                    val liveState = IndexingPolicy.liveState(
                        paused = indexingPaused,
                        resumeAtMillis = indexingResumeAtMillis,
                        nowEpochMillis = nowMillis,
                        schedule = indexingSchedule,
                        isCharging = isCharging,
                        isAnyScanRunning = liveScanProgress.isRunning,
                        nowTime = LocalTime.now(),
                    )
                    val statusText = when (liveState) {
                        IndexingLiveState.PausedUntilManual ->
                            stringResource(R.string.settings_indexing_status_paused_manual)
                        IndexingLiveState.PausedUntilTime -> {
                            val formattedTime = indexingResumeAtMillis?.let { formatResumeTime(context, it, nowMillis) }.orEmpty()
                            stringResource(R.string.settings_indexing_status_paused_until, formattedTime)
                        }
                        IndexingLiveState.IndexingNow -> {
                            if (liveScanProgress.total > 0) {
                                stringResource(
                                    R.string.settings_indexing_status_running_progress,
                                    liveScanProgress.scanned,
                                    liveScanProgress.total,
                                )
                            } else {
                                stringResource(R.string.settings_indexing_status_running)
                            }
                        }
                        IndexingLiveState.Active ->
                            stringResource(R.string.settings_indexing_status_active)
                        IndexingLiveState.WaitingForCharger ->
                            stringResource(R.string.settings_indexing_status_waiting_charger)
                        IndexingLiveState.WaitingForNight ->
                            stringResource(R.string.settings_indexing_status_waiting_night)
                        IndexingLiveState.WaitingForNightAndCharger ->
                            stringResource(R.string.settings_indexing_status_waiting_night_charger)
                    }

                    // Pause switch + live status + schedule/auto-resume dropdown
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { toggleIndexingPaused(!indexingPaused) }
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    SettingCardHeader(
                                        icon = Icons.Outlined.PauseCircle,
                                        title = stringResource(R.string.settings_indexing_pause),
                                        summary = stringResource(R.string.settings_indexing_pause_summary),
                                        modifier = Modifier.weight(1f),
                                    )
                                    Switch(
                                        checked = indexingPaused,
                                        onCheckedChange = { toggleIndexingPaused(it) },
                                    )
                                }

                                IndexingStatusPill(
                                    liveState = liveState,
                                    text = statusText,
                                )
                            }

                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 20.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                            )

                            AnimatedContent(
                                targetState = indexingPaused,
                                transitionSpec = {
                                    (fadeIn() + expandVertically()) togetherWith (fadeOut() + shrinkVertically())
                                },
                                label = "indexingCardMode",
                            ) { paused ->
                                if (paused) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(20.dp),
                                        verticalArrangement = Arrangement.spacedBy(16.dp),
                                    ) {
                                        SettingCardHeader(
                                            icon = Icons.Outlined.Schedule,
                                            title = stringResource(R.string.settings_indexing_resume),
                                            summary = stringResource(selectedResume.summaryRes),
                                        )
                                        SettingDropdown(
                                            selectedName = selectedResumeName,
                                            expanded = indexingResumeExpanded,
                                            onExpandedChange = { indexingResumeExpanded = it },
                                            items = indexingResumeOptions.map { stringResource(it.nameRes) },
                                            onItemSelected = { index ->
                                                val option = indexingResumeOptions[index]
                                                indexingResumeExpanded = false
                                                viewModel.setIndexingResumeMode(option.mode)
                                            },
                                        )
                                    }
                                } else {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(20.dp),
                                        verticalArrangement = Arrangement.spacedBy(16.dp),
                                    ) {
                                        SettingCardHeader(
                                            icon = Icons.Outlined.Schedule,
                                            title = stringResource(R.string.settings_indexing_schedule),
                                            summary = stringResource(selectedSchedule.summaryRes),
                                        )
                                        SettingDropdown(
                                            selectedName = selectedScheduleName,
                                            expanded = indexingScheduleExpanded,
                                            onExpandedChange = { indexingScheduleExpanded = it },
                                            items = indexingScheduleOptions.map { stringResource(it.nameRes) },
                                            onItemSelected = { index ->
                                                val option = indexingScheduleOptions[index]
                                                indexingScheduleExpanded = false
                                                viewModel.setIndexingSchedule(option.schedule)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Looking for faces to group the photos by person; turning it off erases what was learned.
            SettingSwitchCard(
                icon = Icons.Outlined.Face,
                title = stringResource(R.string.settings_face_recognition),
                summary = stringResource(R.string.settings_face_recognition_summary),
                checked = faceRecognition,
                onCheckedChange = { enable -> if (enable) viewModel.setFaceRecognition(true) else showEraseFaces = true },
            )

            // Strip location and camera metadata before sharing photos.
            SettingSwitchCard(
                icon = Icons.Outlined.Share,
                title = stringResource(R.string.settings_private_sharing),
                summary = stringResource(R.string.settings_private_sharing_summary),
                checked = privateSharing,
                onCheckedChange = { viewModel.setPrivateSharing(it) },
            )

            ClipModelCard()

            LockedProtectionCard()

            // The app is free; this only opens a page in the browser, so the app itself still needs no internet.
            SettingsGroup(title = stringResource(R.string.settings_group_support)) {
                SettingActionCard(
                    icon = Icons.Outlined.FavoriteBorder,
                    title = stringResource(R.string.settings_support_title),
                    summary = stringResource(R.string.settings_support_summary),
                    onClick = { openSupportPage(context) },
                )
            }
        }
        }

        if (showHideAlbumsDialog) {
            ExpressiveAlertDialog(
                onDismissRequest = { showHideAlbumsDialog = false },
                title = { Text(stringResource(R.string.settings_hide_albums_dialog_title)) },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_hide_albums_dialog_description),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false),
                        ) {
                            items(albums, key = { it.bucketId }, contentType = { "hidden_album_row" }) { album ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val newHidden = hiddenAlbums.toMutableSet()
                                            if (newHidden.contains(album.bucketId)) {
                                                newHidden.remove(album.bucketId)
                                            } else {
                                                newHidden.add(album.bucketId)
                                            }
                                            viewModel.setHiddenAlbums(newHidden)
                                        }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = hiddenAlbums.contains(album.bucketId),
                                        onCheckedChange = null
                                    )
                                    Text(
                                        text = album.name,
                                        modifier = Modifier.padding(start = 16.dp),
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    ExpressiveDialogButton(onClick = { showHideAlbumsDialog = false }) {
                        Text(stringResource(android.R.string.ok))
                    }
                }
            )
        }
    }
}

/**
 * A choice among a few options: a tonal pill that shows the current one, and a rounded menu under it with the current
 * option marked. The pill springs under the finger, its arrow turns as the menu opens, and the menu gives a click as
 * it opens and a tick as an option is chosen.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingDropdown(
    selectedName: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    items: List<String>,
    onItemSelected: (index: Int) -> Unit,
    title: String? = null,
    summary: String? = null,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    Column(modifier = modifier.fillMaxWidth()) {
        if (title != null) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        }
        if (summary != null) {
            Text(text = summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.padding(vertical = 5.dp))
        Box {
            val interaction = remember { MutableInteractionSource() }
            val arrowTurn by animateFloatAsState(
                targetValue = if (expanded) 180f else 0f,
                animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                label = "dropdown arrow",
            )
            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onExpandedChange(!expanded)
                },
                interactionSource = interaction,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .springyPress(interaction),
            ) {
                Row(
                    modifier = Modifier.padding(start = 24.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = selectedName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.Filled.ArrowDropDown,
                        contentDescription = null,
                        modifier = Modifier.graphicsLayer { rotationZ = arrowTurn },
                    )
                }
            }
            GatedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { onExpandedChange(false) },
                shape = RoundedCornerShape(20.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.widthIn(min = 240.dp),
            ) {
                items.forEachIndexed { index, name ->
                    val selected = name == selectedName
                    DropdownMenuItem(
                        text = { Text(name, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onItemSelected(index)
                        },
                        trailingIcon = if (selected) {
                            { Icon(imageVector = Icons.Filled.Check, contentDescription = null) }
                        } else {
                            null
                        },
                        modifier = Modifier
                            .padding(horizontal = 8.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .then(if (selected) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier),
                    )
                }
            }
        }
    }
}

@Composable
fun SettingCardHeader(
    icon: ImageVector,
    title: String,
    summary: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(24.dp),
            )
        }
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.padding(vertical = 3.dp))
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun SettingSwitchCard(
    icon: ImageVector,
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    // A switch gives a tap that says on or off, whether it is pressed or the whole row is.
    val toggle: (Boolean) -> Unit = { on ->
        onCheckedChange(on)
        haptic.performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
    }
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = { toggle(!checked) },
        interactionSource = interaction,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .springyPress(interaction),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SettingCardHeader(
                icon = icon,
                title = title,
                summary = summary,
                modifier = Modifier.weight(1f),
            )
            Switch(checked = checked, onCheckedChange = toggle)
        }
    }
}

/** Where people can show some love for the app (a Selar page, in naira). */
private const val SUPPORT_URL = "https://selar.com/showlove/femi396w1wue"

/** Opens the support page in the browser; does nothing when the phone has no browser. */
private fun openSupportPage(context: Context) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(SUPPORT_URL)).apply { addCategory(Intent.CATEGORY_BROWSABLE) }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
    }
}

@Composable
fun SettingActionCard(
    icon: ImageVector,
    title: String,
    summary: String,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
            onClick()
        },
        interactionSource = interaction,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .springyPress(interaction),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SettingCardHeader(
                icon = icon,
                title = title,
                summary = summary,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun IndexingStatusPill(
    liveState: IndexingLiveState,
    text: String,
) {
    val (containerColor, contentColor, icon) = when (liveState) {
        IndexingLiveState.IndexingNow -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Outlined.Sync,
        )
        IndexingLiveState.Active -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            Icons.Outlined.CheckCircle,
        )
        IndexingLiveState.PausedUntilManual, IndexingLiveState.PausedUntilTime -> Triple(
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Outlined.PauseCircle,
        )
        IndexingLiveState.WaitingForCharger -> Triple(
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Outlined.BatteryChargingFull,
        )
        IndexingLiveState.WaitingForNight, IndexingLiveState.WaitingForNightAndCharger -> Triple(
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Outlined.Schedule,
        )
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        contentColor = contentColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
            )
        }
    }
}

private fun formatResumeTime(context: Context, resumeAtMillis: Long, nowMillis: Long): String {
    val zone = ZoneId.systemDefault()
    val targetDate = Instant.ofEpochMilli(resumeAtMillis).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val timeText = DateFormat.getTimeFormat(context).format(Date(resumeAtMillis))
    return when (targetDate) {
        today -> context.getString(R.string.settings_indexing_time_today, timeText)
        today.plusDays(1) -> context.getString(R.string.settings_indexing_time_tomorrow, timeText)
        else -> "${DateFormat.getMediumDateFormat(context).format(Date(resumeAtMillis))}, $timeText"
    }
}