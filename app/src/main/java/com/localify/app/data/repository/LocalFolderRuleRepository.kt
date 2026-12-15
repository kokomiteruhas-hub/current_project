package com.localify.app.data.repository

import com.localify.app.data.local.dao.FolderRuleDao
import com.localify.app.data.local.dao.SongDao
import com.localify.app.data.local.entity.FolderRuleEntity
import com.localify.app.data.local.entity.toRule
import com.localify.app.data.scanner.FolderRuleApplier
import com.localify.app.domain.repository.FolderRuleRepository
import com.localify.app.domain.repository.KnownDir
import com.localify.app.domain.repository.RuleItem
import com.localify.app.domain.scanner.FolderRule
import com.localify.app.domain.scanner.FolderRulePresets
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import androidx.room.withTransaction
import javax.inject.Inject

class LocalFolderRuleRepository @Inject constructor(
    private val ruleDao: FolderRuleDao,
    private val songDao: SongDao,
    private val applier: FolderRuleApplier,
    private val db: com.localify.app.data.local.LocalifyDatabase
) : FolderRuleRepository {

    override fun observeRules(): Flow<List<RuleItem>> =
        ruleDao.observeAll().map { list -> list.map { RuleItem(it.id, it.toRule(), it.presetKey) } }

    override suspend fun knownDirs(): List<KnownDir> =
        songDao.getKnownDirs().map { KnownDir(it.volumeName, it.relativePath, it.trackCount) }

    override suspend fun preview(rule: FolderRule): Int = applier.preview(rule)

    override suspend fun addRule(rule: FolderRule, presetKey: String?): Boolean {
        val id = ruleDao.insert(
            FolderRuleEntity(
                volume = rule.volume.orEmpty(), path = rule.path, scope = rule.scope,
                label = rule.label, presetKey = presetKey
            )
        )
        if (id == -1L) return false
        applier.reevaluate()
        return true
    }

    override suspend fun removeRule(id: Long) {
        ruleDao.delete(id)
        applier.reevaluate()
    }

    override suspend fun previewPreset(key: String): Int {
        val preset = FolderRulePresets.byKey(key) ?: return 0
        // Lagu yang cocok salah satu aturan preset, dihitung sekali (bukan dijumlah per aturan).
        val songs = songDao.getLocations().map {
            com.localify.app.domain.scanner.LocatedSong(it.id, it.volumeName, it.relativePath, it.isExcluded)
        }
        return com.localify.app.domain.scanner.ExclusionPlanner.plan(songs, preset.rules()).toExclude.size
    }

    override suspend fun setPreset(key: String, enabled: Boolean) {
        if (enabled) {
            val preset = FolderRulePresets.byKey(key) ?: return
            for (rule in preset.rules()) {
                ruleDao.insert(
                    FolderRuleEntity(volume = rule.volume.orEmpty(), path = rule.path, scope = rule.scope, label = rule.label, presetKey = key)
                )
            }
        } else {
            ruleDao.deleteByPreset(key)
        }
        applier.reevaluate()
    }

    override suspend fun applyPermission(scopeBit: Int, change: com.localify.app.domain.scanner.RuleChange) {
        if (change.deleteKeys.isEmpty() && change.insert.isEmpty()) return
        db.withTransaction {
            for (k in change.deleteKeys) {
                val i = k.indexOf('|')
                ruleDao.deleteExact(k.substring(0, i), k.substring(i + 1), scopeBit)
            }
            for (r in change.insert) {
                ruleDao.insert(FolderRuleEntity(volume = r.volume.orEmpty(), path = r.path, scope = r.scope, label = r.label, allow = r.allow))
            }
        }
        // Hanya mengubah penanda isExcluded (tanpa hapus baris, playlist, favorit, riwayat, antrean); foto tidak punya indeks sehingga tidak ada yang dievaluasi.
        if (scopeBit != com.localify.app.domain.scanner.RuleScope.IMAGE) applier.reevaluate()
    }

    override suspend fun knownMediaDirs(): List<KnownDir> = applier.knownMediaDirs()
}
