package com.projectcitybuild.pcbridge.features.announcements

import com.projectcitybuild.pcbridge.features.announcements.actions.StartAnnouncementTimer
import com.projectcitybuild.pcbridge.features.announcements.listeners.AnnouncementConfigListener
import com.projectcitybuild.pcbridge.features.announcements.repositories.AnnouncementRepository
import com.projectcitybuild.pcbridge.runtime.features.paperFeature
import com.projectcitybuild.pcbridge.runtime.lifecycle.BackgroundService
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module

val announcementsModule =
    module {
        paperFeature("announcements") {
            listeners(get<AnnouncementConfigListener>())
        }

        singleOf(::AnnouncementRepository)
        singleOf(::StartAnnouncementTimer)
        singleOf(::AnnouncementBackgroundService) bind BackgroundService::class
        factoryOf(::AnnouncementConfigListener)
    }
