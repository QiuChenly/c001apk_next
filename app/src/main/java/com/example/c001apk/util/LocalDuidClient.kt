package com.example.c001apk.util

import android.content.Context
import android.os.Build
import android.provider.Settings
import com.example.c001apk.R
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
// API19 移植：okhttp 3.14.9 无 Kotlin 扩展（toMediaType/toRequestBody），改用 Java API
import okhttp3.MediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response

/** Isolated upstream client: no Coolapk cookies, account headers, cloud API, or request body logging. */
internal object LocalDuidClient {
    private val client by lazy {
        SslVerify.apply(okhttp3.OkHttpClient.Builder())
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .protocols(listOf(Protocol.HTTP_1_1))
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .build()
    }

    suspend fun fetch(context: Context): String = withContext(Dispatchers.IO) {
        val ssaid = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
        val template = context.resources.openRawResource(R.raw.szlm_template).bufferedReader().use { it.readText() }
        val body = LocalDuidProtocol.encode(LocalDuidProtocol.payload(template, ssaid))
        val request = Request.Builder()
            .url(LocalDuidProtocol.URL)
            .header("User-Agent", "Dalvik/2.1.0 (Linux; U; Android ${Build.VERSION.RELEASE}; ${Build.MODEL} Build/${Build.ID})")
            .header("Accept", "*/*")
            .header("Accept-Encoding", "identity")
            .post(RequestBody.create(MediaType.parse("application/x-www-form-urlencoded"), body))
            .build()
        suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            AppLog.i(LogModule.NET, "LocalDuidClient", "原生取号：直连 auni.telecome.cn")
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    // API19 移植：记录失败原因（TLS 协议/套件/证书链），便于在 4.4 上定位握手失败
                    AppLog.w(LogModule.NET, "LocalDuidClient", "取号请求失败：${e.javaClass.simpleName}: ${e.message}", e)
                    // API19 移植：打印 ConnectionSpec 与请求参数，确认 ECDSA CBC 规格已注入
                    AppLog.w(LogModule.NET, "LocalDuidClient", "取号失败：connectionSpecs=${client.connectionSpecs()}")
                    continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        val id = response.use {
                            // API19 移植：okhttp 3.14.9 的 Response 是 Java getter，改为函数调用
                            if (!it.isSuccessful) throw IOException("取号 HTTP ${it.code()}")
                            val input = it.body()?.byteStream() ?: throw IOException("取号响应为空")
                            LocalDuidProtocol.decode(LocalDuidProtocol.readBounded(input))
                        }
                        AppLog.i(LogModule.NET, "LocalDuidClient", "上游返回有效 DUID")
                        continuation.resume(id)
                    } catch (e: Exception) {
                        continuation.resumeWithException(e)
                    }
                }
            })
        }
    }
}
