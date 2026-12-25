package io.github.juniorsir.vido.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.juniorsir.vido.data.local.DiagnosticDao
import io.github.juniorsir.vido.data.local.DownloadDao
import io.github.juniorsir.vido.data.local.VidoDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

internal val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE download_tasks ADD COLUMN sponsorBlockCategories TEXT NOT NULL DEFAULT ''")
    }
}

internal val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE INDEX IF NOT EXISTS index_download_tasks_createdAtMillis ON download_tasks(createdAtMillis)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_download_tasks_completedAtMillis ON download_tasks(completedAtMillis)")
    }
}

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideVidoDatabase(@ApplicationContext context: Context): VidoDatabase {
        return Room.databaseBuilder(
            context,
            VidoDatabase::class.java,
            "vido_downloads.db"
        )
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .build()
    }

    @Provides
    fun provideDownloadDao(db: VidoDatabase): DownloadDao = db.downloadDao()

    @Provides
    fun provideDiagnosticDao(db: VidoDatabase): DiagnosticDao = db.diagnosticDao()

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        return OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(90, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }
}
