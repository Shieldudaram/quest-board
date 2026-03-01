package com.shieldudaram.questboard.plugin;

import com.google.gson.JsonObject;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.protocol.packets.interface_.UpdateAnchorUI;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.pages.CustomUIPage;
import com.hypixel.hytale.server.core.modules.anchoraction.AnchorActionModule;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.shieldudaram.questboard.quest.QuestCatalog;
import com.shieldudaram.questboard.ui.QuestShellPage;
import com.shieldudaram.questboard.ui.QuestUiAssetContract;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

public final class QuestEntrypointService {

    public static final String DEFAULT_ANCHOR_ID = "MapServerContent";
    public static final String ACTION_QUEST_OPEN = "questOpen";

    private static final long OPEN_THROTTLE_MS = 250L;
    private static final long FEEDBACK_THROTTLE_MS = 3000L;

    private final QuestCatalog questCatalog;
    private final Supplier<Boolean> uiAvailableSupplier;
    private final HytaleLogger logger;
    private final List<String> discoveryAnchors;

    private final Map<String, Long> lastOpenAtByPlayer = new ConcurrentHashMap<>();
    private final Map<String, Long> lastFailureFeedbackAtByPlayer = new ConcurrentHashMap<>();

    private volatile String activeAnchorId = DEFAULT_ANCHOR_ID;

    public QuestEntrypointService(QuestCatalog questCatalog,
                                  Supplier<Boolean> uiAvailableSupplier,
                                  HytaleLogger logger) {
        this.questCatalog = Objects.requireNonNull(questCatalog, "questCatalog");
        this.uiAvailableSupplier = (uiAvailableSupplier == null) ? () -> true : uiAvailableSupplier;
        this.logger = (logger == null) ? HytaleLogger.forEnclosingClass() : logger;
        this.discoveryAnchors = List.of(
                DEFAULT_ANCHOR_ID,
                "MapServerActions",
                "MapServerButtons",
                "MapServerRightColumn",
                "TabRightButtons"
        );
    }

    public List<String> getDiscoveryAnchors() {
        return discoveryAnchors;
    }

    public String getActiveAnchorId() {
        return activeAnchorId;
    }

    public void setActiveAnchorId(String anchorId) {
        String normalized = normalizeAnchorId(anchorId);
        this.activeAnchorId = normalized;
    }

    public void registerAnchorAction() {
        AnchorActionModule module = AnchorActionModule.get();
        if (module == null) {
            logger.atWarning().log("[QuestBoard] AnchorActionModule unavailable; anchor button actions will be inactive.");
            return;
        }
        module.register(ACTION_QUEST_OPEN, (playerRef, ref, store, payload) -> {
            String payloadAnchor = safeJsonString(payload, "anchorId", activeAnchorId);
            OpenResult result = openQuestPage(playerRef, ref, store, "anchor", payloadAnchor);
            logAnchorAction(playerRef, payloadAnchor, ACTION_QUEST_OPEN, result.code());
        });
    }

    public void unregisterAnchorAction() {
        AnchorActionModule module = AnchorActionModule.get();
        if (module == null) {
            return;
        }
        module.unregister(ACTION_QUEST_OPEN);
    }

    public void sendForAllPlayers() {
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        for (PlayerRef playerRef : universe.getPlayers()) {
            sendForPlayer(playerRef);
        }
    }

    public void clearForAllPlayers() {
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        for (PlayerRef playerRef : universe.getPlayers()) {
            clearForPlayer(playerRef);
        }
    }

    public void sendForPlayer(PlayerRef playerRef) {
        sendForPlayer(playerRef, activeAnchorId, false);
    }

    public void sendDebugForPlayer(PlayerRef playerRef, String anchorId) {
        sendForPlayer(playerRef, anchorId, true);
    }

    public void clearForPlayer(PlayerRef playerRef) {
        clearForPlayer(playerRef, activeAnchorId);
    }

    public void clearForPlayer(PlayerRef playerRef, String anchorId) {
        if (playerRef == null || playerRef.getPacketHandler() == null) {
            return;
        }
        String normalizedAnchorId = normalizeAnchorId(anchorId);
        playerRef.getPacketHandler().writeNoCache(new UpdateAnchorUI(normalizedAnchorId, true, null, null));
    }

    public void openFromCommand(Player player) {
        if (player == null) {
            return;
        }

        Ref<EntityStore> ref = player.getReference();
        if (ref == null || !ref.isValid()) {
            player.sendMessage(Message.raw("[QuestBoard] You are not currently in a world. Rejoin and try /quest again."));
            return;
        }

        Store<EntityStore> store = ref.getStore();
        if (store == null) {
            player.sendMessage(Message.raw("[QuestBoard] Quest page could not open because your world store is unavailable."));
            return;
        }

        PlayerRef playerRef = store.getComponent(ref, PlayerRef.getComponentType());
        if (playerRef == null) {
            player.sendMessage(Message.raw("[QuestBoard] Quest page could not open because your player reference was missing."));
            return;
        }

        OpenResult result = openQuestPage(playerRef, ref, store, "command", "n/a");
        if (!result.success()) {
            logAnchorAction(playerRef, "n/a", ACTION_QUEST_OPEN, result.code());
        }
    }

    public void onPlayerDisconnect(PlayerRef playerRef) {
        String key = playerKey(playerRef);
        if (key == null) {
            return;
        }
        lastOpenAtByPlayer.remove(key);
        lastFailureFeedbackAtByPlayer.remove(key);
    }

    private void sendForPlayer(PlayerRef playerRef, String anchorId, boolean debugLabel) {
        if (playerRef == null || playerRef.getPacketHandler() == null) {
            return;
        }
        if (!isUiAvailable()) {
            return;
        }

        String normalizedAnchorId = normalizeAnchorId(anchorId);
        UICommandBuilder commands = new UICommandBuilder();
        commands.append(QuestUiAssetContract.HUD_QUEST_BUTTON);

        String label = debugLabel
                ? "Quests [" + compactAnchorLabel(normalizedAnchorId) + "]"
                : "Quests";
        commands.set("#QuestBoardButton.Text", label);

        UIEventBuilder events = new UIEventBuilder();
        EventData payload = EventData.of("action", ACTION_QUEST_OPEN)
                .append("anchorId", normalizedAnchorId)
                .append("source", debugLabel ? "debug" : "default");
        events.addEventBinding(CustomUIEventBindingType.Activating, "#QuestBoardButton", payload, false);

        playerRef.getPacketHandler().writeNoCache(new UpdateAnchorUI(
                normalizedAnchorId,
                true,
                commands.getCommands(),
                events.getEvents()
        ));

        logger.atInfo().log("[QuestBoard] anchorSend player=%s anchorId=%s debug=%s", playerRef.getUuid(), normalizedAnchorId, debugLabel);
    }

    private OpenResult openQuestPage(PlayerRef playerRef,
                                     Ref<EntityStore> ref,
                                     Store<EntityStore> store,
                                     String source,
                                     String anchorId) {
        if (playerRef == null) {
            return OpenResult.invalid("invalid-player");
        }
        if (!isUiAvailable()) {
            feedback(playerRef, "Quest UI assets are unavailable right now.");
            return OpenResult.invalid("ui-unavailable");
        }
        if (ref == null || !ref.isValid() || store == null) {
            feedback(playerRef, "Quest page could not open because your world reference is invalid.");
            return OpenResult.invalid("invalid-ref");
        }

        String playerKey = playerKey(playerRef);
        if (playerKey == null) {
            return OpenResult.invalid("invalid-player");
        }

        long now = System.currentTimeMillis();
        Long previousOpen = lastOpenAtByPlayer.put(playerKey, now);
        if (previousOpen != null && (now - previousOpen) < OPEN_THROTTLE_MS) {
            return OpenResult.invalid("throttled");
        }

        try {
            Player player = store.getComponent(ref, Player.getComponentType());
            if (player == null) {
                feedback(playerRef, "Quest page could not open because player state is unavailable.");
                return OpenResult.invalid("missing-player-component");
            }

            CustomUIPage existing = player.getPageManager().getCustomPage();
            if (existing instanceof QuestShellPage) {
                return OpenResult.success("already-open");
            }

            player.getPageManager().openCustomPage(ref, store, new QuestShellPage(playerRef, questCatalog));
            logger.atInfo().log("[QuestBoard] open source=%s player=%s anchorId=%s result=opened", source, playerRef.getUuid(), anchorId);
            return OpenResult.success("opened");
        } catch (Throwable t) {
            logger.atWarning().withCause(t).log("[QuestBoard] Failed opening quest page source=%s player=%s anchorId=%s", source, playerRef.getUuid(), anchorId);
            feedback(playerRef, "Failed to open quest UI. Try /quest again.");
            return OpenResult.invalid("open-failed");
        }
    }

    private void logAnchorAction(PlayerRef playerRef, String anchorId, String action, String result) {
        String player = (playerRef == null || playerRef.getUuid() == null) ? "<unknown>" : playerRef.getUuid().toString();
        logger.atInfo().log("[QuestBoard] anchorAction player=%s anchorId=%s action=%s result=%s", player, anchorId, action, result);
    }

    private void feedback(PlayerRef playerRef, String message) {
        if (playerRef == null || message == null || message.isBlank()) {
            return;
        }
        String playerKey = playerKey(playerRef);
        if (playerKey == null) {
            return;
        }

        long now = System.currentTimeMillis();
        Long previous = lastFailureFeedbackAtByPlayer.put(playerKey, now);
        if (previous != null && (now - previous) < FEEDBACK_THROTTLE_MS) {
            return;
        }

        playerRef.sendMessage(Message.raw("[QuestBoard] " + message));
    }

    private boolean isUiAvailable() {
        try {
            return uiAvailableSupplier.get();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String normalizeAnchorId(String anchorId) {
        if (anchorId == null) {
            return DEFAULT_ANCHOR_ID;
        }
        String trimmed = anchorId.trim();
        return trimmed.isEmpty() ? DEFAULT_ANCHOR_ID : trimmed;
    }

    private static String safeJsonString(JsonObject payload, String key, String fallback) {
        if (payload == null || key == null || key.isBlank()) {
            return fallback;
        }
        try {
            if (!payload.has(key) || payload.get(key) == null) {
                return fallback;
            }
            String value = payload.get(key).getAsString();
            if (value == null || value.isBlank()) {
                return fallback;
            }
            return value.trim();
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static String compactAnchorLabel(String anchorId) {
        if (anchorId == null || anchorId.isBlank()) {
            return "?";
        }
        String normalized = anchorId.trim();
        if (normalized.length() <= 12) {
            return normalized;
        }
        return normalized.substring(0, 12);
    }

    private static String playerKey(PlayerRef playerRef) {
        if (playerRef == null || playerRef.getUuid() == null) {
            return null;
        }
        return playerRef.getUuid().toString().toLowerCase(Locale.ROOT);
    }

    private record OpenResult(boolean success, String code) {
        static OpenResult success(String code) {
            return new OpenResult(true, code);
        }

        static OpenResult invalid(String code) {
            return new OpenResult(false, code);
        }
    }
}
