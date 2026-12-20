package net.flectone.debugstick.common;

import org.jspecify.annotations.NullMarked;

/**
 * Supported server and proxy execution platforms.
 */
@NullMarked
public enum Platform {

    /** Fast pure-JVM Netty EmbeddedChannel server with zero external processes or downloads. */
    IN_MEMORY,
    PAPER,
    SPIGOT,
    FOLIA,
    FABRIC,
    NEOFORGE,
    SPONGE,
    VELOCITY,
    BUNGEECORD,
    HYTALE,
    EXTERNAL

}
