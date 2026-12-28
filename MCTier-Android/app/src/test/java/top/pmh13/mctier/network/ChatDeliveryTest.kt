package top.pmh13.mctier.network

import fi.iki.elonen.NanoHTTPD
import java.io.File
import java.lang.reflect.Proxy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test
import top.pmh13.mctier.data.ChatPeerIdentity
import top.pmh13.mctier.data.ChatWireMessage

class ChatDeliveryTest {
    /** Replace only the socket hop. Each endpoint has its own real session,
     * serializer, authenticated POST handler, ID cache and receive callback. */
    private class Phone(index: Int) : java.io.Closeable {
        val signer = requireNotNull(ChatAuth.ChatSigner.generate())
        val me = ChatPeerIdentity(signer.identityId(), "phone-$index", "10.126.126.$index", signer.publicKeyBase64())
        val received = mutableListOf<ChatWireMessage>()
        private val scope = CoroutineScope(Dispatchers.Unconfined)
        val chat = ChatP2PClient(me.playerId, scope, me.virtualIp, { received.add(it) }, File("unused"), signer)
        private val server = ChatP2PClient::class.java.getDeclaredField("server").apply { isAccessible = true }.get(chat) as ChatHttpServer

        fun connect(other: Phone, host: String) {
            val transport = OkHttpClient.Builder().addInterceptor { chain ->
                val request = chain.request()
                check(request.method == "POST" && request.url.host == other.me.virtualIp)
                val body = requireNotNull(request.body)
                val bytes = Buffer().also { body.writeTo(it) }.readByteArray()
                val headers = request.headers.associate { it.first.lowercase() to it.second } + mapOf(
                    "content-length" to bytes.size.toString(), "content-type" to body.contentType().toString(),
                )
                val session = NanoHTTPD.IHTTPSession::class.java
                val input = bytes.inputStream()
                val http = Proxy.newProxyInstance(session.classLoader, arrayOf(session)) { _, method, _ ->
                    when (method.name) {
                        "getHeaders" -> headers
                        "getMethod" -> NanoHTTPD.Method.POST
                        "getUri" -> request.url.encodedPath
                        "getInputStream" -> input
                        "getRemoteIpAddress" -> me.virtualIp
                        else -> error(method.name)
                    }
                } as NanoHTTPD.IHTTPSession
                other.server.serve(http).use { response ->
                    check(response.status.requestStatus == 200)
                    Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body(response.data.readBytes().toResponseBody()).build()
                }
            }.build()
            ChatP2PClient::class.java.getDeclaredField("client").apply { isAccessible = true }.set(chat, transport)
            assertTrue(chat.setPeers(listOf(other.me)))
            assertTrue(chat.configureSession("a".repeat(64), 1, me.playerName, host))
        }

        override fun close() { chat.stop(); scope.cancel() }
    }

    @Test fun bothPhonesReceiveRoomAndPrivatePostsBeforeReturnWithoutAPollOrTimer() {
        Phone(1).use { a -> Phone(2).use { b ->
            a.connect(b, a.me.playerId)
            b.connect(a, a.me.playerId)
            repeat(10) { i ->
                if (i == 5) for (phone in listOf(a, b)) assertTrue(phone.chat.rotateToken("b".repeat(64), 2))
                for ((from, to) in listOf(a to b, b to a)) {
                    val target = if (i % 2 == 0) null else to.me.playerId
                    val sent = requireNotNull(from.chat.sendText(from.me.playerName, "同样的消息 🌙", target))
                    assertEquals(i + 1, to.received.size)
                    assertEquals(sent.id, to.received.last().id)
                    assertEquals(target, to.received.last().recipientId)
                    assertEquals(sent.content, to.received.last().content)
                }
            }
        } }
    }
}
