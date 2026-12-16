package org.jlab.phaser.network;

import static org.junit.Assert.*;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.StringReader;
import java.util.LinkedHashSet;
import java.util.List;
import javax.json.Json;
import javax.json.JsonObject;
import org.jlab.phaser.TestServer;
import org.jlab.phaser.exception.CommandException;
import org.jlab.phaser.model.Algorithm;
import org.jlab.phaser.model.JobSpecification;
import org.junit.After;
import org.junit.Test;

public class AlgorithmSelectionTest {
  private final PhaserClientMessageDecoder decoder = new PhaserClientMessageDecoder();
  private final NettyJsonConsole console = new NettyJsonConsole(decoder);
  private final EmbeddedChannel server = new EmbeddedChannel(new TestServer.TestServerHandler());
  private final EmbeddedChannel client;
  private String startError;
  private JsonObject lastRequest;
  private JsonObject lastNotice;

  public AlgorithmSelectionTest() {
    client =
        new EmbeddedChannel(
            new ChannelOutboundHandlerAdapter() {
              @Override
              public void write(ChannelHandlerContext ctx, Object message, ChannelPromise promise) {
                String command = (String) message;
                assertTrue(command.endsWith("\n"));
                lastRequest = parse(command);
                if ("start".equals(lastRequest.getString("command")) && startError != null) {
                  client.writeInbound(
                      Json.createObjectBuilder()
                          .add("response", "error")
                          .add("message", startError)
                          .build());
                } else {
                  server.writeInbound(command);
                  drainServer();
                }
                promise.setSuccess();
              }
            },
            decoder);
    console.setChannel(client);
    drainServer();
  }

  private void drainServer() {
    String line;
    while ((line = server.readOutbound()) != null) {
      JsonObject json = parse(line);
      if ("job".equals(json.getString("notification", ""))) lastNotice = json;
      client.writeInbound(json);
    }
  }

  private static JsonObject parse(String text) {
    try (var reader = Json.createReader(new StringReader(text))) {
      return reader.readObject();
    }
  }

  @After
  public void close() {
    client.finishAndReleaseAll();
    server.finishAndReleaseAll();
  }

  private static JobSpecification job(Algorithm algorithm) {
    return new JobSpecification(
        false, false, 10, 0.001f, algorithm, 8, new LinkedHashSet<>(List.of("0L03-2", "0L03-1")));
  }

  @Test
  public void roundTripBothAlgorithms() throws Exception {
    console.checkAlgorithmSupport(console.serverVersion());
    assertEquals("version", lastRequest.getString("command"));
    assertTrue(console.isKrestAvailable());
    for (Algorithm algorithm : Algorithm.values()) {
      console.start(job(algorithm));
      assertEquals("start", lastRequest.getString("command"));
      JsonObject sent = lastRequest.getJsonObject("job");
      assertEquals(algorithm == Algorithm.SKI ? "ski" : "krest", sent.getString("algorithm"));
      assertEquals("0L03-2", sent.getJsonArray("cavities").getString(0));
      assertEquals(8, sent.getInt("kick-samples"));
      assertEquals(0.001, sent.getJsonNumber("max-momentum-error").doubleValue(), 0);
      assertEquals(sent, lastNotice.getJsonObject("job"));
      console.stop();
      assertTrue(lastNotice.isNull("job"));
    }
  }

  @Test
  public void originalJobConstructorStillStartsSki() throws Exception {
    assertBlocked();
    console.start(
        new JobSpecification(false, false, 10, 0.001f, 8, new LinkedHashSet<>(List.of("0L03-1"))));
    assertEquals("ski", lastRequest.getJsonObject("job").getString("algorithm"));
    assertTrue(console.isKrestAvailable());
  }

  @Test
  public void legacyServerCannotSilentlySubstituteSki() throws Exception {
    for (String version : List.of("2.0.0", "3.1.2", "unknown")) {
      console.checkAlgorithmSupport(version);
      assertBlocked();
    }
    // A development server can still identify itself as 3.1.2 but report algorithms.
    console.checkAlgorithmSupport("3.1.2");
    console.start(job(Algorithm.SKI));
    assertTrue(console.isKrestAvailable());
  }

  @Test
  public void serverCanRejectLiveKrestWithoutClientRetryingAsSki() throws Exception {
    startError = "The krest algorithm can't run in live mode";
    console.checkAlgorithmSupport("4.0.0");
    CommandException error =
        assertThrows(CommandException.class, () -> console.start(job(Algorithm.KREST)));
    assertTrue(error.getMessage().contains(startError));
    assertEquals("krest", lastRequest.getJsonObject("job").getString("algorithm"));
    assertTrue(lastNotice.isNull("job"));
  }

  private void assertBlocked() {
    assertFalse(console.isKrestAvailable());
    JsonObject previous = lastRequest;
    assertThrows(CommandException.class, () -> console.start(job(Algorithm.KREST)));
    assertSame(previous, lastRequest);
  }
}
