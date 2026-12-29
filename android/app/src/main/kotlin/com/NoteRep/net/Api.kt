package com.NoteRep.net

import com.NoteRep.model.Correction
import com.NoteRep.model.EngineInput
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNamingStrategy
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming
import java.util.concurrent.TimeUnit

/** The backend speaks snake_case. */
@OptIn(ExperimentalSerializationApi::class)
val ApiJson: Json = Json {
    namingStrategy = JsonNamingStrategy.SnakeCase
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
}

@Serializable
data class ChildJoinRequest(val classCode: String?, val firstName: String, val age: Int)

@Serializable
data class ChildJoinResponse(val childId: String, val childToken: String, val familyCode: String)

@Serializable
data class ParentJoinRequest(val familyCode: String)

@Serializable
data class ParentJoinResponse(val parentToken: String, val childId: String, val firstName: String)

@Serializable
data class WorkCreatedResponse(val workId: String)

@Serializable
data class RefineRequest(val engineInput: EngineInput, val ruleCorrection: Correction)

/** The contract only says "list", so every field but the id is optional. */
@Serializable
data class RemoteWork(
    val workId: String? = null,
    val id: String? = null,
    val title: String? = null,
    val dateIso: String? = null,
    val createdAt: String? = null,
) {
    val key: String? get() = workId ?: id
}

interface NoteRepApi {
    @POST("api/children/join")
    suspend fun joinChild(@Body body: ChildJoinRequest): ChildJoinResponse

    @POST("api/parents/join")
    suspend fun joinParent(@Body body: ParentJoinRequest): ParentJoinResponse

    @Multipart
    @POST("api/works")
    suspend fun uploadWork(
        @Header("Authorization") auth: String,
        @Part meta: MultipartBody.Part,
        @Part cleanPdf: MultipartBody.Part,
        @Part childPdf: MultipartBody.Part,
        @Part adultPdf: MultipartBody.Part,
        @Part summary: MultipartBody.Part,
    ): WorkCreatedResponse

    /** Either a bare array or an object wrapping one. */
    @GET("api/works")
    suspend fun works(@Header("Authorization") auth: String, @Query("child_id") childId: String): JsonElement

    @Streaming
    @GET("api/works/{id}/pdf/{kind}")
    suspend fun pdf(@Header("Authorization") auth: String, @Path("id") id: String, @Path("kind") kind: String): ResponseBody

    @POST("api/intent/refine")
    suspend fun refine(@Header("Authorization") auth: String, @Body body: RefineRequest): Correction

    companion object {
        fun create(baseUrl: String): NoteRepApi {
            val client = OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .build()
            return Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(client)
                .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(NoteRepApi::class.java)
        }
    }
}

fun bearer(token: String) = "Bearer $token"
