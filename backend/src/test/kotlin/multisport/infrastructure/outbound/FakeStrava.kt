package multisport.infrastructure.outbound

import com.sun.net.httpserver.HttpServer
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager
import java.net.InetAddress
import java.net.InetSocketAddress

class FakeStrava(private val status: Int, private val body: String) : QuarkusTestResourceLifecycleManager {
    @Suppress("unused")
    constructor() : this(200, """{"access_token": "invented", "athlete": {"id": 1001, "firstname": "Test"}}""")

    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
    val url = "http://localhost:${server.address.port}"
    var tokenRequestBody: String? = null
        private set

    override fun start(): Map<String, String> {
        server.createContext("/oauth/token") { exchange ->
            tokenRequestBody = exchange.requestBody.readAllBytes().decodeToString()
            val bytes = body.toByteArray()
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        return mapOf("strava.url" to url)
    }

    override fun stop() = server.stop(0)
}
