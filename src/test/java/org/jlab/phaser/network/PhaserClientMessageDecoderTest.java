package org.jlab.phaser.network;

import static org.junit.Assert.*;

import java.io.StringReader;
import java.util.Calendar;
import javax.json.Json;
import javax.json.JsonObject;
import org.jlab.phaser.NotificationListener;
import org.jlab.phaser.model.Algorithm;
import org.jlab.phaser.model.JobSpecification;
import org.junit.Before;
import org.junit.Test;

public class PhaserClientMessageDecoderTest {

  private final PhaserClientMessageDecoder decoder = new PhaserClientMessageDecoder();
  private JobSpecification lastJob;
  private String lastCavity;

  @Test
  public void parseAndDispatchNotificationTest() {

    String serverResponseStr =
        "{\"name\":\"1L22-3\",\"notification\":\"cavity\",\"start\":\"2023-09-12T10:26:21\"}";
    JsonObject serverResponseJson =
        Json.createReader(new StringReader(serverResponseStr)).readObject();

    decoder.parseAndDispatchNotification(serverResponseJson);
    assertEquals("1L22-3", lastCavity);
  }

  @Test
  public void jobNotificationsDistinguishLegacyAndExplicitAlgorithms() {
    var job =
        Json.createObjectBuilder()
            .add("correct", false)
            .add("continuous", false)
            .add("max-phase-error", 10)
            .add("max-momentum-error", 0.001)
            .add("kick-samples", 8)
            .add("cavities", Json.createArrayBuilder().add("0L03-1"))
            .build();
    assertThrows(
        IllegalArgumentException.class,
        () ->
            decoder.parseAndDispatchNotification(
                notice(Json.createObjectBuilder(job).add("algorithm", "unknown").build())));
    assertFalse(decoder.reportsAlgorithm());
    assertNull(lastJob);
    decoder.parseAndDispatchNotification(notice(job));
    assertEquals(Algorithm.SKI, lastJob.getAlgorithm());
    assertFalse(decoder.reportsAlgorithm());
    decoder.parseAndDispatchNotification(
        notice(Json.createObjectBuilder(job).add("algorithm", "krest").build()));
    assertEquals(Algorithm.KREST, lastJob.getAlgorithm());
    assertTrue(decoder.reportsAlgorithm());
    decoder.parseAndDispatchNotification(
        notice(Json.createObjectBuilder(job).add("algorithm", "ski").build()));
    assertEquals(Algorithm.SKI, lastJob.getAlgorithm());
    decoder.parseAndDispatchNotification(
        Json.createObjectBuilder().add("notification", "job").addNull("job").build());
    assertNull(lastJob);
    assertTrue(decoder.reportsAlgorithm());
  }

  private JsonObject notice(JsonObject job) {
    return Json.createObjectBuilder().add("notification", "job").add("job", job).build();
  }

  @Before
  public void listen() {

    decoder.addNotificationListener(
        new NotificationListener() {
          @Override
          public void statusNotification(String message, Boolean error) {}

          @Override
          public void jobNotification(
              JobSpecification job,
              Long jobId,
              Calendar jobStart,
              Boolean paused,
              Integer loop,
              String cavity,
              Calendar cavityStart,
              Integer progress,
              String label) {
            lastJob = job;
          }

          @Override
          public void pausedNotification(Boolean paused) {}

          @Override
          public void loopNotification(Integer loop) {}

          @Override
          public void cavityNotification(Calendar start, String cavity) {
            lastCavity = cavity;
          }

          @Override
          public void progressNotification(Integer value, String label) {}
        });
  }
}
