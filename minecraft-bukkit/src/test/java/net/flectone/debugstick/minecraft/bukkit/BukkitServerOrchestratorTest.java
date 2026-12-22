package net.flectone.debugstick.minecraft.bukkit;

import com.github.retrooper.packetevents.manager.server.ServerVersion;
import net.flectone.debugstick.common.Platform;
import net.flectone.debugstick.common.ServerSpec;
import net.flectone.debugstick.minecraft.MinecraftVersion;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("BukkitServerOrchestrator")
class BukkitServerOrchestratorTest {

    @Test
    @DisplayName("should add outdated-build bypass flag for modern Paper versions without legacy Java flags")
    void shouldAddOutdatedBypassForModernVersions() {
        // given
        ServerSpec spec = ServerSpec.builder()
                .platform(Platform.PAPER)
                .version(MinecraftVersion.of(ServerVersion.V_1_21_4))
                .build();

        // when
        ServerSpec effective = BukkitServerOrchestrator.withStartupFlagsIfNeeded(spec);

        // then
        assertTrue(effective.jvmArgs().contains("-DIReallyKnowWhatIAmDoingISwear=true"));
        assertFalse(effective.jvmArgs().contains("-DPaper.IgnoreJavaVersion=true"));
        assertFalse(effective.jvmArgs().contains("-Dignore.JavaVersion=true"));
    }

    @Test
    @DisplayName("should add legacy Java and outdated-build flags for versions older than 1.17")
    void shouldAddLegacyJavaAndOutdatedFlagsBefore117() {
        // given
        ServerSpec spec = ServerSpec.builder()
                .platform(Platform.PAPER)
                .version(MinecraftVersion.of(ServerVersion.V_1_16_5))
                .build();

        // when
        ServerSpec effective = BukkitServerOrchestrator.withStartupFlagsIfNeeded(spec);

        // then
        assertTrue(effective.jvmArgs().contains("-DPaper.IgnoreJavaVersion=true"));
        assertTrue(effective.jvmArgs().contains("-Dignore.JavaVersion=true"));
        assertTrue(effective.jvmArgs().contains("-DIReallyKnowWhatIAmDoingISwear=true"));
    }

    @Test
    @DisplayName("should not duplicate startup flags when caller already supplies bare or explicit values")
    void shouldRespectCallerProvidedFlags() {
        // given
        ServerSpec spec = ServerSpec.builder()
                .platform(Platform.PAPER)
                .version(MinecraftVersion.of(ServerVersion.V_1_16_5))
                .jvmArg("-DIReallyKnowWhatIAmDoingISwear")
                .jvmArg("-DPaper.IgnoreJavaVersion=false")
                .jvmArg("-Dignore.JavaVersion")
                .build();

        // when
        ServerSpec effective = BukkitServerOrchestrator.withStartupFlagsIfNeeded(spec);

        // then
        assertEquals(spec.jvmArgs(), effective.jvmArgs());
    }

}
