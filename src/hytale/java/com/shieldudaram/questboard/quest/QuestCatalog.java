package com.shieldudaram.questboard.quest;

import java.util.List;
import java.util.Optional;

public interface QuestCatalog {

    String VIEW_ACTIVE = "active";
    String VIEW_ALL = "all";

    List<QuestDefinition> list(String view);

    Optional<QuestDefinition> findById(String id);

    default String normalizeView(String view) {
        if (VIEW_ALL.equalsIgnoreCase(view)) {
            return VIEW_ALL;
        }
        return VIEW_ACTIVE;
    }
}
