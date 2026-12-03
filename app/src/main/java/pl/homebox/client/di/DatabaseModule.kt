// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import pl.homebox.client.data.local.db.OfflineDatabase
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): OfflineDatabase =
        Room.databaseBuilder(context, OfflineDatabase::class.java, "offline.db")
            .addMigrations(OfflineDatabase.MIGRATION_1_2)
            // Ostatnia deska ratunku przy nieznanej wersji bazy (np. po cofnięciu aplikacji):
            // to kopia danych z serwera, więc można ją pobrać od nowa.
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
}
