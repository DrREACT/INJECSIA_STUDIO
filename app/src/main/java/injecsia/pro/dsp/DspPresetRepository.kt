package injecsia.pro.dsp

import android.content.Context
import android.net.Uri
import injecsia.pro.core.model.DspConfiguration
import injecsia.pro.core.model.DspPreset
import injecsia.pro.data.local.DspDao
import injecsia.pro.data.local.DspPresetEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class DspPresetRepository(
    context: Context,
    private val dspDao: DspDao,
) {
    private val appContext = context.applicationContext

    val presetsFlow: Flow<List<DspPreset>> = dspDao.observeAllPresets().map { entities ->
        entities.mapNotNull(::entityToPreset)
    }

    suspend fun ensureBuiltInsSeeded() = withContext(Dispatchers.IO) {
        if (dspDao.getPresetCount() > 0) return@withContext
        val builtIns = DspBuiltInCatalog.builtInPresets(System.currentTimeMillis())
        val entities = builtIns.map { preset ->
            val cfg = DspBuiltInCatalog.presetToConfiguration(preset, DspConfiguration())
            DspPresetEntity(
                id = preset.id,
                name = preset.name,
                isBuiltIn = true,
                payloadSerialized = DspBuiltInCatalog.encodeConfigurationPayload(cfg),
                updatedAtMillis = preset.updatedAtMillis,
            )
        }
        dspDao.insertPresets(entities)
    }

    suspend fun getPresetById(id: Long): DspPreset? = withContext(Dispatchers.IO) {
        dspDao.getPresetById(id)?.let(::entityToPreset)
    }

    suspend fun saveUserPreset(name: String, config: DspConfiguration): Long = withContext(Dispatchers.IO) {
        val cleanName = name.trim().ifBlank { "Custom Preset" }
        val cleanCfg = config.copy(activePresetName = cleanName)
        val payload = DspBuiltInCatalog.encodeConfigurationPayload(cleanCfg)
        dspDao.insertPreset(
            DspPresetEntity(
                id = 0L,
                name = cleanName,
                isBuiltIn = false,
                payloadSerialized = payload,
                updatedAtMillis = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun renamePreset(id: Long, newName: String): Boolean = withContext(Dispatchers.IO) {
        val clean = newName.trim()
        if (clean.isEmpty()) return@withContext false
        val existing = dspDao.getPresetById(id) ?: return@withContext false
        if (existing.isBuiltIn) return@withContext false
        dspDao.updatePreset(
            existing.copy(
                name = clean,
                updatedAtMillis = System.currentTimeMillis(),
            ),
        )
        true
    }

    suspend fun duplicatePreset(preset: DspPreset): Long = withContext(Dispatchers.IO) {
        val copyName = "${preset.name} (Kopya)"
        val cfg = DspBuiltInCatalog.presetToConfiguration(preset, DspConfiguration()).copy(
            activePresetName = copyName,
        )
        dspDao.insertPreset(
            DspPresetEntity(
                id = 0L,
                name = copyName,
                isBuiltIn = false,
                payloadSerialized = DspBuiltInCatalog.encodeConfigurationPayload(cfg),
                updatedAtMillis = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun deleteCustomPreset(id: Long) = withContext(Dispatchers.IO) {
        dspDao.deleteCustomPreset(id)
    }

    suspend fun resetBuiltInPreset(id: Long) = withContext(Dispatchers.IO) {
        val canonical = DspBuiltInCatalog.builtInPresets(System.currentTimeMillis()).firstOrNull { it.id == id }
            ?: return@withContext
        val cfg = DspBuiltInCatalog.presetToConfiguration(canonical, DspConfiguration())
        dspDao.updatePreset(
            DspPresetEntity(
                id = canonical.id,
                name = canonical.name,
                isBuiltIn = true,
                payloadSerialized = DspBuiltInCatalog.encodeConfigurationPayload(cfg),
                updatedAtMillis = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun exportPresetToUri(uri: Uri, presetName: String, config: DspConfiguration): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = DspBuiltInCatalog.encodeConfigurationPayload(
                    config.copy(activePresetName = presetName),
                )
                appContext.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                    out.write(payload.encodeToByteArray())
                    out.flush()
                } ?: error("Fayl çıxış axını açıla bilmədi.")
                Unit
            }
        }

    suspend fun importPresetFromUri(uri: Uri, fallbackName: String): Result<DspPreset> =
        withContext(Dispatchers.IO) {
            runCatching {
                val raw = appContext.contentResolver.openInputStream(uri)?.use { input ->
                    input.readBytes().decodeToString()
                } ?: error("Fayl oxuna bilmədi.")
                val decoded = DspBuiltInCatalog.decodeConfigurationPayload(raw)
                    ?: error("Düzgün INJECSIA PRO DSP preset faylı deyil.")
                val finalName = decoded.activePresetName.ifBlank { fallbackName }.take(48)
                val newId = saveUserPreset(finalName, decoded)
                DspPreset(
                    id = newId,
                    name = finalName,
                    isBuiltIn = false,
                    graphicBandCount = decoded.graphicBandCount,
                    graphicBands = decoded.graphicBands,
                    parametricBands = decoded.parametricBands,
                    preamp = decoded.preamp,
                    tonal = decoded.tonal,
                    channel = decoded.channel,
                    compressor = decoded.compressor,
                    limiter = decoded.limiter,
                    softClipper = decoded.softClipper,
                    filters = decoded.filters,
                    updatedAtMillis = System.currentTimeMillis(),
                )
            }
        }

    private fun entityToPreset(entity: DspPresetEntity): DspPreset? {
        val cfg = DspBuiltInCatalog.decodeConfigurationPayload(entity.payloadSerialized) ?: return null
        return DspPreset(
            id = entity.id,
            name = entity.name,
            isBuiltIn = entity.isBuiltIn,
            graphicBandCount = cfg.graphicBandCount,
            graphicBands = cfg.graphicBands,
            parametricBands = cfg.parametricBands,
            preamp = cfg.preamp,
            tonal = cfg.tonal,
            channel = cfg.channel,
            compressor = cfg.compressor,
            limiter = cfg.limiter,
            softClipper = cfg.softClipper,
            filters = cfg.filters,
            updatedAtMillis = entity.updatedAtMillis,
        )
    }
}
