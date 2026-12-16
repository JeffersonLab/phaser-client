package org.jlab.phaser.model;

/** The measurement algorithm for a phasing job. Oracle and the UI use the enum names. */
public enum Algorithm {
  SKI("ski"),
  KREST("krest");

  private final String wireName;

  Algorithm(String wireName) {
    this.wireName = wireName;
  }

  public String wireName() {
    return wireName;
  }

  public static Algorithm fromWireName(String name) {
    for (Algorithm algorithm : values()) {
      if (algorithm.wireName.equals(name)) {
        return algorithm;
      }
    }
    throw new IllegalArgumentException("Unknown phasing algorithm: " + name);
  }
}
