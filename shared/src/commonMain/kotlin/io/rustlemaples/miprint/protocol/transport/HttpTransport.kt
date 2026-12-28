package io.rustlemaples.miprint.protocol.transport

data class HttpResponseData(
    val code: Int,
    val headers: Map<String, List<String>>,
    val body: ByteArray,
    val contentType: String = "",
) {
    val isSuccessful: Boolean get() = code in 200..299

    fun header(name: String): String? =
        headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value?.firstOrNull()

    fun bodyAsUtf8(): String = body.decodeToString()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is HttpResponseData) return false
        return code == other.code &&
            headers == other.headers &&
            body.contentEquals(other.body) &&
            contentType == other.contentType
    }

    override fun hashCode(): Int {
        var result = code
        result = 31 * result + headers.hashCode()
        result = 31 * result + body.contentHashCode()
        result = 31 * result + contentType.hashCode()
        return result
    }
}

interface HttpTransport {
    suspend fun request(
        method: String,
        url: String,
        contentType: String? = null,
        body: ByteArray? = null,
        headers: Map<String, String> = emptyMap(),
        connectTimeoutMs: Int = 5_000,
        readTimeoutMs: Int = 15_000,
        onUploadProgress: ((Float) -> Unit)? = null,
    ): Result<HttpResponseData>
}
