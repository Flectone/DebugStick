package net.flectone.debugstick.common;

import org.jspecify.annotations.NullMarked;

/**
 * Network direction of a recorded packet relative to the test client.
 */
@NullMarked
public enum PacketDirection {

    INBOUND,
    OUTBOUND

}
