package com.workspaceba.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SwaggerDocumentationTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void swaggerUiAndConfigurationArePublic() throws Exception {
        mvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", containsString("/swagger-ui/index.html")));
        mvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Swagger UI")));
        mvc.perform(get("/v3/api-docs/swagger-config"))
                .andExpect(status().isOk());
    }

    @Test
    void documentsSeparateBearerAndCsrfAuthentication() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.components.securitySchemes.csrfToken.name").value("X-XSRF-TOKEN"))
                .andExpect(jsonPath("$.paths['/api/auth/csrf'].get.security").isEmpty())
                .andExpect(jsonPath("$.paths['/api/auth/login'].post.security[0].csrfToken").isArray())
                .andExpect(jsonPath("$.paths['/api/auth/login'].post.security[0].bearerAuth").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/users/me'].get.security[0].bearerAuth").isArray())
                .andExpect(jsonPath("$.paths['/api/workspaces'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['/api/workspaces'].post.security[0].bearerAuth").isArray())
                .andExpect(jsonPath("$.paths['/api/workspaces'].get.security[0].bearerAuth").isArray())
                .andExpect(jsonPath("$.paths['/api/workspaces/{id}'].get.security[0].bearerAuth").isArray())
                .andExpect(jsonPath("$.paths['/api/workspaces/{id}'].patch.security[0].bearerAuth").isArray())
                .andExpect(jsonPath("$.paths['/api/workspaces'].post.parameters").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/workspaces/{workspaceId}/jira-connection'].put.security[0].bearerAuth").isArray())
                .andExpect(jsonPath("$.paths['/api/workspaces/{workspaceId}/jira-connection'].get.security[0].bearerAuth").isArray())
                .andExpect(jsonPath("$.paths['/api/workspaces/{workspaceId}/jira-connection'].delete.security[0].bearerAuth").isArray())
                .andExpect(jsonPath("$.paths['/api/workspaces/{workspaceId}/jira-connection/spaces'].get.security[0].bearerAuth").isArray())
                .andExpect(jsonPath("$.components.schemas.JiraConnectRequest.properties.apiToken.writeOnly").value(true))
                .andExpect(jsonPath("$.components.schemas.JiraConnectionResponse.properties.apiToken").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.JiraConnectionResponse.properties.encryptedApiToken").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/workspaces/{workspaceId}/jira-projects/selection'].put.security[0].bearerAuth").isArray())
                .andExpect(jsonPath("$.paths['/api/workspaces/{workspaceId}/jira-projects'].get.security[0].bearerAuth").isArray())
                .andExpect(jsonPath("$.paths['/api/workspaces/{workspaceId}/jira-projects/sync'].post.security[0].bearerAuth").isArray())
                .andExpect(jsonPath("$.paths['/api/workspaces/{workspaceId}/jira-projects/{projectId}/issues'].get.security[0].bearerAuth").isArray())
                .andExpect(jsonPath("$.paths['/api/auth/refresh'].post.parameters").doesNotExist());
    }
}
