package org.jlab.phaser.network;

import static org.junit.Assert.*;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;
import javax.json.Json;
import javax.json.JsonObject;
import javax.json.JsonObjectBuilder;
import org.jlab.phaser.model.ServerMode;
import org.junit.Test;

public class ServerModeTest {
  @Test
  public void modeIsReportedIndependentlyOfAlgorithmSupport() {
    assertMode(ServerMode.LIVE, ok().add("mode", "LIVE").build());
    assertMode(ServerMode.TEST, ok().add("mode", "TEST").build());
    assertMode(ServerMode.LIVE, ok().add("mode", "live").build());
  }

  @Test
  public void noModeIsAssumedForUnknownOrUnavailableReplies() {
    assertMode(ServerMode.UNKNOWN, ok().build());
    assertMode(ServerMode.UNKNOWN, ok().add("mode", "other").build());
    assertMode(ServerMode.UNKNOWN, ok().addNull("mode").build());
    assertMode(
        ServerMode.UNKNOWN,
        Json.createObjectBuilder()
            .add("response", "error")
            .add("message", "Unsupported command")
            .build());
  }

  private static JsonObjectBuilder ok() {
    return Json.createObjectBuilder().add("response", "ok");
  }

  private static void assertMode(ServerMode expected, JsonObject response) {
    PhaserClientMessageDecoder decoder = new PhaserClientMessageDecoder();
    NettyJsonConsole console = new NettyJsonConsole(decoder);
    EmbeddedChannel client =
        new EmbeddedChannel(
            new ChannelOutboundHandlerAdapter() {
              @Override
              public void write(
                  ChannelHandlerContext context, Object message, ChannelPromise promise) {
                context.write(message, promise);
                context.fireChannelRead(response);
              }
            },
            decoder);
    try {
      console.setChannel(client);
      console.checkAlgorithmSupport("4.0.0");
      assertEquals(expected, console.serverMode());
      assertEquals("{\"command\":\"mode\"}\n", client.readOutbound());
      assertTrue(console.isKrestAvailable());
    } finally {
      client.finishAndReleaseAll();
    }
  }
}
