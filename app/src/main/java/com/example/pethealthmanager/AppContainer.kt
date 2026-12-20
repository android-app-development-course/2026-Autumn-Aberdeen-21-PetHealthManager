package com.example.pethealthmanager

import android.content.Context
import androidx.room.Room
import com.example.pethealthmanager.data.AiClient
import com.example.pethealthmanager.data.BackupManager
import com.example.pethealthmanager.data.ExportManager
import com.example.pethealthmanager.data.ImageStorage
import com.example.pethealthmanager.data.SettingsStore
import com.example.pethealthmanager.data.local.PetHealthDatabase
import com.example.pethealthmanager.data.repository.AccountRepository
import com.example.pethealthmanager.data.repository.ChatRepository
import com.example.pethealthmanager.data.repository.FamilyRepository
import com.example.pethealthmanager.data.repository.HealthRepository
import com.example.pethealthmanager.data.repository.PetRepository
import com.example.pethealthmanager.data.repository.ReminderRepository
import com.example.pethealthmanager.data.repository.RoomRepository
import com.example.pethealthmanager.notifications.ReminderScheduler
import com.example.pethealthmanager.viewmodel.MessageBus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Hand-written singleton container. Screens and ViewModels depend on the
 * repository interfaces, so the backing store can change without touching UI.
 */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settings = SettingsStore(appContext, appScope)

    private val database: PetHealthDatabase = Room.databaseBuilder(
        appContext,
        PetHealthDatabase::class.java,
        "pet_health.db"
    ).addMigrations(PetHealthDatabase.MIGRATION_1_2).build()

    private val store = RoomRepository(database, settings, appScope)

    val accountRepository: AccountRepository = store
    val petRepository: PetRepository = store
    val healthRepository: HealthRepository = store
    val reminderRepository: ReminderRepository = store
    val familyRepository: FamilyRepository = store
    val chatRepository: ChatRepository = store

    val imageStorage = ImageStorage(appContext)
    val reminderScheduler = ReminderScheduler(appContext)
    val exportManager = ExportManager(appContext)
    val backupManager = BackupManager(appContext, database, settings)
    val aiClient = AiClient()
    val messages = MessageBus()
}
