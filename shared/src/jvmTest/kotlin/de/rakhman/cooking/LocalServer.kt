package de.rakhman.cooking

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetAddress
import java.net.InetSocketAddress

/** Serves [handler] on a local server and returns its base URL to [block]. */
fun withServer(handler: (HttpExchange) -> Unit, block: (String) -> Unit) {
    val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
    server.createContext("/") { exchange -> exchange.use(handler) }
    server.start()
    try {
        block("http://127.0.0.1:${server.address.port}")
    } finally {
        server.stop(0)
    }
}

fun HttpExchange.redirect(location: String) {
    responseHeaders.add("Location", location)
    sendResponseHeaders(302, -1)
}

fun HttpExchange.status(code: Int) = sendResponseHeaders(code, -1)

fun HttpExchange.html(html: String) = bytes(html.toByteArray())

fun HttpExchange.bytes(bytes: ByteArray) {
    sendResponseHeaders(200, bytes.size.toLong())
    responseBody.write(bytes)
}
