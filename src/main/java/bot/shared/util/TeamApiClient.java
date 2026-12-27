package bot.shared.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * HTTP client for Bot Team {@code /api/v1/*} endpoints, enabling backend-to-UI "Trust &amp; Verify"
 * contract assertions and sandbox-guarded deterministic {@code BT-14} check-in verification.
 */
@SuppressWarnings({"ClassWithoutLogger", "MissingJavadoc", "UtilityClass", "WeakerAccess"})
public record TeamApiClient() {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public record HealthSnapshot(
            String status,
            String instanceName,
            String seedProfile,
            int port,
            int workspaces,
            int agents,
            int runningAgents,
            boolean cliInstalled,
            String llmCmd,
            String llmModel,
            boolean jiraEnabled,
            boolean jiraConfigured,
            boolean paused,
            String pauseReason,
            boolean errorBackoffEnabled,
            int fleetConsecutiveErrors,
            int pendingRetries) {

        public boolean isSandbox() {

            return "dev".equalsIgnoreCase(seedProfile) || "DEV".equalsIgnoreCase(instanceName);
        }
    }

    public record AgentSummary(
            String id,
            String role,
            String displayName,
            String cwd,
            boolean running,
            int sleepinessScore,
            String sleepinessLevel) {
    }

    public record WorkspaceSummary(String id, String label, String jiraProject, List<AgentSummary> agents) {

        public boolean isNoJira() {

            return null == jiraProject || jiraProject.isBlank() || "NONE".equalsIgnoreCase(jiraProject.trim());
        }

        public boolean isCrossProjectJira() {

            return null != jiraProject && "ALL".equalsIgnoreCase(jiraProject.trim());
        }
    }

    public record RoomSnapshot(String room, int messageCount, int agentCount) {
    }

    public record AgentCheckinSnapshot(
            String agentId,
            String workspaceId,
            String role,
            String displayName,
            boolean enabled,
            int unreadCount,
            String lastReadAt,
            String lastCheckedAt,
            String nextCheckAt,
            int quietStreak,
            String lastOutcome,
            boolean running) {
    }

    public record CheckinOverview(
            boolean enabled,
            int minMinutes,
            int maxMinutes,
            int maxQuietMinutes,
            String effort,
            int maxConcurrent,
            int activeAmbientRuns,
            String mode,
            List<AgentCheckinSnapshot> agents) {

        public boolean supportsModes() {

            return null != mode && !mode.isBlank();
        }

        public AgentCheckinSnapshot findAgent(final String agentId) {

            for (final AgentCheckinSnapshot a : agents) {
                if (a.agentId().equalsIgnoreCase(agentId)) {
                    return a;
                }
            }
            return null;
        }
    }

    public record TriggerSnapshot(
            String agentId,
            boolean dryRun,
            int unreadCount,
            String outcome,
            String runId,
            String lastReadAt,
            String nextCheckAt,
            String promptPreview) {
    }

    public record ApiResult(int statusCode, String body, JsonNode json) {

        public boolean is2xx() {

            return statusCode >= 200 && statusCode < 300;
        }
    }

    public record BinaryApiResult(int statusCode, byte[] body, Map<String, List<String>> headers) {

        public String headerFirst(final String name) {

            if (null == headers || null == name) {
                return "";
            }
            for (final Map.Entry<String, List<String>> e : headers.entrySet()) {
                if (name.equalsIgnoreCase(e.getKey()) && null != e.getValue() && !e.getValue().isEmpty()) {
                    return e.getValue().get(0);
                }
            }
            return "";
        }
    }

    public record StorageOverviewSnapshot(
            String dataDir,
            String formattedTotal,
            String formattedAppData,
            String formattedRuntime,
            long totalFiles,
            String formattedDiskUsable,
            int bucketCount,
            int tableCount,
            int largestCount,
            long totalRows,
            List<String> bucketIds) {
    }

    public record BackupRecordSnapshot(
            String id,
            String fileName,
            String provider,
            long sizeBytes,
            int fileCount,
            boolean includeRuns) {
    }

    public record BackupStatusSnapshot(
            String provider,
            String resolvedLocalDir,
            boolean includeRuns,
            int keepCount,
            boolean scheduleEnabled,
            String scheduleCron,
            boolean onLightsOut,
            String driveFolderName,
            boolean sandboxProfile,
            boolean googleCredentialsPresent,
            boolean googleConnected,
            boolean activeProviderConfigured,
            String activeProviderStatusMessage,
            String lastOpKind,
            String lastOpPhase,
            boolean lastOpInProgress,
            boolean lastOpSuccess,
            String lastOpBackupId,
            String lastOpMessage,
            String lastOpSafetyBackupPath,
            List<BackupRecordSnapshot> backups) {
    }

    public record ConfigStatusSnapshot(
            String configDir,
            String teamYamlPath,
            boolean teamYamlExists,
            boolean writeBackActive,
            String promptsDir,
            String themesDir,
            String reposBaseDir,
            int workspaceCount,
            int permanentAgentCount) {
    }

    public record SnapshotsListSnapshot(String snapshotDir, int count) {
    }

    public record ArchivedSessionItem(
            String sessionId,
            String agentId,
            String title,
            String status,
            int messageCount) {
    }

    public record ArchiveListSnapshot(String archiveDir, int count, List<ArchivedSessionItem> sessions) {
    }

    public record LightsOutAgentCandidate(
            String agentId,
            String displayName,
            long activeMessageCount,
            boolean running,
            boolean defaultSelected) {
    }

    public record LightsOutPreviewSnapshot(
            List<LightsOutAgentCandidate> agents,
            int dirtyRepoCount,
            int activeSessionCount,
            int runningCount,
            String defaultCommitMessage) {
    }

    public record QueuedItemSnapshot(String id, int position, String kind, String prompt) {
    }

    public record QueueSnapshot(
            String agentId,
            boolean running,
            boolean paused,
            int count,
            List<QueuedItemSnapshot> items) {
    }

    public record RoomSummarySnapshot(
            String id,
            String title,
            String purpose,
            String kind,
            boolean general,
            List<String> members,
            String status,
            int maxAutoHops,
            int consecutiveAgentHops,
            boolean dispatchPaused,
            long messageCount) {
    }

    public record PersonasOverviewSnapshot(
            int activeEphemeralCount,
            int maxEphemeral,
            int pendingProposalCount,
            int agentCount,
            int proposalCount) {
    }

    public record AvatarMetaSnapshot(
            boolean hasAvatar,
            String avatarFile,
            int focusX,
            int focusY,
            double zoom,
            String etag,
            String thumbUrl,
            String fullUrl) {
    }

    public record OperatorProfileSnapshot(
            String name,
            String title,
            String instanceName,
            AvatarMetaSnapshot avatar,
            int workspaceCount,
            int enabledAgentCount,
            int permanentAgentCount,
            int ephemeralAgentCount) {
    }

    public record AgentProfileSnapshot(
            String id,
            String workspaceId,
            String role,
            String roleCssClass,
            String displayName,
            String lifecycle,
            boolean enabled,
            String bio,
            String effectiveBio,
            int memoryLineCount,
            long memorySizeBytes,
            boolean hasMemorySizeBytes,
            String memoryHealth,
            AvatarMetaSnapshot avatar) {
    }

    public record AgentSleepinessSnapshot(
            String agentId,
            String sessionId,
            int score,
            String level,
            int contextScore,
            int compactionScore,
            int loadScore,
            int unconsolidatedScore,
            int frictionScore,
            boolean autoSleepEnabled,
            int autoSleepThreshold,
            int autoSleepTicketSwitchSoftCapTokens,
            int autoSleepGraceSeconds,
            boolean hasPendingAutoSleep,
            boolean firstTurnAutoSleep,
            boolean hasFirstTurnAutoSleep) {
    }

    public record SleepinessOverview(
            boolean enabled,
            int threshold,
            int contextSoftCapTokens,
            int ticketSwitchSoftCapTokens,
            int graceSeconds,
            int maxAutoContinuations,
            int pendingAutoSleepCount,
            List<AgentSleepinessSnapshot> agents) {

        public boolean supportsSoftCap() {

            return contextSoftCapTokens >= 0;
        }

        public boolean supportsTicketSwitchCap() {

            return ticketSwitchSoftCapTokens >= 0;
        }

        public boolean supportsGraceSeconds() {

            return graceSeconds >= 0;
        }

        public boolean supportsMaxAutoContinuations() {

            return maxAutoContinuations >= 0;
        }

        public AgentSleepinessSnapshot findAgent(final String agentId) {

            for (final AgentSleepinessSnapshot a : agents) {
                if (a.agentId().equalsIgnoreCase(agentId)) {
                    return a;
                }
            }
            return null;
        }
    }

    public record PauseStateSnapshot(
            boolean paused,
            String reason,
            String pausedAt,
            int runningAgents) {
    }

    public record BackoffConfigSnapshot(
            boolean enabled,
            int baseSeconds,
            double multiplier,
            int maxSeconds,
            int maxAutoRetries) {
    }

    public record BackoffStatusSnapshot(
            BackoffConfigSnapshot config,
            int fleetConsecutiveErrors,
            String fleetCooldownUntil,
            int pendingRetryCount) {
    }

    public record GitConfigSnapshot(int driftWarningThreshold) {
    }

    public record AgentRepoSnapshot(
            boolean exists,
            boolean gitRepo,
            String resolvedPath,
            String branch,
            int changedFiles,
            int modifiedFiles,
            int untrackedFiles,
            int driftWarningThreshold,
            boolean driftWarning) {
    }

    public record QuotaConfigSnapshot(
            boolean enabled,
            boolean sampleOnRunEnd,
            int pollMinutes,
            int cooldownSeconds,
            String llmCmd,
            boolean cliSupported,
            boolean sandboxProfile,
            boolean fixtureActive) {
    }

    public record BucketPacingSnapshot(
            Integer actualPct,
            Double expectedPct,
            Double paceDeltaPct,
            String status,
            boolean willExhaustBeforeReset) {
    }

    public record QuotaOverviewSnapshot(
            QuotaConfigSnapshot config,
            boolean hasLatest,
            Integer latestWeeklyPct,
            Integer latest5hPct,
            String worstStatus,
            String lastAttemptError,
            BucketPacingSnapshot weeklyPacing,
            BucketPacingSnapshot fiveHPacing) {
    }

    public static HealthSnapshot fetchHealth() {

        return parseHealthSnapshot(getJson("/api/v1/health"));
    }

    public static HealthSnapshot fetchStatus() {

        return parseHealthSnapshot(getJson("/api/v1/status"));
    }

    private static HealthSnapshot parseHealthSnapshot(final JsonNode root) {

        final JsonNode eb = root.path("errorBackoff");
        return new HealthSnapshot(
                root.path("status").asText(""),
                root.path("instanceName").asText(""),
                root.path("seedProfile").asText(""),
                root.path("port").asInt(-1),
                root.path("workspaces").asInt(-1),
                root.path("agents").asInt(-1),
                root.path("runningAgents").asInt(-1),
                root.path("cliInstalled").asBoolean(false),
                root.path("llmCmd").asText(""),
                root.path("llmModel").asText(""),
                root.path("jiraEnabled").asBoolean(true),
                root.path("jiraConfigured").asBoolean(false),
                root.path("paused").asBoolean(false),
                root.path("pauseReason").asText(""),
                eb.path("enabled").asBoolean(false),
                eb.path("fleetConsecutiveErrors").asInt(0),
                eb.path("pendingRetries").asInt(0)
        );
    }

    public static List<WorkspaceSummary> fetchWorkspaces() {

        final JsonNode arr = getJson("/api/v1/workspaces");
        final List<WorkspaceSummary> out = new ArrayList<>();
        if (arr.isArray()) {
            for (final JsonNode ws : arr) {
                final List<AgentSummary> agents = new ArrayList<>();
                final JsonNode agArr = ws.path("agents");
                if (agArr.isArray()) {
                    for (final JsonNode ag : agArr) {
                        agents.add(new AgentSummary(
                                ag.path("id").asText(""),
                                ag.path("role").asText(""),
                                ag.path("displayName").asText(""),
                                ag.path("cwd").asText(""),
                                ag.path("running").asBoolean(false),
                                ag.path("sleepinessScore").asInt(-1),
                                ag.path("sleepinessLevel").asText("")
                        ));
                    }
                }
                out.add(new WorkspaceSummary(
                        ws.path("id").asText(""),
                        ws.path("label").asText(""),
                        ws.path("jiraProject").asText(""),
                        List.copyOf(agents)
                ));
            }
        }
        return List.copyOf(out);
    }

    public static RoomSnapshot fetchRoomSnapshot(final String room) {

        final String target = (null == room || room.isBlank()) ? "general" : room.trim();
        final JsonNode root = getJson("/api/v1/room/messages?room=" + target + "&limit=1000");
        return new RoomSnapshot(
                root.path("room").asText(target),
                root.path("messages").isArray() ? root.path("messages").size() : 0,
                root.path("agents").isArray() ? root.path("agents").size() : 0
        );
    }

    public static CheckinOverview fetchRoomCheckins() {

        return parseCheckinOverview(getJson("/api/v1/room/checkins"));
    }

    public static ApiResult updateRoomCheckinsConfigRaw(final Map<String, Object> payload) {

        requireSandbox("POST /api/v1/room/checkins/config");
        return postJsonRaw("/api/v1/room/checkins/config", payload);
    }

    public static CheckinOverview updateRoomCheckinsConfig(
            final boolean enabled,
            final int minMinutes,
            final int maxMinutes,
            final int maxQuietMinutes,
            final String effort,
            final int maxConcurrent) {

        return updateRoomCheckinsConfig(enabled, minMinutes, maxMinutes, maxQuietMinutes, effort, maxConcurrent, null);
    }

    public static CheckinOverview updateRoomCheckinsConfig(
            final boolean enabled,
            final int minMinutes,
            final int maxMinutes,
            final int maxQuietMinutes,
            final String effort,
            final int maxConcurrent,
            final String mode) {

        final Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("enabled", enabled);
        payload.put("minMinutes", minMinutes);
        payload.put("maxMinutes", maxMinutes);
        payload.put("maxQuietMinutes", maxQuietMinutes);
        payload.put("effort", effort);
        payload.put("maxConcurrent", maxConcurrent);
        if (null != mode && !mode.isBlank()) {
            payload.put("mode", mode);
        }
        final ApiResult res = updateRoomCheckinsConfigRaw(payload);
        if (!res.is2xx()) {
            throw new IllegalStateException("POST /api/v1/room/checkins/config failed with HTTP "
                    + res.statusCode() + ": " + res.body());
        }
        return parseCheckinOverview(res.json());
    }

    public static AgentCheckinSnapshot toggleAgentCheckin(
            final String workspace, final String role, final boolean enabled) {

        requireSandbox("POST /api/v1/room/checkins/{workspace}/{role}/toggle");
        final String path = "/api/v1/room/checkins/" + encodeSegment(workspace) + "/" + encodeSegment(role) + "/toggle";
        final ApiResult res = postJsonRaw(path, Map.of("enabled", enabled));
        if (!res.is2xx()) {
            throw new IllegalStateException("POST " + path + " failed with HTTP " + res.statusCode() + ": " + res.body());
        }
        return parseAgentCheckin(res.json());
    }

    public static ApiResult triggerAgentCheckinRaw(
            final String workspace, final String role, final boolean dryRun) {

        requireSandbox("POST /api/v1/room/checkins/{workspace}/{role}/trigger");
        final String path = "/api/v1/room/checkins/" + encodeSegment(workspace) + "/" + encodeSegment(role)
                + "/trigger?dryRun=" + dryRun;
        return postJsonRaw(path, null);
    }

    public static TriggerSnapshot parseTriggerSnapshot(final JsonNode root) {

        return new TriggerSnapshot(
                root.path("agentId").asText(""),
                root.path("dryRun").asBoolean(false),
                root.path("unreadCount").asInt(-1),
                root.path("outcome").asText(""),
                root.path("runId").asText(""),
                root.path("lastReadAt").asText(""),
                root.path("nextCheckAt").asText(""),
                root.path("promptPreview").asText("")
        );
    }

    public static ApiResult postRoomMessageNoDispatch(final String room, final String text) {

        requireSandbox("POST /api/v1/room/messages");
        final Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("room", (null == room || room.isBlank()) ? "general" : room.trim());
        payload.put("text", text);
        payload.put("senderAgentId", "");
        payload.put("sender", "QA Probe");
        payload.put("notify", List.of());
        payload.put("dispatch", false);
        return postJsonRaw("/api/v1/room/messages", payload);
    }

    public static ApiResult postRoomMessageAsAgentRaw(final String room, final String senderAgentId, final String text) {

        requireSandbox("POST /api/v1/room/messages (agent)");
        final Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("room", (null == room || room.isBlank()) ? "general" : room.trim());
        payload.put("text", text);
        payload.put("senderAgentId", null == senderAgentId ? "" : senderAgentId);
        payload.put("sender", "");
        payload.put("notify", List.of());
        payload.put("dispatch", false);
        return postJsonRaw("/api/v1/room/messages", payload);
    }

    public static StorageOverviewSnapshot fetchStorageOverview() {

        final JsonNode root = getJson("/api/v1/storage");
        long totalRows = 0L;
        final JsonNode tables = root.path("tableCounts");
        if (tables.isArray()) {
            for (final JsonNode t : tables) {
                totalRows += t.path("rows").asLong(0L);
            }
        }
        final List<String> bucketIds = new ArrayList<>();
        final JsonNode buckets = root.path("buckets");
        if (buckets.isArray()) {
            for (final JsonNode b : buckets) {
                bucketIds.add(b.path("id").asText(""));
            }
        }
        return new StorageOverviewSnapshot(
                root.path("dataDir").asText(""),
                root.path("formattedTotal").asText(""),
                root.path("formattedAppData").asText(""),
                root.path("formattedRuntime").asText(""),
                root.path("totalFiles").asLong(0L),
                root.path("formattedDiskUsable").asText(""),
                bucketIds.size(),
                tables.isArray() ? tables.size() : 0,
                root.path("largestFiles").isArray() ? root.path("largestFiles").size() : 0,
                totalRows,
                List.copyOf(bucketIds)
        );
    }

    public static SnapshotsListSnapshot fetchSnapshots() {

        final JsonNode root = getJson("/api/v1/snapshots");
        return new SnapshotsListSnapshot(
                root.path("snapshotDir").asText(""),
                root.path("count").asInt(0)
        );
    }

    public static ConfigStatusSnapshot fetchConfigStatus() {

        final JsonNode root = getJson("/api/v1/config/status");
        return new ConfigStatusSnapshot(
                root.path("configDir").asText(""),
                root.path("teamYamlPath").asText(""),
                root.path("teamYamlExists").asBoolean(false),
                root.path("writeBackActive").asBoolean(false),
                root.path("promptsDir").asText(""),
                root.path("themesDir").asText(""),
                root.path("reposBaseDir").asText(""),
                root.path("workspaceCount").asInt(0),
                root.path("permanentAgentCount").asInt(0)
        );
    }

    public static ApiResult fetchConfigYamlRaw() {

        return getRaw("/api/v1/config/yaml");
    }

    public static ApiResult exportConfigRaw(final String targetDir, final boolean copyPrompts) {

        requireSandbox("exportConfig");
        final Map<String, Object> payload = new LinkedHashMap<>();
        if (null != targetDir) {
            payload.put("targetDir", targetDir);
        }
        payload.put("copyPrompts", copyPrompts);
        return postJsonRaw("/api/v1/config/export", payload);
    }

    public static ApiResult fetchSnapshotMarkdownRaw(final String name) {

        return getRaw("/api/v1/snapshots/" + encodeSegment(name) + "/markdown");
    }

    public static ApiResult fetchPrintSnapshotRaw(final String name) {

        return getRaw("/api/print/snapshot/" + encodeSegment(name));
    }

    public static ArchiveListSnapshot fetchArchivedSessions(final String agentId, final String status, final String q) {

        final StringBuilder qs = new StringBuilder("/api/v1/archives/sessions?");
        qs.append("agentId=").append(encodeQuery(agentId));
        qs.append("&status=").append(encodeQuery(null == status || status.isBlank() ? "ALL" : status));
        qs.append("&q=").append(encodeQuery(q));
        final JsonNode root = getJson(qs.toString());
        final List<ArchivedSessionItem> items = new ArrayList<>();
        final JsonNode arr = root.path("sessions");
        if (arr.isArray()) {
            for (final JsonNode n : arr) {
                items.add(new ArchivedSessionItem(
                        n.path("sessionId").asText(""),
                        n.path("agentId").asText(""),
                        n.path("title").asText(""),
                        n.path("status").asText(""),
                        n.path("messageCount").asInt(0)
                ));
            }
        }
        return new ArchiveListSnapshot(
                root.path("archiveDir").asText(""),
                root.path("count").asInt(items.size()),
                List.copyOf(items)
        );
    }

    public static ApiResult fetchArchivedSessionMarkdownRaw(final String sessionId) {

        return getRaw("/api/v1/archives/sessions/" + encodeSegment(sessionId) + "/markdown");
    }

    public static LightsOutPreviewSnapshot fetchLightsOutPreview() {

        final JsonNode preview = getJson("/api/v1/fleet/lights-out").path("preview");
        final List<LightsOutAgentCandidate> agents = new ArrayList<>();
        final JsonNode arr = preview.path("agents");
        if (arr.isArray()) {
            for (final JsonNode a : arr) {
                agents.add(new LightsOutAgentCandidate(
                        a.path("agentId").asText(""),
                        a.path("displayName").asText(""),
                        a.path("activeMessageCount").asLong(0L),
                        a.path("running").asBoolean(false),
                        a.path("defaultSelected").asBoolean(false)
                ));
            }
        }
        return new LightsOutPreviewSnapshot(
                List.copyOf(agents),
                preview.path("dirtyRepoCount").asInt(0),
                preview.path("activeSessionCount").asInt(0),
                preview.path("runningCount").asInt(0),
                preview.path("defaultCommitMessage").asText("")
        );
    }

    public static QueueSnapshot fetchAgentQueue(final String workspace, final String role) {

        final String path = "/api/v1/agents/" + encodeSegment(workspace) + "/" + encodeSegment(role) + "/queue";
        return parseQueueSnapshot(getJson(path));
    }

    public static ApiResult enqueueAgentMessageRaw(
            final String workspace, final String role, final String prompt, final String kind) {

        requireSandbox("POST /api/v1/agents/{ws}/{role}/queue");
        final String path = "/api/v1/agents/" + encodeSegment(workspace) + "/" + encodeSegment(role) + "/queue";
        final Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("prompt", prompt);
        payload.put("kind", null == kind || kind.isBlank() ? "PROMPT" : kind);
        return postJsonRaw(path, payload);
    }

    public static QueueSnapshot pauseAgentQueue(final String workspace, final String role, final boolean paused) {

        requireSandbox("POST /api/v1/agents/{ws}/{role}/queue/pause");
        final String path = "/api/v1/agents/" + encodeSegment(workspace) + "/" + encodeSegment(role) + "/queue/pause";
        final ApiResult res = postJsonRaw(path, Map.of("paused", paused));
        if (!res.is2xx()) {
            throw new IllegalStateException("POST " + path + " failed with HTTP " + res.statusCode() + ": " + res.body());
        }
        return parseQueueSnapshot(res.json());
    }

    public static QueueSnapshot clearAgentQueue(final String workspace, final String role) {

        requireSandbox("DELETE /api/v1/agents/{ws}/{role}/queue");
        final String path = "/api/v1/agents/" + encodeSegment(workspace) + "/" + encodeSegment(role) + "/queue";
        final ApiResult res = deleteRaw(path);
        if (!res.is2xx()) {
            throw new IllegalStateException("DELETE " + path + " failed with HTTP " + res.statusCode() + ": " + res.body());
        }
        return parseQueueSnapshot(res.json());
    }

    public static List<RoomSummarySnapshot> fetchRooms(final String viewer, final boolean includeArchived) {

        final String path = "/api/v1/rooms?viewer=" + encodeQuery(viewer) + "&includeArchived=" + includeArchived;
        final JsonNode arr = getJson(path).path("rooms");
        final List<RoomSummarySnapshot> out = new ArrayList<>();
        if (arr.isArray()) {
            for (final JsonNode r : arr) {
                out.add(parseRoomSummary(r));
            }
        }
        return List.copyOf(out);
    }

    public static ApiResult fetchRoomMessagesRaw(final String room, final String viewer) {

        final String path = "/api/v1/room/messages?room=" + encodeQuery(room)
                + "&limit=50&viewer=" + encodeQuery(viewer);
        return getRaw(path);
    }

    public static ApiResult createOrFindRoomRaw(
            final String slug,
            final String title,
            final String purpose,
            final List<String> members,
            final String createdBy,
            final Integer maxAutoHops) {

        requireSandbox("POST /api/v1/rooms");
        final Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("slug", null == slug ? "" : slug);
        payload.put("title", null == title ? "" : title);
        payload.put("purpose", null == purpose ? "" : purpose);
        payload.put("members", members);
        payload.put("createdBy", null == createdBy ? "user" : createdBy);
        if (null != maxAutoHops) {
            payload.put("maxAutoHops", maxAutoHops);
        }
        return postJsonRaw("/api/v1/rooms", payload);
    }

    public static RoomSummarySnapshot updateRoomConfig(
            final String roomId, final String actor, final String title, final String purpose, final Integer maxAutoHops) {

        requireSandbox("POST /api/v1/rooms/{id}/config");
        final Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("actor", null == actor ? "" : actor);
        if (null != title) payload.put("title", title);
        if (null != purpose) payload.put("purpose", purpose);
        if (null != maxAutoHops) payload.put("maxAutoHops", maxAutoHops);
        final String path = "/api/v1/rooms/" + encodeSegment(roomId) + "/config";
        final ApiResult res = postJsonRaw(path, payload);
        if (!res.is2xx()) {
            throw new IllegalStateException("POST " + path + " failed with HTTP " + res.statusCode() + ": " + res.body());
        }
        return parseRoomSummary(res.json());
    }

    public static ApiResult archiveRoomRaw(final String roomId, final String actor, final String summaryToGeneral) {

        requireSandbox("POST /api/v1/rooms/{id}/archive");
        final Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("actor", null == actor ? "" : actor);
        payload.put("summaryToGeneral", null == summaryToGeneral ? "" : summaryToGeneral);
        return postJsonRaw("/api/v1/rooms/" + encodeSegment(roomId) + "/archive", payload);
    }

    public static PersonasOverviewSnapshot fetchPersonasOverview() {

        final JsonNode root = getJson("/api/v1/personas");
        return new PersonasOverviewSnapshot(
                root.path("activeEphemeralCount").asInt(0),
                root.path("maxEphemeral").asInt(0),
                root.path("pendingProposalCount").asInt(0),
                root.path("agents").isArray() ? root.path("agents").size() : 0,
                root.path("proposals").isArray() ? root.path("proposals").size() : 0
        );
    }

    public static ApiResult proposePermanentPersonaRaw(
            final String workspaceId,
            final boolean createWorkspace,
            final String workspaceLabel,
            final String role,
            final String personaName,
            final String purpose,
            final String proposedBy) {

        requireSandbox("POST /api/v1/personas/proposals");
        final Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("workspaceId", workspaceId);
        payload.put("createWorkspace", createWorkspace);
        payload.put("workspaceLabel", null == workspaceLabel ? "" : workspaceLabel);
        payload.put("workspaceJiraProject", "NONE");
        payload.put("role", role);
        payload.put("personaName", personaName);
        payload.put("purpose", purpose);
        payload.put("proposedBy", proposedBy);
        return postJsonRaw("/api/v1/personas/proposals", payload);
    }

    public static ApiResult rejectPersonaProposalRaw(final String proposalId, final String decisionNote) {

        requireSandbox("POST /api/v1/personas/proposals/{id}/reject");
        final String path = "/api/v1/personas/proposals/" + encodeSegment(proposalId) + "/reject";
        return postJsonRaw(path, Map.of("decisionNote", null == decisionNote ? "" : decisionNote));
    }

    public static ApiResult spawnEphemeralPersonaRaw(
            final String workspaceId,
            final String role,
            final String personaName,
            final String purpose,
            final String execModeOverride,
            final String createdBy) {

        requireSandbox("POST /api/v1/personas/spawn");
        final Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("workspaceId", workspaceId);
        payload.put("role", role);
        payload.put("personaName", personaName);
        payload.put("purpose", purpose);
        payload.put("execModeOverride", null == execModeOverride ? "plan" : execModeOverride);
        payload.put("createdBy", null == createdBy ? "user" : createdBy);
        return postJsonRaw("/api/v1/personas/spawn", payload);
    }

    public static ApiResult spawnEphemeralPersonaRaw(final Map<String, Object> payload) {

        requireSandbox("POST /api/v1/personas/spawn");
        return postJsonRaw("/api/v1/personas/spawn", payload);
    }

    public static ApiResult fetchGitConfigRaw() {

        return getRaw("/api/v1/git/config");
    }

    public static GitConfigSnapshot parseGitConfig(final JsonNode root) {

        return new GitConfigSnapshot(root == null ? -1 : root.path("driftWarningThreshold").asInt(-1));
    }

    public static ApiResult updateGitConfigRaw(final Map<String, Object> payload) {

        requireSandbox("POST /api/v1/git/config");
        return postJsonRaw("/api/v1/git/config", payload);
    }

    public static ApiResult fetchAgentRepoRaw(final String workspace, final String role) {

        return getRaw("/api/v1/agents/" + encodeSegment(workspace) + "/" + encodeSegment(role) + "/repo");
    }

    public static AgentRepoSnapshot parseAgentRepo(final JsonNode root) {

        if (null == root) {
            return new AgentRepoSnapshot(false, false, "", "", 0, 0, 0, -1, false);
        }
        return new AgentRepoSnapshot(
                root.path("exists").asBoolean(false),
                root.path("gitRepo").asBoolean(false),
                root.path("resolvedPath").asText(""),
                root.path("branch").asText(""),
                root.path("changedFiles").asInt(0),
                root.path("modifiedFiles").asInt(0),
                root.path("untrackedFiles").asInt(0),
                root.path("driftWarningThreshold").asInt(-1),
                root.path("driftWarning").asBoolean(false)
        );
    }

    public static ApiResult auditAgentDirtyTreeRaw(final String workspace, final String role) {

        requireSandbox("POST /api/v1/agents/{ws}/{role}/repo/audit");
        return postJsonRaw("/api/v1/agents/" + encodeSegment(workspace) + "/" + encodeSegment(role) + "/repo/audit", null);
    }

    public static ApiResult fetchQuotaOverviewRaw() {

        return getRaw("/api/v1/quota");
    }

    public static ApiResult fetchQuotaConfigRaw() {

        return getRaw("/api/v1/quota/config");
    }

    public static ApiResult fetchQuotaHistoryRaw(final String window) {

        return getRaw("/api/v1/quota/history?window=" + encodeQuery(null == window ? "7d" : window));
    }

    public static ApiResult fetchRunRollupRaw(final String window) {

        return getRaw("/api/v1/runs/rollup?window=" + encodeQuery(null == window ? "all" : window));
    }

    public static ApiResult fetchPrintRunsRaw() {

        return getRaw("/api/print/runs");
    }

    public static ApiResult fetchPrintSessionRaw(final String sessionId) {

        return getRaw("/api/print/session/" + encodeSegment(sessionId));
    }

    public static ApiResult fetchPrintMemoryRaw(final String agentId) {

        return getRaw("/api/print/memory?agentId=" + encodeQuery(null == agentId ? "" : agentId));
    }

    public static ApiResult fetchPersonasRaw() {

        return getRaw("/api/v1/personas");
    }

    public static ApiResult fetchOperatorProfileRaw() {

        return getRaw("/api/v1/personas/operator");
    }

    public static ApiResult fetchAgentProfileRaw(final String workspace, final String role) {

        return getRaw("/api/v1/personas/" + encodeSegment(workspace) + "/" + encodeSegment(role));
    }

    public static BinaryApiResult fetchOperatorAvatarRaw(final String size, final String ifNoneMatch) {

        final String qs = (null == size || size.isBlank()) ? "" : ("?size=" + encodeQuery(size));
        return getBinaryRawWithHeaders("/api/v1/avatars/operator" + qs, ifNoneMatch);
    }

    public static BinaryApiResult fetchAgentAvatarRaw(
            final String workspace, final String role, final String size, final String ifNoneMatch) {

        final String qs = (null == size || size.isBlank()) ? "" : ("?size=" + encodeQuery(size));
        return getBinaryRawWithHeaders(
                "/api/v1/avatars/agent/" + encodeSegment(workspace) + "/" + encodeSegment(role) + qs,
                ifNoneMatch);
    }

    public static ApiResult uploadOperatorAvatarRaw(
            final String filename, final String contentType, final byte[] bytes) {

        requireSandbox("POST /api/v1/avatars/operator");
        return postMultipartRaw("/api/v1/avatars/operator", "file", filename, contentType, bytes);
    }

    public static ApiResult deleteOperatorAvatarRaw() {

        requireSandbox("DELETE /api/v1/avatars/operator");
        return deleteRaw("/api/v1/avatars/operator");
    }

    public static AvatarMetaSnapshot parseAvatarMeta(final JsonNode node) {

        if (null == node || node.isMissingNode() || node.isNull()) {
            return new AvatarMetaSnapshot(false, "", 50, 26, 1.65, "", "", "");
        }
        return new AvatarMetaSnapshot(
                node.path("hasAvatar").asBoolean(false),
                node.path("avatarFile").asText(""),
                node.path("focusX").asInt(50),
                node.path("focusY").asInt(26),
                node.path("zoom").asDouble(1.65),
                node.path("etag").asText(""),
                node.path("thumbUrl").asText(""),
                node.path("fullUrl").asText("")
        );
    }

    public static OperatorProfileSnapshot parseOperatorProfile(final JsonNode root) {

        if (null == root || root.isMissingNode() || root.isNull()) {
            return new OperatorProfileSnapshot("", "", "", parseAvatarMeta(null), 0, 0, 0, 0);
        }
        return new OperatorProfileSnapshot(
                root.path("name").asText(""),
                root.path("title").asText(""),
                root.path("instanceName").asText(""),
                parseAvatarMeta(root.path("avatar")),
                root.path("workspaceCount").asInt(0),
                root.path("enabledAgentCount").asInt(0),
                root.path("permanentAgentCount").asInt(0),
                root.path("ephemeralAgentCount").asInt(0)
        );
    }

    public static AgentProfileSnapshot parseAgentProfile(final JsonNode root) {

        if (null == root || root.isMissingNode() || root.isNull()) {
            return new AgentProfileSnapshot("", "", "", "", "", "", false, "", "", 0, -1L, false, "", parseAvatarMeta(null));
        }
        final boolean hasMemBytes = root.has("memorySizeBytes") && !root.path("memorySizeBytes").isNull();
        return new AgentProfileSnapshot(
                root.path("id").asText(""),
                root.path("workspaceId").asText(""),
                root.path("role").asText(""),
                root.path("roleCssClass").asText(""),
                root.path("displayName").asText(""),
                root.path("lifecycle").asText(""),
                root.path("enabled").asBoolean(false),
                root.path("bio").asText(""),
                root.path("effectiveBio").asText(""),
                root.path("memoryLineCount").asInt(0),
                hasMemBytes ? root.path("memorySizeBytes").asLong(-1L) : -1L,
                hasMemBytes,
                root.path("memoryHealth").asText(""),
                parseAvatarMeta(root.path("avatar"))
        );
    }

    public static ApiResult updateQuotaConfigRaw(final Map<String, Object> payload) {

        requireSandbox("POST /api/v1/quota/config");
        return postJsonRaw("/api/v1/quota/config", payload);
    }

    public static ApiResult refreshQuotaRaw(final boolean force) {

        requireSandbox("POST /api/v1/quota/refresh");
        return postJsonRaw("/api/v1/quota/refresh?force=" + force, null);
    }

    public static QuotaConfigSnapshot parseQuotaConfig(final JsonNode root) {

        if (null == root) {
            return new QuotaConfigSnapshot(false, false, -1, -1, "", false, false, false);
        }
        return new QuotaConfigSnapshot(
                root.path("enabled").asBoolean(false),
                root.path("sampleOnRunEnd").asBoolean(false),
                root.path("pollMinutes").asInt(-1),
                root.path("cooldownSeconds").asInt(-1),
                root.path("llmCmd").asText(""),
                root.path("cliSupported").asBoolean(false),
                root.path("sandboxProfile").asBoolean(false),
                root.path("fixtureActive").asBoolean(false)
        );
    }

    public static BucketPacingSnapshot parseBucketPacing(final JsonNode node) {

        if (null == node || node.isMissingNode() || node.isNull()) {
            return null;
        }
        final Integer actual = node.has("actualPct") && !node.path("actualPct").isNull()
                ? node.path("actualPct").asInt()
                : null;
        final Double expected = node.has("expectedPct") && !node.path("expectedPct").isNull()
                ? node.path("expectedPct").asDouble()
                : null;
        final Double delta = node.has("paceDeltaPct") && !node.path("paceDeltaPct").isNull()
                ? node.path("paceDeltaPct").asDouble()
                : null;
        final String status = node.path("status").asText("");
        final boolean willExhaust = node.path("willExhaustBeforeReset").asBoolean(false);
        return new BucketPacingSnapshot(actual, expected, delta, status, willExhaust);
    }

    public static String expectedResetAwareQuotaStatus(final BucketPacingSnapshot b) {

        if (null == b || null == b.actualPct()) {
            return "UNKNOWN";
        }
        final int actual = Math.max(0, Math.min(100, b.actualPct()));
        if (actual <= 0) {
            return "CRITICAL";
        }
        final boolean knownPace = null != b.paceDeltaPct() && Double.isFinite(b.paceDeltaPct());
        if (actual <= 15 && (!knownPace || b.paceDeltaPct() < 0.0 || b.willExhaustBeforeReset())) {
            return "CRITICAL";
        }
        if (!knownPace) {
            return "ON_PACE";
        }
        if (b.paceDeltaPct() < -15.0) {
            return "CRITICAL";
        }
        if (b.paceDeltaPct() < -5.0) {
            return "HOT";
        }
        if (b.paceDeltaPct() >= 5.0) {
            return "SURPLUS";
        }
        return "ON_PACE";
    }

    public static String expectedQuotaToneClass(final String status) {

        if (null == status) {
            return "";
        }
        return switch (status) {
            case "CRITICAL" -> "err";
            case "HOT" -> "warn";
            case "SURPLUS", "ON_PACE" -> "ok";
            default -> "";
        };
    }

    public static QuotaOverviewSnapshot parseQuotaOverview(final JsonNode root) {

        if (null == root) {
            return new QuotaOverviewSnapshot(parseQuotaConfig(null), false, null, null, "", "", null, null);
        }
        final QuotaConfigSnapshot cfg = parseQuotaConfig(root.path("config"));
        final JsonNode latest = root.path("latest");
        final boolean hasLatest = !latest.isMissingNode() && !latest.isNull();
        final Integer weekly = hasLatest && latest.has("geminiWeeklyPct") && !latest.path("geminiWeeklyPct").isNull()
                ? latest.path("geminiWeeklyPct").asInt()
                : null;
        final Integer fiveH = hasLatest && latest.has("gemini5hPct") && !latest.path("gemini5hPct").isNull()
                ? latest.path("gemini5hPct").asInt()
                : null;
        final JsonNode pacing = root.path("pacing");
        final String worstStatus = pacing.path("worstStatus").asText("");
        final String lastErr = root.path("lastAttemptError").isNull() ? "" : root.path("lastAttemptError").asText("");
        final BucketPacingSnapshot weeklyPacing = parseBucketPacing(pacing.path("geminiWeekly"));
        final BucketPacingSnapshot fiveHPacing = parseBucketPacing(pacing.path("gemini5h"));
        return new QuotaOverviewSnapshot(cfg, hasLatest, weekly, fiveH, worstStatus, lastErr, weeklyPacing, fiveHPacing);
    }

    public static ApiResult retirePersonaRaw(
            final String workspaceId, final String role, final String actor, final String reason) {

        requireSandbox("POST /api/v1/personas/{ws}/{role}/retire");
        final String path = "/api/v1/personas/" + encodeSegment(workspaceId) + "/" + encodeSegment(role) + "/retire";
        final Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("actor", null == actor ? "user" : actor);
        payload.put("reason", null == reason ? "" : reason);
        return postJsonRaw(path, payload);
    }

    public static QueueSnapshot parseQueueSnapshot(final JsonNode root) {

        final List<QueuedItemSnapshot> items = new ArrayList<>();
        final JsonNode arr = root.path("items");
        if (arr.isArray()) {
            for (final JsonNode n : arr) {
                items.add(new QueuedItemSnapshot(
                        n.path("id").asText(""),
                        n.path("position").asInt(0),
                        n.path("kind").asText(""),
                        n.path("prompt").asText("")
                ));
            }
        }
        return new QueueSnapshot(
                root.path("agentId").asText(""),
                root.path("running").asBoolean(false),
                root.path("paused").asBoolean(false),
                root.path("count").asInt(items.size()),
                List.copyOf(items)
        );
    }

    public static RoomSummarySnapshot parseRoomSummary(final JsonNode r) {

        final List<String> members = new ArrayList<>();
        final JsonNode arr = r.path("members");
        if (arr.isArray()) {
            for (final JsonNode m : arr) {
                members.add(m.asText(""));
            }
        }
        return new RoomSummarySnapshot(
                r.path("id").asText(""),
                r.path("title").asText(""),
                r.path("purpose").asText(""),
                r.path("kind").asText(""),
                r.path("general").asBoolean(false),
                List.copyOf(members),
                r.path("status").asText(""),
                r.path("maxAutoHops").asInt(0),
                r.path("consecutiveAgentHops").asInt(0),
                r.path("dispatchPaused").asBoolean(false),
                r.path("messageCount").asLong(0L)
        );
    }

    public static BackupStatusSnapshot fetchBackupStatus() {

        final JsonNode root = getJson("/api/v1/backup/status");
        final JsonNode cfg = root.path("config");
        final JsonNode ga = root.path("googleAuth");
        final JsonNode op = root.path("lastOperation");
        final List<BackupRecordSnapshot> backups = new ArrayList<>();
        final JsonNode arr = root.path("backups");
        if (arr.isArray()) {
            for (final JsonNode b : arr) {
                backups.add(new BackupRecordSnapshot(
                        b.path("id").asText(""),
                        b.path("fileName").asText(""),
                        b.path("provider").asText(""),
                        b.path("sizeBytes").asLong(0L),
                        b.path("fileCount").asInt(0),
                        b.path("includeRuns").asBoolean(false)
                ));
            }
        }
        return new BackupStatusSnapshot(
                cfg.path("provider").asText(""),
                cfg.path("resolvedLocalDir").asText(""),
                cfg.path("includeRuns").asBoolean(false),
                cfg.path("keepCount").asInt(0),
                cfg.path("scheduleEnabled").asBoolean(false),
                cfg.path("scheduleCron").asText(""),
                cfg.path("onLightsOut").asBoolean(false),
                cfg.path("driveFolderName").asText(""),
                cfg.path("sandboxProfile").asBoolean(false),
                ga.path("credentialsPresent").asBoolean(false),
                ga.path("connected").asBoolean(false),
                root.path("activeProviderConfigured").asBoolean(false),
                root.path("activeProviderStatusMessage").asText(""),
                op.path("kind").asText(""),
                op.path("phase").asText(""),
                op.path("inProgress").asBoolean(false),
                op.path("success").asBoolean(false),
                op.path("backupId").asText(""),
                op.path("message").asText(""),
                op.path("safetyBackupPath").asText(""),
                List.copyOf(backups)
        );
    }

    public static ApiResult connectGoogleBackupJsonRaw() {

        return getRaw("/api/v1/backup/google/connect?mode=json");
    }

    public static ApiResult updateBackupConfigRaw(final Map<String, Object> payload) {

        requireSandbox("POST /api/v1/backup/config");
        return postJsonRaw("/api/v1/backup/config", payload);
    }

    public static ApiResult restoreBackupRaw(final String backupId) {

        requireSandbox("POST /api/v1/backup/restore/{id}");
        return postJsonRaw("/api/v1/backup/restore/" + encodeSegment(backupId), null);
    }

    public static ApiResult deleteBackupRaw(final String backupId) {

        requireSandbox("DELETE /api/v1/backup/{id}");
        return deleteRaw("/api/v1/backup/" + encodeSegment(backupId));
    }

    public static ApiResult uploadAttachmentRaw(
            final String filename, final String contentType, final byte[] bytes) {

        requireSandbox("POST /api/v1/attachments");
        return postMultipartRaw("/api/v1/attachments", "file", filename, contentType, bytes);
    }

    public static BinaryApiResult fetchAttachmentRaw(final String id) {

        final String url = UiHelper.baseUrl() + "/api/v1/attachments/" + encodeSegment(id);
        try {
            final HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(15))
                    .GET()
                    .build();
            final HttpResponse<byte[]> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
            return new BinaryApiResult(
                    resp.statusCode(),
                    null == resp.body() ? new byte[0] : resp.body(),
                    resp.headers().map());
        } catch (final RuntimeException ex) {
            throw ex;
        } catch (final Exception ex) {
            throw new IllegalStateException("Failed to GET attachment " + url + ": " + ex.getMessage(), ex);
        }
    }

    public static ApiResult deleteAttachmentRaw(final String id) {

        requireSandbox("DELETE /api/v1/attachments/{id}");
        return deleteRaw("/api/v1/attachments/" + encodeSegment(id));
    }

    public static ApiResult fetchPrintRoomRaw(final String roomId) {

        return getRaw("/api/print/room/" + encodeSegment(roomId));
    }

    public static BinaryApiResult fetchFilePreviewRaw(
            final String path,
            final String agentId,
            final String workspaceId,
            final Integer startLine,
            final Integer endLine,
            final boolean exact) {

        final StringBuilder qs = new StringBuilder("/api/v1/files/preview?path=").append(encodeQuery(path));
        if (null != agentId && !agentId.isBlank()) {
            qs.append("&agent=").append(encodeQuery(agentId));
        }
        if (null != workspaceId && !workspaceId.isBlank()) {
            qs.append("&workspace=").append(encodeQuery(workspaceId));
        }
        if (null != startLine && startLine > 0) {
            qs.append("&startLine=").append(startLine);
        }
        if (null != endLine && endLine > 0) {
            qs.append("&endLine=").append(endLine);
        }
        if (exact) {
            qs.append("&exact=true");
        }
        return getBinaryRaw(qs.toString());
    }

    public static BinaryApiResult fetchFilePreviewRawMedia(
            final String path, final String agentId, final String workspaceId) {

        final StringBuilder qs = new StringBuilder("/api/v1/files/preview/raw?path=").append(encodeQuery(path));
        if (null != agentId && !agentId.isBlank()) {
            qs.append("&agent=").append(encodeQuery(agentId));
        }
        if (null != workspaceId && !workspaceId.isBlank()) {
            qs.append("&workspace=").append(encodeQuery(workspaceId));
        }
        return getBinaryRaw(qs.toString());
    }

    private static BinaryApiResult getBinaryRaw(final String path) {

        return getBinaryRawWithHeaders(path, null);
    }

    private static BinaryApiResult getBinaryRawWithHeaders(final String path, final String ifNoneMatch) {

        final String url = UiHelper.baseUrl() + path;
        try {
            final HttpRequest.Builder rb = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(15))
                    .header("Accept", "application/json, image/*, */*");
            if (null != ifNoneMatch && !ifNoneMatch.isBlank()) {
                rb.header("If-None-Match", ifNoneMatch);
            }
            final HttpResponse<byte[]> resp = HTTP.send(rb.GET().build(), HttpResponse.BodyHandlers.ofByteArray());
            return new BinaryApiResult(
                    resp.statusCode(),
                    null == resp.body() ? new byte[0] : resp.body(),
                    resp.headers().map());
        } catch (final RuntimeException ex) {
            throw ex;
        } catch (final Exception ex) {
            throw new IllegalStateException("Failed to GET " + url + ": " + ex.getMessage(), ex);
        }
    }

    public static SleepinessOverview fetchSleepinessOverview() {

        final JsonNode root = getJson("/api/v1/sleepiness");
        final List<AgentSleepinessSnapshot> agents = new ArrayList<>();
        final JsonNode arr = root.path("agents");
        if (arr.isArray()) {
            for (final JsonNode n : arr) {
                agents.add(parseAgentSleepiness(n));
            }
        }
        return new SleepinessOverview(
                root.path("enabled").asBoolean(false),
                root.path("threshold").asInt(-1),
                root.has("contextSoftCapTokens") ? root.path("contextSoftCapTokens").asInt(-1) : -1,
                root.has("ticketSwitchSoftCapTokens") ? root.path("ticketSwitchSoftCapTokens").asInt(-1) : -1,
                root.has("graceSeconds") ? root.path("graceSeconds").asInt(-1) : -1,
                root.has("maxAutoContinuations") ? root.path("maxAutoContinuations").asInt(-1) : -1,
                root.path("pendingAutoSleep").isArray() ? root.path("pendingAutoSleep").size() : 0,
                List.copyOf(agents)
        );
    }

    public static ApiResult fetchAgentSleepinessRaw(final String workspace, final String role) {

        return getRaw("/api/v1/agents/" + encodeSegment(workspace) + "/" + encodeSegment(role) + "/sleepiness");
    }

    public static ApiResult holdPendingAutoSleepRaw(final String workspace, final String role, final boolean held) {

        requireSandbox("POST /api/v1/agents/{ws}/{role}/auto-sleep/hold");
        return postJsonRaw(
                "/api/v1/agents/" + encodeSegment(workspace) + "/" + encodeSegment(role) + "/auto-sleep/hold",
                Map.of("held", held));
    }

    public static ApiResult commitPendingAutoSleepRaw(
            final String workspace, final String role, final String additionalPrompt) {

        requireSandbox("POST /api/v1/agents/{ws}/{role}/auto-sleep/commit");
        final Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("additionalPrompt", null == additionalPrompt ? "" : additionalPrompt);
        return postJsonRaw(
                "/api/v1/agents/" + encodeSegment(workspace) + "/" + encodeSegment(role) + "/auto-sleep/commit",
                payload);
    }

    public static ApiResult cancelPendingAutoSleepRaw(
            final String workspace, final String role, final String prompt) {

        requireSandbox("POST /api/v1/agents/{ws}/{role}/auto-sleep/cancel");
        final Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("prompt", null == prompt ? "" : prompt);
        return postJsonRaw(
                "/api/v1/agents/" + encodeSegment(workspace) + "/" + encodeSegment(role) + "/auto-sleep/cancel",
                payload);
    }

    public static ApiResult updateSleepinessConfigRaw(final Map<String, Object> payload) {

        requireSandbox("POST /api/v1/sleepiness/config");
        return postJsonRaw("/api/v1/sleepiness/config", payload);
    }

    public static ApiResult updateSleepinessConfig(final boolean enabled, final Integer threshold) {

        requireSandbox("POST /api/v1/sleepiness/config");
        final Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("enabled", enabled);
        if (null != threshold) {
            payload.put("threshold", threshold);
        }
        return postJsonRaw("/api/v1/sleepiness/config", payload);
    }

    public static AgentSleepinessSnapshot parseAgentSleepiness(final JsonNode n) {

        final JsonNode pendingNode = n.path("pendingAutoSleep");
        final boolean hasFirstTurn = n.has("firstTurnAutoSleep") && !n.path("firstTurnAutoSleep").isNull();
        return new AgentSleepinessSnapshot(
                n.path("agentId").asText(""),
                n.path("sessionId").asText(""),
                n.path("score").asInt(-1),
                n.path("level").asText(""),
                n.path("contextScore").asInt(-1),
                n.path("compactionScore").asInt(-1),
                n.path("loadScore").asInt(-1),
                n.path("unconsolidatedScore").asInt(-1),
                n.path("frictionScore").asInt(-1),
                n.path("autoSleepEnabled").asBoolean(false),
                n.path("autoSleepThreshold").asInt(-1),
                n.has("autoSleepTicketSwitchSoftCapTokens") ? n.path("autoSleepTicketSwitchSoftCapTokens").asInt(-1) : -1,
                n.has("autoSleepGraceSeconds") ? n.path("autoSleepGraceSeconds").asInt(-1) : -1,
                !pendingNode.isMissingNode() && !pendingNode.isNull(),
                hasFirstTurn && n.path("firstTurnAutoSleep").asBoolean(false),
                hasFirstTurn
        );
    }

    public static PauseStateSnapshot fetchSystemPause() {

        final JsonNode root = getJson("/api/v1/system/pause");
        return new PauseStateSnapshot(
                root.path("paused").asBoolean(false),
                root.path("reason").asText(""),
                root.path("pausedAt").isNull() ? "" : root.path("pausedAt").asText(""),
                root.path("runningAgents").asInt(0)
        );
    }

    public static ApiResult updateSystemPauseRaw(final Map<String, Object> payload) {

        requireSandbox("POST /api/v1/system/pause");
        return postJsonRaw("/api/v1/system/pause", payload);
    }

    public static ApiResult resumeSystem() {

        requireSandbox("POST /api/v1/system/pause (resume)");
        return postJsonRaw("/api/v1/system/pause", Map.of("paused", false));
    }

    public static BackoffStatusSnapshot fetchBackoffStatus() {

        final JsonNode root = getJson("/api/v1/system/backoff");
        final JsonNode cfg = root.path("config");
        final JsonNode retries = root.path("pendingRetries");
        return new BackoffStatusSnapshot(
                new BackoffConfigSnapshot(
                        cfg.path("enabled").asBoolean(false),
                        cfg.path("baseSeconds").asInt(-1),
                        cfg.path("multiplier").asDouble(-1.0),
                        cfg.path("maxSeconds").asInt(-1),
                        cfg.path("maxAutoRetries").asInt(-1)
                ),
                root.path("fleetConsecutiveErrors").asInt(0),
                root.path("fleetCooldownUntil").isNull() ? "" : root.path("fleetCooldownUntil").asText(""),
                retries.isArray() ? retries.size() : 0
        );
    }

    public static ApiResult updateBackoffConfigRaw(final Map<String, Object> payload) {

        requireSandbox("POST /api/v1/system/backoff/config");
        return postJsonRaw("/api/v1/system/backoff/config", payload);
    }

    public static ApiResult resetBackoffRaw(final boolean cancelRetries) {

        requireSandbox("POST /api/v1/system/backoff/reset");
        return postJsonRaw("/api/v1/system/backoff/reset", Map.of("cancelRetries", cancelRetries));
    }

    public static ApiResult cancelAgentRetryRaw(final String workspace, final String role) {

        requireSandbox("POST /api/v1/agents/{ws}/{role}/retry/cancel");
        return postJsonRaw("/api/v1/agents/" + encodeSegment(workspace) + "/" + encodeSegment(role) + "/retry/cancel", null);
    }

    public static ApiResult retryAgentNowRaw(final String workspace, final String role) {

        requireSandbox("POST /api/v1/agents/{ws}/{role}/retry/now");
        return postJsonRaw("/api/v1/agents/" + encodeSegment(workspace) + "/" + encodeSegment(role) + "/retry/now", null);
    }

    private static final Set<String> FORBIDDEN_DIAGNOSTIC_KEYS = Set.of(
            "secret", "token", "password", "passwd", "apikey", "api_key",
            "authorization", "cookie", "credential", "privatekey", "private_key",
            "memory", "memories", "dotenv"
    );

    public static ApiResult fetchFederationPeersRaw() {

        return getRaw("/api/v1/federation/peers");
    }

    public static ApiResult fetchFederationOutboxRaw() {

        return getRaw("/api/v1/federation/outbox");
    }

    public static ApiResult fetchFederationBridgesRaw() {

        return getRaw("/api/v1/federation/bridges");
    }

    public static ApiResult fetchFederationPingUnsignedRaw() {

        return getRaw("/api/v1/federation/ping");
    }

    public static ApiResult fetchDiagnosticsStatusRaw() {

        return getRaw("/api/v1/diagnostics/status");
    }

    public static List<String> findForbiddenDiagnosticKeys(final JsonNode root) {

        final List<String> hits = new ArrayList<>();
        collectForbiddenKeys(root, "", hits);
        return List.copyOf(hits);
    }

    private static void collectForbiddenKeys(final JsonNode node, final String path, final List<String> hits) {

        if (null == node || node.isNull()) {
            return;
        }
        if (node.isObject()) {
            final Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                final Map.Entry<String, JsonNode> entry = fields.next();
                final String key = entry.getKey() == null ? "" : entry.getKey();
                final String lower = key.toLowerCase(Locale.ROOT);
                final String childPath = path.isEmpty() ? key : (path + "." + key);
                for (final String forbidden : FORBIDDEN_DIAGNOSTIC_KEYS) {
                    if (lower.contains(forbidden)) {
                        hits.add(childPath);
                        break;
                    }
                }
                collectForbiddenKeys(entry.getValue(), childPath, hits);
            }
        } else if (node.isArray()) {
            for (int i = 0; i < node.size(); i++) {
                collectForbiddenKeys(node.get(i), path + "[" + i + "]", hits);
            }
        }
    }

    public static ApiResult postRoomMessageWithNotifyNoDispatch(
            final String room,
            final String senderAgentId,
            final String text,
            final List<String> notify) {

        requireSandbox("POST /api/v1/room/messages (notify, dispatch=false)");
        final Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("room", (null == room || room.isBlank()) ? "general" : room.trim());
        payload.put("text", text);
        payload.put("senderAgentId", null == senderAgentId ? "" : senderAgentId);
        payload.put("sender", "");
        payload.put("notify", null == notify ? List.of() : notify);
        payload.put("dispatch", false);
        return postJsonRaw("/api/v1/room/messages", payload);
    }

    public static ApiResult resumeRoomRaw(final String roomId, final boolean wakePending) {

        requireSandbox("POST /api/v1/rooms/{id}/resume");
        return postJsonRaw("/api/v1/rooms/" + encodeSegment(roomId) + "/resume",
                Map.of("wakePending", wakePending));
    }

    public static ApiResult bindFederationBridgeRaw(
            final String roomId, final String peerId, final String bridgeKey) {

        requireSandbox("POST /api/v1/federation/bridges");
        final Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("roomId", null == roomId ? "" : roomId);
        payload.put("peerId", null == peerId ? "" : peerId);
        payload.put("bridgeKey", null == bridgeKey ? "" : bridgeKey);
        return postJsonRaw("/api/v1/federation/bridges", payload);
    }

    private static void requireSandbox(final String operation) {

        final HealthSnapshot health = fetchHealth();
        if (!health.isSandbox()) {
            throw new IllegalStateException("Safety guard blocked mutating call (" + operation
                    + ") against non-sandbox instance (instanceName='" + health.instanceName()
                    + "', seedProfile='" + health.seedProfile() + "')");
        }
    }

    private static CheckinOverview parseCheckinOverview(final JsonNode root) {

        final List<AgentCheckinSnapshot> agents = new ArrayList<>();
        final JsonNode arr = root.path("agents");
        if (arr.isArray()) {
            for (final JsonNode node : arr) {
                agents.add(parseAgentCheckin(node));
            }
        }
        return new CheckinOverview(
                root.path("enabled").asBoolean(false),
                root.path("minMinutes").asInt(-1),
                root.path("maxMinutes").asInt(-1),
                root.path("maxQuietMinutes").asInt(-1),
                root.path("effort").asText(""),
                root.path("maxConcurrent").asInt(-1),
                root.path("activeAmbientRuns").asInt(-1),
                root.path("mode").asText(""),
                List.copyOf(agents)
        );
    }

    private static AgentCheckinSnapshot parseAgentCheckin(final JsonNode node) {

        return new AgentCheckinSnapshot(
                node.path("agentId").asText(""),
                node.path("workspaceId").asText(""),
                node.path("role").asText(""),
                node.path("displayName").asText(""),
                node.path("enabled").asBoolean(false),
                node.path("unreadCount").asInt(-1),
                node.path("lastReadAt").asText(""),
                node.path("lastCheckedAt").asText(""),
                node.path("nextCheckAt").asText(""),
                node.path("quietStreak").asInt(-1),
                node.path("lastOutcome").asText(""),
                node.path("running").asBoolean(false)
        );
    }

    private static String encodeSegment(final String value) {

        return URLEncoder.encode(value == null ? "" : value.trim(), StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String encodeQuery(final String value) {

        return URLEncoder.encode(value == null ? "" : value.trim(), StandardCharsets.UTF_8);
    }

    private static ApiResult getRaw(final String path) {

        final String url = UiHelper.baseUrl() + path;
        try {
            final HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(15))
                    .header("Accept", "application/json, text/markdown, */*")
                    .GET()
                    .build();
            final HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            return toApiResult(resp);
        } catch (final RuntimeException ex) {
            throw ex;
        } catch (final Exception ex) {
            throw new IllegalStateException("Failed to GET Bot Team API " + url + ": " + ex.getMessage(), ex);
        }
    }

    private static ApiResult deleteRaw(final String path) {

        final String url = UiHelper.baseUrl() + path;
        try {
            final HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(15))
                    .header("Accept", "application/json")
                    .DELETE()
                    .build();
            final HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            return toApiResult(resp);
        } catch (final RuntimeException ex) {
            throw ex;
        } catch (final Exception ex) {
            throw new IllegalStateException("Failed to DELETE Bot Team API " + url + ": " + ex.getMessage(), ex);
        }
    }

    private static ApiResult toApiResult(final HttpResponse<String> resp) {

        final String body = null == resp.body() ? "" : resp.body();
        JsonNode json = MAPPER.createObjectNode();
        if (!body.isBlank()) {
            try {
                json = MAPPER.readTree(body);
            } catch (final Exception ignored) {
                // Non-JSON body (e.g. text/markdown or error text)
            }
        }
        return new ApiResult(resp.statusCode(), body, json);
    }

    private static JsonNode getJson(final String path) {

        final String url = UiHelper.baseUrl() + path;
        try {
            final HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(15))
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            final HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw new IllegalStateException("Bot Team API HTTP " + resp.statusCode() + " for " + url);
            }
            return MAPPER.readTree(resp.body());
        } catch (final RuntimeException ex) {
            throw ex;
        } catch (final Exception ex) {
            throw new IllegalStateException("Failed to call Bot Team API " + url + ": " + ex.getMessage(), ex);
        }
    }

    private static ApiResult postJsonRaw(final String path, final Object payload) {

        final String url = UiHelper.baseUrl() + path;
        try {
            final HttpRequest.Builder rb = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(15))
                    .header("Accept", "application/json");
            if (null != payload) {
                rb.header("Content-Type", "application/json");
                rb.POST(HttpRequest.BodyPublishers.ofString(MAPPER.writeValueAsString(payload)));
            } else {
                rb.POST(HttpRequest.BodyPublishers.noBody());
            }
            final HttpResponse<String> resp = HTTP.send(rb.build(), HttpResponse.BodyHandlers.ofString());
            final String body = null == resp.body() ? "" : resp.body();
            JsonNode json = MAPPER.createObjectNode();
            if (!body.isBlank()) {
                try {
                    json = MAPPER.readTree(body);
                } catch (final Exception ignored) {
                    // Non-JSON error body
                }
            }
            return new ApiResult(resp.statusCode(), body, json);
        } catch (final RuntimeException ex) {
            throw ex;
        } catch (final Exception ex) {
            throw new IllegalStateException("Failed to POST Bot Team API " + url + ": " + ex.getMessage(), ex);
        }
    }

    private static ApiResult postMultipartRaw(
            final String path,
            final String fieldName,
            final String filename,
            final String contentType,
            final byte[] bytes) {

        final String url = UiHelper.baseUrl() + path;
        final String boundary = "----BotTeamQaBoundary" + System.nanoTime();
        final String safeName = (null == filename ? "file.bin" : filename).replace("\"", "_").replace("\r", "").replace("\n", "");
        final String partHead = "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"" + fieldName + "\"; filename=\"" + safeName + "\"\r\n"
                + (null != contentType && !contentType.isBlank() ? ("Content-Type: " + contentType + "\r\n") : "")
                + "\r\n";
        final String partTail = "\r\n--" + boundary + "--\r\n";
        final byte[] headBytes = partHead.getBytes(StandardCharsets.UTF_8);
        final byte[] tailBytes = partTail.getBytes(StandardCharsets.UTF_8);
        final byte[] payload = null == bytes ? new byte[0] : bytes;
        final byte[] combined = new byte[headBytes.length + payload.length + tailBytes.length];
        System.arraycopy(headBytes, 0, combined, 0, headBytes.length);
        System.arraycopy(payload, 0, combined, headBytes.length, payload.length);
        System.arraycopy(tailBytes, 0, combined, headBytes.length + payload.length, tailBytes.length);

        try {
            final HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(20))
                    .header("Accept", "application/json")
                    .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                    .POST(HttpRequest.BodyPublishers.ofByteArray(combined))
                    .build();
            final HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            return toApiResult(resp);
        } catch (final RuntimeException ex) {
            throw ex;
        } catch (final Exception ex) {
            throw new IllegalStateException("Failed to multipart POST Bot Team API " + url + ": " + ex.getMessage(), ex);
        }
    }
}
