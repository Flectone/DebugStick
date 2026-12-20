package net.flectone.debugstick.junit;

import com.github.retrooper.packetevents.manager.server.ServerVersion;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import net.flectone.debugstick.common.HytaleVersion;
import net.flectone.debugstick.common.Platform;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * Configures a JUnit 6 test class with a managed {@link net.flectone.debugstick.common.TestServer}
 * (fast {@link Platform#IN_MEMORY} by default, or live {@link Platform#PAPER} / {@link Platform#FABRIC} / etc.).
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@ExtendWith(DebugStickExtension.class)
public @interface DebugStickTest {

    Platform platform() default Platform.IN_MEMORY;

    ServerVersion version() default ServerVersion.V_1_21_4;

    HytaleVersion hytaleVersion() default HytaleVersion.V_0_8_1;

    String host() default "127.0.0.1";

    int port() default 0;

    String[] plugins() default {};

    boolean enableBridge() default true;

    boolean assertNoServerErrors() default true;

    /**
     * When {@code true}, reuses a single server instance across all test classes sharing the same
     * platform, version, plugins, and bridge configuration for the lifetime of the JUnit test session.
     */
    boolean reuseServer() default false;

}
