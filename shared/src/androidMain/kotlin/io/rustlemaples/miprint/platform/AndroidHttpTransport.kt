package io.rustlemaples.miprint.platform

import io.rustlemaples.miprint.protocol.transport.HttpResponseData
import io.rustlemaples.miprint.protocol.transport.HttpTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.X509TrustManager

/**
 * Lightweight Android HTTP/HTTPS transport built on HttpURLConnection.
 * Self-signed certificate acceptance is strictly restricted to LAN/link-local/loopback hosts
 * for printer LEDM HTTPS endpoints (matching HpOkHttpRequestManger behavior verified from APK).
 */
class AndroidHttpTransport : HttpTransport {
    private val lanTrustManager = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    private val lanSslSocketFactory: SSLSocketFactory by lazy {
        val ctx = SSLContext.getInstance("TLS")
        ctx.init(null, arrayOf(lanTrustManager), SecureRandom())
        ctx.socketFactory
    }

    override suspend fun request(
        method: String,
        url: String,
        contentType: String?,
        body: ByteArray?,
        headers: Map<String, String>,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        onUploadProgress: ((Float) -> Unit)?,
    ): Result<HttpResponseData> = withContext(Dispatchers.IO) {
        val targetUrl = runCatching { URL(url) }.getOrElse {
            return@withContext Result.failure(IllegalArgumentException("地址格式无效: $url", it))
        }
        val endpointLabel = buildString {
            append(targetUrl.host)
            if (targetUrl.port > 0) append(":${targetUrl.port}")
        }
        try {
            val conn = (targetUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                useCaches = false
                instanceFollowRedirects = true
                if (this is HttpsURLConnection && isLanHost(targetUrl.host)) {
                    sslSocketFactory = lanSslSocketFactory
                    setHostnameVerifier { hostname, _ -> isLanHost(hostname) }
                }
                setRequestProperty("Accept", "*/*")
                setRequestProperty("User-Agent", "MiPrintMiuix/2.1")
                setRequestProperty("Connection", "close")
                if (contentType != null) {
                    setRequestProperty("Content-Type", contentType)
                }
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
                if (body != null) {
                    doOutput = true
                    setFixedLengthStreamingMode(body.size)
                }
            }

            try {
                if (body != null) {
                    conn.outputStream.use { out ->
                        val chunkSize = 16 * 1024
                        var written = 0
                        while (written < body.size) {
                            val count = minOf(chunkSize, body.size - written)
                            out.write(body, written, count)
                            written += count
                            onUploadProgress?.invoke(written.toFloat() / body.size.coerceAtLeast(1))
                        }
                        out.flush()
                    }
                }

                val code = conn.responseCode
                val stream = if (code in 200..399) conn.inputStream else conn.errorStream
                val respBytes = stream?.use { input ->
                    val baos = ByteArrayOutputStream()
                    val buffer = ByteArray(8 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        baos.write(buffer, 0, read)
                    }
                    baos.toByteArray()
                } ?: ByteArray(0)

                val respHeaders = linkedMapOf<String, List<String>>()
                conn.headerFields.forEach { (key, values) ->
                    if (key != null) {
                        respHeaders[key] = values.filterNotNull()
                    }
                }

                Result.success(
                    HttpResponseData(
                        code = code,
                        headers = respHeaders,
                        body = respBytes,
                        contentType = conn.contentType.orEmpty(),
                    ),
                )
            } finally {
                conn.disconnect()
            }
        } catch (e: SocketTimeoutException) {
            Result.failure(SocketTimeoutException("连接超时 ($endpointLabel)"))
        } catch (e: ConnectException) {
            Result.failure(ConnectException("端口拒绝连接 ($endpointLabel)"))
        } catch (e: NoRouteToHostException) {
            Result.failure(NoRouteToHostException("无法路由到设备 ($endpointLabel)"))
        } catch (e: UnknownHostException) {
            Result.failure(UnknownHostException("无法解析主机 ($endpointLabel)"))
        } catch (e: SSLException) {
            Result.failure(SSLException("TLS 握手失败 ($endpointLabel): ${e.message.orEmpty()}", e))
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    private fun isLanHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val cleaned = host.trim().removePrefix("[").removeSuffix("]")
            .substringBefore("%25")
            .substringBefore('%')
        val lower = cleaned.lowercase()
        if (lower.endsWith(".local") || lower.endsWith(".local.")) return true
        return runCatching {
            val addr = InetAddress.getByName(cleaned)
            addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress
        }.getOrDefault(false)
    }
}
