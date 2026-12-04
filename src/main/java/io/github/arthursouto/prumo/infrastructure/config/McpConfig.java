package io.github.arthursouto.prumo.infrastructure.config;



import io.github.arthursouto.prumo.infrastructure.adapter.in.mcp.McpCaller;
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper;
import io.modelcontextprotocol.server.transport.DefaultServerTransportSecurityValidator;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStatelessServerTransport;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

@Configuration
public class McpConfig {

    @Bean
    WebMvcStatelessServerTransport webMvcStatelessServerTransport(
            JsonMapper jsonMapper,
            @Value("${spring.ai.mcp.server.streamable-http.mcp-endpoint:/mcp}") String endpoint,
            @Value("${app.mcp.allowed-origins:http://localhost:3000,http://localhost:7300}") List<String> allowedOrigins) {
        return WebMvcStatelessServerTransport.builder()
                .jsonMapper(new JacksonMcpJsonMapper(jsonMapper))
                .messageEndpoint(endpoint)
                .contextExtractor(McpCaller.extractor())
                .securityValidator(DefaultServerTransportSecurityValidator.builder()
                        .allowedOrigins(allowedOrigins)
                        .build())
                .build();
    }
}
