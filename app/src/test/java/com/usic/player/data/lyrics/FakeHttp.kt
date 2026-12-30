package com.usic.player.data.lyrics

import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer

internal data class FakeHttpResponse(
    val code: Int,
    val body: String = "",
    val headers: Map<String, String> = emptyMap(),
)

internal class FakeHttpServer(
    private val handler: (Request, Int) -> FakeHttpResponse,
) : Interceptor {
    val requests: MutableList<Request> = mutableListOf()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val index = synchronized(requests) {
            requests.add(request)
            requests.size - 1
        }
        val response = handler(request, index)
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(response.code)
            .message(if (response.code in 200..299) "OK" else "Error")
            .apply { response.headers.forEach { (name, value) -> header(name, value) } }
            .body(response.body.toResponseBody("application/json; charset=utf-8".toMediaType()))
            .build()
    }

    fun client(): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(this)
            .build()
}

internal fun Request.bodyText(): String {
    val body = body ?: return ""
    val buffer = Buffer()
    body.writeTo(buffer)
    return buffer.readUtf8()
}

internal fun <T : Any> assertNonNull(value: T?): T {
    org.junit.Assert.assertNotNull(value)
    return value!!
}
