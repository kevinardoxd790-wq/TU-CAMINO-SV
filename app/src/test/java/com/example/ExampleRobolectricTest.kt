package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.LiveRelayClient
import com.example.model.BeaconStatus
import com.example.model.EcoDataMode
import com.example.model.LiveBeacon
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Tu Camino SV", appName)
  }

  @Test
  fun `main activity launches without crash`() {
    val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
    val activity = controller.get()
    assertNotNull(activity)
    controller.pause().stop().destroy()
  }

  @Test
  fun `live relay derives private deterministic topic and roundtrips compact beacon payload`() {
    val topicA = LiveRelayClient.deriveTopic("RV-8K3P-42")
    val topicB = LiveRelayClient.deriveTopic("rv8k3p42")
    val topicOther = LiveRelayClient.deriveTopic("RV-9999-AA")

    assertEquals(topicA, topicB)
    assertNotEquals(topicA, topicOther)
    assertTrue(topicA.startsWith("tcsv-"))

    val beacon1 =
      LiveBeacon(
        shareCode = "RV8K3P42",
        ownerId = "sv-device1",
        hostAlias = "Carlos",
        lat = 13.6929,
        lng = -89.2182,
        accuracyM = 7.5,
        speedMps = 4.5,
        bearingDeg = 90.0,
        status = BeaconStatus.LIVE.name,
        ecoMode = EcoDataMode.EXTREME.name,
        seq = 1L,
        createdAtMs = 1000L,
        updatedAtMs = 1000L
      )
    val beacon2 = beacon1.copy(lat = 13.6941, lng = -89.2170, seq = 2L, updatedAtMs = 5000L)

    val env1 =
      JSONObject()
        .put("event", "message")
        .put("message", LiveRelayClient.encodeBeaconPayload(beacon1))
        .toString()
    val env2 =
      JSONObject()
        .put("event", "message")
        .put("message", LiveRelayClient.encodeBeaconPayload(beacon2))
        .toString()
    val keepalive = JSONObject().put("event", "keepalive").toString()

    val latest = LiveRelayClient.extractLatestFromNdjson("$env1\n$keepalive\n$env2\n")
    assertNotNull(latest)
    assertEquals(2L, latest?.seq)
    assertEquals("Carlos", latest?.hostAlias)
    assertEquals(13.6941, latest?.lat ?: 0.0, 1e-5)
  }
}
