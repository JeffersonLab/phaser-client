package org.jlab.phaser;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Properties;

/** The Phaser endpoint for one launch. Parsing does not resolve the host or change the settings. */
final class ServerEndpoint {
  static final String USAGE = "Usage: phaser-client [--server HOST[:PORT]]";
  final String host;
  final int port;

  private ServerEndpoint(String host, int port) {
    if (host == null || host.isBlank() || port < 1 || port > 65535) {
      throw new IllegalArgumentException("Expected a server host and a port from 1 to 65535.");
    }
    this.host = host;
    this.port = port;
  }

  static ServerEndpoint parse(String[] args, Properties config) {
    String host = config.getProperty("server.host");
    int port = -1;
    if (args.length != 0) {
      if (args.length != 2 || !"--server".equals(args[0])) {
        throw new IllegalArgumentException(
            "Expected one --server argument followed by HOST[:PORT].");
      }
      String value = args[1];
      try {
        URI address = new URI("phaser://" + value).parseServerAuthority();
        if (address.getHost() == null
            || address.getUserInfo() != null
            || !address.getPath().isEmpty()
            || address.getQuery() != null
            || address.getFragment() != null
            || value.endsWith(":")) {
          throw new IllegalArgumentException("Invalid --server address. Expected HOST[:PORT].");
        }
        host = address.getHost();
        port = address.getPort();
      } catch (URISyntaxException e) {
        throw new IllegalArgumentException("Invalid --server address. Expected HOST[:PORT].", e);
      }
    }
    if (port == -1) {
      try {
        port = Integer.parseInt(config.getProperty("server.port"));
      } catch (NumberFormatException e) {
        throw new IllegalArgumentException("Invalid server.port in client.properties.", e);
      }
    }
    return new ServerEndpoint(host, port);
  }
}
