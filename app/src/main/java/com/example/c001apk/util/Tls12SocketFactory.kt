package com.example.c001apk.util

import android.os.Build
import java.io.IOException
import java.net.InetAddress
import java.net.Socket
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import okhttp3.ConnectionSpec
import okhttp3.TlsVersion

/**
 * 功能说明：API19 移植适配类。
 * Android 4.4 的 OpenSSL 支持 TLS 1.2，但 `SSLContext.getInstance("TLS")` 创建的
 * SSLSocket 默认只启用 TLSv1.0 且默认套件里不一定包含现代 GCM 套件；服务端只接受
 * TLS 1.2 时握手直接失败（表现为 SSLHandshakeException，取号页提示「无法验证取号
 * 服务的安全连接」）。另外 4.4 的 Conscrypt 不支持任何 GCM 套件（运行时核对
 * `SUPPORTED_CIPHER_SUITE_NAMES` 无 gcm），OkHttp 默认 MODERN_TLS 的 ECDSA 套件
 * 全是 GCM/CHACHA，与 ECDSA 证书的服务端取交集后无共同套件。这里包装
 * SSLSocketFactory，在 API21 以下为新建的 SSLSocket 追加启用 TLSv1.2、现代 GCM
 * 套件与 ECDSA CBC 套件，并提供 API19 专用 ConnectionSpec；API21+ 原样返回。
 */
class Tls12SocketFactory(private val delegate: SSLSocketFactory) : SSLSocketFactory() {

    /**
     * 功能说明：基于已有 Socket 创建 SSL Socket，并在 API19 上补齐 TLS1.2 与现代套件。
     */
    @Throws(IOException::class)
    override fun createSocket(s: Socket?, host: String?, port: Int, autoClose: Boolean): Socket {
        return patch(delegate.createSocket(s, host, port, autoClose))
    }

    /**
     * 功能说明：按主机名与端口创建 SSL Socket，并在 API19 上补齐 TLS1.2 与现代套件。
     */
    @Throws(IOException::class)
    override fun createSocket(host: String?, port: Int): Socket {
        return patch(delegate.createSocket(host, port))
    }

    /**
     * 功能说明：按主机名、端口、本地地址与本地端口创建 SSL Socket，并补齐 TLS1.2 与现代套件。
     */
    @Throws(IOException::class)
    override fun createSocket(
        host: String?,
        port: Int,
        localHost: InetAddress?,
        localPort: Int
    ): Socket {
        return patch(delegate.createSocket(host, port, localHost, localPort))
    }

    /**
     * 功能说明：按目标地址与端口创建 SSL Socket，并在 API19 上补齐 TLS1.2 与现代套件。
     */
    @Throws(IOException::class)
    override fun createSocket(host: InetAddress?, port: Int): Socket {
        return patch(delegate.createSocket(host, port))
    }

    /**
     * 功能说明：按目标地址、端口、本地地址与本地端口创建 SSL Socket，并补齐 TLS1.2 与现代套件。
     */
    @Throws(IOException::class)
    override fun createSocket(
        address: InetAddress?,
        port: Int,
        localAddress: InetAddress?,
        localPort: Int
    ): Socket {
        return patch(delegate.createSocket(address, port, localAddress, localPort))
    }

    /**
     * 功能说明：返回委托工厂的默认加密套件列表。
     */
    override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites

    /**
     * 功能说明：返回委托工厂支持的加密套件列表。
     */
    override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites

    /**
     * 功能说明：若创建出的是 SSLSocket 则补齐协议与套件，否则原样返回。
     */
    private fun patch(socket: Socket): Socket {
        // 仅 SSLSocket 需要补协议/套件
        if (socket is SSLSocket) {
            return enableTls12(socket)
        }
        return socket
    }

    /**
     * 功能说明：在系统支持的前提下，为 SSLSocket 打开 TLSv1.2 与现代 GCM 套件。
     * 说明：只追加不删除，OkHttp 的 ConnectionSpec 会在此之上再取交集。
     */
    private fun enableTls12(socket: SSLSocket): SSLSocket {
        // API19 移植：4.4 上个别内置套件（如 3DES）可能出现在 supported 列表却被 setEnabled 拒绝，
        // 这里统一用 runCatching 兜底，单项失败不影响其余协议/套件的启用
        runCatching {
            val supportedProtocols = socket.supportedProtocols
            val enabledProtocols = socket.enabledProtocols
            // Android 4.4 支持 TLS1.2 但默认只开启 TLS1.0；仅在支持且未开启时追加
            if (supportedProtocols.contains("TLSv1.2") && !enabledProtocols.contains("TLSv1.2")) {
                socket.enabledProtocols = enabledProtocols + "TLSv1.2"
            }
        }
        runCatching {
            val supportedSuites = socket.supportedCipherSuites
            val enabledSuites = socket.enabledCipherSuites
            // OkHttp 的 MODERN_TLS 要求现代 AEAD 套件；设备支持但默认未启用时补充
            val preferredModernSuites = listOf(
                "TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256",
                "TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256",
                "TLS_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384",
                "TLS_ECDHE_RSA_WITH_AES_256_GCM_SHA384",
                "TLS_ECDHE_ECDSA_WITH_CHACHA20_POLY1305_SHA256",
                "TLS_ECDHE_RSA_WITH_CHACHA20_POLY1305_SHA256",
                "TLS_RSA_WITH_AES_128_GCM_SHA256",
                "TLS_RSA_WITH_AES_256_GCM_SHA384",
                // API19 移植：4.4 Conscrypt 无 GCM，ECDSA 证书服务端只能走 CBC 套件
                "TLS_ECDHE_ECDSA_WITH_AES_128_CBC_SHA",
                "TLS_ECDHE_ECDSA_WITH_AES_256_CBC_SHA",
            )
            // 逐个尝试补充：只保留真正能被 setEnabledCipherSuites 接受的套件
            var current = enabledSuites
            for (suite in preferredModernSuites) {
                if (!supportedSuites.contains(suite) || current.contains(suite)) continue
                val candidate = current + suite
                if (runCatching { socket.enabledCipherSuites = candidate }.isSuccess) {
                    current = candidate
                }
            }
        }
        return socket
    }

    companion object {
        /**
         * 功能说明：API<21 专属 ConnectionSpec 列表。
         * OkHttp 默认 MODERN_TLS 的 ECDSA 套件只有 GCM/CHACHA，在 4.4 上被交集过滤后
         * 只剩 RSA 套件，遇到 ECDSA 证书的服务端（如取号 auni.telecome.cn）必然握手失败。
         * 这里显式加入 4.4 支持的 ECDSA CBC 套件，TLS 版本限定 1.2/1.1/1.0，并保留
         * COMPATIBLE_TLS 兜底；API21+ 返回 null 让调用方保持默认。
         */
        fun api19ConnectionSpecs(): List<ConnectionSpec>? {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) return null
            // 先用 TLS1.2 + ECDSA CBC/GCM，再退回 OkHttp 默认 MODERN_TLS/COMPATIBLE_TLS
            val api19 = ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS)
                .cipherSuites(
                    "TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256",
                    "TLS_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384",
                    "TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256",
                    "TLS_ECDHE_RSA_WITH_AES_256_GCM_SHA384",
                    "TLS_ECDHE_ECDSA_WITH_AES_128_CBC_SHA",
                    "TLS_ECDHE_ECDSA_WITH_AES_256_CBC_SHA",
                    "TLS_ECDHE_RSA_WITH_AES_128_CBC_SHA",
                    "TLS_ECDHE_RSA_WITH_AES_256_CBC_SHA",
                    "TLS_RSA_WITH_AES_128_CBC_SHA",
                    "TLS_RSA_WITH_AES_256_CBC_SHA"
                    // API19 移植：不能列入 TLS_RSA_WITH_3DES_EDE_CBC_SHA——
                    // 4.4 的 NativeCrypto.checkEnabledCipherSuites 实测对该套件直接抛
                    // IllegalArgumentException（SSL_get_cipher_suites 列出但 setEnabled 拒绝），
                    // OkHttp 应用 ConnectionSpec 时会让整个请求失败
                )
                .tlsVersions(TlsVersion.TLS_1_2, TlsVersion.TLS_1_1, TlsVersion.TLS_1_0)
                .supportsTlsExtensions(true)
                .build()
            return listOf(api19, ConnectionSpec.MODERN_TLS, ConnectionSpec.COMPATIBLE_TLS)
        }

        /**
         * 功能说明：API21 以下返回包装后的工厂，以上直接返回原工厂；已包装过则复用。
         */
        fun wrap(factory: SSLSocketFactory): SSLSocketFactory {
            // API21+ 系统默认启用 TLS1.2，无需包装
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                return factory
            }
            // 已经包装过则直接复用，避免多层代理
            if (factory is Tls12SocketFactory) {
                return factory
            }
            return Tls12SocketFactory(factory)
        }

        /**
         * 功能说明：获取默认启用 TLS1.2 的 SSLContext；API<22 优先用 "TLSv1.2" 协议名，
         * 不可用时回退 "TLS"（Android 4.4 的 "TLS" 上下文默认只启用 TLSv1.0）。
         */
        fun tls12Context(): SSLContext {
            // API19 移植：SDK 16~21 上 OkHttp 自己的 AndroidPlatform 也用 "TLSv1.2"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
                runCatching { return SSLContext.getInstance("TLSv1.2") }
            }
            return SSLContext.getInstance("TLS")
        }
    }
}
