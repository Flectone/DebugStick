package net.flectone.debugstick.junit;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.flectone.debugstick.common.GameVersion;
import net.flectone.debugstick.common.Platform;
import net.flectone.debugstick.common.ServerSpec;
import net.flectone.debugstick.common.TestClient;
import net.flectone.debugstick.common.TestServer;
import net.flectone.debugstick.minecraft.MinecraftVersion;
import net.flectone.debugstick.minecraft.inmemory.InMemoryMinecraftServer;
import org.jspecify.annotations.NullMarked;
import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.api.extension.ParameterResolver;
import org.junit.jupiter.api.extension.TestExecutionExceptionHandler;
import org.junit.platform.commons.support.AnnotationSupport;

/**
 * JUnit 6 extension backing {@link DebugStickTest}, supporting per-class and session-reused servers,
 * automatic client cleanup, per-test server error assertions, and failure trace dumps.
 */
@NullMarked
public final class DebugStickExtension implements
        BeforeAllCallback,
        BeforeEachCallback,
        AfterEachCallback,
        AfterAllCallback,
        ParameterResolver,
        TestExecutionExceptionHandler {

    private static final ExtensionContext.Namespace NAMESPACE = ExtensionContext.Namespace.create(DebugStickExtension.class);
    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\$\\{([^}]+)}");
    private static final String KEY_SESSION = "session";
    private static final String KEY_ANNOTATION = "annotation";
    private static final String KEY_ERROR_MARK = "error-mark";
    private static final String KEY_TRACE_DUMPED = "trace-dumped";

    @Override
    public void beforeAll(ExtensionContext context) {
        DebugStickTest annotation = AnnotationSupport.findAnnotation(context.getRequiredTestClass(), DebugStickTest.class)
                .orElseThrow(() -> new IllegalStateException("@DebugStickTest annotation not found"));

        ManagedSession session;
        if (annotation.reuseServer()) {
            String cacheKey = buildReuseKey(annotation);
            ExtensionContext.Store rootStore = context.getRoot().getStore(NAMESPACE);
            session = rootStore.getOrComputeIfAbsent(cacheKey, ignored -> createSession(annotation), ManagedSession.class);
        } else {
            session = createSession(annotation);
        }

        ExtensionContext.Store store = context.getStore(NAMESPACE);
        store.put(KEY_SESSION, session);
        store.put(KEY_ANNOTATION, annotation);
    }

    @Override
    public void beforeEach(ExtensionContext context) {
        ExtensionContext.Store store = context.getStore(NAMESPACE);
        store.remove(KEY_TRACE_DUMPED);

        ManagedSession session = store.get(KEY_SESSION, ManagedSession.class);
        if (session != null) {
            store.put(KEY_ERROR_MARK, session.server.logWatcher().markErrors());
        }
    }

    @Override
    public void afterEach(ExtensionContext context) {
        ExtensionContext.Store store = context.getStore(NAMESPACE);
        ManagedSession session = store.get(KEY_SESSION, ManagedSession.class);
        DebugStickTest annotation = store.get(KEY_ANNOTATION, DebugStickTest.class);
        if (session == null) {
            return;
        }

        TestServer server = session.server;
        boolean hadClients = !server.connectedClients().isEmpty();

        try {
            for (TestClient client : server.connectedClients()) {
                try {
                    client.disconnect();
                } catch (Exception ignored) {
                }
            }

            if (hadClients && server.platform() != Platform.IN_MEMORY) {
                waitForCleanDisconnect(server);
            }

            if (annotation != null && annotation.assertNoServerErrors()) {
                Integer mark = store.get(KEY_ERROR_MARK, Integer.class);
                try {
                    server.logWatcher().assertNoErrorsSince(mark != null ? mark : 0);
                } catch (AssertionError error) {
                    if (!Boolean.TRUE.equals(store.get(KEY_TRACE_DUMPED, Boolean.class))) {
                        String testName = context.getRequiredTestClass().getSimpleName() + "." + context.getDisplayName();
                        server.dumpTrace(testName, error);
                        store.put(KEY_TRACE_DUMPED, Boolean.TRUE);
                    }

                    throw error;
                }
            }
        } finally {
            server.disconnectAllClients();
        }
    }

    @Override
    public void handleTestExecutionException(ExtensionContext context, Throwable throwable) throws Throwable {
        ExtensionContext.Store store = context.getStore(NAMESPACE);
        ManagedSession session = store.get(KEY_SESSION, ManagedSession.class);
        if (session != null) {
            String testName = context.getRequiredTestClass().getSimpleName() + "." + context.getDisplayName();
            session.server.dumpTrace(testName, throwable);
            store.put(KEY_TRACE_DUMPED, Boolean.TRUE);
        }

        throw throwable;
    }

    @Override
    public void afterAll(ExtensionContext context) {
        ExtensionContext.Store store = context.getStore(NAMESPACE);
        DebugStickTest annotation = store.remove(KEY_ANNOTATION, DebugStickTest.class);
        ManagedSession session = store.remove(KEY_SESSION, ManagedSession.class);

        if (session != null && (annotation == null || !annotation.reuseServer())) {
            session.close();
        }
    }

    @Override
    public boolean supportsParameter(ParameterContext parameterContext, ExtensionContext extensionContext) {
        Class<?> type = parameterContext.getParameter().getType();
        return TestServer.class.isAssignableFrom(type)
                || InMemoryMinecraftServer.class.isAssignableFrom(type)
                || DebugStick.class.isAssignableFrom(type);
    }

    @Override
    public Object resolveParameter(ParameterContext parameterContext, ExtensionContext extensionContext) {
        ManagedSession session = extensionContext.getStore(NAMESPACE).get(KEY_SESSION, ManagedSession.class);
        if (session == null) {
            throw new IllegalStateException("DebugStick TestServer was not initialized");
        }

        Class<?> type = parameterContext.getParameter().getType();
        if (DebugStick.class.isAssignableFrom(type)) {
            return session.runtime;
        }

        return session.server;
    }

    private static ManagedSession createSession(DebugStickTest annotation) {
        DebugStick runtime = DebugStick.create();
        GameVersion resolvedVersion = annotation.platform() == Platform.HYTALE
                ? annotation.hytaleVersion()
                : MinecraftVersion.of(annotation.version());

        ServerSpec.ServerSpecBuilder specBuilder = ServerSpec.builder()
                .platform(annotation.platform())
                .version(resolvedVersion)
                .host(annotation.host())
                .port(annotation.port())
                .enableBridge(annotation.enableBridge());

        for (String pluginPath : annotation.plugins()) {
            specBuilder.plugin(Path.of(resolvePlaceholders(pluginPath)));
        }

        TestServer server = runtime.startServer(specBuilder.build());
        return new ManagedSession(runtime, server);
    }

    private static String buildReuseKey(DebugStickTest annotation) {
        String versionKey = annotation.platform() == Platform.HYTALE
                ? annotation.hytaleVersion().name()
                : annotation.version().name();
        String[] resolvedPlugins = Arrays.stream(annotation.plugins())
                .map(DebugStickExtension::resolvePlaceholders)
                .toArray(String[]::new);
        return "reused:" + annotation.platform().name()
                + ":" + versionKey
                + ":" + annotation.host()
                + ":" + annotation.port()
                + ":" + annotation.enableBridge()
                + ":" + Arrays.toString(resolvedPlugins);
    }

    private static String resolvePlaceholders(String raw) {
        Matcher matcher = PLACEHOLDER_PATTERN.matcher(raw);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            String key = matcher.group(1);
            String value = System.getProperty(key);
            if (value == null) {
                value = System.getenv(key);
            }

            if (value == null) {
                throw new IllegalStateException("Unresolved @DebugStickTest placeholder '${" + key + "}' — set system property -D" + key + "=...");
            }

            matcher.appendReplacement(result, Matcher.quoteReplacement(value));
        }

        matcher.appendTail(result);
        return result.toString();
    }

    private static void waitForCleanDisconnect(TestServer server) {
        long deadline = System.nanoTime() + Duration.ofSeconds(3).toNanos();
        while (System.nanoTime() < deadline) {
            try {
                if (server.pingStatus().onlinePlayers() == 0) {
                    return;
                }

                Thread.sleep(50);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception ignored) {
                return;
            }
        }
    }

    private record ManagedSession(DebugStick runtime, TestServer server) implements AutoCloseable {

        @Override
        public void close() {
            try {
                server.close();
            } finally {
                runtime.close();
            }
        }

    }

}
