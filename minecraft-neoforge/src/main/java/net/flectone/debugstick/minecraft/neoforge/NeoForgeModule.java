package net.flectone.debugstick.minecraft.neoforge;

import com.google.inject.AbstractModule;
import com.google.inject.multibindings.Multibinder;
import net.flectone.debugstick.common.ServerOrchestrator;
import org.jspecify.annotations.NullMarked;

/**
 * Guice module wiring the NeoForge dedicated server orchestrator.
 */
@NullMarked
public final class NeoForgeModule extends AbstractModule {

    @Override
    protected void configure() {
        Multibinder.newSetBinder(binder(), ServerOrchestrator.class)
                .addBinding()
                .to(NeoForgeServerOrchestrator.class);
    }

}
