package io.github.cansuukorkmmaz.shopsense.recommendation;

import java.net.http.HttpClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
class RecommenderClientConfig {

    @Bean
    RestClient recommenderRestClient(RestClient.Builder builder, RecommenderProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout())
                .version(HttpClient.Version.HTTP_1_1)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.readTimeout());

        RestClient.Builder configured = builder.clone()
                .baseUrl(properties.baseUrl().toString())
                .requestFactory(requestFactory);
        if (properties.apiKey() != null && !properties.apiKey().isBlank()) {
            configured.defaultHeader("X-API-Key", properties.apiKey());
        }
        return configured.build();
    }
}
