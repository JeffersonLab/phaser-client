package org.jlab.phaser.network;

import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import java.lang.module.ModuleDescriptor.Version;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.LinkedHashSet;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.json.Json;
import javax.json.JsonArray;
import javax.json.JsonObject;
import javax.json.JsonString;
import javax.json.JsonValue;
import org.jlab.phaser.PhaserServerConsole;
import org.jlab.phaser.exception.CommandException;
import org.jlab.phaser.model.Algorithm;
import org.jlab.phaser.model.JobSpecification;
import org.jlab.phaser.model.ServerMode;

/**
 * An implementation of a PhaserServerConsole which leverages the Netty network library to do the
 * heavy lifting.
 *
 * <p>Register the console as a response listener or supply the decoder at construction.
 *
 * @author ryans
 */
public class NettyJsonConsole implements PhaserServerConsole, ResponseListener {

  private static final Logger LOGGER = Logger.getLogger(NettyJsonConsole.class.getName());
  private static final long RESPONSE_POLL_SECONDS = 5;
  private Channel channel = null;
  private final PhaserClientMessageDecoder decoder;
  private boolean newerThanSkiOnlyRelease;

  /** For callers that register response listeners separately. */
  public NettyJsonConsole() {
    decoder = null;
  }

  /** Register with the decoder that receives job notifications on this connection. */
  public NettyJsonConsole(PhaserClientMessageDecoder decoder) {
    this.decoder = decoder;
    decoder.addResponseListener(this);
  }

  /** Record version support at connection time. The server decides which jobs it accepts. */
  public void checkAlgorithmSupport(String version) {
    // Released servers through 3.1.2 silently run SKI for any start request.
    newerThanSkiOnlyRelease =
        version.matches("[0-9]+\\.[0-9]+\\.[0-9]+")
            && Version.parse(version).compareTo(Version.parse("3.1.2")) > 0;
  }

  @Override
  public boolean isKrestAvailable() {
    return newerThanSkiOnlyRelease || (decoder != null && decoder.reportsAlgorithm());
  }

  /** The response queue should have either zero or one response in it at any given time. */
  private final BlockingQueue<JsonObject> responseQueue = new LinkedBlockingQueue<>(1);

  /**
   * Serializes client command/response pairs and checks for an "ok" response.
   *
   * @param command The command
   * @return The response JsonObject
   * @throws CommandException If something goes wrong
   */
  private synchronized JsonObject sendCommand(String command) throws CommandException {
    // As a matter of housekeeping first check response queue.  If something
    // is present then clear it and log it as an issue
    if (responseQueue.size() > 0) {
      for (JsonObject response : responseQueue) {
        LOGGER.log(
            Level.SEVERE, "Unsolicited response found in response queue: {0}", response.toString());
      }
      responseQueue.clear();
    }

    ChannelFuture future = channel.writeAndFlush(command);

    future.awaitUninterruptibly();

    JsonObject response = null;

    if (future.isSuccess()) {
      try {
        response = responseQueue.poll(RESPONSE_POLL_SECONDS, TimeUnit.SECONDS);

        if (response == null) {
          throw new CommandException(
              "Server did not respond within " + RESPONSE_POLL_SECONDS + " seconds");
        }

        if (!"ok".equals(response.getString("response"))) {
          String message = response.getString("message");
          throw new CommandException("Unable to execute command: " + message);
        }
      } catch (InterruptedException e) {
        throw new CommandException("Interrupted while waiting for server response", e);
      }
    } else {
      throw new CommandException("Unable to send command", future.cause());
    }

    return response;
  }

  /**
   * Parses the server JsonObject response into a list of cavity names.
   *
   * @param response The JsonObject returned from the server
   * @return The cavity name list
   * @throws CommandException If unable to parse the response
   */
  private LinkedHashSet<String> parseCavitiesResponse(JsonObject response) throws CommandException {
    LinkedHashSet<String> cavities = new LinkedHashSet<>();

    if (!response.containsKey("cavities")) {
      throw new CommandException("Server response did not contain cavities");
    }

    JsonArray cavitiesArray = response.getJsonArray("cavities");
    for (JsonValue value : cavitiesArray) {
      cavities.add(((JsonString) value).getString());
    }

    return cavities;
  }

  @Override
  public LinkedHashSet<String> cavities() throws CommandException {
    String command = "{\"command\": \"cavities\"}\n";

    LOGGER.log(Level.FINEST, "Client Command: {0}", command);

    JsonObject response = sendCommand(command);

    return parseCavitiesResponse(response);
  }

  @Override
  public void applyCorrections(BigInteger[] resultIdArray) throws CommandException {
    String command = "{\"command\": \"apply-corrections\", \"results\": [";

    if (resultIdArray != null) {
      if (resultIdArray.length > 0) {
        command = command + resultIdArray[0];
      }

      for (int i = 1; i < resultIdArray.length; i++) {
        command = command + ", " + resultIdArray[i];
      }
    }

    command = command + "]}\n";

    LOGGER.log(Level.FINEST, "Client Command: {0}", command);

    sendCommand(command);
  }

  @Override
  public void start(JobSpecification job) throws CommandException {
    if (job.getAlgorithm() == Algorithm.KREST && !isKrestAvailable()) {
      throw new CommandException("The server has not confirmed support for algorithm selection.");
    }
    JsonObject specification =
        Json.createObjectBuilder()
            .add("algorithm", job.getAlgorithm().wireName())
            .add("correct", job.isCorrect())
            .add("continuous", job.isContinuous())
            .add("max-phase-error", new BigDecimal(Float.toString(job.getMaxPhaseError())))
            .add("max-momentum-error", new BigDecimal(Float.toString(job.getMaxMomentumError())))
            .add("kick-samples", job.getKickSamples())
            .add("cavities", Json.createArrayBuilder(job.getCavities()))
            .build();
    String command =
        Json.createObjectBuilder().add("command", "start").add("job", specification).build() + "\n";

    LOGGER.log(Level.FINEST, "Client Command: {0}", command);

    sendCommand(command);
  }

  @Override
  public void pause() throws CommandException {
    String command = "{\"command\": \"pause\"}\n";

    LOGGER.log(Level.FINEST, "Client Command: {0}", command);

    sendCommand(command);
  }

  @Override
  public void resume() throws CommandException {
    String command = "{\"command\": \"resume\"}\n";

    LOGGER.log(Level.FINEST, "Client Command: {0}", command);

    sendCommand(command);
  }

  private String parseServerVersion(JsonObject response) throws CommandException {
    if (!response.containsKey("version")) {
      throw new CommandException("Server response did not contain version");
    }

    JsonString value = response.getJsonString("version");
    String version = value.getString();

    return version;
  }

  @Override
  public String serverVersion() throws CommandException {
    String command = "{\"command\": \"version\"}\n";

    LOGGER.log(Level.FINEST, "Client Command: {0}", command);

    JsonObject response = sendCommand(command);

    return parseServerVersion(response);
  }

  @Override
  public ServerMode serverMode() {
    try {
      JsonObject response = sendCommand("{\"command\":\"mode\"}\n");
      String mode = response.getString("mode", "");
      if ("LIVE".equalsIgnoreCase(mode)) {
        return ServerMode.LIVE;
      }
      if ("TEST".equalsIgnoreCase(mode)) {
        return ServerMode.TEST;
      }
      LOGGER.warning("Server returned an unrecognized operating mode");
    } catch (CommandException e) {
      LOGGER.log(Level.WARNING, "Unable to determine the server mode", e);
    }
    return ServerMode.UNKNOWN;
  }

  @Override
  public void stop() throws CommandException {
    String command = "{\"command\": \"stop\"}\n";

    LOGGER.log(Level.FINEST, "Client Command: {0}", command);

    sendCommand(command);
  }

  @Override
  public void skip() throws CommandException {
    String command = "{\"command\": \"skip\"}\n";

    LOGGER.log(Level.FINEST, "Client Command: {0}", command);

    sendCommand(command);
  }

  @Override
  public void handleResponse(JsonObject json) {
    responseQueue.add(json);
  }

  /**
   * Set the Netty communication channel to use.
   *
   * @param channel The channel
   */
  public void setChannel(Channel channel) {
    this.channel = channel;
  }
}
