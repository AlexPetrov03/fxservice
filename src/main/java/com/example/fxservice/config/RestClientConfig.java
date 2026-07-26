package com.example.fxservice.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Builds the {@link RestClient} used to call the external FX provider, with
 * explicit connect and read timeouts so a slow or unresponsive provider fails
 * fast instead of hanging request threads.
 */
@Configuration
@EnableConfigurationProperties(FxProperties.class)
public class RestClientConfig {

    @Bean
    public RestClient fxRestClient(FxProperties properties) {
        FxProperties.Provider provider = properties.provider();

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout((int) provider.connectTimeout().toMillis());
        requestFactory.setReadTimeout((int) provider.readTimeout().toMillis());

        return RestClient.builder()
                .baseUrl(provider.baseUrl())
                .requestFactory(requestFactory)
                .build();
    }
}