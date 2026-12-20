package net.flectone.debugstick.common;

import org.jspecify.annotations.NullMarked;

/**
 * Strongly-typed representation of a target game server version.
 */
@NullMarked
public interface GameVersion {

    String releaseName();

    int protocolVersion();

}
