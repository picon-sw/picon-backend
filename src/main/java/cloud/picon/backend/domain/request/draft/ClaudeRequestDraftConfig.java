package cloud.picon.backend.domain.request.draft;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ClaudeRequestDraftProperties.class)
class ClaudeRequestDraftConfig {

    @Bean
    ClaudeRequestDraftClient claudeRequestDraftClient(ClaudeRequestDraftProperties properties) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(properties.connectTimeout());
        factory.setReadTimeout(properties.readTimeout());
        var client = RestClient.builder()
                .baseUrl(properties.baseUrl().toString())
                .requestFactory(factory)
                .build();
        return new ClaudeRequestDraftClient(client, properties);
    }
}
