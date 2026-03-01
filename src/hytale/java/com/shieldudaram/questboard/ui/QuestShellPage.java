package com.shieldudaram.questboard.ui;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.shieldudaram.questboard.quest.QuestCatalog;
import com.shieldudaram.questboard.quest.QuestDefinition;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public final class QuestShellPage extends InteractiveCustomUIPage<QuestShellEventData> {

    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private static final int MAX_VISIBLE_ROWS = 12;
    private static final long FAILURE_FEEDBACK_COOLDOWN_MS = 3000L;

    private static final String ACTION_SELECT = "select";
    private static final String ACTION_CLOSE = "close";
    private static final String ACTION_TOGGLE_VIEW = "toggleView";

    private final QuestCatalog catalog;
    private String selectedQuestId = "";
    private String view = QuestCatalog.VIEW_ACTIVE;
    private long lastFailureFeedbackAt = 0L;

    public QuestShellPage(@Nonnull PlayerRef playerRef, QuestCatalog catalog) {
        super(playerRef, CustomPageLifetime.CanDismiss, QuestShellEventData.CODEC);
        this.catalog = catalog;
    }

    @Override
    public void build(@Nonnull Ref<EntityStore> ref,
                      @Nonnull UICommandBuilder ui,
                      @Nonnull UIEventBuilder events,
                      @Nonnull Store<EntityStore> store) {
        ui.append(QuestUiAssetContract.PAGE_QUEST_SHELL);

        view = normalizeView(view);
        List<QuestDefinition> quests = catalog.list(view);
        QuestDefinition selected = resolveSelectedQuest(quests);

        String viewLabel = QuestCatalog.VIEW_ALL.equals(view) ? "All" : "Active";
        ui.set("#QuestViewLabel.Text", "View: " + viewLabel);
        ui.set("#QuestViewToggleButton.Text", QuestCatalog.VIEW_ALL.equals(view) ? "Show Active" : "Show All");

        for (int index = 0; index < MAX_VISIBLE_ROWS; index++) {
            String rowId = "#QuestRow" + index;
            if (index >= quests.size()) {
                ui.set(rowId + ".Visible", false);
                continue;
            }

            QuestDefinition quest = quests.get(index);
            boolean isSelected = selected != null && quest.id().equalsIgnoreCase(selected.id());
            String selectedPrefix = isSelected ? "> " : "";
            String rowText = selectedPrefix + quest.title() + " [" + quest.statusTag() + "]";

            ui.set(rowId + ".Visible", true);
            ui.set(rowId + ".Text", rowText);

            events.addEventBinding(
                    CustomUIEventBindingType.Activating,
                    rowId,
                    EventData.of("action", ACTION_SELECT)
                            .append("questId", quest.id())
                            .append("view", view)
            );
        }

        if (selected == null) {
            ui.set("#QuestDetailTitle.Text", "No Quest Selected");
            ui.set("#QuestDetailStatus.Text", "Status: N/A");
            ui.set("#QuestDetailSummary.Text", "Select a quest from the left panel.");
        } else {
            ui.set("#QuestDetailTitle.Text", selected.title());
            ui.set("#QuestDetailStatus.Text", "Status: " + selected.statusTag());
            ui.set("#QuestDetailSummary.Text", selected.summary());
        }

        events.addEventBinding(
                CustomUIEventBindingType.Activating,
                "#QuestViewToggleButton",
                EventData.of("action", ACTION_TOGGLE_VIEW)
                        .append("view", view)
        );
        events.addEventBinding(
                CustomUIEventBindingType.Activating,
                "#QuestCloseButton",
                EventData.of("action", ACTION_CLOSE)
                        .append("view", view)
        );
    }

    @Override
    public void handleDataEvent(Ref<EntityStore> ref, Store<EntityStore> store, QuestShellEventData data) {
        if (ref == null || store == null || data == null) {
            safeFeedback("Quest UI event was invalid. Try reopening with /quest.");
            LOGGER.atWarning().log("[QuestBoard] Invalid page event payload. ref=%s store=%s data=%s", ref, store, data);
            return;
        }

        String requestedView = normalizeView(data.getView());
        if (!requestedView.isBlank()) {
            view = requestedView;
        }

        String action = normalizeAction(data.getAction());
        if (action.isEmpty()) {
            safeFeedback("Quest UI event was missing action data.");
            LOGGER.atWarning().log("[QuestBoard] Missing action in QuestShellEventData for player=%s", playerRef.getUuid());
            return;
        }

        switch (action) {
            case ACTION_SELECT -> handleSelect(data.getQuestId());
            case ACTION_TOGGLE_VIEW -> handleToggleView();
            case ACTION_CLOSE -> close();
            default -> {
                safeFeedback("Unknown quest UI action: " + action);
                LOGGER.atWarning().log("[QuestBoard] Unknown quest UI action=%s player=%s", action, playerRef.getUuid());
                return;
            }
        }

        if (!ACTION_CLOSE.equals(action)) {
            rebuild();
        }
    }

    private void handleSelect(String questId) {
        String candidateId = normalizeId(questId);
        if (candidateId.isEmpty()) {
            safeFeedback("Quest selection failed: missing quest id.");
            return;
        }

        Optional<QuestDefinition> selected = catalog.findById(candidateId);
        if (selected.isEmpty()) {
            safeFeedback("Quest selection failed: unknown quest id " + candidateId + ".");
            return;
        }

        selectedQuestId = selected.get().id();
    }

    private void handleToggleView() {
        view = QuestCatalog.VIEW_ALL.equals(normalizeView(view))
                ? QuestCatalog.VIEW_ACTIVE
                : QuestCatalog.VIEW_ALL;

        List<QuestDefinition> quests = catalog.list(view);
        QuestDefinition selected = resolveSelectedQuest(quests);
        selectedQuestId = selected == null ? "" : selected.id();
    }

    private QuestDefinition resolveSelectedQuest(List<QuestDefinition> quests) {
        if (quests == null || quests.isEmpty()) {
            selectedQuestId = "";
            return null;
        }

        if (selectedQuestId != null && !selectedQuestId.isBlank()) {
            for (QuestDefinition quest : quests) {
                if (quest.id().equalsIgnoreCase(selectedQuestId)) {
                    selectedQuestId = quest.id();
                    return quest;
                }
            }
        }

        QuestDefinition fallback = quests.get(0);
        selectedQuestId = fallback.id();
        return fallback;
    }

    private void safeFeedback(String text) {
        long now = System.currentTimeMillis();
        if ((now - lastFailureFeedbackAt) < FAILURE_FEEDBACK_COOLDOWN_MS) {
            return;
        }
        lastFailureFeedbackAt = now;
        playerRef.sendMessage(Message.raw("[QuestBoard] " + text));
    }

    private String normalizeView(String rawView) {
        return catalog.normalizeView(rawView);
    }

    private static String normalizeAction(String action) {
        if (action == null) {
            return "";
        }
        return action.trim().toLowerCase(Locale.ROOT);
    }

    private static String normalizeId(String id) {
        if (id == null) {
            return "";
        }
        return id.trim().toLowerCase(Locale.ROOT);
    }
}
