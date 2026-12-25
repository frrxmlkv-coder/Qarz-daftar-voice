package uz.qarzdaftar.pro.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import uz.qarzdaftar.pro.domain.model.DebtDirection
import uz.qarzdaftar.pro.domain.model.InterestType
import uz.qarzdaftar.pro.domain.model.SmsType
import uz.qarzdaftar.pro.domain.model.MovementType
import uz.qarzdaftar.pro.domain.model.ProductUnit
import uz.qarzdaftar.pro.domain.model.RefundMode
import uz.qarzdaftar.pro.domain.model.CashAccount
import uz.qarzdaftar.pro.domain.model.CashCategory
import uz.qarzdaftar.pro.domain.model.CashDirection
import uz.qarzdaftar.pro.domain.model.Role
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

class Converters {
    @TypeConverter fun dir(v: DebtDirection): String = v.name
    @TypeConverter fun dir(v: String): DebtDirection = DebtDirection.valueOf(v)
    @TypeConverter fun interest(v: InterestType): String = v.name
    @TypeConverter fun interest(v: String): InterestType = InterestType.valueOf(v)
    @TypeConverter fun sms(v: SmsType): String = v.name
    @TypeConverter fun sms(v: String): SmsType = SmsType.valueOf(v)
    @TypeConverter fun unit(v: ProductUnit): String = v.name
    @TypeConverter fun unit(v: String): ProductUnit = ProductUnit.valueOf(v)
    @TypeConverter fun movement(v: MovementType): String = v.name
    @TypeConverter fun movement(v: String): MovementType = MovementType.valueOf(v)
    @TypeConverter fun refund(v: RefundMode): String = v.name
    @TypeConverter fun refund(v: String): RefundMode = RefundMode.valueOf(v)
    @TypeConverter fun cashAccount(v: CashAccount): String = v.name
    @TypeConverter fun cashAccount(v: String): CashAccount = CashAccount.valueOf(v)
    @TypeConverter fun cashDir(v: CashDirection): String = v.name
    @TypeConverter fun cashDir(v: String): CashDirection = CashDirection.valueOf(v)
    @TypeConverter fun cashCat(v: CashCategory): String = v.name
    @TypeConverter fun cashCat(v: String): CashCategory = CashCategory.valueOf(v)
    @TypeConverter fun role(v: Role): String = v.name
    @TypeConverter fun role(v: String): Role = Role.valueOf(v)
}

@Database(
    entities = [
        CustomerGroupEntity::class, CustomerEntity::class, DebtEntity::class, DebtPaymentEntity::class,
        SmsTemplateEntity::class, SmsLogEntity::class, AuditLogEntity::class, VoiceCommandEntity::class,
        CategoryEntity::class, ProductEntity::class, StockMovementEntity::class,
        SaleEntity::class, SaleItemEntity::class, ReturnEntity::class,
        DebtInstallmentEntity::class, AttachmentEntity::class,
        CashEntryEntity::class, StaffEntity::class,
    ],
    version = 5,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun customers(): CustomerDao
    abstract fun debts(): DebtDao
    abstract fun sms(): SmsDao
    abstract fun audit(): AuditDao
    abstract fun voice(): VoiceDao
    abstract fun restore(): RestoreDao
    abstract fun catalog(): CatalogDao
    abstract fun sales(): SalesDao
    abstract fun extras(): ExtrasDao
    abstract fun finance(): FinanceDao
    abstract fun staff(): StaffDao

    companion object {
        const val NAME = "qarz_daftar_pro.db"

        /** 1 → 2: mahsulot, ombor va savdo jadvallari. Mavjud ma'lumotlar saqlanadi. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_1_2_SQL.forEach { db.execSQL(it) }
            }
        }

        /** 2 → 3: bo'lib to'lash jadvali va biriktirmalar. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_2_3_SQL.forEach { db.execSQL(it) }
            }
        }

        /** 3 → 4: kassa harakatlari (naqd, karta, daromad, xarajat). */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_3_4_SQL.forEach { db.execSQL(it) }
            }
        }

        /** 4 → 5: xodimlar; audit va savdoda "kim bajardi". */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_4_5_SQL.forEach { db.execSQL(it) }
            }
        }

        val MIGRATION_4_5_SQL = listOf(
            "CREATE TABLE IF NOT EXISTS `staff` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `role` TEXT NOT NULL, `pinSalt` TEXT NOT NULL, `pinHash` TEXT NOT NULL, `active` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)",
            "ALTER TABLE `audit_logs` ADD COLUMN `actor` TEXT NOT NULL DEFAULT ''",
            "ALTER TABLE `sales` ADD COLUMN `staffName` TEXT NOT NULL DEFAULT ''",
        )

        val MIGRATION_3_4_SQL = listOf(
            "CREATE TABLE IF NOT EXISTS `cash_entries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `account` TEXT NOT NULL, `direction` TEXT NOT NULL, `category` TEXT NOT NULL, `amount` INTEGER NOT NULL, `refType` TEXT NOT NULL, `refId` INTEGER, `note` TEXT NOT NULL, `cancelled` INTEGER NOT NULL, `cancelReason` TEXT NOT NULL, `requestId` TEXT NOT NULL, `date` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)",
            "CREATE INDEX IF NOT EXISTS `index_cash_entries_account` ON `cash_entries` (`account`)",
            "CREATE INDEX IF NOT EXISTS `index_cash_entries_date` ON `cash_entries` (`date`)",
            "CREATE INDEX IF NOT EXISTS `index_cash_entries_refType_refId` ON `cash_entries` (`refType`, `refId`)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_cash_entries_requestId` ON `cash_entries` (`requestId`)",
        )

        val MIGRATION_2_3_SQL = listOf(
            "CREATE TABLE IF NOT EXISTS `debt_installments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `debtId` INTEGER NOT NULL, `seq` INTEGER NOT NULL, `dueDate` INTEGER NOT NULL, `amount` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`debtId`) REFERENCES `debts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_debt_installments_debtId` ON `debt_installments` (`debtId`)",
            "CREATE INDEX IF NOT EXISTS `index_debt_installments_dueDate` ON `debt_installments` (`dueDate`)",
            "CREATE TABLE IF NOT EXISTS `attachments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `ownerType` TEXT NOT NULL, `ownerId` INTEGER NOT NULL, `fileName` TEXT NOT NULL, `mime` TEXT NOT NULL, `note` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)",
            "CREATE INDEX IF NOT EXISTS `index_attachments_ownerType_ownerId` ON `attachments` (`ownerType`, `ownerId`)",
        )

        val MIGRATION_1_2_SQL = listOf(
            "CREATE TABLE IF NOT EXISTS `categories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_categories_name` ON `categories` (`name`)",
            "CREATE TABLE IF NOT EXISTS `products` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `barcode` TEXT NOT NULL, `categoryId` INTEGER, `unit` TEXT NOT NULL, `costPrice` INTEGER NOT NULL, `salePrice` INTEGER NOT NULL, `stockMilli` INTEGER NOT NULL, `minStockMilli` INTEGER NOT NULL, `supplier` TEXT NOT NULL, `note` TEXT NOT NULL, `expiryDate` INTEGER, `archived` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
            "CREATE INDEX IF NOT EXISTS `index_products_categoryId` ON `products` (`categoryId`)",
            "CREATE INDEX IF NOT EXISTS `index_products_barcode` ON `products` (`barcode`)",
            "CREATE INDEX IF NOT EXISTS `index_products_name` ON `products` (`name`)",
            "CREATE TABLE IF NOT EXISTS `stock_movements` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `productId` INTEGER NOT NULL, `type` TEXT NOT NULL, `qtyMilli` INTEGER NOT NULL, `unitCost` INTEGER NOT NULL, `saleId` INTEGER, `note` TEXT NOT NULL, `requestId` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`productId`) REFERENCES `products`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
            "CREATE INDEX IF NOT EXISTS `index_stock_movements_productId` ON `stock_movements` (`productId`)",
            "CREATE INDEX IF NOT EXISTS `index_stock_movements_saleId` ON `stock_movements` (`saleId`)",
            "CREATE INDEX IF NOT EXISTS `index_stock_movements_createdAt` ON `stock_movements` (`createdAt`)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_stock_movements_requestId` ON `stock_movements` (`requestId`)",
            "CREATE TABLE IF NOT EXISTS `sales` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `receiptNo` INTEGER NOT NULL, `customerId` INTEGER, `subtotal` INTEGER NOT NULL, `discount` INTEGER NOT NULL, `total` INTEGER NOT NULL, `paidCash` INTEGER NOT NULL, `paidCard` INTEGER NOT NULL, `debtAmount` INTEGER NOT NULL, `debtId` INTEGER, `costTotal` INTEGER NOT NULL, `costKnown` INTEGER NOT NULL, `note` TEXT NOT NULL, `source` TEXT NOT NULL, `requestId` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`customerId`) REFERENCES `customers`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
            "CREATE INDEX IF NOT EXISTS `index_sales_customerId` ON `sales` (`customerId`)",
            "CREATE INDEX IF NOT EXISTS `index_sales_createdAt` ON `sales` (`createdAt`)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_sales_receiptNo` ON `sales` (`receiptNo`)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_sales_requestId` ON `sales` (`requestId`)",
            "CREATE TABLE IF NOT EXISTS `sale_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `saleId` INTEGER NOT NULL, `productId` INTEGER, `name` TEXT NOT NULL, `unit` TEXT NOT NULL, `qtyMilli` INTEGER NOT NULL, `price` INTEGER NOT NULL, `costPrice` INTEGER NOT NULL, `lineTotal` INTEGER NOT NULL, `returnedMilli` INTEGER NOT NULL, FOREIGN KEY(`saleId`) REFERENCES `sales`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`productId`) REFERENCES `products`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
            "CREATE INDEX IF NOT EXISTS `index_sale_items_saleId` ON `sale_items` (`saleId`)",
            "CREATE INDEX IF NOT EXISTS `index_sale_items_productId` ON `sale_items` (`productId`)",
            "CREATE TABLE IF NOT EXISTS `returns` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `saleId` INTEGER NOT NULL, `saleItemId` INTEGER NOT NULL, `productId` INTEGER, `qtyMilli` INTEGER NOT NULL, `amount` INTEGER NOT NULL, `costAmount` INTEGER NOT NULL, `refundMode` TEXT NOT NULL, `note` TEXT NOT NULL, `requestId` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`saleId`) REFERENCES `sales`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`saleItemId`) REFERENCES `sale_items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_returns_saleId` ON `returns` (`saleId`)",
            "CREATE INDEX IF NOT EXISTS `index_returns_saleItemId` ON `returns` (`saleItemId`)",
            "CREATE INDEX IF NOT EXISTS `index_returns_createdAt` ON `returns` (`createdAt`)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_returns_requestId` ON `returns` (`requestId`)",
        )
    }
}
