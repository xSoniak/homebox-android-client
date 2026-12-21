// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.remote

import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test

class TenantInterceptorTest {
    private fun verify(
        request: Request,
        expectedTenant: String?,
        expectedLoss: String?,
        message: String = "requested tenant",
    ) {
        val sent = mutableListOf<String?>()
        val lost = mutableListOf<String>()
        TenantInterceptor.send(request, { "A" }, { lost.add(it) }) {
            sent.add(it.header("X-Tenant"))
            Response.Builder().request(it).protocol(Protocol.HTTP_1_1)
                .code(403).message("Forbidden").body(message.toResponseBody()).build()
        }.use {
            assertEquals(403, it.code)
            assertEquals(message, it.body.string())
        }
        assertEquals(listOf(expectedTenant), sent)
        assertEquals(listOfNotNull(expectedLoss), lost)
    }

    private fun request(path: String) = Request.Builder().url(ServerUrls.PLACEHOLDER_BASE + path)

    @Test
    fun neverReplayDeniedOperationsInDefaultCollection() {
        for (method in listOf("POST", "PUT", "DELETE", "PATCH", "GET", "HEAD")) {
            val body = if (method == "GET" || method == "HEAD") null else "{}".toRequestBody()
            verify(request("api/v1/entities").method(method, body).build(), "A", "A")
        }
    }

    @Test
    fun explicitTenantAndOtherHostsAreUntouched() {
        verify(request("api/v1/groups").header("X-Tenant", "B").delete().build(), "B", null)
        verify(Request.Builder().url("https://example.com/").build(), null, null)
    }

    @Test
    fun accountReadsAllowManualRecovery() {
        for (path in listOf("api/v1/users/self", "api/v1/groups/all")) {
            verify(request(path).build(), null, null)
        }
        verify(request("api/v1/users/self").delete().build(), "A", "A")
    }

    @Test
    fun unrelatedDenialDoesNotSignalLoss() {
        verify(request("api/v1/groups").build(), "A", null, "permission denied")
    }
}
