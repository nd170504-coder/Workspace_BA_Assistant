package com.workspaceba.integration.jira;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.workspaceba.dto.response.JiraSpacePage;
import com.workspaceba.dto.response.JiraSpaceResponse;
import com.workspaceba.entity.enums.JiraTokenType;
import com.workspaceba.exception.JiraException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.function.Supplier;

@Component
public class JiraClient {
    private final RestClient client;

    public JiraClient(@Qualifier("jiraRestClient") RestClient client) { this.client = client; }

    public String cloudId(String siteUrl) {
        Tenant tenant = read(JiraSiteUrl.normalize(siteUrl) + "/_edge/tenant_info", null, null, Tenant.class);
        try {
            if (tenant == null || tenant.cloudId() == null
                    || !UUID.fromString(tenant.cloudId()).toString().equalsIgnoreCase(tenant.cloudId())) {
                throw new IllegalArgumentException();
            }
            return tenant.cloudId();
        } catch (IllegalArgumentException exception) { throw invalidResponse(); }
    }

    public String verify(String siteUrl, String cloudId, JiraTokenType type, String email, String token) {
        Account account = read(baseUrl(siteUrl, cloudId, type) + "/rest/api/3/myself", email, token, Account.class);
        if (account == null || account.accountId() == null || account.accountId().isBlank()
                || account.accountId().length() > 255 || account.active() == null) throw invalidResponse();
        if (!account.active()) throw new JiraException(HttpStatus.UNPROCESSABLE_ENTITY, "JIRA_ACCOUNT_INACTIVE",
                "The connected Atlassian account is inactive.");
        return account.accountId();
    }

    public JiraSpacePage spaces(String siteUrl, String cloudId, JiraTokenType type, String email, String token,
                                int startAt, int maxResults) {
        SpacePage page = read(baseUrl(siteUrl, cloudId, type) + "/rest/api/3/project/search?startAt="
                + startAt + "&maxResults=" + maxResults, email, token, SpacePage.class);
        if (page == null || page.values() == null || page.startAt() == null || page.startAt() < 0
                || page.maxResults() == null || page.maxResults() <= 0 || page.total() == null || page.total() < 0
                || page.values().size() > maxResults || page.values().stream().anyMatch(space -> space == null
                || space.id() == null || space.id().isBlank() || space.key() == null || space.key().isBlank()
                || space.name() == null || space.name().isBlank())) throw invalidResponse();
        boolean isLast = page.isLast() != null ? page.isLast() : (long) page.startAt() + page.values().size() >= page.total();
        return new JiraSpacePage(page.startAt(), page.maxResults(), page.total(), isLast, List.copyOf(page.values()));
    }

    public ProjectDetails project(String siteUrl, String cloudId, JiraTokenType type, String email, String token, String projectId) {
        requireProjectId(projectId);
        ProjectDetails project = read(baseUrl(siteUrl, cloudId, type) + "/rest/api/3/project/" + projectId,
                email, token, ProjectDetails.class);
        if (project == null || !projectId.equals(project.id()) || project.key() == null || project.key().isBlank()
                || project.key().length() > 100 || project.name() == null || project.name().isBlank()
                || project.name().length() > 255) throw invalidResponse();
        return project;
    }

    public IssueSearchPage issues(String siteUrl, String cloudId, JiraTokenType type, String email, String token,
                                  String projectId, String nextPageToken) {
        requireProjectId(projectId);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("jql", "project = " + projectId + " ORDER BY created ASC, key ASC");
        body.put("maxResults", 100);
        body.put("fields", List.of("summary", "description", "issuetype", "status", "parent", "created", "updated", "project"));
        if (nextPageToken != null) body.put("nextPageToken", nextPageToken);
        IssueSearchPage page = execute(() -> client.post()
                .uri(baseUrl(siteUrl, cloudId, type) + "/rest/api/3/search/jql")
                .accept(MediaType.APPLICATION_JSON).contentType(MediaType.APPLICATION_JSON)
                .headers(headers -> headers.setBasicAuth(email, token, StandardCharsets.UTF_8))
                .body(body).retrieve()
                .onStatus(status -> status.is3xxRedirection(), (request, response) -> { throw redirectRejected(); })
                .body(IssueSearchPage.class));
        if (page == null || page.issues() == null || page.issues().size() > 100 || page.isLast() == null
                || (!page.isLast() && (page.nextPageToken() == null || page.nextPageToken().isBlank()))) throw invalidResponse();
        return page;
    }

    private static void requireProjectId(String id) {
        if (id == null || !id.matches("[0-9]{1,30}")) {
            throw new JiraException(HttpStatus.BAD_REQUEST, "JIRA_INVALID_PROJECT_ID", "Use numeric Jira project IDs from the available Spaces endpoint.");
        }
    }

    private static String baseUrl(String siteUrl, String cloudId, JiraTokenType type) {
        String normalized = JiraSiteUrl.normalize(siteUrl);
        if (type != JiraTokenType.SCOPED) return normalized;
        try {
            String id = UUID.fromString(cloudId).toString();
            return "https://api.atlassian.com/ex/jira/" + id;
        } catch (IllegalArgumentException | NullPointerException exception) { throw invalidResponse(); }
    }

    private <T> T read(String url, String email, String token, Class<T> resultType) {
        return execute(() -> client.get().uri(url).accept(MediaType.APPLICATION_JSON)
                    .headers(headers -> {
                        if (email != null) headers.setBasicAuth(email, token, StandardCharsets.UTF_8);
                    }).retrieve()
                    .onStatus(status -> status.is3xxRedirection(), (request, response) -> {
                        throw redirectRejected();
                    }).body(resultType));
    }

    private <T> T execute(Supplier<T> operation) {
        try {
            return operation.get();
        } catch (RestClientResponseException exception) {
            throw switch (exception.getStatusCode().value()) {
                case 400 -> new JiraException(HttpStatus.BAD_GATEWAY, "JIRA_QUERY_FAILED", "Jira rejected the synchronization query. Check the selected project's availability.");
                case 401 -> new JiraException(HttpStatus.UNPROCESSABLE_ENTITY, "JIRA_AUTH_FAILED",
                        "Jira rejected the credentials. Check the email, token expiry and token type.");
                case 403 -> new JiraException(HttpStatus.FORBIDDEN, "JIRA_ACCESS_DENIED",
                        "The Jira account or token does not have permission for this operation. Check its access and scopes.");
                case 404 -> new JiraException(HttpStatus.UNPROCESSABLE_ENTITY, "JIRA_SITE_NOT_FOUND",
                        "The Jira site or API resource was not found. Check the site URL and token type.");
                case 429 -> new JiraException(HttpStatus.TOO_MANY_REQUESTS, "JIRA_RATE_LIMITED",
                        "Jira rate limit reached. Wait before retrying.");
                default -> new JiraException(HttpStatus.BAD_GATEWAY, "JIRA_UNAVAILABLE",
                        "Jira could not complete this request. Try again later.");
            };
        } catch (ResourceAccessException exception) {
            throw new JiraException(HttpStatus.SERVICE_UNAVAILABLE, "JIRA_UNAVAILABLE",
                    "Could not reach Jira within the request timeout. Try again later.");
        } catch (RestClientException exception) { throw invalidResponse(); }
    }

    private static JiraException invalidResponse() {
        return new JiraException(HttpStatus.BAD_GATEWAY, "JIRA_INVALID_RESPONSE", "Jira returned an invalid response.");
    }

    private static JiraException redirectRejected() {
        return new JiraException(HttpStatus.BAD_GATEWAY, "JIRA_REDIRECT_REJECTED", "Jira returned an unexpected redirect. Verify the site URL.");
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Tenant(String cloudId) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Account(String accountId, Boolean active) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SpacePage(Integer startAt, Integer maxResults, Integer total, Boolean isLast, List<JiraSpaceResponse> values) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ProjectDetails(String id, String key, String name, String description) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RemoteIssue(String id, String key, Map<String, Object> fields) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record IssueSearchPage(Boolean isLast, String nextPageToken, List<RemoteIssue> issues) {}
}
