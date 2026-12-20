package net.flectone.debugstick.minecraft.sponge;

import com.google.inject.AbstractModule;
import com.google.inject.multibindings.Multibinder;
import net.flectone.debugstick.common.ServerOrchestrator;
import org.jspecify.annotations.NullMarked;

/**
 * Guice module registering the SpongeVanilla server orchestrator.
 */
@NullMarked
public final class SpongeModule extends AbstractModule {

    @Override
    protected void configure() {
        Multibinder.newSetBinder(binder(), ServerOrchestrator.class)
                .addBinding()
                .to(SpongeServerOrchestrator.class);
    }

}
