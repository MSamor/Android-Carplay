package com.mcarplay.app.net

import com.mcarplay.app.BuildConfig
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket

internal fun receiverTcpSocket(host: String): Socket =
    if (BuildConfig.DEBUG && host == "127.0.0.2") {
        Socket(Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", 18880)))
    } else {
        Socket()
    }
