package com.example.data.di

import com.example.data.repository.MediaRepositoryImpl
import com.example.data.repository.PlaybackProgressRepositoryImpl
import com.example.data.repository.PluginRepositoryStoreImpl
import com.example.data.repository.SettingsRepositoryImpl
import com.example.domain.repository.MediaRepository
import com.example.domain.repository.PlaybackProgressRepository
import com.example.domain.repository.PluginRepositoryStore
import com.example.domain.repository.SettingsRepository
import com.example.playback.Media3PlayerEngineFactory
import com.example.playback.PlaybackSourceResolver
import com.example.playback.PluginPlaybackSourceResolver
import com.example.playback.StremoPlayerEngineFactory
import com.example.plugin.DefaultPluginManifestClient
import com.example.plugin.PluginManifestClient
import com.example.provider.AndroidKeystoreProviderCredentialStore
import com.example.provider.DefaultProviderCatalogClient
import com.example.provider.DefaultProviderIntegrationManager
import com.example.provider.ProviderCatalogClient
import com.example.provider.ProviderCredentialStore
import com.example.provider.ProviderIntegrationManager
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
  @Binds
  @Singleton
  abstract fun bindMediaRepository(impl: MediaRepositoryImpl): MediaRepository

  @Binds
  @Singleton
  abstract fun bindPluginRepositoryStore(impl: PluginRepositoryStoreImpl): PluginRepositoryStore

  @Binds
  @Singleton
  abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository

  @Binds
  @Singleton
  abstract fun bindPluginManifestClient(impl: DefaultPluginManifestClient): PluginManifestClient

  @Binds
  @Singleton
  abstract fun bindPlaybackSourceResolver(impl: PluginPlaybackSourceResolver): PlaybackSourceResolver

  @Binds
  @Singleton
  abstract fun bindPlaybackProgressRepository(
    impl: PlaybackProgressRepositoryImpl,
  ): PlaybackProgressRepository

  @Binds
  @Singleton
  abstract fun bindStremoPlayerEngineFactory(
    impl: Media3PlayerEngineFactory,
  ): StremoPlayerEngineFactory

  @Binds
  @Singleton
  abstract fun bindProviderCatalogClient(
    impl: DefaultProviderCatalogClient,
  ): ProviderCatalogClient

  @Binds
  @Singleton
  abstract fun bindProviderIntegrationManager(
    impl: DefaultProviderIntegrationManager,
  ): ProviderIntegrationManager

  @Binds
  @Singleton
  abstract fun bindProviderCredentialStore(
    impl: AndroidKeystoreProviderCredentialStore,
  ): ProviderCredentialStore
}
