package net.flectone.debugstick.minecraft;

import com.google.inject.AbstractModule;
import com.google.inject.multibindings.Multibinder;
import net.flectone.debugstick.common.ProtocolClientDriver;
import net.flectone.debugstick.common.ServerOrchestrator;
import net.flectone.debugstick.minecraft.inmemory.InMemoryServerOrchestrator;
import org.jspecify.annotations.NullMarked;

/**
 * Guice module registering the Minecraft protocol driver and the fast in-memory server orchestrator.
 */
@NullMarked
public final class MinecraftModule extends AbstractModule {

    @Override
    protected void configure() {
        Multibinder.newSetBinder(binder(), ProtocolClientDriver.class)
                .addBinding()
                .to(MinecraftProtocolDriver.class);

        Multibinder.newSetBinder(binder(), ServerOrchestrator.class)
                .addBinding()
                .to(InMemoryServerOrchestrator.class);
    }

}
