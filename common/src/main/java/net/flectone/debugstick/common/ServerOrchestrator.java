package net.flectone.debugstick.common;

import org.jspecify.annotations.NullMarked;

/**
 * Lifecycle manager responsible for starting and stopping test servers for specific platforms.
 */
@NullMarked
public interface ServerOrchestrator {

    boolean supports(Platform platform);

    TestServer start(ServerSpec spec);

}
