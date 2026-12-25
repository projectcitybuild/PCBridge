package com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.requests

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.HomesMinecraftPlayerHomeLimit200Response
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftBuildData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftBuildIndex200Response
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftBuildNameIndex200ResponseInner
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftBuildPatchRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftBuildStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftBuildUpdateRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftBuildVoteStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftCommandExecutionAuditStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConfigApiData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftConnectionAuthData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftHomeData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftOpAuditStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftOpElevationGrantRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftOpElevationRevokeRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerBanData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerHomeIndex200Response
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerHomeNameIndex200ResponseInner
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerHomeStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerHomeUpdateRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerKillStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerNicknameChangeStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftPlayerUpdateRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftRegisterStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftRegisterUpdateRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftServerEventsData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftVoteStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftWarpData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftWarpIndex200Response
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftWarpNameData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftWarpStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.MinecraftWarpUpdateRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.PlayerBanEventResultData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.PlayerBanStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.PlayerMailApiData
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.PlayerOpElevation
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ServerMinecraftConnectionAuthRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ServerMinecraftConnectionEndRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ServerMinecraftConnectionStartRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ServerMinecraftOnlinePlayersRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ServerMinecraftPlayerStateRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.ServerMinecraftServerEventRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreItemContentAuditRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreMinecraftPlayerWorldTimesRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreMinecraftStatsRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.StoreSecurityAlertRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.V3PlayersMailIndex200Response
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.V3PlayersMailStoreRequest
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.openapi.V3PlayersMailUnreadCount200Response
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

internal fun Retrofit.pcb() = create(PCBRequest::class.java)

internal interface PCBRequest {
    @POST("v3/server/connection/authorize")
    suspend fun connectionAuth(
        @Body request: ServerMinecraftConnectionAuthRequest,
    ): MinecraftConnectionAuthData

    @POST("v3/server/connection/start")
    suspend fun connectionStart(
        @Body request: ServerMinecraftConnectionStartRequest,
    )

    @POST("v3/server/players/online")
    suspend fun reportOnlinePlayers(
        @Body request: ServerMinecraftOnlinePlayersRequest,
    )

    @POST("v3/server/players/state")
    suspend fun playerState(
        @Body request: ServerMinecraftPlayerStateRequest,
    ): MinecraftConnectionAuthData

    @POST("v3/server/events/poll")
    suspend fun pollEvents(
        @Body request: ServerMinecraftServerEventRequest,
    ): MinecraftServerEventsData

    @POST("v3/server/connection/end")
    suspend fun connectionEnd(
        @Body request: ServerMinecraftConnectionEndRequest,
    )

    @GET("v3/server/config")
    suspend fun getConfig(): MinecraftConfigApiData

    @POST("v3/server/stats")
    suspend fun incrementStats(
        @Body event: StoreMinecraftStatsRequest,
    )

    @POST("v3/server/stats/kills")
    suspend fun recordPlayerKill(
        @Body event: MinecraftPlayerKillStoreRequest,
    )

    @POST("v3/server/stats/world-times")
    suspend fun incrementWorldTimes(
        @Body event: StoreMinecraftPlayerWorldTimesRequest,
    )

    @POST("v3/server/alerts")
    suspend fun createServerAlert(
        @Body alert: StoreSecurityAlertRequest,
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
    suspend fun opGrant(
        @Body request: MinecraftOpElevationGrantRequest,
    ): PlayerOpElevation

    @POST("v3/server/pim/op/revoke")
    suspend fun opRevoke(
        @Body request: MinecraftOpElevationRevokeRequest,
    ): PlayerOpElevation

    @POST("v3/server/audit/command/op")
    suspend fun auditCommandOp(
        @Body request: MinecraftOpAuditStoreRequest,
    )

    @POST("v3/server/audit/command-executions")
    suspend fun recordCommandExecutions(
        @Body events: MinecraftCommandExecutionAuditStoreRequest,
    )

    @POST("v3/server/audit/item-content")
    suspend fun recordItemTextAudit(
        @Body event: StoreItemContentAuditRequest,
    )

    /**
     * Begins registration of a PCB account linked to the current
     * Minecraft player
     */
    @POST("v3/server/register")
    suspend fun sendRegisterCode(
        @Body request: MinecraftRegisterStoreRequest,
    )

    /**
     * Finishes registration by verifying the code sent to them
     * over email
     */
    @PUT("v3/server/register")
    suspend fun verifyRegisterCode(
        @Body request: MinecraftRegisterUpdateRequest,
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
    suspend fun createWarp(
        @Body warp: MinecraftWarpStoreRequest,
    ): MinecraftWarpData

    @PUT("v3/warps/{id}")
    suspend fun updateWarp(
        @Path(value = "id") id: Int,
        @Body warp: MinecraftWarpUpdateRequest,
    ): MinecraftWarpData

    @DELETE("v3/warps/{id}")
    suspend fun deleteWarp(
        @Path(value = "id") id: Int,
    )

    @GET("v3/warps/names")
    suspend fun getWarpNames(): List<MinecraftWarpNameData>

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
    suspend fun createBuild(
        @Body build: MinecraftBuildStoreRequest,
    ): MinecraftBuildData

    @PUT("v3/builds/{id}")
    suspend fun updateBuild(
        @Path(value = "id") id: Int,
        @Body build: MinecraftBuildUpdateRequest,
    ): MinecraftBuildData

    @PATCH("v3/builds/{id}/set")
    suspend fun setBuildField(
        @Path(value = "id") id: Int,
        @Body fields: MinecraftBuildPatchRequest,
    ): MinecraftBuildData

    @DELETE("v3/builds/{id}")
    suspend fun deleteBuild(
        @Path(value = "id") id: Int,
        @Query(value = "player_uuid") playerUUID: String,
    )

    @POST("v3/builds/{id}/vote")
    suspend fun buildVote(
        @Path(value = "id") id: Int,
        @Body vote: MinecraftBuildVoteStoreRequest,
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
    suspend fun createHome(
        @Path(value = "player_uuid") playerUUID: String,
        @Body home: MinecraftPlayerHomeStoreRequest,
    ): MinecraftHomeData

    @PUT("v3/players/{player_uuid}/homes/{id}")
    suspend fun updateHome(
        @Path(value = "player_uuid") playerUUID: String,
        @Path(value = "id") id: Int,
        @Body home: MinecraftPlayerHomeUpdateRequest,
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
    ): List<MinecraftPlayerHomeNameIndex200ResponseInner>

    @GET("v3/players/{player_uuid}/homes/limit")
    suspend fun getHomeLimit(
        @Path(value = "player_uuid") playerUUID: String,
    ): HomesMinecraftPlayerHomeLimit200Response

    @GET("v3/players/{player_uuid}")
    suspend fun getPlayer(
        @Path(value = "player_uuid") playerUUID: String,
    ): MinecraftPlayerData

    @PATCH("v3/players/{player_uuid}")
    suspend fun updatePlayer(
        @Path(value = "player_uuid") playerUUID: String,
        @Body player: MinecraftPlayerUpdateRequest,
    )

    @GET("v3/players/{player_uuid}/bans")
    suspend fun getPlayerBans(
        @Path(value = "player_uuid") playerUUID: String,
        @Query(value = "only_active") onlyActiveBans: Boolean? = null,
    ): List<MinecraftPlayerBanData>

    @GET("v3/players/{player_uuid}/mail")
    suspend fun getMailInbox(
        @Path(value = "player_uuid") playerUUID: String,
        @Query(value = "per_page") perPage: Int,
        @Query(value = "cursor") cursor: String?,
    ): V3PlayersMailIndex200Response

    @GET("v3/players/{player_uuid}/mail/unread-count")
    suspend fun getUnreadMailCount(
        @Path(value = "player_uuid") playerUUID: String,
    ): V3PlayersMailUnreadCount200Response

    @PATCH("v3/players/{player_uuid}/mail/{mail_id}/read")
    suspend fun markMailRead(
        @Path(value = "player_uuid") playerUUID: String,
        @Path(value = "mail_id") mailId: Int,
    ): PlayerMailApiData

    @POST("v3/players/{player_uuid}/mail")
    suspend fun sendMail(
        @Path(value = "player_uuid") senderUUID: String,
        @Body mail: V3PlayersMailStoreRequest,
    ): PlayerMailApiData

    @POST("v3/bans/uuid")
    suspend fun createUuidBan(
        @Body event: PlayerBanStoreRequest,
    ): PlayerBanEventResultData
}
