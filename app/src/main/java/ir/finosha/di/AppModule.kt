package ir.finosha.di

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import ir.finosha.data.RoomLedgerRepository
import ir.finosha.data.local.FinanceDatabase
import ir.finosha.domain.LedgerRepository
import ir.finosha.ui.theme.ThemeStore
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {
    @Binds
    @Singleton
    abstract fun ledgerRepository(repository: RoomLedgerRepository): LedgerRepository

    companion object {
        @Provides
        @Singleton
        fun database(@ApplicationContext context: Context): FinanceDatabase =
            FinanceDatabase.open(context)

        @Provides
        @Singleton
        fun themeStore(@ApplicationContext context: Context): ThemeStore = ThemeStore(context)
    }
}
