package com.NoteRep.net

import com.NoteRep.model.Correction
import com.NoteRep.model.EditType
import com.NoteRep.model.EngineInput
import com.NoteRep.model.IntentEngine
import com.NoteRep.model.RecognizedLine
import com.NoteRep.model.Token
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import okhttp3.MultipartBody
import okhttp3.ResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RefiningIntentEngineTest {
    private val input = EngineInput(listOf(RecognizedLine(0, listOf("I saw a beech"), emptyList())))

    private fun tok(text: String, original: String? = null, types: List<EditType> = emptyList(), c: Float = 1f) =
        Token(text, original, emptyList(), c, types)

    private val rules = Correction(
        "I saw a beech",
        listOf(tok("I"), tok("saw"), tok("a"), tok("beech")),
        "I saw a beech",
        "rules",
    )
    private val llm = rules.copy(
        tokens = listOf(tok("I"), tok("saw"), tok("a"), tok("beach", "beech", listOf(EditType.PHONETIC), 0.95f)),
        correctedText = "I saw a beach",
        source = "rules+llm",
    )

    private val local = object : IntentEngine {
        override suspend fun infer(input: EngineInput) = rules
    }

    private class FakeApi(val reply: suspend () -> Correction) : NoteRepApi {
        var calls = 0
        override suspend fun refine(auth: String, body: RefineRequest): Correction {
            calls++
            return reply()
        }
        override suspend fun joinChild(body: ChildJoinRequest) = error("unused")
        override suspend fun joinParent(body: ParentJoinRequest) = error("unused")
        override suspend fun uploadWork(
            auth: String, meta: MultipartBody.Part, cleanPdf: MultipartBody.Part, childPdf: MultipartBody.Part,
            adultPdf: MultipartBody.Part, summary: MultipartBody.Part,
        ) = error("unused")
        override suspend fun works(auth: String, childId: String?): JsonElement = error("unused")
        override suspend fun pdf(auth: String, id: String, kind: String): ResponseBody = error("unused")
        override suspend fun deleteChild(auth: String, childId: String) = error("unused")
    }

    private fun engine(
        api: NoteRepApi,
        on: Boolean = true,
        online: Boolean = true,
        token: String? = "t",
        timeoutMs: Long = 2_000,
    ) = RefiningIntentEngine(local, api, { on }, { online }, { token }, timeoutMs, Dispatchers.Unconfined)

    @Test fun `merges the server suggestion and keeps the child's original`() = runBlocking {
        val result = engine(FakeApi { llm }).infer(input)
        assertEquals("I saw a beach", result.correctedText)
        assertEquals("beech", result.tokens.last().original)
        assertTrue(result.tokens.last().confidence <= 0.9f)
        assertTrue(RefiningIntentEngine.usedSmartHelp(result))
    }

    @Test fun `setting off never calls the server`() = runBlocking {
        val api = FakeApi { llm }
        assertEquals(rules, engine(api, on = false).infer(input))
        assertEquals(0, api.calls)
    }

    @Test fun `offline never calls the server`() = runBlocking {
        val api = FakeApi { llm }
        assertEquals(rules, engine(api, online = false).infer(input))
        assertEquals(0, api.calls)
    }

    @Test fun `not joined keeps the rule result`() = runBlocking {
        assertEquals(rules, engine(FakeApi { llm }, token = null).infer(input))
    }

    @Test fun `server error keeps the rule result`() = runBlocking {
        val result = engine(FakeApi { throw java.io.IOException("down") }).infer(input)
        assertEquals(rules, result)
        assertFalse(RefiningIntentEngine.usedSmartHelp(result))
    }

    @Test fun `slow server keeps the rule result`() = runBlocking {
        assertEquals(rules, engine(FakeApi { delay(5_000); llm }, timeoutMs = 100).infer(input))
    }

    @Test fun `server fallback to rules is not shown as smart help`() = runBlocking {
        val result = engine(FakeApi { rules }).infer(input)
        assertEquals(rules, result)
        assertFalse(RefiningIntentEngine.usedSmartHelp(result))
    }

    @Test fun `server can never delete a word the child wrote`() = runBlocking {
        val dropped = llm.copy(tokens = llm.tokens.take(3), correctedText = "I saw a")
        val result = engine(FakeApi { dropped }).infer(input)
        assertTrue(result.tokens.any { it.text == "beech" || it.original == "beech" })
    }
}
