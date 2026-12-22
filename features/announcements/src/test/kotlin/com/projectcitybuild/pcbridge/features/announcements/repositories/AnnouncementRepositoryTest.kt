package com.projectcitybuild.pcbridge.features.announcements.repositories

import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.RemoteConfigKeyValues
import com.projectcitybuild.pcbridge.core.pcbridgeapi.pcb.models.RemoteConfigVersion
import com.projectcitybuild.pcbridge.features.announcements.domain.data.AnnouncementState
import com.projectcitybuild.pcbridge.features.announcements.domain.data.announcementStateKey
import com.projectcitybuild.pcbridge.runtime.remoteconfig.RemoteConfig
import com.projectcitybuild.pcbridge.runtime.state.store.Store
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

class AnnouncementRepositoryTest {
    private val remoteConfig = mock<RemoteConfig>()
    private val store = mock<Store>()
    private val repository = AnnouncementRepository(remoteConfig, store)
    private var savedState = AnnouncementState()

    @BeforeEach
    fun setUp() = runTest {
        whenever(store.state(announcementStateKey)).thenAnswer { savedState }
        whenever(store.mutate(eq(announcementStateKey), any())).thenAnswer { invocation ->
            savedState = invocation.getArgument<(AnnouncementState) -> AnnouncementState>(1)(savedState)
            savedState
        }
    }

    @Test
    fun `cycles through every announcement`() = runTest {
        givenAnnouncements("a", "b", "c")

        val firstCycle = List(3) { repository.getNextAnnouncement() }
        val secondCycle = List(3) { repository.getNextAnnouncement() }

        assertEquals(setOf("a", "b", "c"), firstCycle.toSet())
        assertEquals(firstCycle, secondCycle)
    }

    @Test
    fun `continues when the list becomes shorter than the saved position`() = runTest {
        givenAnnouncements("a", "b", "c", "d")
        repeat(3) { repository.getNextAnnouncement() }

        givenAnnouncements("x", "y")

        assertTrue(repository.getNextAnnouncement() in setOf("x", "y"))
    }

    private fun givenAnnouncements(vararg messages: String) {
        whenever(remoteConfig.latest).thenReturn(
            RemoteConfigVersion(
                version = 1,
                config = RemoteConfigKeyValues(
                    announcements = RemoteConfigKeyValues.Announcements(messages = messages.toList()),
                ),
            ),
        )
    }
}
