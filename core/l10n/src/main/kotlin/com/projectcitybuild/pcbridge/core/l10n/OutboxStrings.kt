package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder

class OutboxStrings internal constructor() {
    val errorInvalidEventId = mm(
        "<${Hex.ERROR}>Error: Event ID must be a UUID or 'all'</${Hex.ERROR}>",
    )

    val errorEventNotFailed = mm(
        "<${Hex.ERROR}>Error: No failed event exists with that ID</${Hex.ERROR}>",
    )

    val failedEventsEmpty = mm(
        "<${Hex.SECONDARY}>There are no failed outbox events</${Hex.SECONDARY}>",
    )

    fun failedEventsHeader(limit: Int) = mm(
        "<${Hex.SECONDARY}>Failed outbox events (up to <${Hex.DYNAMIC}><limit></${Hex.DYNAMIC}>):</${Hex.SECONDARY}>",
        Placeholder.unparsed("limit", limit.toString()),
    )

    fun failedEventEntry(
        id: String,
        eventType: String,
        attempts: Int,
        error: String?,
    ) = mm(
        "<${Hex.DYNAMIC}><id></${Hex.DYNAMIC}> <${Hex.SECONDARY}>type</${Hex.SECONDARY}> " +
            "<${Hex.DYNAMIC}><type></${Hex.DYNAMIC}> <${Hex.SECONDARY}>attempts</${Hex.SECONDARY}> " +
            "<${Hex.DYNAMIC}><attempts></${Hex.DYNAMIC}> <${Hex.SECONDARY}>error</${Hex.SECONDARY}> " +
            "<${Hex.DYNAMIC}><error></${Hex.DYNAMIC}>",
        Placeholder.unparsed("id", id),
        Placeholder.unparsed("type", eventType),
        Placeholder.unparsed("attempts", attempts.toString()),
        Placeholder.unparsed("error", error ?: "unknown"),
    )

    fun eventsRequeued(count: Int) = mm(
        "<${Hex.SUCCESS}>Requeued <${Hex.DYNAMIC}><count></${Hex.DYNAMIC}> failed event(s) for delivery</${Hex.SUCCESS}>",
        Placeholder.unparsed("count", count.toString()),
    )

    fun eventsCleared(count: Int) = mm(
        "<${Hex.SUCCESS}>Deleted <${Hex.DYNAMIC}><count></${Hex.DYNAMIC}> failed event(s)</${Hex.SUCCESS}>",
        Placeholder.unparsed("count", count.toString()),
    )
}
