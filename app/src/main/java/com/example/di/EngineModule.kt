package com.example.di

import com.example.domain.engine.ShizukuTextureEngine
import com.example.domain.engine.TextureBackend
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class EngineModule {

    @Binds
    @Singleton
    abstract fun bindTextureBackend(impl: ShizukuTextureEngine): TextureBackend
}
