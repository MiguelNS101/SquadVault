package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.EventType
import com.example.data.model.RsvpStatus
import com.example.data.model.ScheduledEvent
import com.example.domain.SchedulingEngine
import com.example.ui.SquadVaultUiState
import com.example.ui.components.EmptyModuleState
import com.example.ui.components.GameCoverArtwork
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.SquadBottomSheet
import com.example.ui.components.SquadCard
import com.example.ui.components.StatusPill
import com.example.ui.components.gameArtPalette
import com.example.ui.theme.LocalSquadColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

private enum class AgendaFilter(val label: String) {
    ALL("Todos"),
    COOP("Co-op"),
    RESERVATIONS("Reservas"),
    MINE("Meus")
}

@Composable
fun AgendaScreen(
    state: SquadVaultUiState,
    onCreateFamily: () -> Unit,
    onCreateEvent: (EventType, String, String?, String?, Long, Int, String?) -> Unit,
    onSetRsvp: (ScheduledEvent, RsvpStatus) -> Unit
) {
    val family = state.activeFamily
    val ext = LocalSquadColors.current
    var filter by remember { mutableStateOf(AgendaFilter.ALL) }
    var selectedDayOffset by remember { mutableStateOf<Int?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    if (family == null) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            EmptyModuleState(
                icon = Icons.Rounded.CalendarMonth,
                title = "Nenhuma família ativa",
                subtitle = "Crie ou entre em uma família para agendar jogatinas Co-op e reservas de slot.",
                actionLabel = "Criar Família",
                onAction = onCreateFamily
            )
        }
        return
    }

    val ptLocale = remember { Locale.forLanguageTag("pt-BR") }
    val dayKeyFmt = remember { SimpleDateFormat("yyyyMMdd", Locale.US) }
    val dayNameFmt = remember { SimpleDateFormat("EEE", ptLocale) }
    val dayNumFmt = remember { SimpleDateFormat("dd", Locale.US) }
    val dayHeaderFmt = remember { SimpleDateFormat("dd/MM", Locale.US) }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.US) }

    val next7Days = remember {
        val cal = Calendar.getInstance()
        (0..6).map { offset ->
            val c = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
            Triple(offset, dayKeyFmt.format(c.time), c.time)
        }
    }

    val eventsByDayKey = remember(state.live.scheduledEvents) {
        state.live.scheduledEvents.groupBy { ev ->
            ev.startAt?.toDate()?.let { dayKeyFmt.format(it) } ?: ""
        }
    }

    val filteredEvents = remember(state.live.scheduledEvents, filter, selectedDayOffset, state.currentUserId) {
        val targetDayKey = selectedDayOffset?.let { off -> next7Days.getOrNull(off)?.second }
        state.live.scheduledEvents
            .filter { ev ->
                val matchesFilter = when (filter) {
                    AgendaFilter.ALL -> true
                    AgendaFilter.COOP -> ev.parsedType() == EventType.COOP_SESSION
                    AgendaFilter.RESERVATIONS -> ev.parsedType() == EventType.SLOT_RESERVATION
                    AgendaFilter.MINE -> ev.createdByUid == state.currentUserId || ev.rsvpFor(state.currentUserId) == RsvpStatus.GOING
                }
                val matchesDay = targetDayKey == null ||
                    (ev.startAt?.toDate()?.let { dayKeyFmt.format(it) } == targetDayKey)
                matchesFilter && matchesDay
            }
            .sortedBy { it.startAt?.toDate()?.time ?: Long.MAX_VALUE }
    }

    val todayKey = next7Days.first().second

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Top Filter Strip + Inline "+ Agendar" Button (Screenshot 6)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AgendaFilter.entries.forEach { f ->
                        FilterChip(
                            selected = filter == f,
                            onClick = { filter = f },
                            label = { Text(f.label) }
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { showCreateDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("fab_add_event")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Agendar", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Interactive 7-Day Calendar Strip with Event Dots
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                next7Days.forEach { (offset, key, date) ->
                    val isSelected = selectedDayOffset == offset
                    val dayEvents = eventsByDayKey[key].orEmpty()
                    val hasCoop = dayEvents.any { it.parsedType() == EventType.COOP_SESSION }
                    val hasReservation = dayEvents.any { it.parsedType() == EventType.SLOT_RESERVATION }
                    val weekdayLabel = if (offset == 0) "Hoje" else dayNameFmt.format(date).replace(".", "").replaceFirstChar { it.uppercase() }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary else ext.cardBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                selectedDayOffset = if (isSelected) null else offset
                            }
                            .testTag("agenda_day_$offset")
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = weekdayLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected || offset == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            Text(
                                text = dayNumFmt.format(date),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.height(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (hasCoop) {
                                    Box(Modifier.size(5.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                                }
                                if (hasReservation) {
                                    Box(Modifier.size(5.dp).clip(CircleShape).background(ext.statusInUse))
                                }
                            }
                        }
                    }
                }
            }
        }

        if (filteredEvents.isEmpty()) {
            item {
                EmptyModuleState(
                    icon = Icons.Rounded.CalendarMonth,
                    title = "Agenda livre neste período",
                    subtitle = "Marque uma jogatina Co-op com RSVP ou reserve um slot de conta sem sobreposição.",
                    actionLabel = "Agendar Agora",
                    onAction = { showCreateDialog = true }
                )
            }
        } else {
            val groupedByDay = filteredEvents.groupBy { ev ->
                val d = ev.startAt?.toDate()
                if (d == null) "A definir"
                else if (dayKeyFmt.format(d) == todayKey) "Hoje · ${dayHeaderFmt.format(d)}"
                else "${dayNameFmt.format(d).replace(".", "").replaceFirstChar { it.uppercase() }} · ${dayHeaderFmt.format(d)}"
            }

            groupedByDay.forEach { (dayLabel, dayEvents) ->
                item(key = "day_hdr_$dayLabel") {
                    Text(
                        text = dayLabel,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                items(dayEvents, key = { it.id }) { ev ->
                    val summary = SchedulingEngine.summarizeRsvps(ev)
                    val myRsvp = ev.rsvpFor(state.currentUserId)
                    val linkedAccount = state.live.accounts.firstOrNull { it.id == ev.accountId }
                    val linkedGame = state.live.games.firstOrNull { it.id == ev.gameId }
                    val isCoop = ev.parsedType() == EventType.COOP_SESSION
                    val startDate = ev.startAt?.toDate()
                    val endDate = startDate?.let { Date(it.time + TimeUnit.MINUTES.toMillis(ev.durationMinutes.toLong())) }
                    val timeRange = if (startDate != null && endDate != null) {
                        val hrsStr = if (ev.durationMinutes % 60 == 0) "${ev.durationMinutes / 60}h" else "${ev.durationMinutes}m"
                        "${timeFmt.format(startDate)} - ${timeFmt.format(endDate)} ($hrsStr)"
                    } else "${ev.durationMinutes} min"

                    val countdownText = startDate?.let { sd ->
                        val diffMs = sd.time - System.currentTimeMillis()
                        if (diffMs <= 0) "Em andamento / encerrado"
                        else {
                            val hrs = TimeUnit.MILLISECONDS.toHours(diffMs)
                            val mins = TimeUnit.MILLISECONDS.toMinutes(diffMs) % 60
                            if (hrs > 24) "Em ${hrs / 24}d ${hrs % 24}h" else "Começa em ${hrs}h ${mins}m"
                        }
                    } ?: ""

                    val totalSeats = linkedGame?.parsedCopies()?.sumOf { it.seats } ?: 0
                    val overbooked = isCoop && totalSeats > 0 && summary.goingCount > totalSeats
                    val palette = gameArtPalette(linkedGame?.title ?: ev.title)

                    SquadCard(
                        highlightBorder = if (isCoop) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f) else ext.statusInUse.copy(alpha = 0.35f)
                    ) {
                        // Top Row: Type badge + Countdown
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(
                                text = ev.parsedType().label,
                                color = if (isCoop) MaterialTheme.colorScheme.primary else ext.statusInUse
                            )
                            if (countdownText.isNotBlank()) {
                                Text(
                                    text = countdownText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        // Body: Cover Thumbnail + Event Details
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                            GameCoverArtwork(
                                title = linkedGame?.title ?: ev.title,
                                coverUrl = linkedGame?.coverUrl,
                                watermarkSize = 26.dp,
                                customWatermark = if (isCoop) Icons.Rounded.Groups else palette.watermark,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = ev.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Schedule,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = timeRange,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (linkedAccount != null) {
                                        StatusPill(linkedAccount.name, MaterialTheme.colorScheme.secondary)
                                    }
                                    if (linkedGame != null) {
                                        StatusPill(linkedGame.title, MaterialTheme.colorScheme.primary)
                                    }
                                    if (!ev.voiceChannel.isNullOrBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(Icons.Rounded.HeadsetMic, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)
                                                Spacer(Modifier.width(4.dp))
                                                Text(ev.voiceChannel, style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Amber Overbooking Warning Banner (Screenshot 6)
                        if (overbooked) {
                            Spacer(Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ext.statusInUse.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, ext.statusInUse.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = ext.statusInUse, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Atenção: ${summary.goingCount} confirmados, mas a família tem $totalSeats acesso(s) simultâneo(s).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ext.statusInUse
                                    )
                                }
                            }
                        }

                        // RSVP Buttons + Confirmed Avatar Row
                        if (isCoop) {
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                listOf(
                                    Triple(RsvpStatus.GOING, "Vou", Icons.Rounded.Check),
                                    Triple(RsvpStatus.MAYBE, "Talvez", Icons.Rounded.HelpOutline),
                                    Triple(RsvpStatus.DECLINED, "Não vou", Icons.Rounded.Close)
                                ).forEach { (rsvp, label, icon) ->
                                    val selected = myRsvp == rsvp
                                    val activeBg = when (rsvp) {
                                        RsvpStatus.GOING -> ext.statusAvailable.copy(alpha = 0.22f)
                                        RsvpStatus.MAYBE -> ext.statusInUse.copy(alpha = 0.22f)
                                        RsvpStatus.DECLINED -> ext.statusUrgent.copy(alpha = 0.22f)
                                    }
                                    val activeContent = when (rsvp) {
                                        RsvpStatus.GOING -> ext.statusAvailable
                                        RsvpStatus.MAYBE -> ext.statusInUse
                                        RsvpStatus.DECLINED -> ext.statusUrgent
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selected) activeBg else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                        border = BorderStroke(1.dp, if (selected) activeContent else ext.cardBorder),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { onSetRsvp(ev, rsvp) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = null,
                                                tint = if (selected) activeContent else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (selected) activeContent else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(8.dp))
                            val goingMembers = ev.rsvps.filterValues { it.equals(RsvpStatus.GOING.name, ignoreCase = true) }
                                .keys.map { family.memberSnapshot(it) }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Text("Vão: ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    goingMembers.take(4).forEach { m ->
                                        PlayerAvatar(m.name, m.avatarColorHex, size = 20.dp)
                                        Spacer(Modifier.width(3.dp))
                                    }
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = goingMembers.joinToString(", ") { it.name.substringBefore(" ") }.ifBlank { "ninguém ainda" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                val maxSlots = linkedGame?.maxCoopPlayers?.takeIf { it > 1 } ?: 4
                                StatusPill("${summary.goingCount}/$maxSlots vagas", MaterialTheme.colorScheme.primary)
                            }
                        } else {
                            Spacer(Modifier.height(8.dp))
                            val creator = family.memberSnapshot(ev.createdByUid)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.background.copy(alpha = 0.6f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    PlayerAvatar(creator.name, creator.avatarColorHex, size = 24.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Reservado por ${creator.name}", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateEventDialog(
            state = state,
            onConfirm = { type, title, accId, gameId, startMs, duration, voice ->
                onCreateEvent(type, title, accId, gameId, startMs, duration, voice)
                showCreateDialog = false
            },
            onDismiss = { showCreateDialog = false }
        )
    }
}

@Composable
private fun CreateEventDialog(
    state: SquadVaultUiState,
    onConfirm: (EventType, String, String?, String?, Long, Int, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var type by remember { mutableStateOf(EventType.COOP_SESSION) }
    var title by remember { mutableStateOf("") }
    var selectedAccountId by remember { mutableStateOf<String?>(state.live.accounts.firstOrNull()?.id) }
    var offsetHours by remember { mutableIntStateOf(2) }
    var durationMinutes by remember { mutableIntStateOf(90) }
    var voiceChannel by remember { mutableStateOf("") }

    val proposedStart = remember(offsetHours) {
        System.currentTimeMillis() + TimeUnit.HOURS.toMillis(offsetHours.toLong())
    }
    val overlaps = remember(type, selectedAccountId, proposedStart, durationMinutes, state.live.scheduledEvents) {
        if (type == EventType.SLOT_RESERVATION) {
            SchedulingEngine.findOverlappingReservations(
                existingEvents = state.live.scheduledEvents,
                accountId = selectedAccountId,
                newStartMillis = proposedStart,
                newDurationMinutes = durationMinutes
            )
        } else emptyList()
    }

    SquadBottomSheet(
        onDismiss = onDismiss,
        title = "Agendar na Família",
        subtitle = "Combine jogatinas co-op ou reserve um slot com aviso de conflito",
        icon = Icons.Rounded.CalendarMonth,
        footer = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
            Button(
                onClick = {
                    onConfirm(type, title.trim(), selectedAccountId, null, proposedStart, durationMinutes, voiceChannel.ifBlank { null })
                },
                enabled = title.isNotBlank() && overlaps.isEmpty(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("confirm_create_event_btn")
            ) { Text("Agendar") }
        }
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            EventType.entries.forEach { t ->
                FilterChip(
                    selected = type == t,
                    onClick = { type = t },
                    label = { Text(t.label) }
                )
            }
        }
        OutlinedTextField(
            value = title,
            onValueChange = { title = it.take(100) },
            label = { Text("Título da sessão") },
            placeholder = { Text("Ex: Raid Monster Hunter Co-op") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("new_event_title_input")
        )
        Text("Início em:", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(1 to "+1h", 2 to "+2h", 4 to "+4h", 24 to "Amanhã", 48 to "+2 dias").forEach { (h, label) ->
                FilterChip(selected = offsetHours == h, onClick = { offsetHours = h }, label = { Text(label) })
            }
        }
        Text("Duração:", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(60 to "1h", 90 to "1h30", 120 to "2h", 180 to "3h").forEach { (m, label) ->
                FilterChip(selected = durationMinutes == m, onClick = { durationMinutes = m }, label = { Text(label) })
            }
        }
        if (state.live.accounts.isNotEmpty()) {
            Text("Conta vinculada:", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                state.live.accounts.forEach { acc ->
                    FilterChip(
                        selected = selectedAccountId == acc.id,
                        onClick = { selectedAccountId = if (selectedAccountId == acc.id) null else acc.id },
                        label = { Text(acc.name) }
                    )
                }
            }
        }
        OutlinedTextField(
            value = voiceChannel,
            onValueChange = { voiceChannel = it.take(80) },
            label = { Text("Canal de voz (opcional)") },
            placeholder = { Text("Ex: Discord #jogatina") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
        if (overlaps.isNotEmpty()) {
            Text(
                text = "Conflito: já existe reserva para esta conta nesse horário!",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}
