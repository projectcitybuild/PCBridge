package com.projectcitybuild.pcbridge.features.teleportation.domain.services

import com.projectcitybuild.pcbridge.core.testsupport.MutableClock
import com.projectcitybuild.pcbridge.features.teleportation.domain.data.TeleportRequest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.util.UUID

class TeleportRequestServiceTest {
    private val start = Instant.parse("2026-10-16T12:00:00Z")

    @Test
    fun `request creation prevents self target`() {
        val service = TeleportRequestService()
        val requester = UUID.randomUUID()

        assertEquals(
            TeleportRequestService.CreateResult.SelfTarget,
            service.create(
                requesterId = requester,
                requesterName = "Alex",
                targetId = requester,
                targetName = "Alex",
                silent = false,
            ),
        )
    }

    @Test
    fun `request creation prevents more than one active outgoing request`() {
        val service = TeleportRequestService()
        val requester = UUID.randomUUID()
        val target = UUID.randomUUID()

        val request = assertInstanceOf(
            TeleportRequestService.CreateResult.Created::class.java,
            service.create(requester, "Alex", target, "Blair", true),
        ).request

        assertEquals(true, request.silent)
        assertEquals(
            TeleportRequestService.CreateResult.AlreadyPending,
            service.create(requester, "Alex", UUID.randomUUID(), "Casey", false),
        )
    }

    @Test
    fun `batch here requests allow one requester to target multiple players`() {
        val service = TeleportRequestService()
        val requester = UUID.randomUUID()
        val firstTarget = UUID.randomUUID()
        val secondTarget = UUID.randomUUID()

        val created = assertInstanceOf(
            TeleportRequestService.CreateManyResult.Created::class.java,
            service.createHereForMany(
                requesterId = requester,
                requesterName = "Alex",
                recipients = listOf(
                    TeleportRequestService.Recipient(firstTarget, "Blair"),
                    TeleportRequestService.Recipient(secondTarget, "Casey"),
                ),
                silent = false,
            ),
        )
        assertEquals(2, created.requests.size)
        assertInstanceOf(
            TeleportRequestService.TakeResult.Taken::class.java,
            service.takeIncoming(firstTarget, requester),
        )
        assertEquals(
            listOf(created.requests.single { it.targetId == secondTarget }),
            service.cancel(requester, secondTarget),
        )
        assertEquals(emptyList<TeleportRequest>(), service.cancel(requester))
    }

    @Test
    fun `requests to many players do not block a different request`() {
        val service = TeleportRequestService()
        val requester = UUID.randomUUID()
        val recipient = TeleportRequestService.Recipient(UUID.randomUUID(), "Blair")
        val newRecipient = TeleportRequestService.Recipient(UUID.randomUUID(), "Casey")
        val other = UUID.randomUUID()

        fun requestAll(vararg recipients: TeleportRequestService.Recipient) =
            service.createHereForMany(requester, "Alex", recipients.toList(), silent = false)

        requestAll(recipient)

        assertEquals(TeleportRequestService.CreateManyResult.AlreadyPending, requestAll(recipient))
        assertEquals(
            TeleportRequestService.CreateResult.AlreadyPending,
            service.create(requester, "Alex", recipient.id, recipient.name, silent = false),
        )
        assertInstanceOf(
            TeleportRequestService.CreateResult.Created::class.java,
            service.create(requester, "Alex", other, "Devon", silent = false),
        )
        val created = assertInstanceOf(
            TeleportRequestService.CreateManyResult.Created::class.java,
            requestAll(recipient, newRecipient),
        )
        assertEquals(listOf(newRecipient.id), created.requests.map { it.targetId })
    }

    @Test
    fun `take incoming detects ambiguity and consumes a request only once`() {
        val service = TeleportRequestService()
        val target = UUID.randomUUID()
        val firstRequester = UUID.randomUUID()
        val secondRequester = UUID.randomUUID()
        service.create(
            requesterId = firstRequester,
            requesterName = "Alex",
            targetId = target,
            targetName = "Blair",
            silent = false,
        )
        service.create(
            requesterId = secondRequester,
            requesterName = "Casey",
            targetId = target,
            targetName = "Blair",
            silent = false,
        )

        assertEquals(
            TeleportRequestService.TakeResult.Ambiguous,
            service.takeIncoming(target, null),
        )
        val taken = assertInstanceOf(
            TeleportRequestService.TakeResult.Taken::class.java,
            service.takeIncoming(target, firstRequester),
        ).request

        assertEquals(firstRequester, taken.requesterId)
        assertEquals(
            TeleportRequestService.TakeResult.Missing,
            service.takeIncoming(
                targetId = target,
                requesterId = firstRequester,
            ),
        )
        assertEquals(
            secondRequester,
            assertInstanceOf(
                TeleportRequestService.TakeResult.Taken::class.java,
                service.takeIncoming(
                    targetId = target,
                    requesterId = null,
                ),
            ).request.requesterId,
        )
    }

    @Test
    fun `cancel expiration and disconnect remove pending requests`() {
        val clock = MutableClock(start)
        val service = TeleportRequestService(
            clock = clock,
            expiration = Duration.ofSeconds(30),
        )
        val requester = UUID.randomUUID()
        val target = UUID.randomUUID()
        val created = assertInstanceOf(
            TeleportRequestService.CreateResult.Created::class.java,
            service.create(
                requesterId = requester,
                requesterName = "Alex",
                targetId = target,
                targetName = "Blair",
                silent = false,
            ),
        ).request

        assertEquals(listOf(created), service.cancel(requester))
        assertEquals(emptyList<TeleportRequest>(), service.cancel(requester))

        service.create(
            requesterId = requester,
            requesterName = "Alex",
            targetId = target,
            targetName = "Blair",
            silent = false,
        )
        clock.current = start.plusSeconds(30)
        assertEquals(
            TeleportRequestService.TakeResult.Expired,
            service.takeIncoming(targetId = target, requesterId = null),
        )
        assertNull(
            service.expire(
                requesterId = requester,
                targetId = target,
                createdAt = start,
            ),
        )

        val request = assertInstanceOf(
            TeleportRequestService.CreateResult.Created::class.java,
            service.create(
                requesterId = requester,
                requesterName = "Alex",
                targetId = target,
                targetName = "Blair",
                silent = false,
            ),
        ).request
        assertEquals(listOf(request), service.disconnect(target))
        assertEquals(TeleportRequestService.TakeResult.Missing, service.takeIncoming(target, null))
    }

    @Test
    fun `scheduled expiration removes the matching request`() {
        val clock = MutableClock(start)
        val service = TeleportRequestService(clock = clock, expiration = Duration.ofSeconds(60))
        val requester = UUID.randomUUID()
        val target = UUID.randomUUID()
        val request = assertInstanceOf(
            TeleportRequestService.CreateResult.Created::class.java,
            service.create(
                requesterId = requester,
                requesterName = "Alex",
                targetId = target,
                targetName = "Blair",
                silent = false,
            ),
        ).request

        clock.current = request.expiresAt
        assertEquals(
            request,
            service.expire(
                requesterId = requester,
                targetId = target,
                createdAt = request.createdAt,
            ),
        )
        assertEquals(
            TeleportRequestService.TakeResult.Missing,
            service.takeIncoming(target, null),
        )
    }

    @Test
    fun `snapshot does not include expired requests`() {
        val clock = MutableClock(start)
        val service = TeleportRequestService(clock = clock, expiration = Duration.ofSeconds(60))
        service.create(UUID.randomUUID(), "Alex", UUID.randomUUID(), "Blair", false)
        clock.current = start.plusSeconds(30)
        service.create(UUID.randomUUID(), "Casey", UUID.randomUUID(), "Drew", false)

        clock.current = start.plusSeconds(61)

        assertEquals(listOf("Casey"), service.snapshot().map { it.requesterName })
    }

    @Test
    fun `restored requests can be accepted`() {
        val clock = MutableClock(start)
        val old = TeleportRequestService(clock = clock)
        val requester = UUID.randomUUID()
        val target = UUID.randomUUID()
        old.create(requester, "Alex", target, "Blair", false)
        val next = TeleportRequestService(clock = clock)

        val restored = next.restore(old.snapshot())

        assertEquals(1, restored.size)
        val taken = assertInstanceOf(
            TeleportRequestService.TakeResult.Taken::class.java,
            next.takeIncoming(target, requester),
        )
        assertEquals(requester, taken.request.requesterId)
    }

    @Test
    fun `restore skips expired requests and requests that a newer request replaced`() {
        val clock = MutableClock(start)
        val service = TeleportRequestService(clock = clock)
        val requester = UUID.randomUUID()
        val target = UUID.randomUUID()
        service.create(requester, "Alex", target, "Blair", false)
        val replaced = request(requester, target, expiresAt = start.plusSeconds(30))
        val expired = request(UUID.randomUUID(), target, expiresAt = start.minusSeconds(1))

        val restored = service.restore(listOf(replaced, expired))

        assertEquals(emptyList<TeleportRequest>(), restored)
        assertEquals(1, service.snapshot().size)
    }

    private fun request(
        requesterId: UUID,
        targetId: UUID,
        expiresAt: Instant,
    ) = TeleportRequest(
        requesterId = requesterId,
        requesterName = "Requester",
        targetId = targetId,
        targetName = "Target",
        createdAt = start,
        expiresAt = expiresAt,
        silent = false,
        direction = TeleportRequest.Direction.TO,
    )
}
