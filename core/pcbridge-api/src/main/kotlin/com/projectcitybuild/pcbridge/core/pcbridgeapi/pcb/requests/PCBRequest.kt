package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.CommandExecutionBatchRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.HomesMinecraftPlayerHomeLimit200Response
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftBuildData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftBuildIndex200Response
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftBuildNameIndex200ResponseInner
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConfigApiData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionAuthData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftHomeData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerBanData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerHomeIndex200Response
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerKillStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerNicknameChangeStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftVoteStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftWarpData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftWarpIndex200Response
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.PlayerOpElevation
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreMinecraftPlayerWorldTimesRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreMinecraftStatsRequest
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

internal fun Retrofit.pcb() = create(PCBRequest::class.java)

internal interface PCBRequest {
    @POST("v3/server/connection/authorize")
    @FormUrlEncoded
    suspend fun connectionAuth(
        @Field("uuid") uuid: String,
        @Field("ip") ip: String?,
    ): MinecraftConnectionAuthData

    @POST("v3/server/connection/end")
    @FormUrlEncoded
    suspend fun connectionEnd(
        @Field("uuid") uuid: String,
        @Field("session_seconds") sessionSeconds: Long,
        @Field("world_uuid") worldUUID: String,
        @Field("x") x: Double,
        @Field("y") y: Double,
        @Field("z") z: Double,
        @Field("pitch") pitch: Double,
        @Field("yaw") yaw: Double,
    )

    @GET("v3/server/config")
    suspend fun getConfig(): MinecraftConfigApiData

    @POST("v3/server/stats")
    suspend fun incrementStats(
        @Body players: StoreMinecraftStatsRequest,
    )

    @POST("v3/server/stats/kills")
    suspend fun recordPlayerKills(
        @Body kills: MinecraftPlayerKillStoreRequest,
    )

    @POST("v3/server/stats/world-times")
    suspend fun incrementWorldTimes(
        @Body increments: StoreMinecraftPlayerWorldTimesRequest,
    )

    @POST("v3/server/players/nickname-changes")
    suspend fun recordNicknameChange(
        @Body change: MinecraftPlayerNicknameChangeStoreRequest,
    )

    @POST("v3/server/votes")
    suspend fun recordVote(
        @Body vote: MinecraftVoteStoreRequest,
    ): Response<ResponseBody>

    @POST("v3/server/pim/op/grant")
    @FormUrlEncoded
    suspend fun opGrant(
        @Field(value = "uuid") uuid: String,
        @Field(value = "reason") reason: String,
    ): PlayerOpElevation

    @POST("v3/server/pim/op/revoke")
    @FormUrlEncoded
    suspend fun opRevoke(
        @Field(value = "uuid") uuid: String,
    ): PlayerOpElevation

    @POST("v3/server/audit/command/op")
    @FormUrlEncoded
    suspend fun auditCommandOp(
        @Field(value = "command") command: String,
        @Field(value = "actor") actor: String,
        @Field(value = "ip") ip: String,
        @Field(value = "meta") meta: String?,
    )

    @POST("v3/server/audit/command-executions")
    suspend fun recordCommandExecutions(
        @Body events: CommandExecutionBatchRequest,
    )

    /**
     * Begins registration of a PCB account linked to the current
     * Minecraft player
     */
    @POST("v3/server/register")
    @FormUrlEncoded
    suspend fun sendRegisterCode(
        @Field(value = "uuid") uuid: String,
        @Field(value = "alias") playerAlias: String,
        @Field(value = "email") email: String,
    )

    /**
     * Finishes registration by verifying the code sent to them
     * over email
     */
    @PUT("v3/server/register")
    @FormUrlEncoded
    suspend fun verifyRegisterCode(
        @Field(value = "uuid") uuid: String,
        @Field(value = "code") code: String,
    )

    @GET("v3/warps")
    suspend fun getWarps(
        @Query(value = "page") page: Int,
        @Query(value = "page_size") size: Int,
    ): MinecraftWarpIndex200Response

    @GET("v3/warps/all")
    suspend fun getAllWarps(): List<MinecraftWarpData>

    @GET("v3/warps/{id}")
    suspend fun getWarp(
        @Path(value = "id") id: Int,
    ): MinecraftWarpData?

    @POST("v3/warps")
    @FormUrlEncoded
    suspend fun createWarp(
        @Field(value = "name") name: String,
        @Field(value = "world") world: String,
        @Field(value = "x") x: Double,
        @Field(value = "y") y: Double,
        @Field(value = "z") z: Double,
        @Field(value = "pitch") pitch: Float,
        @Field(value = "yaw") yaw: Float,
    ): MinecraftWarpData

    @PUT("v3/warps/{id}")
    @FormUrlEncoded
    suspend fun updateWarp(
        @Path(value = "id") id: Int,
        @Field(value = "name") name: String,
        @Field(value = "world") world: String,
        @Field(value = "x") x: Double,
        @Field(value = "y") y: Double,
        @Field(value = "z") z: Double,
        @Field(value = "pitch") pitch: Float,
        @Field(value = "yaw") yaw: Float,
    ): MinecraftWarpData

    @DELETE("v3/warps/{id}")
    suspend fun deleteWarp(
        @Path(value = "id") id: Int,
    )

    @GET("v3/warps/names")
    suspend fun getWarpNames(): List<MinecraftBuildNameIndex200ResponseInner>

    @GET("v3/builds/names")
    suspend fun getBuildNames(): List<MinecraftBuildNameIndex200ResponseInner>

    @GET("v3/builds")
    suspend fun getBuilds(
        @Query(value = "page") page: Int,
        @Query(value = "page_size") size: Int,
    ): MinecraftBuildIndex200Response

    @GET("v3/builds/{id}")
    suspend fun getBuild(
        @Path(value = "id") id: Int,
    ): MinecraftBuildData?

    @POST("v3/builds")
    @FormUrlEncoded
    suspend fun createBuild(
        @Field(value = "player_uuid") playerUUID: String,
        @Field(value = "alias") playerAlias: String,
        @Field(value = "name") name: String,
        @Field(value = "world") world: String,
        @Field(value = "x") x: Double,
        @Field(value = "y") y: Double,
        @Field(value = "z") z: Double,
        @Field(value = "pitch") pitch: Float,
        @Field(value = "yaw") yaw: Float,
    ): MinecraftBuildData

    @PUT("v3/builds/{id}")
    @FormUrlEncoded
    suspend fun updateBuild(
        @Path(value = "id") id: Int,
        @Field(value = "player_uuid") playerUUID: String,
        @Field(value = "name") name: String,
        @Field(value = "world") world: String,
        @Field(value = "x") x: Double,
        @Field(value = "y") y: Double,
        @Field(value = "z") z: Double,
        @Field(value = "pitch") pitch: Float,
        @Field(value = "yaw") yaw: Float,
    ): MinecraftBuildData

    @PATCH("v3/builds/{id}/set")
    @FormUrlEncoded
    suspend fun setBuildField(
        @Path(value = "id") id: Int,
        @Field(value = "player_uuid") playerUUID: String,
        @Field(value = "name") name: String?,
        @Field(value = "description") description: String?,
        @Field(value = "lore") lore: String?,
    ): MinecraftBuildData

    @DELETE("v3/builds/{id}")
    suspend fun deleteBuild(
        @Path(value = "id") id: Int,
        @Query(value = "player_uuid") playerUUID: String,
    )

    @POST("v3/builds/{id}/vote")
    @FormUrlEncoded
    suspend fun buildVote(
        @Path(value = "id") id: Int,
        @Field(value = "player_uuid") playerUUID: String,
    ): MinecraftBuildData

    @DELETE("v3/builds/{id}/vote")
    suspend fun buildUnvote(
        @Path(value = "id") id: Int,
        @Query(value = "player_uuid") playerUUID: String,
    ): MinecraftBuildData

    @GET("v3/players/{player_uuid}/homes")
    suspend fun getHomes(
        @Path(value = "player_uuid") playerUUID: String,
        @Query(value = "page") page: Int,
        @Query(value = "page_size") size: Int,
    ): MinecraftPlayerHomeIndex200Response

    @POST("v3/players/{player_uuid}/homes")
    @FormUrlEncoded
    suspend fun createHome(
        @Path(value = "player_uuid") playerUUID: String,
        @Field(value = "name") name: String,
        @Field(value = "world") world: String,
        @Field(value = "x") x: Double,
        @Field(value = "y") y: Double,
        @Field(value = "z") z: Double,
        @Field(value = "pitch") pitch: Float,
        @Field(value = "yaw") yaw: Float,
    ): MinecraftHomeData

    @PUT("v3/players/{player_uuid}/homes/{id}")
    @FormUrlEncoded
    suspend fun updateHome(
        @Path(value = "player_uuid") playerUUID: String,
        @Path(value = "id") id: Int,
        @Field(value = "name") name: String,
        @Field(value = "world") world: String,
        @Field(value = "x") x: Double,
        @Field(value = "y") y: Double,
        @Field(value = "z") z: Double,
        @Field(value = "pitch") pitch: Float,
        @Field(value = "yaw") yaw: Float,
    ): MinecraftHomeData

    @DELETE("v3/players/{player_uuid}/homes/{id}")
    suspend fun deleteHome(
        @Path(value = "player_uuid") playerUUID: String,
        @Path(value = "id") id: Int,
    )

    @GET("v3/players/{player_uuid}/homes/{id}")
    suspend fun getHome(
        @Path(value = "player_uuid") playerUUID: String,
        @Path(value = "id") id: Int,
    ): MinecraftHomeData?

    @GET("v3/players/{player_uuid}/homes/names")
    suspend fun getHomeNames(
        @Path(value = "player_uuid") playerUUID: String,
    ): List<MinecraftBuildNameIndex200ResponseInner>

    @GET("v3/players/{player_uuid}/homes/limit")
    suspend fun getHomeLimit(
        @Path(value = "player_uuid") playerUUID: String,
    ): HomesMinecraftPlayerHomeLimit200Response

    @GET("v3/players/{player_uuid}/bans")
    suspend fun getPlayerBans(
        @Path(value = "player_uuid") playerUUID: String,
        @Query(value = "only_active") onlyActiveBans: Boolean? = null,
    ): List<MinecraftPlayerBanData>

    @POST("v3/bans/uuid")
    @FormUrlEncoded
    suspend fun createUuidBan(
        @Field(value = "banned_uuid") bannedUUID: String,
        @Field(value = "banned_alias") bannedAlias: String,
        @Field(value = "banner_uuid") bannerUUID: String?,
        @Field(value = "banner_alias") bannerAlias: String?,
        @Field(value = "reason") reason: String,
        @Field(value = "additional_info") additionalInfo: String?,
    ): MinecraftPlayerBanData
}
