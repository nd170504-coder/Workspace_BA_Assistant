package com.workspaceba.integration.jira;

import com.workspaceba.exception.JiraException;
import org.springframework.http.HttpStatus;
import java.net.URI;
import java.util.Locale;

public final class JiraSiteUrl {
    private JiraSiteUrl() {}

    public static String normalize(String value) {
        try {
            URI uri = URI.create(value.strip());
            String host = uri.getHost();
            if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null
                    || !host.toLowerCase(Locale.ROOT).matches("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.atlassian\\.net")
                    || uri.getRawUserInfo() != null || uri.getPort() != -1
                    || uri.getRawQuery() != null || uri.getRawFragment() != null
                    || !(uri.getRawPath().isEmpty() || "/".equals(uri.getRawPath()))) {
                throw new IllegalArgumentException();
            }
            return "https://" + host.toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new JiraException(HttpStatus.BAD_REQUEST, "JIRA_INVALID_SITE_URL",
                    "Use a Jira Cloud root URL such as https://your-team.atlassian.net, without a path, port or query.");
        }
    }
}
