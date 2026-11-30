package com.example.domain

import com.example.data.model.DiscordTrigger

object DiscordWebhookEngine {

    private fun embedColor(trigger: DiscordTrigger): Int = when (trigger) {
        DiscordTrigger.CHECK_IN_OUT -> 0x5EEAD4
        DiscordTrigger.QUEUE_OFFER -> 0x38BDF8
        DiscordTrigger.NEW_EVENT -> 0xCBA6F7
        DiscordTrigger.NEW_CROWDFUND -> 0xFBBF24
        DiscordTrigger.CROWDFUND_DONE -> 0x34D399
        DiscordTrigger.TWO_FA_REQUEST -> 0xFB7185
        DiscordTrigger.NEW_GAME -> 0x818CF8
    }

    private fun esc(raw: String): String = buildString(raw.length + 8) {
        raw.forEach { ch ->
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }

    fun buildPayloadJson(
        familyName: String,
        familyEmoji: String,
        trigger: DiscordTrigger,
        title: String,
        description: String,
        fields: List<Pair<String, String>> = emptyList()
    ): String {
        val fieldsJson = if (fields.isEmpty()) "" else {
            val items = fields.joinToString(",") { (k, v) ->
                """{"name":"${esc(k)}","value":"${esc(v)}","inline":true}"""
            }
            ""","fields":[$items]"""
        }
        val embed = """{"title":"${esc("$familyEmoji $title")}","description":"${esc(description)}","color":${embedColor(trigger)}$fieldsJson,"footer":{"text":"${esc("SquadVault • $familyName")}"}}"""
        return """{"username":"SquadVault","embeds":[$embed]}"""
    }
}
