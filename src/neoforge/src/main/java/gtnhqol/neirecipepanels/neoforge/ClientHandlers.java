package gtnhqol.neirecipepanels.neoforge;

import gtnhqol.neirecipepanels.client.PanelClient;
import gtnhqol.neirecipepanels.network.Packets;

/** Isolated client packet receiver so {@link NeoForgeEntry} never loads client classes on a dedicated server. */
final class ClientHandlers {

    private ClientHandlers() {}

    static void onSyncConfig(Packets.SyncConfig payload) {
        PanelClient.onSyncConfig(payload);
    }
}
