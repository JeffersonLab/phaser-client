package org.jlab.phaser;

import static org.junit.Assert.*;

import java.util.Properties;
import org.junit.Before;
import org.junit.Test;

public class ServerEndpointTest {
  private final Properties config = new Properties();

  @Before
  public void configure() {
    config.setProperty("server.host", "configured.example");
    config.setProperty("server.port", "2048");
    config.setProperty("db.url", "unchanged");
  }

  @Test
  public void defaultsAndOverridesArePerLaunch() {
    Properties before = (Properties) config.clone();
    check("configured.example", 2048);
    check("other.example", 2048, "--server", "other.example");
    check("127.0.0.1", 5000, "--server", "127.0.0.1:5000");
    check("[::1]", 65535, "--server", "[::1]:65535");
    assertEquals(before, config);
  }

  @Test
  public void invalidOptionsNeverFallBackToConfiguredServer() {
    reject("--server");
    reject("--host", "other.example");
    reject("other.example");
    reject("--server", "one", "--server", "two");
    for (String value :
        new String[] {
          "",
          "  ",
          "--help",
          ":2048",
          "http://one",
          "user@host",
          "host/path",
          "host?query",
          "host#section",
          "a b",
          "host:",
          "host:0",
          "host:-1",
          "host:65536",
          "host:bad"
        }) {
      reject("--server", value);
    }
  }

  @Test
  public void onlyRequiredDefaultsAreValidated() {
    config.remove("server.host");
    reject();
    check("localhost", 2048, "--server", "localhost");
    config.setProperty("server.port", "bad");
    reject("--server", "localhost");
    check("localhost", 1, "--server", "localhost:1");
  }

  private void reject(String... args) {
    assertThrows(IllegalArgumentException.class, () -> ServerEndpoint.parse(args, config));
  }

  private void check(String host, int port, String... args) {
    ServerEndpoint result = ServerEndpoint.parse(args, config);
    assertEquals(host, result.host);
    assertEquals(port, result.port);
  }
}
