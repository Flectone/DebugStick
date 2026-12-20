package net.flectone.debugstick.common.process;

import java.io.IOException;
import java.net.ServerSocket;
import org.jspecify.annotations.NullMarked;

/**
 * Allocates available local ephemeral TCP ports.
 */
@NullMarked
public final class PortAllocator {

    private PortAllocator() {
    }

    public static int findFreePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            socket.setReuseAddress(true);
            return socket.getLocalPort();
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to allocate free local TCP port", exception);
        }
    }

}
