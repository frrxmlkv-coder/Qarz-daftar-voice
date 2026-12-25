package uz.qarzdaftar.pro.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import uz.qarzdaftar.pro.database.AppDatabase
import uz.qarzdaftar.pro.database.DatabaseKey
import uz.qarzdaftar.pro.voice.AndroidSpeechEngine
import uz.qarzdaftar.pro.voice.SpeechEngine
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase {
        System.loadLibrary("sqlcipher")
        return Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.NAME)
            .openHelperFactory(SupportOpenHelperFactory(DatabaseKey.passphrase(context)))
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4, AppDatabase.MIGRATION_4_5)
            .build()
    }

    @Provides fun customerDao(db: AppDatabase) = db.customers()
    @Provides fun debtDao(db: AppDatabase) = db.debts()
    @Provides fun smsDao(db: AppDatabase) = db.sms()
    @Provides fun auditDao(db: AppDatabase) = db.audit()
    @Provides fun voiceDao(db: AppDatabase) = db.voice()
    @Provides fun catalogDao(db: AppDatabase) = db.catalog()
    @Provides fun salesDao(db: AppDatabase) = db.sales()
    @Provides fun extrasDao(db: AppDatabase) = db.extras()
    @Provides fun financeDao(db: AppDatabase) = db.finance()
    @Provides fun staffDao(db: AppDatabase) = db.staff()

    /** Ovozni tanish moduli almashtiriladigan: boshqa dvigatel uchun shu yerni o'zgartiring. */
    @Provides
    @Singleton
    fun speechEngine(@ApplicationContext context: Context): SpeechEngine = AndroidSpeechEngine(context)
}
