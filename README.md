# DebugStick

DebugStick is a Java testing framework for Minecraft (1.8.8 through 26.4.1) and Hytale servers. It lets you write real packet and gameplay tests using JUnit 6, Netty, and PacketEventsModern without mocking half the server or fighting `Thread.sleep`.

You use the same client and assertion API in two modes.

- **In-Memory mode (`Platform.IN_MEMORY`)** starts a pure JVM Netty `EmbeddedChannel` server in a few milliseconds with no server JARs. It encodes and decodes real PacketEventsModern packets across versions 1.8.8 through 26.4.1 and lets you register real `PacketListenerAbstract` listeners directly.
- **Real server mode** downloads, caches, and launches Paper, Folia, Fabric, NeoForge, Sponge, Velocity, Hytale, or attaches to an already running server (`Platform.EXTERNAL`). Companion bridge agents are embedded automatically so tests can run console commands, edit server files, manage permissions, teleport players, and check server logs for errors.

## Installation

Add `debugstick-junit` to your test dependencies. It pulls in the core framework, all platform modules, and the JUnit 6 extension.

### Gradle (Groovy)

```groovy
repositories {
    mavenCentral()
    maven {
        url = "https://central.sonatype.com/repository/maven-snapshots/"
    }
}

dependencies {
    testImplementation "net.flectone.debugstick:debugstick-junit:0.1.0-SNAPSHOT"
}
```

### Gradle (Kotlin)

```kotlin
repositories {
    mavenCentral()
    maven("https://central.sonatype.com/repository/maven-snapshots/")
}

dependencies {
    testImplementation("net.flectone.debugstick:debugstick-junit:0.1.0-SNAPSHOT")
}
```

Requires Java 21 or newer (Java 25 is recommended if you run live Paper 26.x servers).

## Examples

### Fast in-memory packet test

Run real `PacketListenerAbstract` code in milliseconds without booting a server.

```java
@DebugStickTest(platform = Platform.IN_MEMORY, version = ServerVersion.V_1_21_4)
class ChatFilterTest {

    @Test
    void filtersOutboundChatPackets(InMemoryMinecraftServer server) {
        server.registerPacketListener(new PacketListenerAbstract() {
            @Override
            public void onPacketSend(PacketSendEvent event) {
                if (event.getPacketType() == PacketType.Play.Server.SYSTEM_CHAT_MESSAGE) {
                    WrapperPlayServerSystemChatMessage packet = new WrapperPlayServerSystemChatMessage(event);
                    packet.setMessage(packet.getMessage().append(Component.text(" [Verified]")));
                    event.markForReEncode(true);
                }
            }
        });

        MinecraftClient bob = (MinecraftClient) server.connectClient("Bob");
        long mark = bob.mark();
        server.sendPacket("Bob", new WrapperPlayServerSystemChatMessage(false, Component.text("Hello")));

        bob.expectChat()
                .since(mark)
                .equalsPlain("Hello [Verified]")
                .within(Duration.ofSeconds(2));
    }

}
```

### Live Paper test with chat, commands, and bridge actions

Annotate a test class with `@DebugStickTest` to spin up a real Paper server, reuse it across test methods, and automatically fail if the server logs an error.

```java
@Tag("live")
@DebugStickTest(
        platform = Platform.PAPER,
        version = ServerVersion.V_1_21_4,
        reuseServer = true,
        assertNoServerErrors = true
)
class LivePaperFeatureTest {

    @Test
    void checksTellrawFormattingAndCommandVisibility(TestServer server) {
        MinecraftClient bob = (MinecraftClient) server.connectClient("Bob");
        bob.commands().awaitCommandsLoaded(Duration.ofSeconds(5));
        assertFalse(bob.commands().hasCommand("ban"));

        long mark = bob.mark();
        server.nativeBridge().executeConsoleCommand(
                "tellraw Bob {\"text\":\"ClickMe\",\"color\":\"#55FFAA\","
                        + "\"hoverEvent\":{\"action\":\"show_text\",\"contents\":\"HoverDetails\"},"
                        + "\"clickEvent\":{\"action\":\"run_command\",\"value\":\"/help\"}}"
        );

        bob.expectChat()
                .since(mark)
                .containsPlain("ClickMe")
                .hasHexColor("#55FFAA")
                .hasHoverText("HoverDetails")
                .hasClickEvent(ClickEvent.Action.RUN_COMMAND, "/help")
                .within(Duration.ofSeconds(5));
    }

}
```

### Multi-server Velocity cluster

Spin up a Velocity proxy connected to multiple Paper backends with Modern or Legacy forwarding and switch players between servers at runtime.

```java
VelocityServerCluster cluster = debugStick.startVelocityCluster(
        proxySpec,
        Map.of("lobby", lobbySpec, "survival", survivalSpec),
        VelocityServerCluster.ForwardingMode.MODERN
);

MinecraftClient alice = (MinecraftClient) cluster.proxy().connectClient("Alice");
int joinsBefore = alice.joinCount();
cluster.switchPlayerServer("Alice", "survival");
alice.awaitNextJoin(joinsBefore, Duration.ofSeconds(10));
assertEquals("survival", cluster.currentServerOf("Alice"));
```

## Client state tracking

Every `MinecraftClient` records raw packets and maintains live client-side mirrors that you can wait on with event-driven timeouts.

- Chat and action bar (`expectChat()`, `expectActionBar()`) with full Adventure color, decoration, hover, click, font, and translation checks
- Tab list entries, latency, display names, header, and footer (`tabList()`)
- Scoreboard teams, prefixes, suffixes, nametag visibility, and sidebar lines (`scoreboard()`)
- Spawned entities, movement, metadata text, equipment, potion effects, and passengers (`entities()`)
- Open inventories, slot contents, and window clicks (`inventory()`)
- Boss bars, titles, sounds, particles, toasts, dialogs, server links, resource packs, commands, tab-complete, plugin messages, and world blocks (`bossBars()`, `titles()`, `sounds()`, `particles()`, `toasts()`, `dialogs()`, `serverLinks()`, `resourcePacks()`, `commands()`, `pluginMessages()`, `world()`)

When a test fails, `@DebugStickTest` saves an interactive HTML and text packet trace under `build/debugstick-traces` so you can inspect the exact traffic leading up to the failure.

## Modules

| Module | Artifact | Purpose |
| --- | --- | --- |
| `common` | `debugstick-common` | Core API (`TestServer`, `TestClient`, `ServerSpec`), `PacketRecorder`, Adventure assertions, `ServerLogWatcher`, `TraceDumper`, HTTP bridge protocol, and process launcher |
| `minecraft-common` | `debugstick-minecraft-common` | Netty and PacketEventsModern client (1.8.8 through 26.4.1), stateful client mirrors, and `InMemoryMinecraftServer` |
| `minecraft-bukkit` | `debugstick-minecraft-bukkit` | Paper, Spigot, and Folia downloader (Fill v3), orchestrator, and embedded `bukkit-agent.jar` |
| `minecraft-fabric` | `debugstick-minecraft-fabric` | Fabric Meta v2 launcher and Modrinth Fabric API downloader and orchestrator |
| `minecraft-neoforge` | `debugstick-minecraft-neoforge` | NeoForge installer downloader, cached server setup, and orchestrator |
| `minecraft-sponge` | `debugstick-minecraft-sponge` | SpongeVanilla Downloads API v2 downloader and orchestrator |
| `minecraft-velocity` | `debugstick-minecraft-velocity` | Velocity orchestrator, `VelocityServerCluster`, and embedded `velocity-agent.jar` |
| `hytale` | `debugstick-hytale` | Hytale driver, orchestrator, and embedded `hytale-agent.jar` |
| `junit` | `debugstick-junit` | JUnit 6 `@DebugStickTest` extension and `DebugStick` entrypoint |

## Building locally

Run the fast unit and in-memory test suite.

```bash
./gradlew test
```

Run live Paper and Velocity cluster tests (downloads and caches server JARs in `~/.debugstick-cache`).

```bash
./gradlew liveTest
```

Publish all 9 modules to your local Maven repository (`~/.m2/repository`).

```bash
./gradlew publishToMavenLocal
```

## License

DebugStick is licensed under the [GNU General Public License v3.0](LICENSE).
