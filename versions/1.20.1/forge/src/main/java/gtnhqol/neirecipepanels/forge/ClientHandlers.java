package gtnhqol.neirecipepanels.forge;

import gtnhqol.neirecipepanels.client.PanelClient;
import gtnhqol.neirecipepanels.network.Packets;

final class ClientHandlers {

    private ClientHandlers() {}

    static void onSyncConfig(Packets.SyncConfig packet) {
        PanelClient.onSyncConfig(packet);
    }
}
