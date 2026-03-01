package com.shieldudaram.questboard.plugin;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.GameMode;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.CommandBase;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;

public final class QuestCommand extends CommandBase {

    private static final Message MSG_PLAYERS_ONLY = Message.raw("[QuestBoard] This command is only available to players.");
    private static final Message MSG_USAGE = Message.raw("[QuestBoard] Usage: /quest [open] | /quest anchor <status|list|use <id>|send [id]|clear [id]>");

    private final QuestEntrypointService entrypointService;

    public QuestCommand(QuestEntrypointService entrypointService) {
        super("quest", "Open the quest board UI.");
        this.entrypointService = entrypointService;
        this.addAliases("quests", "questboard");
        this.setAllowsExtraArguments(true);
        this.setPermissionGroup(GameMode.Adventure);
    }

    @Override
    protected void executeSync(@Nonnull CommandContext ctx) {
        Player player = ctx.senderAs(Player.class);
        if (player == null) {
            ctx.sendMessage(MSG_PLAYERS_ONLY);
            return;
        }

        String[] args = splitArgs(ctx.getInputString());
        if (args.length <= 1) {
            entrypointService.openFromCommand(player);
            return;
        }

        String sub = args[1].trim().toLowerCase();
        if ("open".equals(sub)) {
            entrypointService.openFromCommand(player);
            return;
        }

        if (!"anchor".equals(sub)) {
            ctx.sendMessage(MSG_USAGE);
            return;
        }

        handleAnchorSubcommand(ctx, player, args);
    }

    private void handleAnchorSubcommand(CommandContext ctx, Player player, String[] args) {
        if (args.length <= 2 || "status".equalsIgnoreCase(args[2])) {
            ctx.sendMessage(Message.raw("[QuestBoard] Active anchor: " + entrypointService.getActiveAnchorId()));
            return;
        }

        String action = args[2].trim().toLowerCase();

        if ("list".equals(action)) {
            List<String> anchors = new ArrayList<>(entrypointService.getDiscoveryAnchors());
            ctx.sendMessage(Message.raw("[QuestBoard] Candidate anchors: " + String.join(", ", anchors)));
            return;
        }

        if ("use".equals(action)) {
            if (args.length <= 3) {
                ctx.sendMessage(Message.raw("[QuestBoard] Missing anchor id. Example: /quest anchor use MapServerContent"));
                return;
            }
            String anchorId = args[3].trim();
            if (anchorId.isBlank()) {
                ctx.sendMessage(Message.raw("[QuestBoard] Anchor id cannot be blank."));
                return;
            }

            entrypointService.setActiveAnchorId(anchorId);
            entrypointService.sendForAllPlayers();
            ctx.sendMessage(Message.raw("[QuestBoard] Active anchor set to " + entrypointService.getActiveAnchorId() + " and resent to online players."));
            return;
        }

        if ("send".equals(action)) {
            String anchorId = (args.length >= 4) ? args[3] : entrypointService.getActiveAnchorId();
            PlayerRef playerRef = resolvePlayerRef(player);
            if (playerRef == null) {
                ctx.sendMessage(Message.raw("[QuestBoard] Could not resolve your player reference in the world."));
                return;
            }
            entrypointService.sendDebugForPlayer(playerRef, anchorId);
            ctx.sendMessage(Message.raw("[QuestBoard] Sent debug quest button to anchor " + anchorId + "."));
            return;
        }

        if ("clear".equals(action)) {
            String anchorId = (args.length >= 4) ? args[3] : entrypointService.getActiveAnchorId();
            PlayerRef playerRef = resolvePlayerRef(player);
            if (playerRef == null) {
                ctx.sendMessage(Message.raw("[QuestBoard] Could not resolve your player reference in the world."));
                return;
            }
            entrypointService.clearForPlayer(playerRef, anchorId);
            ctx.sendMessage(Message.raw("[QuestBoard] Cleared quest button from anchor " + anchorId + "."));
            return;
        }

        ctx.sendMessage(MSG_USAGE);
    }

    private static String[] splitArgs(String raw) {
        if (raw == null) {
            return new String[]{"quest"};
        }
        String normalized = raw.trim();
        if (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        normalized = normalized.trim();
        if (normalized.isEmpty()) {
            return new String[]{"quest"};
        }
        return normalized.split("\\s+");
    }

    private static PlayerRef resolvePlayerRef(Player player) {
        if (player == null) {
            return null;
        }

        Ref<EntityStore> ref = player.getReference();
        if (ref == null || !ref.isValid()) {
            return null;
        }

        Store<EntityStore> store = ref.getStore();
        if (store == null) {
            return null;
        }

        return store.getComponent(ref, PlayerRef.getComponentType());
    }
}
