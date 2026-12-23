package ru.smartcampus.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import ru.smartcampus.data.LocalCampusRepository
import ru.smartcampus.data.LocalScheduleRepository
import ru.smartcampus.data.LocalSessionRepository
import ru.smartcampus.domain.CampusRepository
import ru.smartcampus.domain.ScheduleRepository
import ru.smartcampus.domain.SessionRepository
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object Repositories {
    @Provides @Singleton fun session(@ApplicationContext context: Context): SessionRepository =
        LocalSessionRepository(context)

    @Provides @Singleton fun schedule(@ApplicationContext context: Context): ScheduleRepository =
        LocalScheduleRepository(context)

    @Provides @Singleton fun campus(): CampusRepository = LocalCampusRepository()
}
