package com.example

import com.example.data.mapper.EntityMappers
import com.example.data.seed.SampleCatalogData
import com.example.data.seed.SamplePluginData
import com.example.domain.model.MediaType
import com.example.domain.model.PluginCategory
import com.example.domain.model.PluginVersion
import com.example.domain.model.StremoPluginManifestEntry
import com.example.domain.model.StremoRepositoryManifest
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StremoFoundationTest {

  @Test
  fun sampleCatalogContainsMoviesAndSeriesMarkedAsSample() {
    val entities = SampleCatalogData.createSeedMediaEntities()
    assertTrue("Expected at least 10 sample titles", entities.size >= 10)
    assertTrue(entities.all { it.isSampleData })
    assertTrue(entities.any { it.type == MediaType.MOVIE.name })
    assertTrue(entities.any { it.type == MediaType.SERIES.name })
  }

  @Test
  fun pluginModelsSupportSemVerAndManifestSerialization() {
    val v1 = PluginVersion(1, 0, 0)
    val v2 = PluginVersion(1, 2, 0, "schema")
    assertTrue(v2 > v1)
    assertEquals("v1.2.0-schema", v2.formatted)

    val plugins = SamplePluginData.createSeedPlugins()
    assertTrue(plugins.any { it.category == PluginCategory.CATALOG_PROVIDER.name })
    assertTrue(plugins.any { it.category == PluginCategory.STREAM_SOURCE.name })

    val firstConfig = EntityMappers.run { plugins.first().toDomain().configuration }
    val manifest =
      StremoRepositoryManifest(
        schemaVersion = "1.0.0",
        repositoryId = "repo_stremo_official",
        publisher = "STREMO",
        generatedAtIso = "2026-12-18T00:00:00Z",
        plugins =
          listOf(
            StremoPluginManifestEntry(
              id = "plugin_sample",
              name = "Sample Plugin",
              summary = "Schema verification entry",
              author = "STREMO Core",
              version = v2,
              category = PluginCategory.METADATA.name,
              capabilities = listOf("Metadata"),
              minAppVersionCode = 1,
              defaultConfig = firstConfig,
            )
          ),
      )

    val encoded = EntityMappers.json.encodeToString(manifest)
    val decoded = EntityMappers.json.decodeFromString<StremoRepositoryManifest>(encoded)
    assertEquals(manifest.repositoryId, decoded.repositoryId)
    assertEquals(1, decoded.plugins.size)
  }
}
