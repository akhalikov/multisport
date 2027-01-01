package multisport.infrastructure.outbound

import com.fasterxml.jackson.databind.JsonNode
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

internal fun JsonNode.double(field: String): Double? = path(field).takeIf { it.isNumber }?.doubleValue()

internal fun JsonNode.float(field: String): Float? = double(field)?.toFloat()

internal fun JsonNode.int(field: String): Int? = double(field)?.toInt()

internal fun JsonNode.short(field: String): Short? = int(field)?.toShort()

internal fun JsonNode.text(field: String): String? = path(field).textValue()

internal fun JsonNode.localTime(field: String): LocalDateTime? =
    text(field)?.let { LocalDateTime.parse(it.replace(' ', 'T'), DateTimeFormatter.ISO_DATE_TIME) }

// Garmin's API description calls the sleep times both "date-time" and "in ms", so both are read.
internal fun JsonNode.utcTime(field: String): OffsetDateTime? {
    val epochMilliseconds = path(field).asText().toLongOrNull() ?: return localTime(field)?.atOffset(ZoneOffset.UTC)
    return Instant.ofEpochMilli(epochMilliseconds).atOffset(ZoneOffset.UTC)
}
