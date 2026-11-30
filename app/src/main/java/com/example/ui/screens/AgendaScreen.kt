package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.EventType
import com.example.data.model.RsvpStatus
import com.example.data.model.ScheduledEvent
import com.example.domain.SchedulingEngine
import com.example.ui.SquadVaultUiState
import com.example.ui.components.EmptyModuleState
import com.example.ui.components.SquadCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalSquadColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

@Composable
fun AgendaScreen(
    state: SquadVaultUiState,
    onCreateFamily: () -> Unit,
    onCreateEvent: (EventType, String, String?, String?, Long, Int, String?) -> Unit,
    onSetRsvp: (ScheduledEvent, RsvpStatus) -> Unit
) {
    val family = state.activeFamily
    val ext = LocalSquadColors.current
    var filterType by remember { mutableStateOf<EventType?>(null) }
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

    val events = remember(state.live.scheduledEvents, filterType) {
        state.live.scheduledEvents
            .filter { filterType == null || it.parsedType() == filterType }
            .sortedBy { it.startAt?.toDate()?.time ?: Long.MAX_VALUE }
    }
    val dateFmt = remember { SimpleDateFormat("dd/MM · HH:mm", Locale.getDefault()) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("fab_add_event")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Agendar evento")
            }
        }
    ) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 84.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = filterType == null,
                        onClick = { filterType = null },
                        label = { Text("Todos (${state.live.scheduledEvents.size})") }
                    )
                    FilterChip(
                        selected = filterType == EventType.COOP_SESSION,
                        onClick = { filterType = if (filterType == EventType.COOP_SESSION) null else EventType.COOP_SESSION },
                        label = { Text("Jogatinas Co-op") }
                    )
                    FilterChip(
                        selected = filterType == EventType.SLOT_RESERVATION,
                        onClick = { filterType = if (filterType == EventType.SLOT_RESERVATION) null else EventType.SLOT_RESERVATION },
                        label = { Text("Reservas") }
                    )
                }
            }

            if (events.isEmpty()) {
                item {
                    EmptyModuleState(
                        icon = Icons.Rounded.CalendarMonth,
                        title = "Agenda livre por enquanto",
                        subtitle = "Marque uma jogatina Co-op com RSVP ou reserve um slot de conta sem sobreposição.",
                        actionLabel = "Agendar Agora",
                        onAction = { showCreateDialog = true }
                    )
                }
            } else {
                items(events, key = { it.id }) { ev ->
                    val summary = SchedulingEngine.summarizeRsvps(ev)
                    val myRsvp = ev.rsvpFor(state.currentUserId)
                    val linkedAccount = state.live.accounts.firstOrNull { it.id == ev.accountId }
                    val startStr = ev.startAt?.toDate()?.let { dateFmt.format(it) } ?: "A definir"

                    SquadCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ev.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "$startStr · ${ev.durationMinutes} min · por ${family.memberSnapshot(ev.createdByUid).name}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(
                                text = ev.parsedType().label,
                                color = if (ev.parsedType() == EventType.COOP_SESSION) MaterialTheme.colorScheme.primary else ext.statusOffered
                            )
                        }

                        if (linkedAccount != null || !ev.voiceChannel.isNullOrBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (linkedAccount != null) {
                                    StatusPill("Conta: ${linkedAccount.name}", ext.statusInUse)
                                }
                                if (!ev.voiceChannel.isNullOrBlank()) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.HeadsetMic, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(4.dp))
                                        Text(ev.voiceChannel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Confirmados: ${summary.goingCount} · Talvez: ${summary.maybeCount} · Não vão: ${summary.declinedCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            RsvpStatus.entries.forEach { rsvp ->
                                val selected = myRsvp == rsvp
                                if (selected) {
                                    Button(
                                        onClick = { onSetRsvp(ev, rsvp) },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) { Text(rsvp.label, style = MaterialTheme.typography.labelMedium) }
                                } else {
                                    OutlinedButton(
                                        onClick = { onSetRsvp(ev, rsvp) },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) { Text(rsvp.label, style = MaterialTheme.typography.labelMedium) }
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
    var voiceChannel by remember { mutableStateOf("Discord #jogatina") }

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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Novo Agendamento") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    label = { Text("Título") },
                    placeholder = { Text("Ex: Raid Destiny 2 / Reserva PSN") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (state.live.accounts.isNotEmpty()) {
                    Text("Conta vinculada", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        state.live.accounts.forEach { acc ->
                            FilterChip(
                                selected = selectedAccountId == acc.id,
                                onClick = { selectedAccountId = acc.id },
                                label = { Text(acc.name) }
                            )
                        }
                    }
                }
                Text("Quando começar", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(1 to "+1h", 2 to "+2h", 4 to "+4h", 24 to "Amanhã").forEach { (h, lbl) ->
                        FilterChip(
                            selected = offsetHours == h,
                            onClick = { offsetHours = h },
                            label = { Text(lbl) }
                        )
                    }
                }
                Text("Duração", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(60 to "1h", 90 to "1h30", 120 to "2h", 180 to "3h").forEach { (m, lbl) ->
                        FilterChip(
                            selected = durationMinutes == m,
                            onClick = { durationMinutes = m },
                            label = { Text(lbl) }
                        )
                    }
                }
                if (type == EventType.COOP_SESSION) {
                    OutlinedTextField(
                        value = voiceChannel,
                        onValueChange = { voiceChannel = it.take(80) },
                        label = { Text("Canal de voz") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (overlaps.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Conflito com reserva \"${overlaps.first().title}\" nesta conta!",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        type,
                        title.trim(),
                        if (type == EventType.SLOT_RESERVATION) selectedAccountId else selectedAccountId,
                        null,
                        proposedStart,
                        durationMinutes,
                        if (type == EventType.COOP_SESSION) voiceChannel.ifBlank { null } else null
                    )
                },
                enabled = title.isNotBlank() && overlaps.isEmpty()
            ) { Text("Agendar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
