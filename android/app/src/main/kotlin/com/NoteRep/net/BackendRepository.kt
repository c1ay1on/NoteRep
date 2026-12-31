package com.NoteRep.net

import com.NoteRep.data.SettingsStore
import com.NoteRep.data.WorkEntity
import com.NoteRep.model.WorkMeta
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File

class BackendRepository(private val api: NoteRepApi, private val settings: SettingsStore) {
    private val joinLock = Mutex()

    /** Joins the backend if not done yet. Throws when it cannot be reached. */
    suspend fun ensureChildJoined(): String = joinLock.withLock {
        val s = settings.current()
        s.childToken?.let { return@withLock it }
        check(s.childName.isNotBlank()) { "No child profile yet" }
        val joined = api.joinChild(ChildJoinRequest(s.classCode, s.childName, s.childAge ?: 8))
        settings.update {
            // The profile may have been deleted while the request was in flight.
            if (it.localChildId != s.localChildId) it
            else it.copy(remoteChildId = joined.childId, childToken = joined.childToken, familyCode = joined.familyCode)
        }
        joined.childToken
    }

    /** Best effort: the app works fully offline and syncs later. */
    suspend fun tryJoinChild(): Boolean = try {
        ensureChildJoined()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        false
    }

    /** The child's token, joining first if needed, or null when the backend cannot be reached. */
    suspend fun childTokenOrNull(): String? = try {
        ensureChildJoined()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    suspend fun upload(work: WorkEntity): String {
        val token = ensureChildJoined()
        val meta = ApiJson.encodeToString(WorkMeta.serializer(), WorkMeta(work.workId, work.childName, work.dateIso, work.title))
        return api.uploadWork(
            bearer(token),
            jsonPart("meta", meta),
            pdfPart("clean_pdf", File(work.cleanPath)),
            pdfPart("transcript_child_pdf", File(work.childTranscriptPath)),
            pdfPart("transcript_adult_pdf", File(work.adultTranscriptPath)),
            jsonPart("summary", work.summaryJson),
        ).workId
    }

    suspend fun joinParent(familyCode: String) {
        val joined = api.joinParent(ParentJoinRequest(familyCode.trim()))
        settings.update {
            it.copy(parentToken = joined.parentToken, parentChildId = joined.childId, parentChildName = joined.firstName)
        }
    }

    suspend fun parentWorks(): List<RemoteWork> {
        val s = settings.current()
        val token = checkNotNull(s.parentToken)
        return parseWorks(api.works(bearer(token), checkNotNull(s.parentChildId)))
    }

    /** The child's own works on the server, with teacher comments. Throws when offline. */
    suspend fun childWorks(): List<RemoteWork> {
        val token = ensureChildJoined()
        return parseWorks(api.works(bearer(token), settings.current().remoteChildId))
    }

    /**
     * Best effort: removes the child's works, comments and parent links from the server.
     * Returns true when there was nothing online or it was removed.
     */
    suspend fun deleteRemoteChild(): Boolean {
        val s = settings.current()
        val token = s.childToken ?: return true
        val id = s.remoteChildId ?: return true
        return try {
            val response = api.deleteChild(bearer(token), id)
            response.isSuccessful || response.code() == 404
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    private fun parseWorks(json: kotlinx.serialization.json.JsonElement): List<RemoteWork> {
        val array = json as? JsonArray ?: (json as JsonObject).values.filterIsInstance<JsonArray>().first()
        return ApiJson.decodeFromJsonElement(ListSerializer(RemoteWork.serializer()), array).filter { it.key != null }
    }

    suspend fun downloadPdf(workId: String, kind: String, target: File): File {
        val token = checkNotNull(settings.current().parentToken)
        val body = api.pdf(bearer(token), workId, kind)
        return withContext(Dispatchers.IO) {
            target.parentFile?.mkdirs()
            body.byteStream().use { input -> target.outputStream().use { input.copyTo(it) } }
            target
        }
    }

    private fun jsonPart(name: String, json: String) =
        MultipartBody.Part.createFormData(name, "$name.json", json.toRequestBody("application/json".toMediaType()))

    private fun pdfPart(name: String, file: File) =
        MultipartBody.Part.createFormData(name, file.name, file.asRequestBody("application/pdf".toMediaType()))
}
