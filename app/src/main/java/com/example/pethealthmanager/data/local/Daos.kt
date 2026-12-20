package com.example.pethealthmanager.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts WHERE username = :username LIMIT 1")
    suspend fun find(username: String): AccountEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(account: AccountEntity)
}

@Dao
interface PetDao {
    @Query("SELECT * FROM pets ORDER BY createdAt ASC, id ASC")
    fun observeAll(): Flow<List<PetEntity>>

    @Query("SELECT * FROM pets ORDER BY createdAt ASC, id ASC")
    suspend fun listAll(): List<PetEntity>

    @Query("SELECT * FROM pets WHERE id = :id LIMIT 1")
    suspend fun find(id: Long): PetEntity?

    @Query("SELECT * FROM pets WHERE uid = :uid LIMIT 1")
    suspend fun findByUid(uid: String): PetEntity?

    @Insert
    suspend fun insert(pet: PetEntity): Long

    @Update
    suspend fun update(pet: PetEntity)

    @Query("DELETE FROM pets WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM pets")
    suspend fun deleteAll()

    @Query("UPDATE pets SET weightKg = :weightKg WHERE id = :id")
    suspend fun updateWeight(id: Long, weightKg: Double)

    @Query("UPDATE pets SET localRole = :role WHERE uid = :uid")
    suspend fun updateLocalRole(uid: String, role: String)
}

@Dao
interface HealthDao {
    @Query("SELECT * FROM health_entries WHERE petId = :petId ORDER BY occurredAt DESC")
    fun observeForPet(petId: Long): Flow<List<HealthEntryEntity>>

    @Query("SELECT * FROM health_entries WHERE petId = :petId ORDER BY occurredAt DESC")
    suspend fun listForPet(petId: Long): List<HealthEntryEntity>

    @Query("SELECT * FROM health_entries ORDER BY occurredAt DESC")
    suspend fun listAll(): List<HealthEntryEntity>

    @Query("SELECT * FROM health_entries WHERE uid = :uid LIMIT 1")
    suspend fun findByUid(uid: String): HealthEntryEntity?

    @Insert
    suspend fun insert(entry: HealthEntryEntity): Long

    @Query("DELETE FROM health_entries WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders ORDER BY nextDueAt ASC")
    fun observeAll(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE petId = :petId ORDER BY nextDueAt ASC")
    fun observeForPet(petId: Long): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE petId = :petId ORDER BY nextDueAt ASC")
    suspend fun listForPet(petId: Long): List<ReminderEntity>

    @Query("SELECT * FROM reminders ORDER BY nextDueAt ASC")
    suspend fun listAll(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE id = :id LIMIT 1")
    suspend fun find(id: Long): ReminderEntity?

    @Query("SELECT * FROM reminders WHERE uid = :uid LIMIT 1")
    suspend fun findByUid(uid: String): ReminderEntity?

    @Insert
    suspend fun insert(reminder: ReminderEntity): Long

    @Update
    suspend fun update(reminder: ReminderEntity)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface FamilyDao {
    @Query("SELECT * FROM family_members WHERE petUid = :petUid ORDER BY addedAt ASC, id ASC")
    fun observeMembers(petUid: String): Flow<List<FamilyMemberEntity>>

    @Query("SELECT * FROM family_members WHERE petUid = :petUid ORDER BY addedAt ASC, id ASC")
    suspend fun listMembers(petUid: String): List<FamilyMemberEntity>

    @Query("SELECT * FROM family_members WHERE id = :id LIMIT 1")
    suspend fun findMember(id: Long): FamilyMemberEntity?

    @Insert
    suspend fun insertMember(member: FamilyMemberEntity): Long

    @Query("UPDATE family_members SET role = :role WHERE id = :id")
    suspend fun updateMemberRole(id: Long, role: String)

    @Query("DELETE FROM family_members WHERE id = :id")
    suspend fun deleteMember(id: Long)

    @Query("DELETE FROM family_members WHERE petUid = :petUid")
    suspend fun deleteMembersForPet(petUid: String)

    @Query("SELECT * FROM family_members")
    suspend fun listAllMembers(): List<FamilyMemberEntity>

    @Query("DELETE FROM family_members")
    suspend fun deleteAllMembers()

    @Query("SELECT * FROM activity_log WHERE petUid = :petUid ORDER BY at DESC, id DESC LIMIT :limit")
    fun observeActivity(petUid: String, limit: Int): Flow<List<ActivityEntity>>

    @Query("SELECT * FROM activity_log WHERE petUid = :petUid ORDER BY at DESC, id DESC LIMIT :limit")
    suspend fun listActivity(petUid: String, limit: Int): List<ActivityEntity>

    @Query("SELECT * FROM activity_log WHERE petUid = :petUid ORDER BY at DESC, id DESC")
    suspend fun listAllActivity(petUid: String): List<ActivityEntity>

    @Insert
    suspend fun insertActivity(activity: ActivityEntity): Long

    @Query("DELETE FROM activity_log WHERE petUid = :petUid")
    suspend fun deleteActivityForPet(petUid: String)

    @Query("DELETE FROM activity_log")
    suspend fun deleteAllActivity()
}

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_messages ORDER BY at ASC, id ASC")
    fun observeAll(): Flow<List<ChatMessageEntity>>

    @Insert
    suspend fun insert(message: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages")
    suspend fun clear()
}
