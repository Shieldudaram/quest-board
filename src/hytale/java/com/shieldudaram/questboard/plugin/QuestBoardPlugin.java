package com.shieldudaram.questboard.plugin;

import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.event.events.player.AddPlayerToWorldEvent;
import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.shieldudaram.questboard.quest.QuestCatalog;
import com.shieldudaram.questboard.quest.StaticQuestCatalog;
import com.shieldudaram.questboard.ui.QuestUiAssetContract;

import javax.annotation.Nonnull;
import java.util.List;

public final class QuestBoardPlugin extends JavaPlugin {

    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();

    private QuestEntrypointService entrypointService;
    private volatile boolean uiAssetsReady;

    public QuestBoardPlugin(@Nonnull JavaPluginInit init) {
        super(init);
        LOGGER.atInfo().log("Loaded %s v%s", this.getName(), this.getManifest().getVersion().toString());
    }

    @Override
    protected void setup() {
        LOGGER.atInfo().log("[QuestBoard] Setting up plugin...");

        QuestUiAssetContract.ValidationResult uiValidation = QuestUiAssetContract.validate(this.getClass().getClassLoader());
        if (!uiValidation.manifestIncludesAssetPack()) {
            LOGGER.atSevere().log("[QuestBoard] manifest IncludesAssetPack=false. Set IncludesAssetPack=true before building.");
        }
        List<String> missingUiDocs = uiValidation.missingUiDocuments();
        if (!missingUiDocs.isEmpty()) {
            LOGGER.atSevere().log("[QuestBoard] Missing required UI docs in plugin assets: %s", String.join(", ", missingUiDocs));
        }

        this.uiAssetsReady = uiValidation.ready();
        if (!this.uiAssetsReady) {
            LOGGER.atWarning().log("[QuestBoard] UI assets not ready. /quest remains available for diagnostics only.");
        }

        QuestCatalog questCatalog = new StaticQuestCatalog();
        this.entrypointService = new QuestEntrypointService(questCatalog, () -> this.uiAssetsReady, LOGGER);

        this.getCommandRegistry().registerCommand(new QuestCommand(entrypointService));
        this.getEventRegistry().registerGlobal(AddPlayerToWorldEvent.class, this::onAddPlayerToWorld);
        this.getEventRegistry().register(PlayerDisconnectEvent.class, this::onPlayerDisconnect);

        this.entrypointService.registerAnchorAction();
        this.entrypointService.sendForAllPlayers();

        LOGGER.atInfo().log("[QuestBoard] Setup complete. uiAssetsReady=%s activeAnchor=%s",
                this.uiAssetsReady,
                this.entrypointService.getActiveAnchorId());
    }

    @Override
    protected void shutdown() {
        if (entrypointService != null) {
            entrypointService.clearForAllPlayers();
            entrypointService.unregisterAnchorAction();
        }
        super.shutdown();
    }

    private void onAddPlayerToWorld(AddPlayerToWorldEvent event) {
        if (event == null || entrypointService == null) {
            return;
        }

        PlayerRef playerRef = event.getHolder() == null
                ? null
                : event.getHolder().getComponent(PlayerRef.getComponentType());
        if (playerRef == null) {
            return;
        }

        entrypointService.sendForPlayer(playerRef);
    }

    private void onPlayerDisconnect(PlayerDisconnectEvent event) {
        if (event == null || entrypointService == null) {
            return;
        }

        PlayerRef playerRef = event.getPlayerRef();
        if (playerRef == null) {
            return;
        }

        entrypointService.onPlayerDisconnect(playerRef);
    }
}
