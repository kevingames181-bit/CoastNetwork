package com.coastmc.api.model;

import com.coastmc.api.storage.YamlMaps;

import java.util.LinkedHashMap;
import java.util.Map;

/** Player-owned display/privacy preferences. */
public class PlayerPreferences {
    private boolean scoreboardVisible = true;
    private boolean tabVisible = true;
    private boolean privateMessages = true;
    private boolean globalChat = true;
    private boolean staffChatSpy = false;
    private boolean cosmeticsVisible = true;
    private boolean particlesEnabled = true;
    private boolean playerVisibility = true;

    public boolean isScoreboardVisible() { return scoreboardVisible; }
    public void setScoreboardVisible(boolean v) { this.scoreboardVisible = v; }
    public boolean isTabVisible() { return tabVisible; }
    public void setTabVisible(boolean v) { this.tabVisible = v; }
    public boolean isPrivateMessages() { return privateMessages; }
    public void setPrivateMessages(boolean v) { this.privateMessages = v; }
    public boolean isGlobalChat() { return globalChat; }
    public void setGlobalChat(boolean v) { this.globalChat = v; }
    public boolean isStaffChatSpy() { return staffChatSpy; }
    public void setStaffChatSpy(boolean v) { this.staffChatSpy = v; }
    public boolean isCosmeticsVisible() { return cosmeticsVisible; }
    public void setCosmeticsVisible(boolean v) { this.cosmeticsVisible = v; }
    public boolean isParticlesEnabled() { return particlesEnabled; }
    public void setParticlesEnabled(boolean v) { this.particlesEnabled = v; }
    public boolean isPlayerVisibility() { return playerVisibility; }
    public void setPlayerVisibility(boolean v) { this.playerVisibility = v; }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("scoreboard-visible", scoreboardVisible);
        m.put("tab-visible", tabVisible);
        m.put("private-messages", privateMessages);
        m.put("global-chat", globalChat);
        m.put("staffchat-spy", staffChatSpy);
        m.put("cosmetics-visible", cosmeticsVisible);
        m.put("particles-enabled", particlesEnabled);
        m.put("player-visibility", playerVisibility);
        return m;
    }

    public static PlayerPreferences fromMap(Map<String, Object> m) {
        PlayerPreferences p = new PlayerPreferences();
        if (m == null || m.isEmpty()) return p;
        p.scoreboardVisible = YamlMaps.getBoolean(m, "scoreboard-visible", true);
        p.tabVisible = YamlMaps.getBoolean(m, "tab-visible", true);
        p.privateMessages = YamlMaps.getBoolean(m, "private-messages", true);
        p.globalChat = YamlMaps.getBoolean(m, "global-chat", true);
        p.staffChatSpy = YamlMaps.getBoolean(m, "staffchat-spy", false);
        p.cosmeticsVisible = YamlMaps.getBoolean(m, "cosmetics-visible", true);
        p.particlesEnabled = YamlMaps.getBoolean(m, "particles-enabled", true);
        p.playerVisibility = YamlMaps.getBoolean(m, "player-visibility", true);
        return p;
    }
}
