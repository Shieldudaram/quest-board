package com.shieldudaram.questboard.quest;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Collectors;

public final class StaticQuestCatalog implements QuestCatalog {

    private static final List<QuestDefinition> QUESTS = List.of(
            new QuestDefinition(
                    "arrival",
                    "A New Arrival",
                    "Speak to the town steward and learn what threats are gathering near the frontier.",
                    "Available"
            ),
            new QuestDefinition(
                    "supply-run",
                    "Supply Run",
                    "Collect 10 fiber bundles and 6 carved planks for the outpost quartermaster.",
                    "In Progress"
            ),
            new QuestDefinition(
                    "wolves-at-gate",
                    "Wolves At The Gate",
                    "Thin the wolf pack circling the east gate before nightfall.",
                    "Available"
            ),
            new QuestDefinition(
                    "old-ruins",
                    "Secrets Of The Old Ruins",
                    "Recover the weathered relic from beneath the collapsed shrine.",
                    "Completed"
            ),
            new QuestDefinition(
                    "banner-oath",
                    "Banner Oath",
                    "Meet your faction envoy and choose a realm banner to represent.",
                    "Available"
            )
    );

    private final Map<String, QuestDefinition> byId;

    public StaticQuestCatalog() {
        this.byId = QUESTS.stream()
                .collect(Collectors.toUnmodifiableMap(QuestDefinition::id, quest -> quest));
    }

    @Override
    public List<QuestDefinition> list(String view) {
        String normalized = normalizeView(view);
        Predicate<QuestDefinition> filter = VIEW_ALL.equals(normalized)
                ? quest -> true
                : quest -> !"completed".equalsIgnoreCase(quest.statusTag());
        return QUESTS.stream().filter(filter).toList();
    }

    @Override
    public Optional<QuestDefinition> findById(String id) {
        if (id == null) {
            return Optional.empty();
        }
        String normalizedId = id.trim().toLowerCase(Locale.ROOT);
        if (normalizedId.isEmpty()) {
            return Optional.empty();
        }
        QuestDefinition direct = byId.get(normalizedId);
        if (direct != null) {
            return Optional.of(direct);
        }
        return byId.values().stream()
                .filter(quest -> quest.id().equalsIgnoreCase(normalizedId))
                .findFirst();
    }
}
