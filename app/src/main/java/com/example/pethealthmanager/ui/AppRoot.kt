package com.example.pethealthmanager.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.pethealthmanager.AuthViewModel
import com.example.pethealthmanager.PetHealthApp
import com.example.pethealthmanager.R
import com.example.pethealthmanager.ui.components.AppBottomBar
import com.example.pethealthmanager.ui.screens.assistant.AssistantScreen
import com.example.pethealthmanager.ui.screens.family.FamilyShareScreen
import com.example.pethealthmanager.ui.screens.health.AddRecordScreen
import com.example.pethealthmanager.ui.screens.health.HealthScreen
import com.example.pethealthmanager.ui.screens.pets.PetEditorScreen
import com.example.pethealthmanager.ui.screens.pets.PetsScreen
import com.example.pethealthmanager.ui.screens.profile.ProfileScreen
import com.example.pethealthmanager.ui.screens.reminders.ReminderEditorScreen
import com.example.pethealthmanager.ui.screens.reminders.RemindersScreen
import com.example.pethealthmanager.ui.theme.Cream
import com.example.pethealthmanager.viewmodel.AppScreen
import com.example.pethealthmanager.viewmodel.AppViewModel
import com.example.pethealthmanager.viewmodel.AssistantViewModel
import com.example.pethealthmanager.viewmodel.FamilyViewModel
import com.example.pethealthmanager.viewmodel.HealthViewModel
import com.example.pethealthmanager.viewmodel.HomeTab
import com.example.pethealthmanager.viewmodel.PetsViewModel
import com.example.pethealthmanager.viewmodel.RemindersViewModel
import com.example.pethealthmanager.viewmodel.SettingsViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val container = remember(context) {
        (context.applicationContext as PetHealthApp).container
    }

    val appVm: AppViewModel = viewModel()
    val settingsVm: SettingsViewModel = viewModel(
        factory = viewModelFactory {
            initializer { SettingsViewModel(container.settings) }
        }
    )
    val authVm: AuthViewModel = viewModel(
        factory = viewModelFactory {
            initializer { AuthViewModel(container.accountRepository) }
        }
    )
    val petsVm: PetsViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                PetsViewModel(
                    petRepository = container.petRepository,
                    reminderRepository = container.reminderRepository,
                    familyRepository = container.familyRepository,
                    imageStorage = container.imageStorage,
                    scheduler = container.reminderScheduler,
                    settings = container.settings,
                    messages = container.messages
                )
            }
        }
    )
    val healthVm: HealthViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                HealthViewModel(
                    petRepository = container.petRepository,
                    healthRepository = container.healthRepository,
                    reminderRepository = container.reminderRepository,
                    familyRepository = container.familyRepository,
                    scheduler = container.reminderScheduler,
                    imageStorage = container.imageStorage,
                    exportManager = container.exportManager,
                    settings = container.settings,
                    messages = container.messages
                )
            }
        }
    )
    val remindersVm: RemindersViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                RemindersViewModel(
                    petRepository = container.petRepository,
                    reminderRepository = container.reminderRepository,
                    familyRepository = container.familyRepository,
                    scheduler = container.reminderScheduler,
                    settings = container.settings,
                    messages = container.messages
                )
            }
        }
    )
    val familyVm: FamilyViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                FamilyViewModel(
                    appContext = context.applicationContext,
                    petRepository = container.petRepository,
                    healthRepository = container.healthRepository,
                    reminderRepository = container.reminderRepository,
                    familyRepository = container.familyRepository,
                    backupManager = container.backupManager,
                    scheduler = container.reminderScheduler,
                    settings = container.settings,
                    messages = container.messages
                )
            }
        }
    )
    val assistantVm: AssistantViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                AssistantViewModel(
                    chatRepository = container.chatRepository,
                    settings = container.settings,
                    aiClient = container.aiClient,
                    petRepository = container.petRepository,
                    healthRepository = container.healthRepository,
                    reminderRepository = container.reminderRepository
                )
            }
        }
    )

    val snackbarMessage by container.messages.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMessage) {
        val text = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(text, duration = SnackbarDuration.Short)
        container.messages.clear()
    }

    Box(Modifier.fillMaxSize()) {
        if (authVm.authActive) {
            AuthFlow(authVm)
        } else {
            val screen = appVm.screen
            BackHandler(enabled = screen != null) { appVm.back() }

            when (screen) {
                is AppScreen.PetEditor -> {
                    val existing = screen.petId?.let { petsVm.pet(it) }
                    PetEditorScreen(
                        existing = existing,
                        onBack = appVm::back,
                        onSave = { draft ->
                            if (existing == null) {
                                petsVm.addPet(draft)
                            } else {
                                petsVm.updatePet(
                                    existing.copy(
                                        name = draft.name,
                                        species = draft.species,
                                        breed = draft.breed,
                                        gender = draft.gender,
                                        birthDate = draft.birthDate,
                                        weightKg = draft.weightKg,
                                        avatarPath = draft.avatarPath,
                                        adoptionDate = draft.adoptionDate,
                                        notes = draft.notes,
                                        neutered = draft.neutered,
                                        coatColor = draft.coatColor,
                                        microchip = draft.microchip,
                                        allergies = draft.allergies
                                    )
                                )
                            }
                            appVm.back()
                        },
                        onImportImage = petsVm::importImage
                    )
                }

                is AppScreen.RecordEditor -> {
                    val pet by healthVm.selectedPet.collectAsStateWithLifecycle()
                    AddRecordScreen(
                        pet = pet,
                        defaultType = screen.defaultType,
                        onBack = appVm::back,
                        onSave = { draft ->
                            healthVm.addEntry(draft)
                            appVm.back()
                        },
                        onImportImage = healthVm::importImage
                    )
                }

                is AppScreen.ReminderEditor -> {
                    val pet by remindersVm.selectedPet.collectAsStateWithLifecycle()
                    val existing = screen.reminderId?.let { remindersVm.reminder(it) }
                    ReminderEditorScreen(
                        pet = pet,
                        existing = existing,
                        onBack = appVm::back,
                        onSave = { draft ->
                            if (existing == null) {
                                remindersVm.addReminder(draft)
                            } else {
                                remindersVm.updateReminder(existing.id, draft)
                            }
                            appVm.back()
                        }
                    )
                }

                AppScreen.FamilyShare -> FamilyShareScreen(
                    viewModel = familyVm,
                    onBack = appVm::back
                )

                AppScreen.Assistant -> AssistantScreen(
                    viewModel = assistantVm,
                    onBack = appVm::back
                )

                null -> HomeTabs(
                    appVm = appVm,
                    petsVm = petsVm,
                    healthVm = healthVm,
                    remindersVm = remindersVm,
                    authVm = authVm,
                    settingsVm = settingsVm
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp)
                .padding(bottom = 96.dp)
        )
    }
}

@Composable
private fun HomeTabs(
    appVm: AppViewModel,
    petsVm: PetsViewModel,
    healthVm: HealthViewModel,
    remindersVm: RemindersViewModel,
    authVm: AuthViewModel,
    settingsVm: SettingsViewModel
) {
    val pets by petsVm.pets.collectAsStateWithLifecycle()
    val selectedPetId by petsVm.selectedPetId.collectAsStateWithLifecycle()

    val pagerState = rememberPagerState(initialPage = appVm.tab.ordinal) { HomeTab.entries.size }
    val scope = rememberCoroutineScope()

    // Keep the selected tab in sync with the pager, including manual swipes.
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page ->
                val tab = HomeTab.entries.getOrNull(page) ?: return@collect
                if (appVm.tab != tab) appVm.selectTab(tab)
            }
    }

    val onSelectTab: (HomeTab) -> Unit = { tab ->
        appVm.selectTab(tab)
        scope.launch {
            // Scroll with snap so the page settles exactly on the chosen tab.
            pagerState.animateScrollToPage(tab.ordinal)
        }
    }

    Scaffold(
        containerColor = Cream,
        bottomBar = {
            AppBottomBar(selected = appVm.tab, onSelect = onSelectTab)
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Group pet photo sits at the bottom of every page, flush with the navigation bar.
            Image(
                painter = painterResource(R.drawable.pet1_bg),
                contentDescription = null,
                contentScale = ContentScale.FillWidth,
                alignment = Alignment.BottomCenter,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(0.90f)
                    .aspectRatio(1080f / 595f)
            )

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                key = { page -> HomeTab.entries[page].name }
            ) { page ->
                when (HomeTab.entries[page]) {
                    HomeTab.PETS -> PetsScreen(
                        viewModel = petsVm,
                        pets = pets,
                        selectedPetId = selectedPetId,
                        onAddPet = { appVm.open(AppScreen.PetEditor(null)) },
                        onEditPet = { id -> appVm.open(AppScreen.PetEditor(id)) }
                    )

                    HomeTab.HEALTH -> HealthScreen(
                        viewModel = healthVm,
                        pets = pets,
                        selectedPetId = selectedPetId,
                        onSelectPet = petsVm::selectPet,
                        onAddPet = { appVm.open(AppScreen.PetEditor(null)) },
                        onAddRecord = { type -> appVm.open(AppScreen.RecordEditor(type)) },
                        onOpenPets = { appVm.selectTab(HomeTab.PETS) }
                    )

                    HomeTab.REMINDERS -> RemindersScreen(
                        viewModel = remindersVm,
                        pets = pets,
                        selectedPetId = selectedPetId,
                        onSelectPet = petsVm::selectPet,
                        onAddPet = { appVm.open(AppScreen.PetEditor(null)) },
                        onAddReminder = { appVm.open(AppScreen.ReminderEditor(null)) },
                        onEditReminder = { id -> appVm.open(AppScreen.ReminderEditor(id)) },
                        onOpenPets = { appVm.selectTab(HomeTab.PETS) }
                    )

                    HomeTab.PROFILE -> ProfileScreen(
                        authViewModel = authVm,
                        settingsViewModel = settingsVm,
                        onOpenFamily = { appVm.open(AppScreen.FamilyShare) },
                        onOpenAssistant = { appVm.open(AppScreen.Assistant) }
                    )
                }
            }
        }
    }
}
