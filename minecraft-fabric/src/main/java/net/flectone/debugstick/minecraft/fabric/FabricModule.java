package net.flectone.debugstick.minecraft.fabric;

import com.google.inject.AbstractModule;
import com.google.inject.multibindings.Multibinder;
import net.flectone.debugstick.common.ServerOrchestrator;
import org.jspecify.annotations.NullMarked;

/**
 * Guice module registering the Fabric server orchestrator.
 */
@NullMarked
public final class FabricModule extends AbstractModule {

    @Override
    protected void configure() {
        Multibinder.newSetBinder(binder(), ServerOrchestrator.class)
                .addBinding()
                .to(FabricServerOrchestrator.class);
    }

}
