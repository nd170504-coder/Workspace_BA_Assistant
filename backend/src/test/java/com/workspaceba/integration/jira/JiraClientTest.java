package com.workspaceba.integration.jira;

import com.workspaceba.entity.enums.JiraTokenType;
import com.workspaceba.exception.JiraException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.*;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class JiraClientTest {
    private static final String SITE = "https://demo.atlassian.net";
    private static final String CLOUD = "a42d707c-ab93-4456-a6ac-99c5fd841650";
    private MockRestServiceServer server;
    private JiraClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new JiraClient(builder.build());
    }

    @Test
    void discoversCloudWithoutSendingCredentials() {
        server.expect(requestTo(SITE + "/_edge/tenant_info"))
                .andExpect(headerDoesNotExist("Authorization"))
                .andRespond(withSuccess("{\"cloudId\":\"" + CLOUD + "\"}", MediaType.APPLICATION_JSON));
        assertEquals(CLOUD, client.cloudId(SITE));
        server.verify();
    }

    @Test
    void unscopedTokenUsesSiteWithMatchingEmailAndBasicAuth() {
        String basic = "Basic " + Base64.getEncoder().encodeToString("person@example.com:secret-token".getBytes(StandardCharsets.UTF_8));
        server.expect(requestTo(SITE + "/rest/api/3/myself")).andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", basic))
                .andRespond(withSuccess("{\"accountId\":\"jira-account\",\"active\":true}", MediaType.APPLICATION_JSON));
        assertEquals("jira-account", client.verify(SITE, CLOUD, JiraTokenType.UNSCOPED, "person@example.com", "secret-token"));
        server.verify();
    }

    @Test
    void scopedTokenUsesGatewayAndDoesNotFollowProviderNextPageUrl() {
        server.expect(requestTo("https://api.atlassian.com/ex/jira/" + CLOUD + "/rest/api/3/project/search?startAt=50&maxResults=50"))
                .andRespond(withSuccess("""
                        {"startAt":50,"maxResults":50,"total":51,"isLast":true,
                        "nextPage":"http://127.0.0.1/private", "values":[
                          {"id":"10001","key":"BADEMO","name":"BA Assistant Demo","projectTypeKey":"software","self":"private-url"}]}
                        """, MediaType.APPLICATION_JSON));
        var page = client.spaces(SITE, CLOUD, JiraTokenType.SCOPED, "person@example.com", "secret-token", 50, 50);
        assertEquals("BADEMO", page.values().getFirst().key());
        assertTrue(page.isLast());
        server.verify();
    }

    @Test
    void mapsInvalidCredentialsWithoutLeakingProviderBody() {
        server.expect(anything()).andRespond(withStatus(HttpStatus.UNAUTHORIZED)
                .body("secret-token provider-details person@example.com"));
        JiraException error = assertThrows(JiraException.class, () ->
                client.verify(SITE, CLOUD, JiraTokenType.UNSCOPED, "person@example.com", "secret-token"));
        assertEquals("JIRA_AUTH_FAILED", error.getCode());
        assertEquals(422, error.getStatus().value());
        assertFalse(error.toString().contains("secret-token"));
        assertFalse(error.toString().contains("provider-details"));
        server.verify();
    }

    @Test
    void mapsRateLimitAndRejectsRedirects() {
        server.expect(anything()).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        server.expect(anything()).andRespond(withStatus(HttpStatus.FOUND).location(java.net.URI.create("https://attacker.example")));
        assertEquals("JIRA_RATE_LIMITED", assertThrows(JiraException.class, () -> client.cloudId(SITE)).getCode());
        assertEquals("JIRA_REDIRECT_REJECTED", assertThrows(JiraException.class, () -> client.cloudId(SITE)).getCode());
        server.verify();
    }

    @Test
    void rejectsMalformedAndInactiveResponses() {
        server.expect(anything()).andRespond(withSuccess("{\"cloudId\":\"invalid/path\"}", MediaType.APPLICATION_JSON));
        server.expect(anything()).andRespond(withSuccess("{\"active\":true}", MediaType.APPLICATION_JSON));
        server.expect(anything()).andRespond(withSuccess("{\"accountId\":\"id\",\"active\":false}", MediaType.APPLICATION_JSON));
        server.expect(anything()).andRespond(withSuccess("{\"values\":[]}", MediaType.APPLICATION_JSON));
        assertEquals("JIRA_INVALID_RESPONSE", assertThrows(JiraException.class, () -> client.cloudId(SITE)).getCode());
        assertEquals("JIRA_INVALID_RESPONSE", assertThrows(JiraException.class,
                () -> client.verify(SITE, CLOUD, JiraTokenType.UNSCOPED, "email", "token")).getCode());
        assertEquals("JIRA_ACCOUNT_INACTIVE", assertThrows(JiraException.class,
                () -> client.verify(SITE, CLOUD, JiraTokenType.UNSCOPED, "email", "token")).getCode());
        assertEquals("JIRA_INVALID_RESPONSE", assertThrows(JiraException.class,
                () -> client.spaces(SITE, CLOUD, JiraTokenType.UNSCOPED, "email", "token", 0, 50)).getCode());
        server.verify();
    }

    @Test
    void siteUrlValidationRejectsUntrustedDestinationsBeforeAnyRequest() {
        assertEquals(SITE, JiraSiteUrl.normalize("https://DEMO.atlassian.net/"));
        for (String url : new String[]{"http://demo.atlassian.net", "https://localhost", "https://127.0.0.1",
                "https://demo.atlassian.net.attacker.com", "https://demo.atlassian.net@attacker.com",
                "https://attacker.com@demo.atlassian.net", "https://demo.atlassian.net:8443",
                "https://demo.atlassian.net/rest/api/3", "https://demo.atlassian.net?target=x",
                "https://demo.atlassian.net/#fragment", "https://demo.atlassian.net./"}) {
            assertEquals("JIRA_INVALID_SITE_URL", assertThrows(JiraException.class, () -> client.cloudId(url)).getCode());
        }
        server.verify();
    }

    @Test
    void issueSearchUsesEnhancedPostEndpointWithNumericProjectAndCursor() {
        server.expect(requestTo(SITE + "/rest/api/3/search/jql"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Basic " + Base64.getEncoder().encodeToString("email:token".getBytes(StandardCharsets.UTF_8))))
                .andExpect(content().json("""
                        {"jql":"project = 10001 ORDER BY created ASC, key ASC","maxResults":100,
                         "fields":["summary","description","issuetype","status","parent","created","updated","project"],
                         "nextPageToken":"cursor-two"}
                        """))
                .andRespond(withSuccess("{\"isLast\":true,\"issues\":[]}", MediaType.APPLICATION_JSON));
        assertTrue(client.issues(SITE, CLOUD, JiraTokenType.UNSCOPED, "email", "token", "10001", "cursor-two").isLast());
        server.verify();
    }

    @Test
    void projectLookupUsesGatewayAndRejectsMismatchedProjectIdentity() {
        server.expect(requestTo("https://api.atlassian.com/ex/jira/" + CLOUD + "/rest/api/3/project/10001"))
                .andRespond(withSuccess("{\"id\":\"10002\",\"key\":\"OTHER\",\"name\":\"Other project\"}", MediaType.APPLICATION_JSON));
        assertEquals("JIRA_INVALID_RESPONSE", assertThrows(JiraException.class,
                () -> client.project(SITE, CLOUD, JiraTokenType.SCOPED, "email", "token", "10001")).getCode());
        assertThrows(JiraException.class, () -> client.issues(SITE, CLOUD, JiraTokenType.UNSCOPED, "email", "token", "10001 OR project = 2", null));
        server.verify();
    }

    @Test
    void nonFinalSearchPageMustHaveCursor() {
        server.expect(anything()).andRespond(withSuccess("{\"isLast\":false,\"issues\":[]}", MediaType.APPLICATION_JSON));
        assertEquals("JIRA_INVALID_RESPONSE", assertThrows(JiraException.class,
                () -> client.issues(SITE, CLOUD, JiraTokenType.UNSCOPED, "email", "token", "10001", null)).getCode());
        server.verify();
    }
}
