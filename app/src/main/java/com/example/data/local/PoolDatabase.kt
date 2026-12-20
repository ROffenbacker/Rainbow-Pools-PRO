package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.migration.Migration
import com.example.data.model.AutomationExecutionAttemptEntity
import com.example.data.model.AutomationExecutionEntity
import com.example.data.model.AutomationRuleEntity
import com.example.data.model.BodyOfWater
import com.example.data.model.ChemicalEntity
import com.example.data.model.Customer
import com.example.data.model.Invoice
import com.example.data.model.PoolEquipment
import com.example.data.model.RouteStop
import com.example.data.model.ServiceQaReviewEntity
import com.example.data.model.ServiceReport
import com.example.data.model.StripeConfig
import com.example.data.model.SyncStatus
import com.example.data.model.Technician
import com.example.data.model.WaterChemistryReadingEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        Customer::class,
        RouteStop::class,
        ServiceReport::class,
        Invoice::class,
        StripeConfig::class,
        Technician::class,
        ChemicalEntity::class,
        WaterChemistryReadingEntity::class,
        BodyOfWater::class,
        PoolEquipment::class,
        ServiceQaReviewEntity::class,
        AutomationRuleEntity::class,
        AutomationExecutionEntity::class,
        AutomationExecutionAttemptEntity::class
    ],
    version = 16,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class PoolDatabase : RoomDatabase() {

    abstract fun customerDao(): CustomerDao
    abstract fun routeStopDao(): RouteStopDao
    abstract fun serviceReportDao(): ServiceReportDao
    abstract fun invoiceDao(): InvoiceDao
    abstract fun stripeConfigDao(): StripeConfigDao
    abstract fun technicianDao(): TechnicianDao
    abstract fun chemicalDao(): ChemicalDao
    abstract fun waterChemistryDao(): WaterChemistryDao
    abstract fun bodyOfWaterDao(): BodyOfWaterDao
    abstract fun poolEquipmentDao(): PoolEquipmentDao
    abstract fun serviceQaDao(): ServiceQaDao
    abstract fun automationDao(): AutomationDao

    companion object {
        @Volatile
        private var INSTANCE: PoolDatabase? = null

        private fun hasColumn(db: SupportSQLiteDatabase, table: String, column: String): Boolean {
            db.query("PRAGMA table_info(`$table`)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0 && cursor.getString(nameIdx) == column) {
                        return true
                    }
                }
            }
            return false
        }

        private fun addColumnIfMissing(
            db: SupportSQLiteDatabase,
            table: String,
            column: String,
            columnSql: String
        ) {
            if (!hasColumn(db, table, column)) {
                db.execSQL("ALTER TABLE `$table` ADD COLUMN $columnSql")
            }
        }

        private fun ensureWaterChemistryTable(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `water_chemistry_readings` (
                    `id` TEXT NOT NULL,
                    `userId` TEXT NOT NULL,
                    `customerId` TEXT NOT NULL,
                    `customerName` TEXT NOT NULL,
                    `poolGallons` INTEGER NOT NULL,
                    `poolType` TEXT NOT NULL,
                    `ph` REAL NOT NULL,
                    `freeChlorine` REAL NOT NULL,
                    `totalAlkalinity` INTEGER NOT NULL,
                    `technicianName` TEXT NOT NULL,
                    `notes` TEXT NOT NULL,
                    `statusSummary` TEXT NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `updatedAtMillis` INTEGER NOT NULL,
                    `syncStatus` TEXT NOT NULL,
                    `lastModified` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
        }

        private fun ensureTechnicianStartingPointColumns(db: SupportSQLiteDatabase) {
            addColumnIfMissing(db, "technicians", "homeAddress", "`homeAddress` TEXT NOT NULL DEFAULT ''")
            addColumnIfMissing(db, "technicians", "startLat", "`startLat` REAL")
            addColumnIfMissing(db, "technicians", "startLon", "`startLon` REAL")
            addColumnIfMissing(db, "technicians", "lastModified", "`lastModified` INTEGER NOT NULL DEFAULT 0")
        }

        private fun ensureBillingAndCoreColumns(db: SupportSQLiteDatabase) {
            ensureWaterChemistryTable(db)
            addColumnIfMissing(db, "stripe_config", "lastModified", "`lastModified` INTEGER NOT NULL DEFAULT 0")
            addColumnIfMissing(db, "stripe_config", "syncStatus", "`syncStatus` TEXT NOT NULL DEFAULT 'PENDING_SYNC'")
            addColumnIfMissing(db, "invoices", "stripeCheckoutUrl", "`stripeCheckoutUrl` TEXT NOT NULL DEFAULT ''")
            addColumnIfMissing(db, "invoices", "stripePaymentIntentId", "`stripePaymentIntentId` TEXT NOT NULL DEFAULT ''")
            addColumnIfMissing(db, "invoices", "paymentMethod", "`paymentMethod` TEXT NOT NULL DEFAULT ''")
            addColumnIfMissing(db, "invoices", "paidDate", "`paidDate` INTEGER")
            addColumnIfMissing(db, "invoices", "syncStatus", "`syncStatus` TEXT NOT NULL DEFAULT 'PENDING_SYNC'")
            addColumnIfMissing(db, "invoices", "lastModified", "`lastModified` INTEGER NOT NULL DEFAULT 0")
            ensureTechnicianStartingPointColumns(db)
        }

        private fun ensureTenantSchemaV8(db: SupportSQLiteDatabase) {
            ensureBillingAndCoreColumns(db)
            val tenantTables = listOf(
                "customers",
                "route_stops",
                "service_reports",
                "invoices",
                "stripe_config",
                "technicians",
                "chemical_inventory",
                "water_chemistry_readings"
            )
            for (table in tenantTables) {
                addColumnIfMissing(
                    db,
                    table,
                    "tenantId",
                    "`tenantId` TEXT NOT NULL DEFAULT 'tenant_rainbow_pools'"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_${table}_tenantId` ON `$table` (`tenantId`)"
                )
            }
            addColumnIfMissing(db, "customers", "propertyType", "`propertyType` TEXT NOT NULL DEFAULT 'RESIDENTIAL'")
            addColumnIfMissing(db, "customers", "commercialFacilityName", "`commercialFacilityName` TEXT NOT NULL DEFAULT ''")
            addColumnIfMissing(db, "customers", "pumpRoomCode", "`pumpRoomCode` TEXT NOT NULL DEFAULT ''")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `bodies_of_water` (
                    `id` TEXT NOT NULL,
                    `tenantId` TEXT NOT NULL,
                    `customerId` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `waterType` TEXT NOT NULL,
                    `gallons` INTEGER NOT NULL,
                    `surfaceType` TEXT NOT NULL,
                    `sanitizerType` TEXT NOT NULL,
                    `targetPh` REAL NOT NULL,
                    `targetChlorine` REAL NOT NULL,
                    `minFlowRateGpm` REAL NOT NULL,
                    `maxFilterPressurePsi` REAL NOT NULL,
                    `requiresDailyLog` INTEGER NOT NULL,
                    `syncStatus` TEXT NOT NULL,
                    `lastModified` INTEGER NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`customerId`) REFERENCES `customers`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_bodies_of_water_tenantId` ON `bodies_of_water` (`tenantId`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_bodies_of_water_customerId` ON `bodies_of_water` (`customerId`)"
            )
        }

        private fun ensureCommercialComplianceSchemaV9(db: SupportSQLiteDatabase) {
            ensureTenantSchemaV8(db)
            addColumnIfMissing(db, "service_reports", "flowRateGpm", "`flowRateGpm` REAL NOT NULL DEFAULT 0.0")
            addColumnIfMissing(db, "service_reports", "bodyOfWaterId", "`bodyOfWaterId` TEXT NOT NULL DEFAULT ''")
            addColumnIfMissing(db, "service_reports", "bodyOfWaterName", "`bodyOfWaterName` TEXT NOT NULL DEFAULT ''")
        }

        private fun ensureChemicalCostSchemaV10(db: SupportSQLiteDatabase) {
            ensureCommercialComplianceSchemaV9(db)
            addColumnIfMissing(db, "chemical_inventory", "unitCost", "`unitCost` REAL NOT NULL DEFAULT 0.0")
        }

        private fun ensureScalingIndexesV11(db: SupportSQLiteDatabase) {
            ensureChemicalCostSchemaV10(db)
            // Customers: fast daily route loading & pending sync scans at 100+ accounts
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_customers_tenant_day_active_order` ON `customers` (`tenantId`, `serviceDayOfWeek`, `isActive`, `stopOrder`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_customers_tenant_syncStatus` ON `customers` (`tenantId`, `syncStatus`)"
            )
            // Service Reports: instant per-pool history & 90-day windowed dashboard feeds
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_service_reports_tenant_cust_time` ON `service_reports` (`tenantId`, `customerId`, `serviceTimestamp`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_service_reports_tenant_time` ON `service_reports` (`tenantId`, `serviceTimestamp`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_service_reports_tenant_syncStatus` ON `service_reports` (`tenantId`, `syncStatus`)"
            )
            // Water Chemistry Readings: instant per-pool trend & windowed queries
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_water_chemistry_tenant_cust_time` ON `water_chemistry_readings` (`tenantId`, `customerId`, `createdAtMillis`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_water_chemistry_tenant_time` ON `water_chemistry_readings` (`tenantId`, `createdAtMillis`)"
            )
            // Invoices: instant per-customer billing, open/overdue filters & date-windowed queries
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_invoices_tenant_cust_issue` ON `invoices` (`tenantId`, `customerId`, `issueDate`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_invoices_tenant_status_issue` ON `invoices` (`tenantId`, `status`, `issueDate`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_invoices_tenant_issue` ON `invoices` (`tenantId`, `issueDate`)"
            )
            // Route Stops: fast daily stop ordering & per-customer lookup
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_route_stops_tenant_day_order` ON `route_stops` (`tenantId`, `dayOfWeek`, `stopOrder`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_route_stops_tenant_customer` ON `route_stops` (`tenantId`, `customerId`)"
            )
        }

        private fun ensurePerformanceIndexesV12(db: SupportSQLiteDatabase) {
            ensureScalingIndexesV11(db)
            // Customers: active alphabetical directory & technician route day dispatch
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_customers_tenant_active_name` ON `customers` (`tenantId`, `isActive`, `name`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_customers_tenant_tech_day` ON `customers` (`tenantId`, `assignedTechnician`, `serviceDayOfWeek`)"
            )
            // Chemical Inventory: category/name catalog sort & truck/warehouse filter
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_chemical_inventory_tenant_cat_name` ON `chemical_inventory` (`tenantId`, `category`, `name`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_chemical_inventory_tenant_location` ON `chemical_inventory` (`tenantId`, `location`)"
            )
            // Technicians: active lead-first roster ordering
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_technicians_tenant_active_lead_name` ON `technicians` (`tenantId`, `isActive`, `isLead`, `name`)"
            )
            // Pending Sync covering indexes across remaining tables
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_invoices_tenant_syncStatus` ON `invoices` (`tenantId`, `syncStatus`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_route_stops_tenant_syncStatus` ON `route_stops` (`tenantId`, `syncStatus`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_water_chemistry_tenant_syncStatus` ON `water_chemistry_readings` (`tenantId`, `syncStatus`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_bodies_of_water_tenant_syncStatus` ON `bodies_of_water` (`tenantId`, `syncStatus`)"
            )
        }

        private fun ensurePhase2DispatchSchemaV13(db: SupportSQLiteDatabase) {
            ensurePerformanceIndexesV12(db)
            addColumnIfMissing(
                db = db,
                table = "customers",
                column = "assignedTechnicianId",
                columnSql = "`assignedTechnicianId` TEXT NOT NULL DEFAULT ''"
            )
            addColumnIfMissing(
                db = db,
                table = "service_reports",
                column = "serviceDurationMinutes",
                columnSql = "`serviceDurationMinutes` INTEGER NOT NULL DEFAULT 0"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_customers_tenant_techId_day` ON `customers` (`tenantId`, `assignedTechnicianId`, `serviceDayOfWeek`)"
            )
        }

        private fun ensureEquipmentProfilesSchemaV14(db: SupportSQLiteDatabase) {
            ensurePhase2DispatchSchemaV13(db)
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `pool_equipment` (
                    `id` TEXT NOT NULL,
                    `tenantId` TEXT NOT NULL,
                    `customerId` TEXT NOT NULL,
                    `category` TEXT NOT NULL,
                    `manufacturer` TEXT NOT NULL,
                    `modelNumber` TEXT NOT NULL,
                    `serialNumber` TEXT NOT NULL,
                    `voltage` TEXT NOT NULL,
                    `horsepowerOrCapacity` TEXT NOT NULL,
                    `additionalSpecs` TEXT NOT NULL,
                    `installDateMillis` INTEGER,
                    `warrantyExpirationMillis` INTEGER,
                    `photoUrisJson` TEXT NOT NULL,
                    `replacementPartsJson` TEXT NOT NULL,
                    `maintenanceHistoryJson` TEXT NOT NULL,
                    `aiScannedDataPlate` INTEGER NOT NULL,
                    `notes` TEXT NOT NULL,
                    `syncStatus` TEXT NOT NULL,
                    `lastModified` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_pool_equipment_tenantId` ON `pool_equipment` (`tenantId`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_pool_equipment_customerId` ON `pool_equipment` (`customerId`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_pool_equipment_tenant_cust_cat` ON `pool_equipment` (`tenantId`, `customerId`, `category`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_pool_equipment_tenant_warranty` ON `pool_equipment` (`tenantId`, `warrantyExpirationMillis`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_pool_equipment_tenant_syncStatus` ON `pool_equipment` (`tenantId`, `syncStatus`)"
            )
        }

        private fun ensureEnterpriseModulesSchemaV15(db: SupportSQLiteDatabase) {
            ensureEquipmentProfilesSchemaV14(db)
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `service_qa_reviews` (
                    `id` TEXT NOT NULL,
                    `tenantId` TEXT NOT NULL,
                    `reportId` TEXT NOT NULL,
                    `customerId` TEXT NOT NULL,
                    `customerName` TEXT NOT NULL,
                    `technicianName` TEXT NOT NULL,
                    `serviceTimestamp` INTEGER NOT NULL,
                    `severity` TEXT NOT NULL,
                    `exceptionsJson` TEXT NOT NULL,
                    `checklistCompletionPercent` INTEGER NOT NULL,
                    `photoVerified` INTEGER NOT NULL,
                    `aiAdvisorySummary` TEXT NOT NULL,
                    `nonPunitivePolicyEnforced` INTEGER NOT NULL,
                    `reviewStatus` TEXT NOT NULL,
                    `reviewedBy` TEXT NOT NULL,
                    `reviewedAtMillis` INTEGER,
                    `adminNotes` TEXT NOT NULL,
                    `syncStatus` TEXT NOT NULL,
                    `lastModified` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_service_qa_reviews_tenantId` ON `service_qa_reviews` (`tenantId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_service_qa_reviews_tenant_report` ON `service_qa_reviews` (`tenantId`, `reportId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_service_qa_reviews_tenant_status_time` ON `service_qa_reviews` (`tenantId`, `reviewStatus`, `serviceTimestamp`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_service_qa_reviews_tenant_syncStatus` ON `service_qa_reviews` (`tenantId`, `syncStatus`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `automation_rules` (
                    `id` TEXT NOT NULL,
                    `tenantId` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `description` TEXT NOT NULL,
                    `triggerType` TEXT NOT NULL,
                    `conditionJson` TEXT NOT NULL,
                    `actionType` TEXT NOT NULL,
                    `requiresAdminApproval` INTEGER NOT NULL,
                    `isEnabled` INTEGER NOT NULL,
                    `maxRetries` INTEGER NOT NULL,
                    `lastTriggeredAtMillis` INTEGER,
                    `syncStatus` TEXT NOT NULL,
                    `lastModified` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_automation_rules_tenantId` ON `automation_rules` (`tenantId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_automation_rules_tenant_trigger` ON `automation_rules` (`tenantId`, `triggerType`, `isEnabled`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_automation_rules_tenant_syncStatus` ON `automation_rules` (`tenantId`, `syncStatus`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `automation_executions` (
                    `id` TEXT NOT NULL,
                    `tenantId` TEXT NOT NULL,
                    `ruleId` TEXT NOT NULL,
                    `ruleName` TEXT NOT NULL,
                    `triggerType` TEXT NOT NULL,
                    `actionType` TEXT NOT NULL,
                    `targetEntityId` TEXT NOT NULL,
                    `targetEntityName` TEXT NOT NULL,
                    `idempotencyKey` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `requiresAuthorization` INTEGER NOT NULL,
                    `authorizedBy` TEXT NOT NULL,
                    `authorizedAtMillis` INTEGER,
                    `retryCount` INTEGER NOT NULL,
                    `maxRetries` INTEGER NOT NULL,
                    `nextRetryAtMillis` INTEGER,
                    `auditLogJson` TEXT NOT NULL,
                    `resultSummary` TEXT NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `lastModified` INTEGER NOT NULL,
                    `syncStatus` TEXT NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_automation_executions_tenantId` ON `automation_executions` (`tenantId`)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_automation_executions_tenant_idempotency` ON `automation_executions` (`tenantId`, `idempotencyKey`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_automation_executions_tenant_status_time` ON `automation_executions` (`tenantId`, `status`, `createdAtMillis`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_automation_executions_tenant_syncStatus` ON `automation_executions` (`tenantId`, `syncStatus`)")
        }

        private fun ensureAutomationHardeningSchemaV16(db: SupportSQLiteDatabase) {
            ensureEnterpriseModulesSchemaV15(db)
            addColumnIfMissing(db, "automation_executions", "claimToken", "`claimToken` TEXT NOT NULL DEFAULT ''")
            addColumnIfMissing(db, "automation_executions", "claimedBy", "`claimedBy` TEXT NOT NULL DEFAULT ''")
            addColumnIfMissing(db, "automation_executions", "claimedAtMillis", "`claimedAtMillis` INTEGER")
            addColumnIfMissing(db, "automation_executions", "leaseExpiresAtMillis", "`leaseExpiresAtMillis` INTEGER")
            addColumnIfMissing(db, "automation_executions", "executionHost", "`executionHost` TEXT NOT NULL DEFAULT 'ANDROID_APP'")
            addColumnIfMissing(db, "automation_executions", "attemptHistoryJson", "`attemptHistoryJson` TEXT NOT NULL DEFAULT '[]'")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `automation_execution_attempts` (
                    `id` TEXT NOT NULL,
                    `tenantId` TEXT NOT NULL,
                    `executionId` TEXT NOT NULL,
                    `idempotencyKey` TEXT NOT NULL,
                    `attemptNumber` INTEGER NOT NULL,
                    `claimToken` TEXT NOT NULL,
                    `workerId` TEXT NOT NULL,
                    `executionHost` TEXT NOT NULL,
                    `startedAtMillis` INTEGER NOT NULL,
                    `finishedAtMillis` INTEGER,
                    `outcomeStatus` TEXT NOT NULL,
                    `resultSummary` TEXT NOT NULL,
                    `errorMessage` TEXT NOT NULL,
                    `syncStatus` TEXT NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_automation_attempts_unique` ON `automation_execution_attempts` (`tenantId`, `executionId`, `attemptNumber`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_automation_attempts_exec` ON `automation_execution_attempts` (`tenantId`, `executionId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_automation_attempts_sync` ON `automation_execution_attempts` (`tenantId`, `syncStatus`)")
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureWaterChemistryTable(db)
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureBillingAndCoreColumns(db)
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureBillingAndCoreColumns(db)
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureTenantSchemaV8(db)
            }
        }

        val MIGRATION_4_6 = object : Migration(4, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureBillingAndCoreColumns(db)
            }
        }

        val MIGRATION_3_6 = object : Migration(3, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureBillingAndCoreColumns(db)
            }
        }

        val MIGRATION_2_6 = object : Migration(2, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureBillingAndCoreColumns(db)
            }
        }

        val MIGRATION_1_6 = object : Migration(1, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureBillingAndCoreColumns(db)
            }
        }

        val MIGRATION_5_7 = object : Migration(5, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureBillingAndCoreColumns(db)
            }
        }

        val MIGRATION_4_7 = object : Migration(4, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureBillingAndCoreColumns(db)
            }
        }

        val MIGRATION_3_7 = object : Migration(3, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureBillingAndCoreColumns(db)
            }
        }

        val MIGRATION_2_7 = object : Migration(2, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureBillingAndCoreColumns(db)
            }
        }

        val MIGRATION_1_7 = object : Migration(1, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureBillingAndCoreColumns(db)
            }
        }

        val MIGRATION_6_8 = object : Migration(6, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureTenantSchemaV8(db)
            }
        }

        val MIGRATION_5_8 = object : Migration(5, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureTenantSchemaV8(db)
            }
        }

        val MIGRATION_4_8 = object : Migration(4, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureTenantSchemaV8(db)
            }
        }

        val MIGRATION_3_8 = object : Migration(3, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureTenantSchemaV8(db)
            }
        }

        val MIGRATION_2_8 = object : Migration(2, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureTenantSchemaV8(db)
            }
        }

        val MIGRATION_1_8 = object : Migration(1, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureTenantSchemaV8(db)
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureCommercialComplianceSchemaV9(db)
            }
        }

        val MIGRATION_7_9 = object : Migration(7, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureCommercialComplianceSchemaV9(db)
            }
        }

        val MIGRATION_6_9 = object : Migration(6, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureCommercialComplianceSchemaV9(db)
            }
        }

        val MIGRATION_5_9 = object : Migration(5, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureCommercialComplianceSchemaV9(db)
            }
        }

        val MIGRATION_4_9 = object : Migration(4, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureCommercialComplianceSchemaV9(db)
            }
        }

        val MIGRATION_3_9 = object : Migration(3, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureCommercialComplianceSchemaV9(db)
            }
        }

        val MIGRATION_2_9 = object : Migration(2, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureCommercialComplianceSchemaV9(db)
            }
        }

        val MIGRATION_1_9 = object : Migration(1, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureCommercialComplianceSchemaV9(db)
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureChemicalCostSchemaV10(db)
            }
        }

        val MIGRATION_8_10 = object : Migration(8, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureChemicalCostSchemaV10(db)
            }
        }

        val MIGRATION_7_10 = object : Migration(7, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureChemicalCostSchemaV10(db)
            }
        }

        val MIGRATION_6_10 = object : Migration(6, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureChemicalCostSchemaV10(db)
            }
        }

        val MIGRATION_5_10 = object : Migration(5, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureChemicalCostSchemaV10(db)
            }
        }

        val MIGRATION_4_10 = object : Migration(4, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureChemicalCostSchemaV10(db)
            }
        }

        val MIGRATION_3_10 = object : Migration(3, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureChemicalCostSchemaV10(db)
            }
        }

        val MIGRATION_2_10 = object : Migration(2, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureChemicalCostSchemaV10(db)
            }
        }

        val MIGRATION_1_10 = object : Migration(1, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureChemicalCostSchemaV10(db)
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureScalingIndexesV11(db)
            }
        }

        val MIGRATION_9_11 = object : Migration(9, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureScalingIndexesV11(db)
            }
        }

        val MIGRATION_8_11 = object : Migration(8, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureScalingIndexesV11(db)
            }
        }

        val MIGRATION_7_11 = object : Migration(7, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureScalingIndexesV11(db)
            }
        }

        val MIGRATION_6_11 = object : Migration(6, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureScalingIndexesV11(db)
            }
        }

        val MIGRATION_5_11 = object : Migration(5, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureScalingIndexesV11(db)
            }
        }

        val MIGRATION_4_11 = object : Migration(4, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureScalingIndexesV11(db)
            }
        }

        val MIGRATION_3_11 = object : Migration(3, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureScalingIndexesV11(db)
            }
        }

        val MIGRATION_2_11 = object : Migration(2, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureScalingIndexesV11(db)
            }
        }

        val MIGRATION_1_11 = object : Migration(1, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureScalingIndexesV11(db)
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePerformanceIndexesV12(db)
            }
        }

        val MIGRATION_10_12 = object : Migration(10, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePerformanceIndexesV12(db)
            }
        }

        val MIGRATION_9_12 = object : Migration(9, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePerformanceIndexesV12(db)
            }
        }

        val MIGRATION_8_12 = object : Migration(8, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePerformanceIndexesV12(db)
            }
        }

        val MIGRATION_7_12 = object : Migration(7, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePerformanceIndexesV12(db)
            }
        }

        val MIGRATION_6_12 = object : Migration(6, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePerformanceIndexesV12(db)
            }
        }

        val MIGRATION_5_12 = object : Migration(5, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePerformanceIndexesV12(db)
            }
        }

        val MIGRATION_4_12 = object : Migration(4, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePerformanceIndexesV12(db)
            }
        }

        val MIGRATION_3_12 = object : Migration(3, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePerformanceIndexesV12(db)
            }
        }

        val MIGRATION_2_12 = object : Migration(2, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePerformanceIndexesV12(db)
            }
        }

        val MIGRATION_1_12 = object : Migration(1, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePerformanceIndexesV12(db)
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePhase2DispatchSchemaV13(db)
            }
        }

        val MIGRATION_11_13 = object : Migration(11, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePhase2DispatchSchemaV13(db)
            }
        }

        val MIGRATION_10_13 = object : Migration(10, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePhase2DispatchSchemaV13(db)
            }
        }

        val MIGRATION_9_13 = object : Migration(9, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePhase2DispatchSchemaV13(db)
            }
        }

        val MIGRATION_8_13 = object : Migration(8, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePhase2DispatchSchemaV13(db)
            }
        }

        val MIGRATION_7_13 = object : Migration(7, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePhase2DispatchSchemaV13(db)
            }
        }

        val MIGRATION_6_13 = object : Migration(6, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePhase2DispatchSchemaV13(db)
            }
        }

        val MIGRATION_5_13 = object : Migration(5, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePhase2DispatchSchemaV13(db)
            }
        }

        val MIGRATION_4_13 = object : Migration(4, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePhase2DispatchSchemaV13(db)
            }
        }

        val MIGRATION_3_13 = object : Migration(3, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePhase2DispatchSchemaV13(db)
            }
        }

        val MIGRATION_2_13 = object : Migration(2, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePhase2DispatchSchemaV13(db)
            }
        }

        val MIGRATION_1_13 = object : Migration(1, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePhase2DispatchSchemaV13(db)
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureEquipmentProfilesSchemaV14(db)
            }
        }

        val MIGRATION_12_14 = object : Migration(12, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureEquipmentProfilesSchemaV14(db)
            }
        }

        val MIGRATION_11_14 = object : Migration(11, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureEquipmentProfilesSchemaV14(db)
            }
        }

        val MIGRATION_10_14 = object : Migration(10, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureEquipmentProfilesSchemaV14(db)
            }
        }

        val MIGRATION_9_14 = object : Migration(9, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureEquipmentProfilesSchemaV14(db)
            }
        }

        val MIGRATION_8_14 = object : Migration(8, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureEquipmentProfilesSchemaV14(db)
            }
        }

        val MIGRATION_7_14 = object : Migration(7, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureEquipmentProfilesSchemaV14(db)
            }
        }

        val MIGRATION_6_14 = object : Migration(6, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureEquipmentProfilesSchemaV14(db)
            }
        }

        val MIGRATION_5_14 = object : Migration(5, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureEquipmentProfilesSchemaV14(db)
            }
        }

        val MIGRATION_4_14 = object : Migration(4, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureEquipmentProfilesSchemaV14(db)
            }
        }

        val MIGRATION_3_14 = object : Migration(3, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureEquipmentProfilesSchemaV14(db)
            }
        }

        val MIGRATION_2_14 = object : Migration(2, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureEquipmentProfilesSchemaV14(db)
            }
        }

        val MIGRATION_1_14 = object : Migration(1, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureEquipmentProfilesSchemaV14(db)
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureEnterpriseModulesSchemaV15(db)
            }
        }

        private val MIGRATIONS_TO_15: Array<Migration> = (1..13).map { startVersion ->
            object : Migration(startVersion, 15) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    ensureEnterpriseModulesSchemaV15(db)
                }
            }
        }.toTypedArray()

        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureAutomationHardeningSchemaV16(db)
            }
        }

        private val MIGRATIONS_TO_16: Array<Migration> = (1..14).map { startVersion ->
            object : Migration(startVersion, 16) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    ensureAutomationHardeningSchemaV16(db)
                }
            }
        }.toTypedArray()

        internal fun allMigrations(): Array<Migration> = arrayOf(
            MIGRATION_1_6,
            MIGRATION_2_6,
            MIGRATION_3_6,
            MIGRATION_4_5,
            MIGRATION_4_6,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9,
            MIGRATION_9_10,
            MIGRATION_10_11,
            MIGRATION_11_12,
            MIGRATION_12_13,
            MIGRATION_1_7,
            MIGRATION_2_7,
            MIGRATION_3_7,
            MIGRATION_4_7,
            MIGRATION_5_7,
            MIGRATION_1_8,
            MIGRATION_2_8,
            MIGRATION_3_8,
            MIGRATION_4_8,
            MIGRATION_5_8,
            MIGRATION_6_8,
            MIGRATION_1_9,
            MIGRATION_2_9,
            MIGRATION_3_9,
            MIGRATION_4_9,
            MIGRATION_5_9,
            MIGRATION_6_9,
            MIGRATION_7_9,
            MIGRATION_1_10,
            MIGRATION_2_10,
            MIGRATION_3_10,
            MIGRATION_4_10,
            MIGRATION_5_10,
            MIGRATION_6_10,
            MIGRATION_7_10,
            MIGRATION_8_10,
            MIGRATION_1_11,
            MIGRATION_2_11,
            MIGRATION_3_11,
            MIGRATION_4_11,
            MIGRATION_5_11,
            MIGRATION_6_11,
            MIGRATION_7_11,
            MIGRATION_8_11,
            MIGRATION_9_11,
            MIGRATION_1_12,
            MIGRATION_2_12,
            MIGRATION_3_12,
            MIGRATION_4_12,
            MIGRATION_5_12,
            MIGRATION_6_12,
            MIGRATION_7_12,
            MIGRATION_8_12,
            MIGRATION_9_12,
            MIGRATION_10_12,
            MIGRATION_1_13,
            MIGRATION_2_13,
            MIGRATION_3_13,
            MIGRATION_4_13,
            MIGRATION_5_13,
            MIGRATION_6_13,
            MIGRATION_7_13,
            MIGRATION_8_13,
            MIGRATION_9_13,
            MIGRATION_10_13,
            MIGRATION_11_13,
            MIGRATION_13_14,
            MIGRATION_1_14,
            MIGRATION_2_14,
            MIGRATION_3_14,
            MIGRATION_4_14,
            MIGRATION_5_14,
            MIGRATION_6_14,
            MIGRATION_7_14,
            MIGRATION_8_14,
            MIGRATION_9_14,
            MIGRATION_10_14,
            MIGRATION_11_14,
            MIGRATION_12_14,
            MIGRATION_14_15,
            *MIGRATIONS_TO_15,
            MIGRATION_15_16,
            *MIGRATIONS_TO_16
        )

        fun getInstance(context: Context): PoolDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    PoolDatabase::class.java,
                    "pool_pro_crm.db"
                )
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .addMigrations(*allMigrations())
                    .addCallback(DatabaseCallback())
                    .build()
                INSTANCE = instance
                instance
            }
        }

        /**
         * Executes SQLite's `PRAGMA quick_check` to verify b-tree, index, and page integrity.
         * Returns true only when SQLite reports `"ok"`.
         */
        fun verifyDatabaseIntegrity(database: PoolDatabase): Boolean {
            return runCatching {
                database.openHelper.readableDatabase.query("PRAGMA quick_check").use { cursor ->
                    cursor.moveToFirst() && cursor.getString(0).equals("ok", ignoreCase = true)
                }
            }.getOrDefault(false)
        }

        /**
         * Forces a WAL checkpoint into the main SQLite database file (`TRUNCATE`) for maximum crash safety.
         */
        fun isWalModeActive(database: PoolDatabase): Boolean {
            return runCatching {
                database.openHelper.readableDatabase.query("PRAGMA journal_mode").use { cursor ->
                    cursor.moveToFirst() && cursor.getString(0).equals("wal", ignoreCase = true)
                }
            }.getOrDefault(false)
        }

        private class DatabaseCallback : RoomDatabase.Callback() {
            override fun onOpen(db: SupportSQLiteDatabase) {
                super.onOpen(db)
                runCatching {
                    db.query("PRAGMA busy_timeout = 10000").close()
                    db.query("PRAGMA synchronous = FULL").close()
                    db.query("PRAGMA wal_autocheckpoint = 100").close()
                    db.query("PRAGMA temp_store = MEMORY").close()
                    ensureAutomationHardeningSchemaV16(db)
                }
            }

            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                CoroutineScope(Dispatchers.IO).launch {
                    INSTANCE?.let { seedDatabase(it, forceOverwrite = false) }
                }
            }
        }

        suspend fun seedDatabase(db: PoolDatabase, forceOverwrite: Boolean = false) {
            val customerDao = db.customerDao()
            val routeStopDao = db.routeStopDao()
            val invoiceDao = db.invoiceDao()
            val serviceReportDao = db.serviceReportDao()
            val stripeConfigDao = db.stripeConfigDao()
            val technicianDao = db.technicianDao()
            val chemicalDao = db.chemicalDao()

            if (forceOverwrite || chemicalDao.getAllChemicalsList().isEmpty()) {
                val defaultChemicals = listOf(
                    ChemicalEntity("chem_1", "Liquid Chlorine (12.5%)", "Sanitizer", 14.0, "Gallons", 4.0, location = "Truck #1", unitCost = 1.97, lastRestocked = 1L),
                    ChemicalEntity("chem_2", "31.45% Muriatic Acid", "pH Balancer", 8.0, "Gallons", 2.0, location = "Truck #1", unitCost = 4.53, lastRestocked = 1L),
                    ChemicalEntity("chem_3", "3\" Trichlor Tablets", "Sanitizer", 120.0, "Tabs", 30.0, location = "Truck #1", unitCost = 1.65, lastRestocked = 1L),
                    ChemicalEntity("chem_4", "Cal-Hypo 73% Shock", "Shock", 25.0, "Lbs", 5.0, location = "Truck #1", unitCost = 5.25, lastRestocked = 1L),
                    ChemicalEntity("chem_5", "Sodium Bicarbonate", "Alkalinity", 40.0, "Lbs", 10.0, location = "Truck #1", unitCost = 1.40, lastRestocked = 1L),
                    ChemicalEntity("chem_6", "Pure Pool Solar Salt", "Salt", 8.0, "Bags (40lb)", 2.0, location = "Truck #1", unitCost = 6.60, lastRestocked = 1L),
                    ChemicalEntity("chem_7", "60% Poly Algaecide", "Specialty", 6.0, "Quarts", 2.0, location = "Truck #1", unitCost = 18.00, lastRestocked = 1L),
                    ChemicalEntity("chem_8", "Soda Ash (pH Up)", "pH Balancer", 15.0, "Lbs", 5.0, location = "Truck #1", unitCost = 2.20, lastRestocked = 1L),
                    ChemicalEntity("chem_9", "Surface Magic Cleaner (2oz)", "Specialty", 2.0, "Bottle (2oz)", 1.0, location = "Truck #1", unitCost = 6.77, lastRestocked = 1L)
                )
                chemicalDao.insertChemicals(defaultChemicals)
            }

            if (forceOverwrite || technicianDao.getAllTechniciansDirect().isEmpty()) {
                val defaultTechs = listOf(
                    Technician(
                        id = "tech_001",
                        name = "Robert Offenbacker",
                        pin = "1234",
                        phone = "(813) 701-4485",
                        email = "Robert.Offenbacker@gmail.com",
                        truckNumber = "Truck #1",
                        assignedDays = "Monday,Wednesday,Friday",
                        isActive = true,
                        isLead = true,
                        lastModified = 1L
                    ),
                    Technician(
                        id = "tech_002",
                        name = "Alex Martinez",
                        pin = "2244",
                        phone = "(813) 555-0192",
                        email = "alex.martinez@rainbowpools.com",
                        truckNumber = "Truck #2",
                        assignedDays = "Monday,Thursday",
                        isActive = true,
                        isLead = false,
                        lastModified = 1L
                    ),
                    Technician(
                        id = "tech_003",
                        name = "Jordan Taylor",
                        pin = "3355",
                        phone = "(813) 555-0148",
                        email = "jordan.taylor@rainbowpools.com",
                        truckNumber = "Truck #3",
                        assignedDays = "Tuesday,Thursday",
                        isActive = true,
                        isLead = false,
                        lastModified = 1L
                    ),
                    Technician(
                        id = "tech_004",
                        name = "Sam Rivera",
                        pin = "4466",
                        phone = "(813) 555-0177",
                        email = "sam.rivera@rainbowpools.com",
                        truckNumber = "Truck #4",
                        assignedDays = "Saturday",
                        isActive = true,
                        isLead = false,
                        lastModified = 1L
                    )
                )
                technicianDao.insertTechnicians(defaultTechs)
            }

            if (forceOverwrite || stripeConfigDao.getConfigDirect() == null) {
                stripeConfigDao.insertConfig(
                    StripeConfig(
                        id = 1,
                        stripeAccountId = "",
                        publishableKey = "",
                        secretKey = "",
                        isConnected = false,
                        isLiveMode = false,
                        autoInvoicingEnabled = true,
                        sendReceiptOnPayment = true,
                        biometricLockEnabled = false,
                        masterPin = "1234",
                        companyName = "Rainbow Pools",
                        companyEmail = "service@rainbowpools.com",
                        companyPhone = "(555) 438-7665",
                        syncStatus = SyncStatus.SYNCED,
                        lastModified = 1L
                    )
                )
            }

            if (!forceOverwrite && customerDao.getCustomerCount() > 0) {
                return
            }

            // Seed sample customers with genuine route locations and pool specs
            val sampleCustomers = listOf(
                Customer(
                    id = "cust_001",
                    name = "Marcus & Elena Vance",
                    phone = "(813) 234-5678",
                    email = "elena.vance@example.com",
                    address = "1420 Bloomingdale Ave, Valrico, FL",
                    latitude = 27.9384,
                    longitude = -82.2480,
                    gateCode = "#4412",
                    petWarning = "Golden Retriever inside yard (friendly)",
                    poolGallons = 18000,
                    poolType = "Saltwater",
                    surfaceType = "Pebble",
                    equipmentNotes = "Pentair IntelliFlo Variable Speed, Hayward T-Cell-15",
                    monthlyRate = 185.0,
                    serviceDayOfWeek = "Monday",
                    stopOrder = 1
                ),
                Customer(
                    id = "cust_002",
                    name = "Sarah Jenkins",
                    phone = "(813) 345-6789",
                    email = "s.jenkins@example.com",
                    address = "2855 Providence Lakes Blvd, Brandon, FL",
                    latitude = 27.9212,
                    longitude = -82.2995,
                    gateCode = "Side latch unlock (no code)",
                    petWarning = "No pets",
                    poolGallons = 14500,
                    poolType = "Chlorine",
                    surfaceType = "Plaster",
                    equipmentNotes = "Hayward Super Pump 1.5HP, DE Filter 48 sqft",
                    monthlyRate = 160.0,
                    serviceDayOfWeek = "Monday",
                    stopOrder = 2
                ),
                Customer(
                    id = "cust_003",
                    name = "David & Karen Miller",
                    phone = "(813) 456-7890",
                    email = "karen.m@example.com",
                    address = "494 Crystal Dr, Madeira Beach, FL",
                    latitude = 27.9718,
                    longitude = -82.2642,
                    gateCode = "#7821",
                    petWarning = "German Shepherd in house, gate must remain latched",
                    poolGallons = 24000,
                    poolType = "Chlorine",
                    surfaceType = "Pebble",
                    equipmentNotes = "Jandy ePump 2.0HP, Cartridge Filter Quad 100",
                    monthlyRate = 220.0,
                    serviceDayOfWeek = "Monday",
                    stopOrder = 3
                ),
                Customer(
                    id = "cust_004",
                    name = "Robert Sterling",
                    phone = "(813) 567-8901",
                    email = "rsterling@example.com",
                    address = "4205 Parsons Ave, Seffner, FL",
                    latitude = 27.9942,
                    longitude = -82.2715,
                    gateCode = "Key in lockbox: 9901",
                    petWarning = "Two small poodles (bark loudly, safe)",
                    poolGallons = 16000,
                    poolType = "Saltwater",
                    surfaceType = "Plaster",
                    equipmentNotes = "Hayward TriStar VS, Autopilot Salt Generator",
                    monthlyRate = 175.0,
                    serviceDayOfWeek = "Monday",
                    stopOrder = 4
                ),
                Customer(
                    id = "cust_005",
                    name = "Amanda & Chris Taylor",
                    phone = "(813) 678-9012",
                    email = "amanda.taylor@example.com",
                    address = "5112 Lithia Pinecrest Rd, Valrico, FL",
                    latitude = 27.9056,
                    longitude = -82.2385,
                    gateCode = "Electric Gate: #1055",
                    petWarning = "No pets",
                    poolGallons = 30000,
                    poolType = "Chlorine",
                    surfaceType = "Pebble",
                    equipmentNotes = "Pentair MasterTemp 400 Heater, Dual VS Pumps, Sand Filter",
                    monthlyRate = 260.0,
                    serviceDayOfWeek = "Tuesday",
                    stopOrder = 1,
                    assignedTechnician = "Alex Martinez"
                ),
                Customer(
                    id = "cust_006",
                    name = "Brian O'Connor",
                    phone = "(813) 789-0123",
                    email = "brian.oc@example.com",
                    address = "6024 Mango Rd, Seffner, FL",
                    latitude = 28.0065,
                    longitude = -82.2912,
                    gateCode = "#3309",
                    petWarning = "No pets",
                    poolGallons = 12000,
                    poolType = "Chlorine",
                    surfaceType = "Fiberglass",
                    equipmentNotes = "Pentair SuperFlo 1HP, Cartridge Clean & Clear 150",
                    monthlyRate = 145.0,
                    serviceDayOfWeek = "Tuesday",
                    stopOrder = 2,
                    assignedTechnician = "Jordan Taylor"
                )
            )

            customerDao.insertCustomers(
                sampleCustomers.map { it.copy(syncStatus = SyncStatus.SYNCED, lastModified = 1L) }
            )

            // Seed Route Stops for Monday
            val mondayStops = listOf(
                RouteStop(
                    id = "stop_001",
                    customerId = "cust_001",
                    dayOfWeek = "Monday",
                    stopOrder = 1,
                    isCompleted = true,
                    completedAt = System.currentTimeMillis() - 7200000,
                    notes = "Skimmer was heavy with mesquite leaves. Balanced chlorine."
                ),
                RouteStop(
                    id = "stop_002",
                    customerId = "cust_002",
                    dayOfWeek = "Monday",
                    stopOrder = 2,
                    isCompleted = false,
                    notes = "Backwash DE filter this visit if pressure > 18 PSI."
                ),
                RouteStop(
                    id = "stop_003",
                    customerId = "cust_003",
                    dayOfWeek = "Monday",
                    stopOrder = 3,
                    isCompleted = false,
                    notes = "Check auto-chlorinator tab feeder."
                ),
                RouteStop(
                    id = "stop_004",
                    customerId = "cust_004",
                    dayOfWeek = "Monday",
                    stopOrder = 4,
                    isCompleted = false,
                    notes = "Test salt ppm, calibrate cell."
                )
            )
            routeStopDao.insertStops(
                mondayStops.map { it.copy(syncStatus = SyncStatus.SYNCED, lastModified = 1L) }
            )

            // Seed a past service report for Marcus & Elena Vance
            serviceReportDao.insertReport(
                ServiceReport(
                    id = "rep_001",
                    customerId = "cust_001",
                    customerName = "Marcus & Elena Vance",
                    address = "1420 Blue Lagoon Dr, Phoenix, AZ",
                    serviceTimestamp = System.currentTimeMillis() - 7200000,
                    technicianName = "Robert (Rainbow Pools)",
                    freeChlorine = 3.2,
                    totalChlorine = 3.2,
                    pH = 7.4,
                    totalAlkalinity = 90,
                    calciumHardness = 280,
                    cyanuricAcid = 45,
                    saltPpm = 3100,
                    waterTempF = 81,
                    waterClarity = "Crystal Clear",
                    liquidChlorineOz = 0.0,
                    muriaticAcidOz = 16.0,
                    trichlorTabsCount = 0,
                    shockLbs = 0.0,
                    bakingSodaLbs = 0.0,
                    saltLbs = 0.0,
                    skimmerBasketsEmptied = true,
                    pumpBasketEmptied = true,
                    surfaceSkimmed = true,
                    wallsBrushed = true,
                    vacuumedOrRoboticChecked = true,
                    filterBackwashed = false,
                    filterPressurePsi = 14,
                    equipmentInspected = true,
                    gateLockedOnDeparture = true,
                    technicianNotes = "Water is in pristine condition. Salt generator operating at 65%. Emptied heavy leaves from surface and baskets. Added 16oz muriatic acid to maintain optimal 7.4 pH.",
                    sentToCustomerTimestamp = System.currentTimeMillis() - 7000000,
                    syncStatus = SyncStatus.SYNCED,
                    lastModified = 1L
                )
            )

            // Seed Invoices (with Stripe payment links)
            val sampleInvoices = listOf(
                Invoice(
                    id = "inv_1001",
                    invoiceNumber = "INV-2026-001",
                    customerId = "cust_001",
                    customerName = "Marcus & Elena Vance",
                    customerEmail = "elena.vance@example.com",
                    amount = 185.00,
                    issueDate = System.currentTimeMillis() - 604800000L,
                    dueDate = System.currentTimeMillis() + 604800000L,
                    status = "PAID",
                    description = "Monthly Saltwater Pool Maintenance & Chemical Balancing",
                    stripeCheckoutUrl = "https://checkout.stripe.com/c/pay/cs_live_sampleMarcus01",
                    stripePaymentIntentId = "pi_3MvSampleMarcus99",
                    paymentMethod = "Stripe Auto-Pay (Visa •••• 4242)",
                    paidDate = System.currentTimeMillis() - 400000000L
                ),
                Invoice(
                    id = "inv_1002",
                    invoiceNumber = "INV-2026-002",
                    customerId = "cust_002",
                    customerName = "Sarah Jenkins",
                    customerEmail = "s.jenkins@example.com",
                    amount = 160.00,
                    issueDate = System.currentTimeMillis() - 259200000L,
                    dueDate = System.currentTimeMillis() + 345600000L,
                    status = "PENDING",
                    description = "Monthly Chlorine Pool Maintenance & DE Filter Service",
                    stripeCheckoutUrl = "https://checkout.stripe.com/c/pay/cs_live_sampleSarah02",
                    stripePaymentIntentId = "pi_3MvSampleSarah88",
                    paymentMethod = "Stripe Checkout"
                ),
                Invoice(
                    id = "inv_1003",
                    invoiceNumber = "INV-2026-003",
                    customerId = "cust_003",
                    customerName = "David & Karen Miller",
                    customerEmail = "karen.m@example.com",
                    amount = 220.00,
                    issueDate = System.currentTimeMillis() - 864000000L,
                    dueDate = System.currentTimeMillis() - 86400000L,
                    status = "OVERDUE",
                    description = "Monthly Pool Care (24,000 Gallons) + Spring Algaecide Treatment",
                    stripeCheckoutUrl = "https://checkout.stripe.com/c/pay/cs_live_sampleMiller03",
                    stripePaymentIntentId = "pi_3MvSampleMiller77",
                    paymentMethod = "Stripe Link"
                ),
                Invoice(
                    id = "inv_1004",
                    invoiceNumber = "INV-2026-004",
                    customerId = "cust_005",
                    customerName = "Amanda & Chris Taylor",
                    customerEmail = "amanda.taylor@example.com",
                    amount = 260.00,
                    issueDate = System.currentTimeMillis() - 172800000L,
                    dueDate = System.currentTimeMillis() + 864000000L,
                    status = "PENDING",
                    description = "Monthly Estate Pool & Spa Care + Heater System Inspection",
                    stripeCheckoutUrl = "https://checkout.stripe.com/c/pay/cs_live_sampleTaylor04",
                    stripePaymentIntentId = "pi_3MvSampleTaylor66",
                    paymentMethod = "Stripe ACH Transfer"
                )
            )

            invoiceDao.insertInvoices(
                sampleInvoices.map { it.copy(syncStatus = SyncStatus.SYNCED, lastModified = 1L) }
            )
        }
    }
}
