package multisport.infrastructure.outbound

import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import jakarta.enterprise.context.ApplicationScoped
import org.eclipse.microprofile.config.inject.ConfigProperty
import org.jboss.logging.Logger
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.HttpResponse.BodyHandlers
import java.time.Duration
import java.time.LocalDate
import java.util.Optional

class GarminException(val failure: GarminSyncFailure) : RuntimeException("Garmin sync failed: $failure")

@ApplicationScoped
class GarminClient(
    private val objectMapper: ObjectMapper,
    @param:ConfigProperty(name = "garmin.url") private val garminUrl: String,
    @param:ConfigProperty(name = "garmin.api-key") private val apiKey: Optional<String>,
    @param:ConfigProperty(name = "garmin.request-interval") private val requestInterval: Duration,
) {
    private val httpClient = HttpClient.newBuilder().connectTimeout(TIMEOUT).build()

    fun hasApiKey(): Boolean = apiKey.isPresent

    fun createAccessToken(): String {
        val request = HttpRequest.newBuilder(URI(garminUrl + TOKEN_PATH))
            .header("Authorization", "ApiKey ${apiKey.get().trim()}")
            .POST(HttpRequest.BodyPublishers.noBody())
        return send(request, TOKEN_PATH).body().trim()
    }

    fun getActivities(accessToken: String, from: LocalDate?, offset: Int): List<JsonNode> {
        val startDate = from?.let { "&startDate=$it" }.orEmpty()
        return get(accessToken, "$ACTIVITIES_PATH?start=$offset&limit=$PAGE_SIZE&sortBy=startLocal&sortOrder=asc$startDate")
            ?.toList().orEmpty()
    }

    fun getDateToSleep(accessToken: String, from: LocalDate, to: LocalDate): Map<LocalDate, JsonNode> =
        byDate(get(accessToken, "$SLEEP_PATH?startDate=$from&endDate=$to"))

    fun getDateToHrv(accessToken: String, from: LocalDate, to: LocalDate): Map<LocalDate, JsonNode> =
        byDate(get(accessToken, "$HRV_PATH/$from/$to")?.path("hrvSummaries"))

    fun getDailyStats(accessToken: String, date: LocalDate): JsonNode? =
        get(accessToken, "$DAILY_STATS_PATH?calendarDate=$date")

    private fun byDate(days: JsonNode?): Map<LocalDate, JsonNode> =
        days?.associateBy { LocalDate.parse(it.path("calendarDate").asText()) }.orEmpty()

    private fun get(accessToken: String, path: String): JsonNode? {
        val request = HttpRequest.newBuilder(URI(garminUrl + path)).header("Authorization", "Bearer $accessToken").GET()
        // Garmin answers 204 when it has no data for the dates.
        val body = send(request, path).body().ifBlank { return null }
        return try {
            objectMapper.readTree(body).also(::removeCoordinates)
        } catch (exception: JsonProcessingException) {
            logger.warn("Garmin answered $path with something that is not JSON.")
            throw GarminException(GarminSyncFailure.GARMIN_UNAVAILABLE)
        }
    }

    private fun send(request: HttpRequest.Builder, path: String): HttpResponse<String> {
        Thread.sleep(requestInterval)
        val response = try {
            httpClient.send(request.timeout(TIMEOUT).build(), BodyHandlers.ofString())
        } catch (exception: IOException) {
            logger.warn("Garmin gave no answer to $path: ${exception.javaClass.simpleName}.")
            throw GarminException(GarminSyncFailure.GARMIN_UNAVAILABLE)
        }
        if (response.statusCode() in 200..299) return response
        logger.warn("Garmin answered $path with status ${response.statusCode()}.")
        throw GarminException(
            when (response.statusCode()) {
                401 -> GarminSyncFailure.KEY_REFUSED
                429 -> GarminSyncFailure.TOO_MANY_REQUESTS
                else -> GarminSyncFailure.GARMIN_UNAVAILABLE
            },
        )
    }

    private fun removeCoordinates(node: JsonNode) {
        if (node is ObjectNode) {
            node.remove(node.fieldNames().asSequence().filter(::isCoordinate).toList())
        }
        node.forEach(::removeCoordinates)
    }

    private fun isCoordinate(fieldName: String): Boolean =
        COORDINATE_SUFFIXES.any { fieldName.endsWith(it, ignoreCase = true) }

    private companion object {
        const val TOKEN_PATH = "/personalapitoken-service/personal-api/personal-api-key/token"
        const val ACTIVITIES_PATH = "/activitylist-service/activities/search/activities"
        const val SLEEP_PATH = "/sleep-service/sleep/dailySleepSummariesByDate"
        const val HRV_PATH = "/hrv-service/hrv/daily"
        const val DAILY_STATS_PATH = "/usersummary-service/usersummary/daily"
        const val PAGE_SIZE = 50
        val COORDINATE_SUFFIXES = listOf("latitude", "longitude")
        val TIMEOUT: Duration = Duration.ofSeconds(30)
        val logger: Logger = Logger.getLogger(GarminClient::class.java)
    }
}
