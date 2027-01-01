package multisport.infrastructure.outbound

import com.fasterxml.jackson.databind.ObjectMapper
import com.sun.net.httpserver.HttpServer
import java.net.InetAddress
import java.net.InetSocketAddress
import java.time.Duration
import java.time.LocalDate
import java.util.Optional

data class FakeAnswer(val status: Int, val body: String = "")

class FakeGarmin : AutoCloseable {
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
    private val activities = mutableListOf<Pair<LocalDate, String>>()
    private val dateToSleep = mutableMapOf<LocalDate, String>()
    private val dateToHrv = mutableMapOf<LocalDate, String>()
    private val dateToStats = mutableMapOf<LocalDate, String>()
    private val pathToFailure = mutableMapOf<String, FakeAnswer>()
    val requests = mutableListOf<String>()
    val authorizations = mutableListOf<String>()

    init {
        server.createContext("/") { exchange ->
            val request = "${exchange.requestMethod} ${exchange.requestURI}"
            requests += request
            authorizations += exchange.requestHeaders.getFirst("Authorization")
            val answer = pathToFailure.entries.firstOrNull { it.key in request }?.value
                ?: answerTo(exchange.requestURI.path, parametersOf(exchange.requestURI.query))
            val bytes = answer.body.toByteArray()
            exchange.sendResponseHeaders(answer.status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
    }

    fun client(apiKey: String? = "test-key") = GarminClient(
        ObjectMapper(),
        "http://localhost:${server.address.port}",
        Optional.ofNullable(apiKey),
        Duration.ZERO,
    )

    fun addActivity(date: LocalDate, json: String) {
        activities += date to json
    }

    fun addRecoveryDay(date: LocalDate, sleep: String, hrv: String, stats: String) {
        dateToSleep[date] = sleep
        dateToHrv[date] = hrv
        dateToStats[date] = stats
    }

    fun failOn(pathPart: String, answer: FakeAnswer) {
        pathToFailure[pathPart] = answer
    }

    fun recover() = pathToFailure.clear()

    override fun close() = server.stop(0)

    private fun parametersOf(query: String?): Map<String, String> =
        query.orEmpty().split("&").filter { "=" in it }.associate { it.substringBefore("=") to it.substringAfter("=") }

    private fun answerTo(path: String, parameters: Map<String, String>): FakeAnswer = when {
        path.endsWith("/token") -> FakeAnswer(200, "test-token\n")
        path.endsWith("/search/activities") -> FakeAnswer(200, activityPage(parameters))
        path.endsWith("/dailySleepSummariesByDate") ->
            FakeAnswer(200, daysBetween(dateToSleep, parameters.getValue("startDate"), parameters.getValue("endDate")))
        "/hrv/daily/" in path -> {
            val (from, to) = path.split("/").takeLast(2)
            val days = daysBetween(dateToHrv, from, to)
            if (days == "[]") FakeAnswer(204) else FakeAnswer(200, """{"hrvSummaries": $days}""")
        }
        else -> dateToStats[LocalDate.parse(parameters.getValue("calendarDate"))]?.let { FakeAnswer(200, it) } ?: FakeAnswer(204)
    }

    private fun activityPage(parameters: Map<String, String>): String {
        val from = parameters["startDate"]?.let(LocalDate::parse) ?: LocalDate.MIN
        return activities.filter { (date, _) -> date >= from }
            .sortedBy { (date, _) -> date }
            .drop(parameters.getValue("start").toInt())
            .take(SERVER_PAGE_SIZE)
            .joinToString(",", "[", "]") { (_, json) -> json }
    }

    private fun daysBetween(dateToDay: Map<LocalDate, String>, from: String, to: String): String =
        dateToDay.filterKeys { it in LocalDate.parse(from)..LocalDate.parse(to) }.values.joinToString(",", "[", "]")

    companion object {
        private const val SERVER_PAGE_SIZE = 2

        fun activity(id: Long, date: LocalDate, typeKey: String = "gravel_cycling", name: String = "Test ride") = """
            {
              "activityId": $id, "activityName": "$name", "activityType": {"typeKey": "$typeKey"},
              "startTimeLocal": "$date 09:00:00", "startTimeGMT": "$date 08:00:00", "endTimeGMT": "$date 10:00:00",
              "duration": 7200.0, "movingDuration": 7000.0, "elapsedDuration": 7300.0, "distance": 50000.0,
              "averageHR": 131.0, "avgPower": 150.0, "normPower": 165.0, "locationName": "Test town",
              "startLatitude": 1.5, "startLongitude": 2.5, "nested": [{"endLatitude": 1.5, "kept": 1}],
              "hrTimeInZone_1": 600.0, "hrTimeInZone_2": 4800.5, "hrTimeInZone_3": 1200.0,
              "hrTimeInZone_4": 500.0, "hrTimeInZone_5": 0.0,
              "splitSummaries": [{"splitType": "INTERVAL_ACTIVE", "noOfSplits": 1, "distance": 50000.0}]
            }
        """.trimIndent()

        fun sleep(date: LocalDate) = """
            {
              "calendarDate": "$date", "sleepTimeSeconds": 27000,
              "sleepStartTimestampGMT": "${date.minusDays(1)}T22:30:00.0", "sleepEndTimestampGMT": "${date}T06:10:00.0",
              "deepSleepSeconds": 5400, "lightSleepSeconds": 15000, "remSleepSeconds": 6600, "awakeSleepSeconds": 600,
              "sleepScores": {"overall": {"value": 80}}
            }
        """.trimIndent()

        fun hrv(date: LocalDate) =
            """{"calendarDate": "$date", "weeklyAvg": 60, "lastNightAvg": 62, "status": "BALANCED"}"""

        fun stats(date: LocalDate) = """
            {
              "calendarDate": "$date", "restingHeartRate": 50, "averageStressLevel": 25,
              "bodyBatteryHighestValue": 90, "bodyBatteryLowestValue": 20, "bodyBatteryAtWakeTime": 88
            }
        """.trimIndent()
    }
}
