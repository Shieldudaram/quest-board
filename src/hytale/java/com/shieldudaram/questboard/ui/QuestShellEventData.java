package com.shieldudaram.questboard.ui;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;

public final class QuestShellEventData {

    public static final BuilderCodec<QuestShellEventData> CODEC = BuilderCodec.builder(QuestShellEventData.class, QuestShellEventData::new)
            .append(new KeyedCodec<>("action", Codec.STRING), QuestShellEventData::setAction, QuestShellEventData::getAction)
            .add()
            .append(new KeyedCodec<>("questId", Codec.STRING), QuestShellEventData::setQuestId, QuestShellEventData::getQuestId)
            .add()
            .append(new KeyedCodec<>("view", Codec.STRING), QuestShellEventData::setView, QuestShellEventData::getView)
            .add()
            .build();

    private String action = "";
    private String questId = "";
    private String view = "";

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = normalize(action);
    }

    public String getQuestId() {
        return questId;
    }

    public void setQuestId(String questId) {
        this.questId = normalize(questId);
    }

    public String getView() {
        return view;
    }

    public void setView(String view) {
        this.view = normalize(view);
    }

    private static String normalize(String value) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? "" : trimmed;
    }
}
