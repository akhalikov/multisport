package multisport.infrastructure.outbound

import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.enterprise.context.ApplicationScoped
import org.eclipse.microprofile.config.inject.ConfigProperty
import org.jboss.logging.Logger
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse.BodyHandlers
import java.time.Duration

@ApplicationScoped
class StravaClient(
    private val objectMapper: ObjectMapper,
    @param:ConfigProperty(name = "strava.url") private val stravaUrl: String,
    @param:ConfigProperty(name = "strava.client-id") private val clientId: String,
    @param:ConfigProperty(name = "strava.client-secret") private val clientSecret: String,
) {
    private val httpClient = HttpClient.newBuilder().connectTimeout(TIMEOUT).build()

    fun getAthleteId(code: String): Long? {
        val form = formOf(
            "client_id" to clientId,
            "client_secret" to clientSecret,
            "code" to code,
            "grant_type" to "authorization_code",
        )
        val request = HttpRequest.newBuilder(URI("$stravaUrl/oauth/token"))
            .timeout(TIMEOUT)
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form))
            .build()
        return try {
            val response = httpClient.send(request, BodyHandlers.ofString())
            if (response.statusCode() == 200) {
                objectMapper.readTree(response.body()).path("athlete").path("id").takeIf { it.isIntegralNumber }?.longValue()
            } else {
                // The body can hold what we sent, so only the status is logged.
                logger.warn("Strava refused the login code with status ${response.statusCode()}.")
                null
            }
        } catch (exception: IOException) {
            logger.warn("Strava gave no usable answer to the login code: ${exception.javaClass.simpleName}.")
            null
        }
    }

    private fun formOf(vararg fields: Pair<String, String>): String =
        fields.joinToString("&") { (name, value) -> "$name=${URLEncoder.encode(value, Charsets.UTF_8)}" }

    private companion object {
        val TIMEOUT: Duration = Duration.ofSeconds(10)
        val logger: Logger = Logger.getLogger(StravaClient::class.java)
    }
}
