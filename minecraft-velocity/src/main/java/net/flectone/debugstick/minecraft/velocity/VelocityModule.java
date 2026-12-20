package net.flectone.debugstick.minecraft.velocity;

import com.google.inject.AbstractModule;
import com.google.inject.multibindings.Multibinder;
import net.flectone.debugstick.common.ServerOrchestrator;
import org.jspecify.annotations.NullMarked;

/**
 * Guice module registering the Velocity proxy orchestrator.
 */
@NullMarked
public final class VelocityModule extends AbstractModule {

    @Override
    protected void configure() {
        Multibinder.newSetBinder(binder(), ServerOrchestrator.class)
                .addBinding()
                .to(VelocityServerOrchestrator.class);
    }

}
