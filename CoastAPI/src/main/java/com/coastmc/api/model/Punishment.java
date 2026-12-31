package com.coastmc.api.model;

import com.coastmc.api.storage.YamlMaps;

import java.util.*;

/** One recorded moderation action. Expired temporary punishments stay in history. */
public class Punishment {
    private String id = UUID.randomUUID().toString();
    private UUID targetUuid;
    private String targetName = "";
    private PunishmentType type = PunishmentType.WARN;
    private String reason = "";
    private String issuerName = "Console";
    private UUID issuerUuid;
    private long createdAt = System.currentTimeMillis();
    private Long expiresAt;
    private String evidence = "";
    private boolean revoked = false;
    private String revokedBy = "";
    private long revokedAt = 0;

    public Punishment() {}
    public Punishment(UUID targetUuid, String targetName, PunishmentType type, String reason) {
        this.targetUuid = targetUuid; this.targetName = targetName; this.type = type; this.reason = reason;
    }

    public String getId() { return id; }
    public void setId(String v) { this.id = v; }
    public UUID getTargetUuid() { return targetUuid; }
    public void setTargetUuid(UUID v) { this.targetUuid = v; }
    public String getTargetName() { return targetName; }
    public void setTargetName(String v) { this.targetName = v == null ? "" : v; }
    public PunishmentType getType() { return type; }
    public void setType(PunishmentType v) { this.type = v; }
    public String getReason() { return reason; }
    public void setReason(String v) { this.reason = v == null ? "" : v; }
    public String getIssuerName() { return issuerName; }
    public void setIssuerName(String v) { this.issuerName = v == null ? "Console" : v; }
    public UUID getIssuerUuid() { return issuerUuid; }
    public void setIssuerUuid(UUID v) { this.issuerUuid = v; }
    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long v) { this.createdAt = v; }
    public Long getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Long v) { this.expiresAt = v; }
    public String getEvidence() { return evidence; }
    public void setEvidence(String v) { this.evidence = v == null ? "" : v; }
    public boolean isRevoked() { return revoked; }
    public void setRevoked(boolean v) { this.revoked = v; }
    public String getRevokedBy() { return revokedBy; }
    public void setRevokedBy(String v) { this.revokedBy = v == null ? "" : v; }
    public long getRevokedAt() { return revokedAt; }
    public void setRevokedAt(long v) { this.revokedAt = v; }

    public boolean isPermanent() { return type.isEnforcing() && expiresAt == null; }
    public boolean isExpired(long now) { return expiresAt != null && expiresAt <= now; }
    public boolean isActive(long now) { return type.isEnforcing() && !revoked && !isExpired(now); }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("target-uuid", targetUuid == null ? "" : targetUuid.toString());
        m.put("target-name", targetName);
        m.put("type", type.name());
        m.put("reason", reason);
        m.put("issuer-name", issuerName);
        m.put("issuer-uuid", issuerUuid == null ? "" : issuerUuid.toString());
        m.put("created-at", createdAt);
        if (expiresAt != null) m.put("expires-at", expiresAt);
        m.put("evidence", evidence);
        m.put("revoked", revoked);
        m.put("revoked-by", revokedBy);
        m.put("revoked-at", revokedAt);
        return m;
    }

    public static Punishment fromMap(Map<String, Object> m) {
        Punishment p = new Punishment();
        p.id = YamlMaps.getString(m, "id", p.id);
        String tu = YamlMaps.getString(m, "target-uuid", "");
        p.targetUuid = tu.isBlank() ? null : UUID.fromString(tu);
        p.targetName = YamlMaps.getString(m, "target-name", "");
        try { p.type = PunishmentType.fromString(YamlMaps.getString(m, "type", "WARN")); }
        catch (Exception e) { p.type = PunishmentType.WARN; }
        p.reason = YamlMaps.getString(m, "reason", "");
        p.issuerName = YamlMaps.getString(m, "issuer-name", "Console");
        String iu = YamlMaps.getString(m, "issuer-uuid", "");
        p.issuerUuid = iu.isBlank() ? null : UUID.fromString(iu);
        p.createdAt = YamlMaps.getLong(m, "created-at", 0);
        Object exp = m.get("expires-at");
        p.expiresAt = exp == null ? null : YamlMaps.getLong(m, "expires-at", 0);
        p.evidence = YamlMaps.getString(m, "evidence", "");
        p.revoked = YamlMaps.getBoolean(m, "revoked", false);
        p.revokedBy = YamlMaps.getString(m, "revoked-by", "");
        p.revokedAt = YamlMaps.getLong(m, "revoked-at", 0);
        return p;
    }
}
