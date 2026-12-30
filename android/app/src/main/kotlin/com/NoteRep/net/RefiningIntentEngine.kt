package com.NoteRep.net

import com.NoteRep.data.SettingsStore
import com.NoteRep.model.Correction
import com.NoteRep.model.EngineInput
import com.NoteRep.model.IntentEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/** Adds optional online "Smart help" on top of the on-device engine. Always falls back to it. */
class RefiningIntentEngine(
    private val local: IntentEngine,
    private val api: NoteRepApi,
    private val settings: SettingsStore,
) : IntentEngine {
    override suspend fun infer(input: EngineInput): Correction {
        val rules = local.infer(input)
        val s = settings.current()
        val token = s.childToken
        if (!s.smartHelp || token == null) return rules
        return try {
            withTimeoutOrNull(TIMEOUT_MS) { api.refine(bearer(token), RefineRequest(input, rules)) } ?: rules
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            rules
        }
    }

    private companion object {
        const val TIMEOUT_MS = 6_000L
    }
}
