package com.NoteRep.data

import com.NoteRep.model.GlyphSet
import kotlinx.serialization.json.Json

class GlyphRepository(private val dao: NoteRepDao) {
    suspend fun load(childId: String): GlyphSet =
        dao.glyphJson(childId)?.let { Json.decodeFromString(GlyphSet.serializer(), it) } ?: GlyphSet(childId, emptyMap())

    suspend fun save(set: GlyphSet) =
        dao.saveGlyphs(GlyphSetEntity(set.childId, Json.encodeToString(GlyphSet.serializer(), set)))

    suspend fun clear(childId: String) = dao.deleteGlyphs(childId)
}
