package net.flectone.debugstick.common;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.inject.AbstractModule;
import com.google.inject.Provides;
import com.google.inject.Singleton;
import com.google.inject.multibindings.Multibinder;
import net.flectone.debugstick.common.process.ExternalServerOrchestrator;
import org.jspecify.annotations.NullMarked;

/**
 * Core Guice module providing shared DebugStick bindings.
 */
@NullMarked
public final class DebugStickCommonModule extends AbstractModule {

    @Override
    protected void configure() {
        Multibinder.newSetBinder(binder(), ServerOrchestrator.class)
                .addBinding()
                .to(ExternalServerOrchestrator.class);
    }

    @Provides
    @Singleton
    Gson provideGson() {
        return new GsonBuilder().disableHtmlEscaping().create();
    }

}
