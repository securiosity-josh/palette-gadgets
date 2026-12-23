package com.joshuaberry.palettegadgets.network;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Registers the messages the mod sends between client and server. */
public final class ModPayloads {
    private ModPayloads() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        // "1" is the network version. Raise it when a payload's format changes after a release, so mismatched clients
        // are turned away. Handlers run on the main thread by default, so they can safely touch the game.
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(GadgetSettingsPayload.TYPE, GadgetSettingsPayload.STREAM_CODEC, GadgetSettingsPayload::handle);
        registrar.playToServer(UndoPayload.TYPE, UndoPayload.STREAM_CODEC, UndoPayload::handle);
        registrar.playToServer(PickBlockPayload.TYPE, PickBlockPayload.STREAM_CODEC, PickBlockPayload::handle);
        registrar.playToServer(EditPalettePayload.TYPE, EditPalettePayload.STREAM_CODEC, EditPalettePayload::handle);
        registrar.playToClient(SwapEffectPayload.TYPE, SwapEffectPayload.STREAM_CODEC, SwapEffectPayload::handle);
        registrar.playToClient(StoredBlocksPayload.TYPE, StoredBlocksPayload.STREAM_CODEC, StoredBlocksPayload::handle);
    }
}
