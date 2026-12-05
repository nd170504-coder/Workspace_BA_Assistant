package com.workspaceba.integration.jira;

import com.workspaceba.exception.JiraException;
import org.springframework.http.HttpStatus;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;

/** Converts the requested Jira fields into a validated snapshot before any issue is written. */
public final class JiraIssueMapper {
    private JiraIssueMapper() {}

    public static Snapshot map(JiraClient.RemoteIssue issue, String expectedProjectId) {
        if (issue == null || !numericId(issue.id()) || !text(issue.key(), 100) || issue.fields() == null) throw invalid();
        Map<String, Object> fields = issue.fields();
        Map<?, ?> project = object(fields.get("project"));
        if (project == null || !expectedProjectId.equals(project.get("id"))) throw invalid();
        String summary = string(fields.get("summary"));
        String type = named(fields.get("issuetype"));
        String status = named(fields.get("status"));
        if (summary == null || summary.isBlank() || !text(type, 100) || !text(status, 100)) throw invalid();
        String parentId = null;
        if (fields.get("parent") != null) {
            Map<?, ?> parent = object(fields.get("parent"));
            if (parent == null || !numericId(string(parent.get("id")))) throw invalid();
            parentId = (String) parent.get("id");
        }
        String description = description(fields.get("description"));
        Instant created = timestamp(fields.get("created"));
        Instant updated = timestamp(fields.get("updated"));
        if (updated.isBefore(created)) throw invalid();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("id", issue.id());
        payload.put("key", issue.key());
        payload.put("fields", new LinkedHashMap<>(fields));
        return new Snapshot(issue.id(), issue.key(), parentId, summary, description, type, status, created, updated, payload);
    }

    private static Instant timestamp(Object value) {
        if (!(value instanceof String text)) throw invalid();
        try { return OffsetDateTime.parse(text).toInstant(); }
        catch (DateTimeParseException ignored) {
            try { return OffsetDateTime.parse(text, DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSZ")).toInstant(); }
            catch (DateTimeParseException exception) { throw invalid(); }
        }
    }

    private static String description(Object value) {
        if (value == null) return null;
        if (value instanceof String text) return text;
        if (!(value instanceof Map<?, ?> document) || !"doc".equals(document.get("type"))) throw invalid();
        StringBuilder output = new StringBuilder();
        appendAdf(document, output, 0);
        return output.toString().strip();
    }

    private static void appendAdf(Object value, StringBuilder output, int depth) {
        if (depth > 50 || output.length() > 1_000_000) throw invalid();
        if (!(value instanceof Map<?, ?> node)) throw invalid();
        String type = string(node.get("type"));
        if ("text".equals(type)) {
            String text = string(node.get("text"));
            if (text == null) throw invalid();
            output.append(text);
        } else if ("hardBreak".equals(type)) output.append('\n');
        else if ("mention".equals(type) && node.get("attrs") instanceof Map<?, ?> attrs) {
            Object label = attrs.get("text");
            if (label instanceof String text) output.append(text);
        }
        Object content = node.get("content");
        if (content != null) {
            if (!(content instanceof List<?> children)) throw invalid();
            for (Object child : children) appendAdf(child, output, depth + 1);
        }
        if (Set.of("paragraph", "heading", "listItem", "codeBlock", "blockquote", "tableRow").contains(type == null ? "" : type)) {
            if (!output.isEmpty() && output.charAt(output.length() - 1) != '\n') output.append('\n');
        }
    }

    private static boolean numericId(String value) { return value != null && value.matches("[0-9]{1,100}"); }
    private static boolean text(String value, int max) { return value != null && !value.isBlank() && value.length() <= max; }
    private static String string(Object value) { return value instanceof String text ? text : null; }
    private static Map<?, ?> object(Object value) { return value instanceof Map<?, ?> map ? map : null; }
    private static String named(Object value) { Map<?, ?> map = object(value); return map == null ? null : string(map.get("name")); }
    private static JiraException invalid() {
        return new JiraException(HttpStatus.BAD_GATEWAY, "JIRA_INVALID_RESPONSE", "Jira returned incomplete or invalid issue data. Previous cached issues were preserved.");
    }

    public record Snapshot(String id, String key, String parentId, String summary, String description,
                           String type, String status, Instant createdAt, Instant updatedAt, Map<String, Object> payload) {}
}
