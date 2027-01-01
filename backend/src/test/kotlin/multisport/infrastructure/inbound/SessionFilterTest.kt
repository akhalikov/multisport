package multisport.infrastructure.inbound

import jakarta.ws.rs.container.ContainerRequestContext
import jakarta.ws.rs.core.Cookie
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.UriInfo
import org.junit.jupiter.api.Test
import org.mockito.BDDMockito.given
import org.mockito.Mockito.mock
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SessionFilterTest {
    private val sessionCookie = mock(SessionCookie::class.java)
    private val filter = SessionFilter(sessionCookie)

    @Test
    fun `filter lets a request with a valid session cookie pass`() {
        // given
        given(sessionCookie.isValid("valid-value")).willReturn(true)

        // when
        val response = filter.filter(requestTo("/api/today", cookieValue = "valid-value"))

        // then
        assertNull(response)
    }

    @Test
    fun `filter answers 401 to an api request without a session cookie`() {
        // when
        val response = filter.filter(requestTo("/api/today"))

        // then
        assertEquals(401, response!!.status)
        assertEquals(ErrorResponse("Not logged in."), response.entity)
        assertEquals(MediaType.APPLICATION_JSON_TYPE, response.mediaType)
    }

    @Test
    fun `filter answers 401 to an api request with an invalid session cookie`() {
        // given
        given(sessionCookie.isValid("forged-value")).willReturn(false)

        // when
        val response = filter.filter(requestTo("/api/today", cookieValue = "forged-value"))

        // then
        assertEquals(401, response!!.status)
    }

    @Test
    fun `filter answers 401 to a path below an api path that is not login`() {
        // when
        val response = filter.filter(requestTo("/api/login/extra"))

        // then
        assertEquals(401, response!!.status)
    }

    @Test
    fun `filter answers 401 to the api root`() {
        // when
        val response = filter.filter(requestTo("/api"))

        // then
        assertEquals(401, response!!.status)
    }

    @Test
    fun `filter lets the start of the login pass without a session cookie`() {
        // when
        val response = filter.filter(requestTo("/api/login/strava"))

        // then
        assertNull(response)
    }

    @Test
    fun `filter lets the login callback pass without a session cookie`() {
        // when
        val response = filter.filter(requestTo("/api/login/strava/callback"))

        // then
        assertNull(response)
    }

    @Test
    fun `filter answers 401 to the paths around the login`() {
        // given
        val paths = listOf("/api/login", "/api/login/strava/", "/api/login/strava/callback/", "/api/login/stravax")

        // when
        val statuses = paths.map { filter.filter(requestTo(it))?.status }

        // then
        assertEquals(List(paths.size) { 401 }, statuses)
    }

    @Test
    fun `filter lets the health check pass without a session cookie`() {
        // when
        val response = filter.filter(requestTo("/q/health"))

        // then
        assertNull(response)
    }

    private fun requestTo(path: String, cookieValue: String? = null): ContainerRequestContext {
        val uriInfo = mock(UriInfo::class.java)
        given(uriInfo.path).willReturn(path)
        val cookies = cookieValue
            ?.let { mapOf(SessionCookie.NAME to Cookie.Builder(SessionCookie.NAME).value(it).build()) }
            ?: emptyMap()
        val requestContext = mock(ContainerRequestContext::class.java)
        given(requestContext.uriInfo).willReturn(uriInfo)
        given(requestContext.cookies).willReturn(cookies)
        return requestContext
    }
}
