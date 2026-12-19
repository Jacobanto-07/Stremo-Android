package com.example.data.di

import com.example.BuildConfig
import com.example.data.remote.tmdb.TmdbApiService
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class TmdbApiKey

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class PluginOkHttpClient

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
  private const val TMDB_BASE_URL = "https://api.themoviedb.org/3/"
  internal const val PLACEHOLDER_KEY = "YOUR_TMDB_API_KEY"

  internal fun normalizeTmdbApiKey(rawKey: String?): String =
    rawKey
      ?.trim()
      ?.takeIf {
        it.isNotBlank() &&
          it != PLACEHOLDER_KEY &&
          !it.startsWith("YOUR_")
      }
      .orEmpty()

  fun isTmdbKeyConfigured(rawKey: String? = BuildConfig.TMDB_API_KEY): Boolean =
    normalizeTmdbApiKey(rawKey).isNotEmpty()

  internal fun createTmdbAuthInterceptor(apiKey: String): Interceptor = Interceptor { chain ->
    val original = chain.request()
    val builder = original.newBuilder().header("Accept", "application/json")
    if (apiKey.startsWith("eyJ")) {
      // Supports TMDB v4 Read Access Bearer Tokens seamlessly
      builder.header("Authorization", "Bearer $apiKey")
    } else if (apiKey.isNotEmpty()) {
      val updatedUrl =
        original.url.newBuilder().addQueryParameter("api_key", apiKey).build()
      builder.url(updatedUrl)
    }
    chain.proceed(builder.build())
  }

  @Provides
  @TmdbApiKey
  fun provideTmdbApiKey(): String = normalizeTmdbApiKey(BuildConfig.TMDB_API_KEY)

  @Provides
  @Singleton
  fun provideMoshi(): Moshi =
    Moshi.Builder()
      .addLast(KotlinJsonAdapterFactory())
      .build()

  @Provides
  @Singleton
  fun provideTmdbOkHttpClient(@TmdbApiKey apiKey: String): OkHttpClient {
    val authInterceptor = createTmdbAuthInterceptor(apiKey)

    val builder =
      OkHttpClient.Builder()
        .connectionSpecs(listOf(okhttp3.ConnectionSpec.MODERN_TLS))
        .addInterceptor(authInterceptor)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)

    if (BuildConfig.DEBUG) {
      val loggingInterceptor =
        HttpLoggingInterceptor { message ->
          android.util.Log.d(
            "StremoNetwork",
            com.example.plugin.NetworkSecurityUtils.sanitizeSensitiveText(message),
          )
        }.apply {
          level = HttpLoggingInterceptor.Level.BASIC
          redactHeader("Authorization")
          redactHeader("Cookie")
        }
      builder.addInterceptor(loggingInterceptor)
    }

    return builder.build()
  }

  @Provides
  @Singleton
  @PluginOkHttpClient
  fun providePluginOkHttpClient(): OkHttpClient {
    val headerInterceptor = Interceptor { chain ->
      val request =
        chain
          .request()
          .newBuilder()
          .header("Accept", "application/json")
          .header("User-Agent", "STREMO-Plugin-Client/${BuildConfig.VERSION_NAME}")
          .build()
      chain.proceed(request)
    }

    return OkHttpClient.Builder()
      .connectionSpecs(listOf(okhttp3.ConnectionSpec.MODERN_TLS))
      .addInterceptor(headerInterceptor)
      .connectTimeout(10, TimeUnit.SECONDS)
      .readTimeout(15, TimeUnit.SECONDS)
      .writeTimeout(15, TimeUnit.SECONDS)
      .retryOnConnectionFailure(true)
      .build()
  }

  @Provides
  @Singleton
  fun provideRetrofit(okHttpClient: OkHttpClient, moshi: Moshi): Retrofit =
    Retrofit.Builder()
      .baseUrl(TMDB_BASE_URL)
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()

  @Provides
  @Singleton
  fun provideTmdbApiService(retrofit: Retrofit): TmdbApiService =
    retrofit.create(TmdbApiService::class.java)
}
