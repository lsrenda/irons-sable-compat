package com.lucciano.ironssablecompat;

import com.lucciano.ironssablecompat.telekinesis.ContraptionTelekinesisHandler;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod("ironssablecompat")
public class IronsSableCompat {
    public IronsSableCompat(IEventBus modEventBus) {
        // Defer event registration until after all mods have initialized
        modEventBus.addListener(this::onCommonSetup);
    }

    private void onCommonSetup(FMLCommonSetupEvent event) {
        // Register event handlers after the common setup phase
        event.enqueueWork(() -> {
            NeoForge.EVENT_BUS.register(ContraptionTelekinesisHandler.class);
        });
    }
}
