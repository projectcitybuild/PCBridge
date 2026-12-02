package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.services

import com.projectcitybuild.pcbridge.core.http.parsing.ResponseParser
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.MinecraftVoteRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.toOpenApiRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests.pcb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import retrofit2.Retrofit

enum class VoteRecordResult {
    CREATED,
    ALREADY_RECORDED,
}

class VoteHttpService(
    private val retrofit: Retrofit,
    private val responseParser: ResponseParser,
) {
    suspend fun record(vote: MinecraftVoteRequest): VoteRecordResult = withContext(Dispatchers.IO) {
        val response = responseParser.parse {
            retrofit.pcb().recordVote(vote.toOpenApiRequest())
        }
        parseResult(response)
    }

    suspend fun recordEvent(eventPayload: String): VoteRecordResult = withContext(Dispatchers.IO) {
        val response = responseParser.parse {
            retrofit.pcb().recordVoteEvent(
                eventPayload.toRequestBody("application/json".toMediaType()),
            )
        }
        parseResult(response)
    }

    private fun parseResult(response: retrofit2.Response<okhttp3.ResponseBody>): VoteRecordResult {
        if (!response.isSuccessful) throw HttpException(response)

        response.body()?.close()
        return when (response.code()) {
            CREATED_RESPONSE_CODE -> VoteRecordResult.CREATED
            DUPLICATE_RESPONSE_CODE -> VoteRecordResult.ALREADY_RECORDED
            else -> throw HttpException(response)
        }
    }

    private companion object {
        const val DUPLICATE_RESPONSE_CODE = 200
        const val CREATED_RESPONSE_CODE = 201
    }
}
