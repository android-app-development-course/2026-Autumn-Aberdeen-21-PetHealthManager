package com.example.pethealthmanager.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AccountEntity::class,
        PetEntity::class,
        HealthEntryEntity::class,
        ReminderEntity::class,
        FamilyMemberEntity::class,
        ActivityEntity::class,
        ChatMessageEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class PetHealthDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun petDao(): PetDao
    abstract fun healthDao(): HealthDao
    abstract fun reminderDao(): ReminderDao
    abstract fun familyDao(): FamilyDao
    abstract fun chatDao(): ChatDao

    companion object {
        /**
         * Version 2 adds stable uids for backup / family sharing, the local
         * role of this device, family members, the activity log and AI chat.
         * Existing rows get a random uid so they can be shared right away.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `pets` ADD COLUMN `uid` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `pets` ADD COLUMN `localRole` TEXT NOT NULL DEFAULT 'OWNER'")
                db.execSQL("ALTER TABLE `health_entries` ADD COLUMN `uid` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `reminders` ADD COLUMN `uid` TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE `pets` SET `uid` = lower(hex(randomblob(16))) WHERE `uid` = ''")
                db.execSQL("UPDATE `health_entries` SET `uid` = lower(hex(randomblob(16))) WHERE `uid` = ''")
                db.execSQL("UPDATE `reminders` SET `uid` = lower(hex(randomblob(16))) WHERE `uid` = ''")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `family_members` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`petUid` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                        "`role` TEXT NOT NULL, `addedAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `activity_log` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`petUid` TEXT NOT NULL, `actor` TEXT NOT NULL, " +
                        "`action` TEXT NOT NULL, `detail` TEXT NOT NULL, `at` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `chat_messages` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`fromUser` INTEGER NOT NULL, `text` TEXT NOT NULL, `at` INTEGER NOT NULL)"
                )
            }
        }
    }
}
