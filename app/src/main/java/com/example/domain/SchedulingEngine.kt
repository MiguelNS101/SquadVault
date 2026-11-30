package com.example.domain

import com.example.data.model.EventType
import com.example.data.model.RsvpStatus
import com.example.data.model.ScheduledEvent

data class RsvpSummary(
    val goingCount: Int,
    val maybeCount: Int,
    val declinedCount: Int
)

object SchedulingEngine {

    fun summarizeRsvps(event: ScheduledEvent): RsvpSummary {
        var going = 0
        var maybe = 0
        var declined = 0
        event.rsvps.values.forEach { raw ->
            when (raw.uppercase()) {
                RsvpStatus.GOING.name -> going++
                RsvpStatus.MAYBE.name -> maybe++
                RsvpStatus.DECLINED.name -> declined++
            }
        }
        return RsvpSummary(going, maybe, declined)
    }

    fun findOverlappingReservations(
        existingEvents: List<ScheduledEvent>,
        accountId: String?,
        newStartMillis: Long,
        newDurationMinutes: Int,
        ignoreEventId: String? = null
    ): List<ScheduledEvent> {
        if (accountId.isNullOrBlank()) return emptyList()
        val newEndMillis = newStartMillis + newDurationMinutes * 60_000L
        return existingEvents.filter { ev ->
            if (ev.id == ignoreEventId) return@filter false
            if (ev.parsedType() != EventType.SLOT_RESERVATION) return@filter false
            if (ev.accountId != accountId) return@filter false
            val start = ev.startAt?.toDate()?.time ?: return@filter false
            val end = start + ev.durationMinutes * 60_000L
            newStartMillis < end && newEndMillis > start
        }
    }
}
