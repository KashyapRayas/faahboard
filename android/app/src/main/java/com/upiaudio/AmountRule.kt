package com.upiaudio

import java.math.BigDecimal

/**
 * "Play [soundId] for [direction] payments of ₹[min] or more." The event's usual sound (Faaah and Cash register
 * unless you change them) plays for every payment no rule catches, and for SMS that carry no amount. When several rules
 * match, the one with the highest minimum wins. A sound has at most one rule per direction.
 */
data class AmountRule(val direction: UpiParser.Direction, val soundId: String, val min: Long) {

    companion object {
        /** The largest minimum the app accepts: ₹10 crore. */
        const val MAX_MIN = 100_000_000L

        /** The sound the matching rule picks, or null when none matches (or the SMS had no amount). */
        fun pick(
            rules: List<AmountRule>,
            direction: UpiParser.Direction,
            amount: String?,
            isKnown: (String) -> Boolean = { true },
        ): String? {
            val value = amount?.replace(",", "")?.trim()?.toBigDecimalOrNull() ?: return null
            return rules
                .filter { it.direction == direction && isKnown(it.soundId) && value >= BigDecimal.valueOf(it.min) }
                .maxByOrNull { it.min }
                ?.soundId
        }

        /** One rule per line, "SENT|500|file:Song.mp3". Sound ids never hold a line break. */
        fun encode(rules: List<AmountRule>): String = rules.joinToString("\n") { "${it.direction.name}|${it.min}|${it.soundId}" }

        fun decode(text: String?): List<AmountRule> = text.orEmpty().lines().mapNotNull { line ->
            val parts = line.split('|', limit = 3)
            if (parts.size != 3) return@mapNotNull null
            val direction = UpiParser.Direction.entries.firstOrNull { it.name == parts[0] } ?: return@mapNotNull null
            val min = parts[1].toLongOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
            AmountRule(direction, parts[2], min)
        }
    }
}
