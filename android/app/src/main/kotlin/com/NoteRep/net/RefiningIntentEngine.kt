package com.NoteRep.net

import com.NoteRep.engine.EngineMerge
import com.NoteRep.model.Correction
import com.NoteRep.model.EngineInput
import com.NoteRep.model.IntentEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The on-device rule engine, plus optional online "Smart help".
 *
 * When Smart help is on and the phone is online, the rule result is sent to `/api/intent/refine` and the
 * reply is merged with [EngineMerge.mergeLlm], which keeps the child's original on every change and never
 * deletes a word the child wrote. Anything that goes wrong (off, offline, not joined, slow, error, the server
 * fell back to rules, bad JSON) silently returns the rule result. A merged result has `source == "rules+llm"`.
 */
class RefiningIntentEngine(
    private val local: IntentEngine,
    private val api: NoteRepApi,
    private val smartHelpOn: suspend () -> Boolean,
    private val isOnline: () -> Boolean,
    private val childToken: suspend () -> String?,
    private val timeoutMs: Long = TIMEOUT_MS,
    private val cpu: CoroutineDispatcher = Dispatchers.Default,
) : IntentEngine {
    override suspend fun infer(input: EngineInput): Correction {
        // The rule engine is CPU-bound and not itself suspending, so keep it off the main thread.
        val rules = withContext(cpu) { local.infer(input) }
        return refine(input, rules)
    }

    suspend fun refine(input: EngineInput, rules: Correction): Correction {
        if (rules.tokens.isEmpty()) return rules
        return try {
            if (!smartHelpOn() || !isOnline()) return rules
            withTimeoutOrNull(timeoutMs) {
                val token = childToken() ?: return@withTimeoutOrNull null
                val llm = api.refine(bearer(token), RefineRequest(input, rules))
                // The server answers with the rule correction itself when its own LLM step failed.
                if (llm.source != SMART_SOURCE || llm.tokens.isEmpty()) return@withTimeoutOrNull null
                withContext(cpu) { EngineMerge.mergeLlm(rules, llm) }.takeIf { it.tokens.isNotEmpty() }
            } ?: rules
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            rules
        }
    }

    companion object {
        const val SMART_SOURCE = "rules+llm"
        private const val TIMEOUT_MS = 6_000L

        fun usedSmartHelp(correction: Correction?) = correction?.source == SMART_SOURCE
    }
}
