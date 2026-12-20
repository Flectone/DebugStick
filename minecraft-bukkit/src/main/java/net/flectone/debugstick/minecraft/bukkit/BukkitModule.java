package net.flectone.debugstick.minecraft.bukkit;

import com.google.inject.AbstractModule;
import com.google.inject.multibindings.Multibinder;
import net.flectone.debugstick.common.ServerOrchestrator;
import org.jspecify.annotations.NullMarked;

/**
 * Guice module registering the Bukkit/Paper/Folia server orchestrator.
 */
@NullMarked
public final class BukkitModule extends AbstractModule {

    @Override
    protected void configure() {
        Multibinder.newSetBinder(binder(), ServerOrchestrator.class)
                .addBinding()
                .to(BukkitServerOrchestrator.class);
    }

}
