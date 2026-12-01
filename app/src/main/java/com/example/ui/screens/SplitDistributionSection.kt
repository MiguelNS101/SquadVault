package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.Family
import com.example.domain.SettlementEngine
import com.example.domain.formatBrlCents
import com.example.ui.theme.LocalSquadColors
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

internal fun parsePercentInput(raw: String): Double {
    val clean = raw.trim().replace("%", "").replace(" ", "").replace(",", ".")
    val value = clean.toDoubleOrNull() ?: 0.0
    return value.coerceIn(0.0, 100.0)
}

internal fun formatPercentLabel(pct: Double): String {
    val rounded = round(pct * 10.0) / 10.0
    return if (abs(rounded - rounded.toInt()) < 0.05) {
        "${rounded.toInt()}%"
    } else {
        String.format(Locale.US, "%.1f%%", rounded).replace(".", ",")
    }
}

internal fun buildEqualPercentageStrings(uids: Collection<String>): Map<String, String> {
    val list = uids.distinct()
    if (list.isEmpty()) return emptyMap()
    // Distribute 1000 tenths of a percent so the sum is always exact 100.0%
    val totalTenths = 1000
    val base = totalTenths / list.size
    var rem = totalTenths % list.size
    return list.associateWith {
        val tenths = base + if (rem > 0) {
            rem--
            1
        } else 0
        if (tenths % 10 == 0) {
            (tenths / 10).toString()
        } else {
            String.format(Locale.US, "%.1f", tenths / 10.0)
        }
    }
}

internal fun resolveCustomPercentages(
    selectedParticipants: Set<String>,
    percentInputs: Map<String, String>
): Map<String, Double> {
    return selectedParticipants.associateWith { uid ->
        parsePercentInput(percentInputs[uid].orEmpty())
    }.filterValues { it > 0.0 }
}

internal fun isPercentageSplitValid(
    useCustomPercent: Boolean,
    selectedParticipants: Set<String>,
    percentInputs: Map<String, String>
): Boolean {
    if (selectedParticipants.isEmpty()) return false
    if (!useCustomPercent) return true
    val sum = selectedParticipants.sumOf { parsePercentInput(percentInputs[it].orEmpty()) }
    return abs(sum - 100.0) <= 0.05 && selectedParticipants.any { parsePercentInput(percentInputs[it].orEmpty()) > 0.0 }
}

@Composable
internal fun SplitDistributionSection(
    family: Family,
    title: String,
    totalCentsPreview: Int,
    selectedParticipants: Set<String>,
    useCustomPercent: Boolean,
    percentInputs: Map<String, String>,
    onToggleCustomPercent: (Boolean) -> Unit,
    onUpdateSelected: (Set<String>) -> Unit,
    onUpdatePercentInputs: (Map<String, String>) -> Unit
) {
    val ext = LocalSquadColors.current
    val members = remember(family) { family.allMembers() }

    val parsedMap = remember(selectedParticipants, percentInputs, useCustomPercent) {
        if (useCustomPercent) {
            selectedParticipants.associateWith { parsePercentInput(percentInputs[it].orEmpty()) }
        } else {
            emptyMap()
        }
    }
    val totalPct = remember(parsedMap) { parsedMap.values.sum() }
    val diffPct = 100.0 - totalPct
    val isValidPct = abs(diffPct) <= 0.05

    val previewShares = remember(totalCentsPreview, selectedParticipants, parsedMap, useCustomPercent) {
        if (totalCentsPreview <= 0 || selectedParticipants.isEmpty()) {
            emptyMap()
        } else if (useCustomPercent) {
            SettlementEngine.allocateCentsByPercentage(
                totalCents = totalCentsPreview,
                participantUids = selectedParticipants.toList(),
                percentagesByUid = parsedMap
            )
        } else {
            SettlementEngine.allocateCentsByPercentage(
                totalCents = totalCentsPreview,
                participantUids = selectedParticipants.toList(),
                percentagesByUid = null
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !useCustomPercent,
                onClick = { onToggleCustomPercent(false) },
                leadingIcon = {
                    Icon(Icons.Rounded.Balance, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                label = { Text("Divisão Igual") },
                modifier = Modifier.testTag("split_mode_equal")
            )
            FilterChip(
                selected = useCustomPercent,
                onClick = {
                    if (!useCustomPercent) {
                        val hasExisting = selectedParticipants.any { parsePercentInput(percentInputs[it].orEmpty()) > 0.0 }
                        if (!hasExisting) {
                            onUpdatePercentInputs(buildEqualPercentageStrings(selectedParticipants))
                        }
                    }
                    onToggleCustomPercent(true)
                },
                leadingIcon = {
                    Icon(Icons.Rounded.Percent, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                label = { Text("Por Porcentagem") },
                modifier = Modifier.testTag("split_mode_percent")
            )
        }

        if (useCustomPercent) {
            val statusColor = if (isValidPct) ext.statusAvailable else ext.statusUrgent
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = statusColor.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (isValidPct) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = when {
                                isValidPct -> "Total: 100% fechado"
                                diffPct > 0 -> "Total: ${formatPercentLabel(totalPct)} · Faltam ${formatPercentLabel(diffPct)}"
                                else -> "Total: ${formatPercentLabel(totalPct)} · Excede ${formatPercentLabel(-diffPct)}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = statusColor
                        )
                    }
                    TextButton(
                        onClick = {
                            onUpdatePercentInputs(buildEqualPercentageStrings(selectedParticipants))
                        },
                        enabled = selectedParticipants.isNotEmpty(),
                        modifier = Modifier.testTag("equalize_percent_btn")
                    ) {
                        Text("Igualar %", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        members.forEach { m ->
            val checked = m.uid in selectedParticipants
            val previewCents = previewShares[m.uid] ?: 0
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val next = if (checked) selectedParticipants - m.uid else selectedParticipants + m.uid
                        onUpdateSelected(next)
                        if (useCustomPercent) {
                            onUpdatePercentInputs(buildEqualPercentageStrings(next))
                        }
                    }
                    .padding(vertical = 2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { isChecked ->
                            val next = if (isChecked) selectedParticipants + m.uid else selectedParticipants - m.uid
                            onUpdateSelected(next)
                            if (useCustomPercent) {
                                onUpdatePercentInputs(buildEqualPercentageStrings(next))
                            }
                        }
                    )
                    Column {
                        Text(m.name, style = MaterialTheme.typography.bodyMedium)
                        if (checked && totalCentsPreview > 0) {
                            Text(
                                text = formatBrlCents(previewCents),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                if (useCustomPercent && checked) {
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(
                        value = percentInputs[m.uid].orEmpty(),
                        onValueChange = { raw ->
                            val filtered = raw.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(5)
                            onUpdatePercentInputs(percentInputs + (m.uid to filtered))
                        },
                        suffix = { Text("%") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .width(96.dp)
                            .height(52.dp)
                            .testTag("percent_input_${m.uid}")
                    )
                }
            }
        }
    }
}
