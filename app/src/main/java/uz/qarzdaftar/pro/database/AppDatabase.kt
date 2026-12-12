package uz.qarzdaftar.pro.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import uz.qarzdaftar.pro.domain.model.DebtDirection
import uz.qarzdaftar.pro.domain.model.InterestType
import uz.qarzdaftar.pro.domain.model.SmsType

class Converters {
    @TypeConverter fun dir(v: DebtDirection): String = v.name
    @TypeConverter fun dir(v: String): DebtDirection = DebtDirection.valueOf(v)
    @TypeConverter fun interest(v: InterestType): String = v.name
    @TypeConverter fun interest(v: String): InterestType = InterestType.valueOf(v)
    @TypeConverter fun sms(v: SmsType): String = v.name
    @TypeConverter fun sms(v: String): SmsType = SmsType.valueOf(v)
}

@Database(
    entities = [
        CustomerGroupEntity::class, CustomerEntity::class, DebtEntity::class, DebtPaymentEntity::class,
        SmsTemplateEntity::class, SmsLogEntity::class, AuditLogEntity::class, VoiceCommandEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun customers(): CustomerDao
    abstract fun debts(): DebtDao
    abstract fun sms(): SmsDao
    abstract fun audit(): AuditDao
    abstract fun voice(): VoiceDao
    abstract fun restore(): RestoreDao

    companion object {
        const val NAME = "qarz_daftar_pro.db"
    }
}
