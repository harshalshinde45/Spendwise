package com.spendwise.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.spendwise.app.data.local.dao.BudgetDao
import com.spendwise.app.data.local.dao.GoalDao
import com.spendwise.app.data.local.dao.NotificationLogDao
import com.spendwise.app.data.local.dao.PendingDetectionDao
import com.spendwise.app.data.local.dao.SubscriptionDao
import com.spendwise.app.data.local.dao.TransactionDao
import com.spendwise.app.data.local.entity.BudgetEntity
import com.spendwise.app.data.local.entity.GoalEntity
import com.spendwise.app.data.local.entity.NotificationLogEntity
import com.spendwise.app.data.local.entity.PendingDetectionEntity
import com.spendwise.app.data.local.entity.SubscriptionEntity
import com.spendwise.app.data.local.entity.TransactionEntity
import com.spendwise.app.security.DatabaseKeyManager
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

/**
 * SpendWise Primary Offline-First Local Database.
 * Encrypted at rest with SQLCipher AES-256 using an Android Keystore-wrapped 256-bit passphrase.
 * Uses explicit non-destructive Room migrations so user financial history is never wiped on upgrade.
 */
@Database(
    entities = [
        TransactionEntity::class,
        BudgetEntity::class,
        PendingDetectionEntity::class,
        GoalEntity::class,
        SubscriptionEntity::class,
        NotificationLogEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class SpendWiseDatabase : RoomDatabase() {

    abstract fun transactionDao(): TransactionDao
    abstract fun budgetDao(): BudgetDao
    abstract fun pendingDetectionDao(): PendingDetectionDao
    abstract fun goalDao(): GoalDao
    abstract fun subscriptionDao(): SubscriptionDao
    abstract fun notificationLogDao(): NotificationLogDao

    suspend fun clearAllUserData(userId: String) {
        transactionDao().deleteAllForUser(userId)
        budgetDao().deleteAllForUser(userId)
        pendingDetectionDao().deleteAllForUser(userId)
        goalDao().deleteAllForUser(userId)
        subscriptionDao().deleteAllForUser(userId)
        notificationLogDao().deleteAllForUser(userId)
    }

    companion object {
        private const val ENCRYPTED_DB_NAME = "spendwise_encrypted_v3.db"
        private const val LEGACY_PLAINTEXT_DB_NAME = "spendwise_offline_first.db"

        @Volatile
        private var INSTANCE: SpendWiseDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE pending_detections ADD COLUMN confidenceScore REAL NOT NULL DEFAULT 0.9"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `goals` (
                        `clientId` TEXT NOT NULL,
                        `serverId` TEXT,
                        `userId` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `targetPaise` INTEGER NOT NULL,
                        `savedPaise` INTEGER NOT NULL,
                        `targetDate` TEXT NOT NULL,
                        `personalMessage` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        `isDeleted` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`clientId`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_goals_userId_createdAt` ON `goals` (`userId`, `createdAt`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `subscriptions` (
                        `clientId` TEXT NOT NULL,
                        `serverId` TEXT,
                        `userId` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `merchant` TEXT NOT NULL,
                        `amountPaise` INTEGER NOT NULL,
                        `billingCycle` TEXT NOT NULL,
                        `nextDueDate` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `isActive` INTEGER NOT NULL,
                        `autoDetected` INTEGER NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        `isDeleted` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`clientId`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_subscriptions_userId_nextDueDate` ON `subscriptions` (`userId`, `nextDueDate`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `notification_logs` (
                        `id` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `body` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `isRead` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notification_logs_userId_createdAt` ON `notification_logs` (`userId`, `createdAt`)")
            }
        }

        fun getInstance(context: Context): SpendWiseDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildEncryptedDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildEncryptedDatabase(appContext: Context): SpendWiseDatabase {
            System.loadLibrary("sqlcipher")
            val passphrase = DatabaseKeyManager.getOrCreatePassphrase(appContext)
            val factory = SupportOpenHelperFactory(passphrase)

            // Securely remove legacy unencrypted pre-v3 database file if present after cloud sync
            runCatching {
                val legacy = appContext.getDatabasePath(LEGACY_PLAINTEXT_DB_NAME)
                if (legacy.exists()) {
                    appContext.deleteDatabase(LEGACY_PLAINTEXT_DB_NAME)
                }
            }

            return Room.databaseBuilder(
                appContext,
                SpendWiseDatabase::class.java,
                ENCRYPTED_DB_NAME
            )
                .openHelperFactory(factory)
                .addMigrations(MIGRATION_1_2)
                .build()
        }
    }
}
