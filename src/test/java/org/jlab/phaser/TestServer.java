package org.jlab.phaser;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.DelimiterBasedFrameDecoder;
import io.netty.handler.codec.Delimiters;
import io.netty.handler.codec.string.StringDecoder;
import io.netty.handler.codec.string.StringEncoder;
import io.netty.util.CharsetUtil;
import io.netty.util.ReferenceCountUtil;
import io.netty.util.internal.logging.InternalLoggerFactory;
import io.netty.util.internal.logging.JdkLoggerFactory;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.time.LocalDateTime;
import java.util.logging.LogManager;
import javax.json.Json;
import javax.json.JsonObject;
import javax.json.JsonReader;
import org.jlab.phaser.exception.InitializationException;

/**
 * @author ryans
 */
public class TestServer {

  private final int MAX_FRAME_LENGTH = 1048576;

  public TestServer() throws InterruptedException {
    int port = 2048;

    MultiThreadIoEventLoopGroup bossGroup =
        new MultiThreadIoEventLoopGroup(NioIoHandler.newFactory());
    MultiThreadIoEventLoopGroup workerGroup =
        new MultiThreadIoEventLoopGroup(NioIoHandler.newFactory());

    try {
      ServerBootstrap boot = new ServerBootstrap();
      boot.group(bossGroup, workerGroup);
      boot.channel(NioServerSocketChannel.class);
      boot.option(ChannelOption.SO_BACKLOG, 128);
      boot.option(ChannelOption.SO_KEEPALIVE, true);
      boot.childHandler(
          new ChannelInitializer<SocketChannel>() {

            @Override
            protected void initChannel(SocketChannel channel) throws Exception {
              channel
                  .pipeline()
                  .addLast(
                      new DelimiterBasedFrameDecoder(
                          MAX_FRAME_LENGTH, true, Delimiters.lineDelimiter()),
                      new StringDecoder(CharsetUtil.UTF_8),
                      new StringEncoder(CharsetUtil.UTF_8),
                      new TestServerHandler());
            }
          });

      System.out.println("Server started");

      ChannelFuture future = boot.bind(port).sync();

      future.channel().closeFuture().sync();

    } finally {
      workerGroup.shutdownGracefully();
      bossGroup.shutdownGracefully();
    }
  }

  public static class TestServerHandler extends ChannelInboundHandlerAdapter {

    @Override
    public void channelRead(ChannelHandlerContext context, Object message) {
      try {
        System.out.println("Server Received Message: " + (String) message);

        JsonReader reader = Json.createReader(new StringReader((String) message));
        JsonObject obj = reader.readObject();
        String command = obj.getString("command");

        switch (command) {
          case "version":
            // Simulate a release newer than the last SKI-only server (3.1.2).
            context.write("{\"response\":\"ok\",\"version\":\"3.2.0\"}\n");
            break;
          case "mode":
            context.write("{\"response\":\"ok\",\"mode\":\"TEST\"}\n");
            break;
          case "cavities":
            context.write(
                "{\"response\": \"ok\", \"cavities\": [\"3L01-1\", \"2L26-8\", \"2L26-7\", \"2L02-1\", \"1L26-8\", \"1L04-1\", \"0L03-1\", \"0L03-2\", \"0L03-3\", \"0L03-4\", \"1L05-1\"]}\n");
            break;
          case "start":
            JsonObject job = obj.getJsonObject("job");
            String algorithm =
                job.containsKey("algorithm") ? job.getString("algorithm", "") : "ski";
            if (!"ski".equals(algorithm) && !"krest".equals(algorithm)) {
              context.write("{\"response\":\"error\",\"message\":\"Invalid algorithm\"}\n");
              break;
            }
            String now =
                LocalDateTime.now()
                    .withNano(0)
                    .format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE_TIME);
            JsonObject notice =
                Json.createObjectBuilder()
                    .add("notification", "job")
                    .add("job", Json.createObjectBuilder(job).add("algorithm", algorithm))
                    .add("job-id", 1)
                    .add("start", now)
                    .add("paused", false)
                    .add("loop", 1)
                    .add("cavity", job.getJsonArray("cavities").getString(0))
                    .add("cavity-start", now)
                    .add("progress", 0)
                    .build();
            context.write(notice + "\n");
            context.write("{\"response\":\"ok\"}\n");
            break;
          case "stop":
            context.write("{\"notification\":\"job\",\"job\":null}\n");
            context.write("{\"response\": \"ok\"}\n");
            break;
          default:
            context.write("{\"response\":\"error\",\"message\":\"Unsupported test command\"}\n");
        }

        context.flush();
      } finally {
        ReferenceCountUtil.release(message);
      }
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext context, Throwable cause) {
      cause.printStackTrace();
      context.close();
    }

    @Override
    public void channelActive(ChannelHandlerContext context) {
      System.out.println("Client Connected");

      // Unavailable scenario
      // context.writeAndFlush("{\"notification\": \"status\", \"message\": \"Energy lock cavity
      // offline\"}\n");
      // Idle scenario
      context.writeAndFlush("{\"notification\": \"status\", \"message\": \"Hello from Server\"}\n");
      context.writeAndFlush("{\"notification\": \"job\", \"job\": null}\n");
    }
  }

  public static void main(String[] args)
      throws InterruptedException, IOException, InitializationException {
    try (InputStream loggingStream =
        PhaserSwingClient.class.getClassLoader().getResourceAsStream("logging.properties")) {

      if (loggingStream == null) {
        throw new InitializationException("File Not Found; Configuration File: logging.properties");
      }

      // java.util.logging configuration defaults to $JAVA_HOME/lib/logging.properties and is
      // overridden by the
      // system property -Djava.util.logging.config.file, but this does NOT search the classpath.
      // So we leverage
      // the classpath search ourselves and manually configure here
      LogManager.getLogManager().readConfiguration(loggingStream);
    }

    InternalLoggerFactory.setDefaultFactory(JdkLoggerFactory.INSTANCE);

    new TestServer();
  }
}
