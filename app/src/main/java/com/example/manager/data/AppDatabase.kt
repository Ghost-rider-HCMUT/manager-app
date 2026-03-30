package com.example.manager.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [Trip::class, AdditionalExpense::class, FuelAgent::class, FuelHistory::class, AgentPayment::class], version = 11, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tripDao(): TripDao
    abstract fun additionalExpenseDao(): AdditionalExpenseDao
    abstract fun fuelAgentDao(): FuelAgentDao
    abstract fun fuelHistoryDao(): FuelHistoryDao
    abstract fun agentPaymentDao(): AgentPaymentDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE trips ADD COLUMN income REAL NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE trips ADD COLUMN currency TEXT NOT NULL DEFAULT 'VND'")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE trips ADD COLUMN incomeCurrency TEXT NOT NULL DEFAULT 'VND'")
                database.execSQL("ALTER TABLE trips ADD COLUMN driverFeeCurrency TEXT NOT NULL DEFAULT 'VND'")
                database.execSQL("ALTER TABLE trips ADD COLUMN fuelCurrency TEXT NOT NULL DEFAULT 'VND'")
                database.execSQL("ALTER TABLE trips ADD COLUMN repairCurrency TEXT NOT NULL DEFAULT 'VND'")
                database.execSQL("ALTER TABLE trips ADD COLUMN otherCurrency TEXT NOT NULL DEFAULT 'VND'")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE trips ADD COLUMN initialExpense REAL NOT NULL DEFAULT 0")
                database.execSQL("ALTER TABLE trips ADD COLUMN initialExpenseCurrency TEXT NOT NULL DEFAULT 'VND'")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE trips ADD COLUMN driverName2 TEXT")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `additional_expenses` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `date` INTEGER NOT NULL,
                        `truckName` TEXT NOT NULL,
                        `amount` REAL NOT NULL,
                        `reason` TEXT NOT NULL,
                        `currency` TEXT NOT NULL,
                        `month` INTEGER NOT NULL,
                        `year` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE trips ADD COLUMN repairNote TEXT")
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE trips ADD COLUMN fuelAgent TEXT")
                database.execSQL("CREATE TABLE IF NOT EXISTS `fuel_agents` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL)")
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `fuel_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `agentName` TEXT NOT NULL,
                        `truckName` TEXT NOT NULL,
                        `date` INTEGER NOT NULL,
                        `amount` REAL NOT NULL,
                        `currency` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `agent_payments` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `agentName` TEXT NOT NULL,
                        `date` INTEGER NOT NULL,
                        `amount` REAL NOT NULL,
                        `note` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            var instance = INSTANCE
            if (instance == null) {
                synchronized(this) {
                    instance = INSTANCE
                    if (instance == null) {
                        instance = Room.databaseBuilder(
                            context.applicationContext,
                            AppDatabase::class.java,
                            "truck_manager_db"
                        ).addMigrations(
                            MIGRATION_1_2,
                            MIGRATION_2_3,
                            MIGRATION_3_4,
                            MIGRATION_4_5,
                            MIGRATION_5_6,
                            MIGRATION_6_7,
                            MIGRATION_7_8,
                            MIGRATION_8_9,
                            MIGRATION_9_10,
                            MIGRATION_10_11
                        )
                            .build()
                        INSTANCE = instance!!
                    }
                }
            }
            return instance!!
        }
    }
}
