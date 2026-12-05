package com.workspaceba.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
public class SupabaseAuthConfig {

    @Bean
    public RestClient supabaseAuthRestClient(
            RestClient.Builder builder,
            @Value("${app.supabase.url}") String url,
            @Value("${app.supabase.publishable-key}") String publishableKey) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(10));
        return builder.clone()
                .baseUrl(url.replaceAll("/+$", "") + "/auth/v1")
                .requestFactory(factory)
                .defaultHeader("apikey", publishableKey)
                .build();
    }
}
