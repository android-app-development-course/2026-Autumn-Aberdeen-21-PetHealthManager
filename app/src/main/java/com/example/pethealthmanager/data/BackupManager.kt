package com.example.pethealthmanager.data

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.content.FileProvider
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.pethealthmanager.data.local.ActivityEntity
import com.example.pethealthmanager.data.local.FamilyMemberEntity
import com.example.pethealthmanager.data.local.HealthEntryEntity
import com.example.pethealthmanager.data.local.PetEntity
import com.example.pethealthmanager.data.local.PetHealthDatabase
import com.example.pethealthmanager.data.local.ReminderEntity
import com.example.pethealthmanager.data.model.FamilyRole
import com.example.pethealthmanager.i18n.AppLocale
import com.example.pethealthmanager.notifications.AutoBackupWorker
import java.io.File
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class ExportOutcome(
    val fileName: String,
    val location: String,
    val uri: Uri,
    val encrypted: Boolean,
    val familyPack: Boolean,
    val petCount: Int,
    val entryCount: Int,
    val reminderCount: Int,
    val memberCount: Int,
    val inviteCode: String? = null
)

/** What the app can tell about a picked backup file before opening it. */
data class BackupPreview(
    val petNames: List<String>,
    val encrypted: Boolean,
    val familyPack: Boolean,
    val inviteCode: String?,
    val exportedAt: Long
)

data class ImportSummary(
    val petsAdded: Int,
    val petsUpdated: Int,
    val entriesAdded: Int,
    val remindersAdded: Int,
    val membersAdded: Int,
    val familyPack: Boolean,
    val inviteCode: String?,
    val importedPetIds: List<Long>,
    val importedPetUids: List<String>
)

sealed interface ImportOutcome {
    data class Success(val summary: ImportSummary) : ImportOutcome
    data object WrongPassword : ImportOutcome
    data class Failure(val reason: String?) : ImportOutcome
}

enum class ImportMode { MERGE, REPLACE }

/**
 * Local-first backup and family sharing.
 *
 * A backup is a single JSON file. It can optionally be encrypted with
 * AES-256-GCM using a key derived from the user's password (PBKDF2).
 * Records carry stable uids, so files exported on different phones can be
 * merged without duplicating pets, records or reminders.
 *
 * Images (pet avatars and record photos) are not included in the file;
 * they stay on the device that took them.
 */
class BackupManager(
    private val context: Context,
    private val database: PetHealthDatabase,
    private val settings: SettingsStore
) {
    private val petDao = database.petDao()
    private val healthDao = database.healthDao()
    private val reminderDao = database.reminderDao()
    private val familyDao = database.familyDao()

    // ---- Export ----

    suspend fun exportFullBackup(password: String?, actor: String): ExportOutcome = withContext(Dispatchers.IO) {
        val payload = buildPayload(null)
        val root = buildRoot(payload, kind = KIND_FULL, inviteCode = null, exporter = actor, password = password)
        val outcome = writeToDownloads(root, "pet_health_backup_${stamp()}.json", payload, KIND_FULL, null, password)
        settings.setLastBackupAt(System.currentTimeMillis())
        outcome
    }

    suspend fun exportFamilyPack(petUid: String, actor: String): ExportOutcome? = withContext(Dispatchers.IO) {
        val pet = petDao.findByUid(petUid) ?: return@withContext null
        val payload = buildPayload(petUid)
        val code = inviteCode(petUid)
        val root = buildRoot(payload, kind = KIND_FAMILY, inviteCode = code, exporter = actor, password = null)
        val fileName = "${safeName(pet.name)}_family_${code}_${stamp()}.json"
        writeToDownloads(root, fileName, payload, KIND_FAMILY, code, null)
    }

    /** Automatic daily backup saved in the app's own external folder, unencrypted. */
    suspend fun runAutoBackup(actor: String): ExportOutcome? = withContext(Dispatchers.IO) {
        val payload = buildPayload(null)
        val root = buildRoot(payload, kind = KIND_FULL, inviteCode = null, exporter = actor, password = null)
        val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "backups").apply { mkdirs() }
        val file = File(dir, "auto_backup_${stamp()}.json")
        file.writeText(root.toString(2), Charsets.UTF_8)
        dir.listFiles { f -> f.name.startsWith("auto_backup_") }
            ?.sortedByDescending { it.lastModified() }
            ?.drop(KEEP_AUTO_BACKUPS)
            ?.forEach { it.delete() }
        val now = System.currentTimeMillis()
        settings.setLastBackupAt(now)
        ExportOutcome(
            fileName = file.name,
            location = file.absolutePath,
            uri = Uri.fromFile(file),
            encrypted = false,
            familyPack = false,
            petCount = payload.optJSONArray("pets")?.length() ?: 0,
            entryCount = payload.optJSONArray("entries")?.length() ?: 0,
            reminderCount = payload.optJSONArray("reminders")?.length() ?: 0,
            memberCount = payload.optJSONArray("members")?.length() ?: 0
        )
    }

    private suspend fun buildPayload(petUidFilter: String?): JSONObject {
        val allPets = petDao.listAll()
        val pets = if (petUidFilter == null) allPets else allPets.filter { it.uid == petUidFilter }
        val localIds = pets.map { it.id }.toSet()
        val uids = pets.map { it.uid }.toSet()
        val idToUid = pets.associate { it.id to it.uid }

        val entries = healthDao.listAll().filter { it.petId in localIds }
        val reminders = reminderDao.listAll().filter { it.petId in localIds }
        val members = familyDao.listAllMembers().filter { it.petUid in uids }
        val activity = uids.flatMap { familyDao.listAllActivity(it) }

        val payload = JSONObject()
        payload.put("pets", JSONArray().apply {
            pets.forEach { pet ->
                put(JSONObject().apply {
                    put("uid", pet.uid)
                    put("name", pet.name)
                    put("species", pet.species)
                    put("breed", pet.breed)
                    put("gender", pet.gender)
                    putNullable("birthDate", pet.birthDate)
                    putNullable("weightKg", pet.weightKg)
                    putNullable("adoptionDate", pet.adoptionDate)
                    put("notes", pet.notes)
                    putNullable("neutered", pet.neutered)
                    put("coatColor", pet.coatColor)
                    put("microchip", pet.microchip)
                    put("allergies", pet.allergies)
                    put("createdAt", pet.createdAt)
                })
            }
        })
        payload.put("entries", JSONArray().apply {
            entries.forEach { entry ->
                put(JSONObject().apply {
                    put("uid", entry.uid)
                    put("petUid", idToUid[entry.petId].orEmpty())
                    put("type", entry.type)
                    put("occurredAt", entry.occurredAt)
                    putNullable("amount", entry.amount)
                    put("note", entry.note)
                    put("isAbnormal", entry.isAbnormal)
                })
            }
        })
        payload.put("reminders", JSONArray().apply {
            reminders.forEach { reminder ->
                put(JSONObject().apply {
                    put("uid", reminder.uid)
                    put("petUid", idToUid[reminder.petId].orEmpty())
                    put("kind", reminder.kind)
                    put("title", reminder.title)
                    putNullable("lastDoneAt", reminder.lastDoneAt)
                    putNullable("intervalDays", reminder.intervalDays)
                    putNullable("intervalHours", reminder.intervalHours)
                    put("dose", reminder.dose)
                    put("nextDueAt", reminder.nextDueAt)
                    put("enabled", reminder.enabled)
                    put("note", reminder.note)
                })
            }
        })
        payload.put("members", JSONArray().apply {
            members.forEach { member ->
                put(JSONObject().apply {
                    put("petUid", member.petUid)
                    put("name", member.name)
                    put("role", member.role)
                    put("addedAt", member.addedAt)
                })
            }
        })
        payload.put("activity", JSONArray().apply {
            activity.forEach { item ->
                put(JSONObject().apply {
                    put("petUid", item.petUid)
                    put("actor", item.actor)
                    put("action", item.action)
                    put("detail", item.detail)
                    put("at", item.at)
                })
            }
        })
        return payload
    }

    private fun buildRoot(
        payload: JSONObject,
        kind: String,
        inviteCode: String?,
        exporter: String,
        password: String?
    ): JSONObject {
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("version", BACKUP_VERSION)
        root.put("kind", kind)
        root.put("exportedAt", System.currentTimeMillis())
        root.put("exporter", exporter)
        if (inviteCode != null) root.put("inviteCode", inviteCode)
        val pwd = password?.takeIf { it.isNotBlank() }
        if (pwd == null) {
            root.put("encrypted", false)
            root.put("payload", payload)
        } else {
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
            val kdf = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                "PBKDF2WithHmacSHA256"
            } else {
                "PBKDF2WithHmacSHA1"
            }
            val key = deriveKey(pwd, salt, PBKDF2_ITERATIONS, kdf)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            val encrypted = cipher.doFinal(payload.toString().toByteArray(Charsets.UTF_8))
            root.put("encrypted", true)
            root.put("cipher", "AES/GCM/NoPadding")
            root.put("kdf", kdf)
            root.put("iterations", PBKDF2_ITERATIONS)
            root.put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            root.put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            root.put("data", Base64.encodeToString(encrypted, Base64.NO_WRAP))
        }
        return root
    }

    private fun writeToDownloads(
        root: JSONObject,
        fileName: String,
        payload: JSONObject,
        kind: String,
        inviteCode: String?,
        password: String?
    ): ExportOutcome {
        val bytes = root.toString(2).toByteArray(Charsets.UTF_8)
        val (mediaUri, location) = saveToDownloads(fileName, bytes)
        // Share a cache copy through FileProvider so the share sheet always shows the real file name.
        val shareUri = cacheCopyUri(fileName, bytes) ?: mediaUri
        return ExportOutcome(
            fileName = fileName,
            location = location,
            uri = shareUri,
            encrypted = !password.isNullOrBlank(),
            familyPack = kind == KIND_FAMILY,
            petCount = payload.optJSONArray("pets")?.length() ?: 0,
            entryCount = payload.optJSONArray("entries")?.length() ?: 0,
            reminderCount = payload.optJSONArray("reminders")?.length() ?: 0,
            memberCount = payload.optJSONArray("members")?.length() ?: 0,
            inviteCode = inviteCode
        )
    }

    private fun saveToDownloads(fileName: String, bytes: ByteArray): Pair<Uri, String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/json")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/PetHealthManager")
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Cannot create download file")
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: throw IllegalStateException("Cannot write download file")
            uri to "Download/PetHealthManager/$fileName"
        } else {
            val base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
            val dir = File(base, "PetHealthManager").apply { mkdirs() }
            val file = File(dir, fileName).apply { writeBytes(bytes) }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            uri to file.absolutePath
        }
    }

    private fun cacheCopyUri(fileName: String, bytes: ByteArray): Uri? {
        return try {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, fileName).apply { writeBytes(bytes) }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (_: Exception) {
            null
        }
    }

    // ---- Import ----

    /** Real file name behind a content:// Uri picked in the system file picker. */
    fun displayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun readText(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext null
            if (bytes.size > MAX_BACKUP_BYTES) return@withContext null
            bytes.toString(Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun preview(text: String): BackupPreview? {
        return try {
            val root = JSONObject(text)
            if (root.optString("format") != FORMAT) return null
            val encrypted = root.optBoolean("encrypted", false)
            val familyPack = root.optString("kind") == KIND_FAMILY
            val inviteCode = if (root.has("inviteCode") && !root.isNull("inviteCode")) root.optString("inviteCode") else null
            val names = if (!encrypted) {
                val arr = root.optJSONObject("payload")?.optJSONArray("pets") ?: JSONArray()
                (0 until arr.length()).mapNotNull { index ->
                    arr.optJSONObject(index)?.optString("name")?.takeIf { it.isNotBlank() }
                }
            } else {
                emptyList()
            }
            BackupPreview(
                petNames = names,
                encrypted = encrypted,
                familyPack = familyPack,
                inviteCode = inviteCode,
                exportedAt = root.optLong("exportedAt", 0L)
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun importBackup(
        text: String,
        password: String?,
        mode: ImportMode,
        joinRole: FamilyRole = FamilyRole.OWNER
    ): ImportOutcome = withContext(Dispatchers.IO) {
        val root = try {
            JSONObject(text)
        } catch (_: Exception) {
            return@withContext ImportOutcome.Failure(null)
        }
        if (root.optString("format") != FORMAT) return@withContext ImportOutcome.Failure(null)

        val payload: JSONObject = if (root.optBoolean("encrypted", false)) {
            val pwd = password.orEmpty()
            if (pwd.isBlank()) return@withContext ImportOutcome.WrongPassword
            decryptPayload(root, pwd) ?: return@withContext ImportOutcome.WrongPassword
        } else {
            root.optJSONObject("payload") ?: return@withContext ImportOutcome.Failure(null)
        }

        val invite = if (root.has("inviteCode") && !root.isNull("inviteCode")) root.optString("inviteCode") else null
        try {
            ImportOutcome.Success(applyPayload(payload, mode, joinRole, root.optString("kind", KIND_FULL), invite))
        } catch (e: Exception) {
            ImportOutcome.Failure(e.message)
        }
    }

    private fun decryptPayload(root: JSONObject, password: String): JSONObject? {
        return try {
            val salt = Base64.decode(root.getString("salt"), Base64.DEFAULT)
            val iv = Base64.decode(root.getString("iv"), Base64.DEFAULT)
            val data = Base64.decode(root.getString("data"), Base64.DEFAULT)
            val iterations = root.optInt("iterations", PBKDF2_ITERATIONS)
            val kdf = root.optString("kdf", "PBKDF2WithHmacSHA256")
            val key = deriveKey(password, salt, iterations, kdf)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            val plain = cipher.doFinal(data)
            JSONObject(String(plain, Charsets.UTF_8))
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun applyPayload(
        payload: JSONObject,
        mode: ImportMode,
        joinRole: FamilyRole,
        kind: String,
        inviteCode: String?
    ): ImportSummary {
        val petsArr = payload.optJSONArray("pets") ?: JSONArray()
        val entriesArr = payload.optJSONArray("entries") ?: JSONArray()
        val remindersArr = payload.optJSONArray("reminders") ?: JSONArray()
        val membersArr = payload.optJSONArray("members") ?: JSONArray()
        val activityArr = payload.optJSONArray("activity") ?: JSONArray()
        val now = System.currentTimeMillis()

        if (mode == ImportMode.REPLACE) {
            petDao.deleteAll()
            familyDao.deleteAllMembers()
            familyDao.deleteAllActivity()
        }

        var petsAdded = 0
        var petsUpdated = 0
        var entriesAdded = 0
        var remindersAdded = 0
        var membersAdded = 0
        val importedIds = mutableListOf<Long>()
        val importedUids = mutableListOf<String>()
        val uidMap = mutableMapOf<String, Long>()

        // Pets
        for (i in 0 until petsArr.length()) {
            val obj = petsArr.optJSONObject(i) ?: continue
            val uid = obj.optString("uid").ifBlank { newUid() }
            val existing = petDao.findByUid(uid)
            if (existing != null) {
                // Keep the local device's role and photo; refresh the profile fields.
                val merged = existing.copy(
                    name = obj.optString("name", existing.name),
                    species = obj.optString("species", existing.species),
                    breed = obj.optString("breed", existing.breed),
                    gender = obj.optString("gender", existing.gender),
                    birthDate = optLong(obj, "birthDate") ?: existing.birthDate,
                    weightKg = optDouble(obj, "weightKg") ?: existing.weightKg,
                    adoptionDate = optLong(obj, "adoptionDate") ?: existing.adoptionDate,
                    notes = obj.optString("notes", existing.notes),
                    neutered = optBool(obj, "neutered") ?: existing.neutered,
                    coatColor = obj.optString("coatColor", existing.coatColor),
                    microchip = obj.optString("microchip", existing.microchip),
                    allergies = obj.optString("allergies", existing.allergies)
                )
                petDao.update(merged)
                uidMap[uid] = existing.id
                petsUpdated++
            } else {
                val entity = PetEntity(
                    id = 0,
                    name = obj.optString("name", "Pet"),
                    species = obj.optString("species", "DOG"),
                    breed = obj.optString("breed", ""),
                    gender = obj.optString("gender", "UNKNOWN"),
                    birthDate = optLong(obj, "birthDate"),
                    weightKg = optDouble(obj, "weightKg"),
                    avatarPath = null,
                    adoptionDate = optLong(obj, "adoptionDate"),
                    notes = obj.optString("notes", ""),
                    neutered = optBool(obj, "neutered"),
                    coatColor = obj.optString("coatColor", ""),
                    microchip = obj.optString("microchip", ""),
                    allergies = obj.optString("allergies", ""),
                    uid = uid,
                    localRole = if (joinRole == FamilyRole.VIEWER) FamilyRole.VIEWER.name else if (joinRole == FamilyRole.EDITOR) FamilyRole.EDITOR.name else FamilyRole.OWNER.name,
                    createdAt = obj.optLong("createdAt", now)
                )
                val newId = petDao.insert(entity)
                uidMap[uid] = newId
                petsAdded++
            }
            importedIds += uidMap.getValue(uid)
            importedUids += uid
        }

        // Health records
        for (i in 0 until entriesArr.length()) {
            val obj = entriesArr.optJSONObject(i) ?: continue
            val localPetId = uidMap[obj.optString("petUid")] ?: continue
            val uid = obj.optString("uid").ifBlank { newUid() }
            if (healthDao.findByUid(uid) != null) continue
            healthDao.insert(
                HealthEntryEntity(
                    id = 0,
                    petId = localPetId,
                    type = obj.optString("type", "MEAL"),
                    occurredAt = obj.optLong("occurredAt", now),
                    amount = optDouble(obj, "amount"),
                    note = obj.optString("note", ""),
                    imagePath = null,
                    isAbnormal = obj.optBoolean("isAbnormal", false),
                    uid = uid
                )
            )
            entriesAdded++
        }

        // Reminders: when both devices changed the same reminder, the later completion wins.
        for (i in 0 until remindersArr.length()) {
            val obj = remindersArr.optJSONObject(i) ?: continue
            val localPetId = uidMap[obj.optString("petUid")] ?: continue
            val uid = obj.optString("uid").ifBlank { newUid() }
            val backupLast = optLong(obj, "lastDoneAt")
            val existing = reminderDao.findByUid(uid)
            if (existing == null) {
                reminderDao.insert(
                    ReminderEntity(
                        id = 0,
                        petId = localPetId,
                        kind = obj.optString("kind", "CUSTOM"),
                        title = obj.optString("title", ""),
                        lastDoneAt = backupLast,
                        intervalDays = optInt(obj, "intervalDays"),
                        intervalHours = optInt(obj, "intervalHours"),
                        dose = obj.optString("dose", ""),
                        nextDueAt = obj.optLong("nextDueAt", now),
                        enabled = obj.optBoolean("enabled", true),
                        note = obj.optString("note", ""),
                        uid = uid
                    )
                )
                remindersAdded++
            } else if (backupLast != null && (existing.lastDoneAt == null || backupLast > existing.lastDoneAt)) {
                reminderDao.update(
                    existing.copy(
                        lastDoneAt = backupLast,
                        nextDueAt = obj.optLong("nextDueAt", existing.nextDueAt),
                        enabled = obj.optBoolean("enabled", existing.enabled),
                        dose = obj.optString("dose", existing.dose),
                        note = obj.optString("note", existing.note)
                    )
                )
            }
        }

        // Family members: matched by pet + name.
        for (i in 0 until membersArr.length()) {
            val obj = membersArr.optJSONObject(i) ?: continue
            val petUid = obj.optString("petUid")
            if (!uidMap.containsKey(petUid)) continue
            val name = obj.optString("name").trim()
            if (name.isEmpty()) continue
            val role = obj.optString("role", FamilyRole.EDITOR.name)
            val already = familyDao.listMembers(petUid).any { it.name.equals(name, ignoreCase = true) }
            if (!already) {
                familyDao.insertMember(
                    FamilyMemberEntity(
                        petUid = petUid,
                        name = name,
                        role = role,
                        addedAt = obj.optLong("addedAt", now)
                    )
                )
                membersAdded++
            }
        }

        // Activity log: identical entries (same time, actor, action and detail) are not duplicated.
        val knownActivity = mutableMapOf<String, MutableSet<String>>()
        for (i in 0 until activityArr.length()) {
            val obj = activityArr.optJSONObject(i) ?: continue
            val petUid = obj.optString("petUid")
            if (!uidMap.containsKey(petUid)) continue
            val at = obj.optLong("at", now)
            val actor = obj.optString("actor", "")
            val action = obj.optString("action", "note")
            val detail = obj.optString("detail", "")
            val seen = knownActivity.getOrPut(petUid) {
                familyDao.listAllActivity(petUid).map { activityKey(it.at, it.actor, it.action, it.detail) }.toMutableSet()
            }
            val key = activityKey(at, actor, action, detail)
            if (seen.add(key)) {
                familyDao.insertActivity(
                    ActivityEntity(petUid = petUid, actor = actor, action = action, detail = detail, at = at)
                )
            }
        }

        return ImportSummary(
            petsAdded = petsAdded,
            petsUpdated = petsUpdated,
            entriesAdded = entriesAdded,
            remindersAdded = remindersAdded,
            membersAdded = membersAdded,
            familyPack = kind == KIND_FAMILY,
            inviteCode = inviteCode,
            importedPetIds = importedIds,
            importedPetUids = importedUids
        )
    }

    private fun activityKey(at: Long, actor: String, action: String, detail: String): String =
        "$at|$actor|$action|$detail"

    // ---- Crypto helpers ----

    private fun deriveKey(password: String, salt: ByteArray, iterations: Int, algorithm: String): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
        return try {
            SecretKeyFactory.getInstance(algorithm).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun newUid(): String = UUID.randomUUID().toString().replace("-", "")

    private fun safeName(name: String): String =
        name.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "pet" }

    private fun stamp(): String = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

    private fun JSONObject.putNullable(key: String, value: Any?) {
        put(key, value ?: JSONObject.NULL)
    }

    companion object {
        const val FORMAT = "pet-health-manager-backup"
        const val BACKUP_VERSION = 2
        const val KIND_FULL = "full"
        const val KIND_FAMILY = "family"
        const val AUTO_WORK_NAME = "pet_health_auto_backup"
        private const val PBKDF2_ITERATIONS = 120_000
        private const val KEEP_AUTO_BACKUPS = 5
        const val MAX_BACKUP_BYTES = 25 * 1024 * 1024

        /** Six-character invite code derived from the pet uid, stable for the same pet. */
        fun inviteCode(petUid: String): String =
            String.format(Locale.US, "%06X", petUid.hashCode().toLong() and 0xFFFFFFL)

        fun setAutoBackupScheduled(context: Context, enabled: Boolean) {
            val workManager = WorkManager.getInstance(context)
            if (enabled) {
                val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(1, TimeUnit.DAYS)
                    .setConstraints(
                        Constraints.Builder()
                            .setRequiresBatteryNotLow(true)
                            .build()
                    )
                    .build()
                workManager.enqueueUniquePeriodicWork(
                    AUTO_WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    request
                )
            } else {
                workManager.cancelUniqueWork(AUTO_WORK_NAME)
            }
        }
    }
}

private fun optLong(obj: JSONObject, key: String): Long? =
    if (obj.has(key) && !obj.isNull(key)) obj.optLong(key) else null

private fun optDouble(obj: JSONObject, key: String): Double? =
    if (obj.has(key) && !obj.isNull(key)) obj.optDouble(key) else null

private fun optInt(obj: JSONObject, key: String): Int? =
    if (obj.has(key) && !obj.isNull(key)) obj.optInt(key) else null

private fun optBool(obj: JSONObject, key: String): Boolean? =
    if (obj.has(key) && !obj.isNull(key)) obj.optBoolean(key) else null

/** Opens the system share sheet for a backup file. */
fun shareBackupFile(context: Context, uri: Uri, fileName: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "application/json"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, fileName)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(send, AppLocale.f("Share %s", fileName)).apply {
        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(chooser)
    } catch (_: Exception) {
        // No share target available; the file is already saved in Downloads.
    }
}
