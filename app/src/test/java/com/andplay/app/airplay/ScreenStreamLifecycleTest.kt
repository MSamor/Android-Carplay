package com.andplay.app.airplay

import com.andplay.app.compat.VehiclePreset
import com.andplay.app.compat.VehiclePresetRuntime
import com.andplay.app.iap2.Iap2SenderSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class ScreenStreamLifecycleTest {
    private data class Request(
        val method: String,
        val path: String,
        val body: Map<*, *>,
    )

    @Test
    fun screenReturnReusesControlSessionAndDisplayWithFreshStreamKeys() {
        val requests =
            exchange(8) { client ->
                val setup = client.runSetup()
                assertNotNull(setup)
                assertNull(client.runScreenStream(ByteArray(32) { 1 }, setup!!.displayUuid))
                assertTrue(client.record())
                val first = client.runScreenStream(ByteArray(32) { 1 }, setup.displayUuid)
                assertNotNull(first)
                assertTrue(client.teardownScreenStream())
                val second = client.runScreenStream(ByteArray(32) { 1 }, setup.displayUuid)
                assertNotNull(second)
                assertNotEquals(first!!.streamConnectionId, second!!.streamConnectionId)
                assertTrue(client.record())
                assertTrue(client.teardownSession())
                assertTrue(client.teardownSession())
            }
        assertEquals(
            listOf(
                "SETUP /setup",
                "GET /info",
                "RECORD /",
                "SETUP /",
                "TEARDOWN /",
                "SETUP /",
                "TEARDOWN /",
                "TEARDOWN /",
            ),
            requests.map { "${it.method} ${it.path}" },
        )
        for (index in listOf(3, 4, 5, 6)) {
            val stream = (requests[index].body["streams"] as List<*>).single() as Map<*, *>
            assertEquals(110L, stream["type"])
            assertEquals("display-test", stream["uuid"])
        }
        assertTrue(requests.last().body.isEmpty())
        assertEquals(1, requests.count { it.path == "/setup" })
    }

    @Test
    fun clusterUsesAdvertisedMapAndSurvivesMainScreenTeardown() {
        var stopped = 0
        var keyFrames = 0
        val requests =
            exchange(10) { client ->
                val setup = client.runSetup()!!
                val cluster = client.clusterDisplay!!
                val secret = ByteArray(32) { 1 }
                assertEquals("cluster-map", cluster.uuid)
                assertEquals(1280, cluster.width)
                assertTrue(client.record())
                val main = client.runScreenStream(secret, setup.displayUuid)!!
                val aux = client.runClusterStream(secret, cluster)!!
                assertNotEquals(main.streamConnectionId, aux.streamConnectionId)
                assertEquals(12445, aux.dataPort)
                assertTrue(
                    client.ownClusterVideo(aux, AutoCloseable { stopped++ }, {
                        keyFrames++
                        true
                    }),
                )
                assertFalse(client.requestClusterKeyFrame(setup.displayUuid))
                assertTrue(client.requestClusterKeyFrame("CLUSTER-MAP"))
                assertTrue(client.teardownScreenStream())
                assertEquals(0, stopped)
                assertNotNull(client.runScreenStream(secret, setup.displayUuid))
                assertTrue(client.requestClusterKeyFrame(cluster.uuid))
                client.beginOrderlyStop()
                assertTrue(client.teardownSession())
                assertEquals(1, stopped)
                assertEquals(2, keyFrames)
                assertFalse(client.requestClusterKeyFrame(cluster.uuid))
            }
        assertEquals(
            listOf(110L, 111L, 110L, 110L, 111L, 110L),
            requests.mapNotNull {
                val entry = (it.body["streams"] as? List<*>)?.singleOrNull() as? Map<*, *>
                entry?.get("type")
            },
        )
    }

    @Test
    fun delayedClusterSetupUsesOnlyItsOriginalControlConnection() {
        val requests =
            exchange(5) { client ->
                val setup = client.runSetup()!!
                val generation = client.connectionGeneration
                assertTrue(client.record())
                assertNotNull(client.runScreenStream(null, setup.displayUuid))

                val cluster = client.clusterDisplay!!
                assertNull(client.runClusterStream(null, cluster, generation - 1))
                assertNotNull(client.runClusterStream(null, cluster, generation))
                assertTrue(client.sessionActive)
            }
        assertEquals(listOf("SETUP", "GET", "RECORD", "SETUP", "SETUP"), requests.map { it.method })
        val stream = (requests.last().body["streams"] as List<*>).single() as Map<*, *>
        assertEquals(111L, stream["type"])
        assertEquals("cluster-map", stream["uuid"])
    }

    @Test
    fun rejectedClusterDoesNotTearDownMainScreen() {
        val requests =
            exchange(7, rejectClusterSetup = true) { client ->
                val setup = client.runSetup()!!
                assertTrue(client.record())
                assertNotNull(client.runScreenStream(null, setup.displayUuid))
                assertNull(client.runClusterStream(null, client.clusterDisplay!!))
                assertTrue(client.teardownSession())
            }
        val teardowns = requests.filter { it.method == "TEARDOWN" }
        assertEquals(2, teardowns.size)
        val stream = (teardowns.first().body["streams"] as List<*>).single() as Map<*, *>
        assertEquals(110L, stream["type"])
    }

    @Test
    fun cancelledSessionStillSendsFullTeardownAfterScreenTeardownFails() {
        val requests =
            exchange(4, rejectScreenTeardown = true) { client ->
                assertTrue(client.record())
                assertNotNull(client.runScreenStream(null, "display-test"))
                client.cancelled = true
                assertFalse(client.teardownSession())
            }
        assertEquals(listOf("RECORD", "SETUP", "TEARDOWN", "TEARDOWN"), requests.map { it.method })
        assertTrue(requests.last().body.isEmpty())
    }

    @Test
    fun stoppingSessionStillSendsScreenAndSessionTeardown() {
        val requests =
            exchange(4) { client ->
                assertTrue(client.record())
                assertNotNull(client.runScreenStream(null, "display-test"))
                client.beginOrderlyStop()
                client.cancelled = true
                assertTrue(client.teardownSession())
                assertFalse(client.record())
            }
        assertEquals(listOf("RECORD", "SETUP", "TEARDOWN", "TEARDOWN"), requests.map { it.method })
        assertTrue(requests.last().body.isEmpty())
    }

    @Test
    fun mercedesMbEPresetUsesOneAbsoluteSessionUriForSessionScopedRequests() {
        val previous = VehiclePresetRuntime.current
        VehiclePresetRuntime.current = VehiclePreset.MERCEDES_MB_E
        try {
            val requests =
                exchange(6) { client ->
                    val setup = client.runSetup()
                    assertNotNull(setup)
                    assertTrue(client.record())
                    assertNotNull(client.runScreenStream(ByteArray(32) { 1 }, setup!!.displayUuid))
                    assertTrue(client.teardownSession())
                }
            assertEquals("GET /info", "${requests[1].method} ${requests[1].path}")
            val uri = requests.first().path
            assertTrue("SETUP 应使用绝对会话 URI：$uri", uri.startsWith("rtsp://127.0.0.1/"))
            val setupBody = requests.first().body
            assertFalse(
                "MB_E-P 不应提议未实现的 mainBuffered",
                (setupBody["features"] as List<*>).contains("mainBuffered"),
            )
            assertEquals(
                listOf("SETUP", "RECORD", "SETUP", "TEARDOWN", "TEARDOWN"),
                requests.filterIndexed { index, _ -> index != 1 }.map { it.method },
            )
            assertTrue(requests.filterIndexed { index, _ -> index != 1 }.all { it.path == uri })
        } finally {
            VehiclePresetRuntime.current = previous
        }
    }

    private fun infoResponse(): Map<String, Any> =
        mapOf(
            "displays" to
                listOf(
                    mapOf("uuid" to "display-test"),
                    mapOf("type" to 111L, "uuid" to "card", "widthPixels" to 320L, "heightPixels" to 240L),
                    mapOf(
                        "type" to 111L,
                        "uuid" to "cluster-map",
                        "initialURL" to "maps:/car/instrumentcluster/map",
                        "widthPixels" to 1281L,
                        "heightPixels" to 480L,
                    ),
                ),
        )

    private fun exchange(
        requestCount: Int,
        rejectScreenTeardown: Boolean = false,
        rejectClusterSetup: Boolean = false,
        run: (AirPlayClient) -> Unit,
    ): List<Request> {
        val executor = Executors.newSingleThreadExecutor()
        try {
            ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
                server.soTimeout = 5_000
                val received =
                    executor.submit(
                        Callable {
                            server.accept().use { peer ->
                                peer.soTimeout = 5_000
                                val input = peer.getInputStream()
                                List(requestCount) {
                                    val header = ByteArrayOutputStream()
                                    var tail = ""
                                    while (!tail.endsWith("\r\n\r\n")) {
                                        val next = input.read()
                                        check(next >= 0)
                                        header.write(next)
                                        tail = (tail + next.toChar()).takeLast(4)
                                        check(header.size() <= 16_384)
                                    }
                                    val lines = header.toString("UTF-8").split("\r\n")
                                    val headers =
                                        lines.drop(1).filter { ':' in it }.associate {
                                            it.substringBefore(':').lowercase() to it.substringAfter(':').trim()
                                        }
                                    val bodyBytes = input.readNBytes(headers.getValue("content-length").toInt())
                                    val body =
                                        if (bodyBytes.isEmpty()) {
                                            emptyMap<String, Any>()
                                        } else {
                                            BinaryPlist.parse(bodyBytes) as Map<*, *>
                                        }
                                    val method = lines.first().substringBefore(' ')
                                    val path = lines.first().split(' ')[1]
                                    val stream = (body["streams"] as? List<*>)?.singleOrNull() as? Map<*, *>
                                    val cluster = stream?.get("type") == 111L
                                    val response =
                                        when {
                                            cluster -> mapOf("streams" to listOf(mapOf("type" to 111L, "dataPort" to 12445L)))
                                            body.containsKey("streams") ->
                                                mapOf("streams" to listOf(mapOf("dataPort" to 12345L)))
                                            path == "/info" -> infoResponse()
                                            path == "/setup" || path.endsWith("/setup") -> mapOf("eventPort" to 0L)
                                            method == "SETUP" -> mapOf("streams" to listOf(mapOf("dataPort" to 12345L)))
                                            else -> emptyMap<String, Any>()
                                        }
                                    val responseBody = BinaryPlist.encode(response)
                                    val status =
                                        when {
                                            rejectScreenTeardown && method == "TEARDOWN" && body.isNotEmpty() -> 500
                                            rejectClusterSetup && method == "SETUP" && cluster -> 400
                                            else -> 200
                                        }
                                    peer.getOutputStream().apply {
                                        write(
                                            (
                                                "RTSP/1.0 $status response\r\nCSeq: ${headers["cseq"]}\r\n" +
                                                    "Content-Length: ${responseBody.size}\r\n\r\n"
                                            ).toByteArray(),
                                        )
                                        write(responseBody)
                                        flush()
                                    }
                                    Request(method, path, body)
                                }
                            }
                        },
                    )
                val endpoint =
                    Iap2SenderSession.CarPlayEndpoint(
                        "test",
                        "",
                        0,
                        0,
                        server.localPort,
                        null,
                        null,
                        null,
                        listOf("127.0.0.1"),
                    )
                val client = AirPlayClient(endpoint, log = {})
                try {
                    assertTrue(client.reconnect())
                    run(client)
                    return received.get(5, TimeUnit.SECONDS)
                } finally {
                    client.close()
                }
            }
        } finally {
            executor.shutdownNow()
        }
    }
}
