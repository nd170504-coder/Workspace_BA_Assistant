package com.workspaceba.integration.jira;

import com.workspaceba.exception.JiraException;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class JiraIssueMapperTest {
    private Map<String, Object> fields() {
        return new HashMap<>(Map.of("project", Map.of("id", "10001"), "summary", "Place an order",
                "issuetype", Map.of("name", "Story"), "status", Map.of("name", "To Do"),
                "created", "2026-12-05T12:00:00.000+0000", "updated", "2026-12-05T13:00:00Z"));
    }

    @Test
    void convertsRichTextAndRetainsOriginalPayloadAndParentId() {
        Map<String, Object> fields = fields();
        fields.put("parent", Map.of("id", "20000"));
        fields.put("description", Map.of("type", "doc", "version", 1, "content", List.of(
                Map.of("type", "paragraph", "content", List.of(Map.of("type", "text", "text", "Customer places an order."))),
                Map.of("type", "paragraph", "content", List.of(Map.of("type", "text", "text", "Stock must be available."))))));
        var issue = JiraIssueMapper.map(new JiraClient.RemoteIssue("20001", "SALES-1", fields), "10001");
        assertEquals("Customer places an order.\nStock must be available.", issue.description());
        assertEquals("20000", issue.parentId());
        assertEquals("Story", issue.type());
        assertEquals(fields, issue.payload().get("fields"));
        assertTrue(issue.updatedAt().isAfter(issue.createdAt()));
    }

    @Test
    void supportsPlainOrMissingDescriptionAndRejectsWrongProjectOrIncompleteFields() {
        var fields = fields();
        fields.put("description", "Plain description");
        assertEquals("Plain description", JiraIssueMapper.map(new JiraClient.RemoteIssue("20001", "SALES-1", fields), "10001").description());
        fields.remove("description");
        assertNull(JiraIssueMapper.map(new JiraClient.RemoteIssue("20001", "SALES-1", fields), "10001").description());
        assertThrows(JiraException.class, () -> JiraIssueMapper.map(new JiraClient.RemoteIssue("20001", "SALES-1", fields), "10002"));
        fields.remove("summary");
        assertThrows(JiraException.class, () -> JiraIssueMapper.map(new JiraClient.RemoteIssue("20001", "SALES-1", fields), "10001"));
    }
}
