package io.github.cansuukorkmmaz.shopsense.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.info.License;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(info = @Info(
        title = "ShopSense API",
        version = "1.0.0",
        description = "E-commerce backend (users, catalogue, cart, orders) with personalised recommendations "
                + "from the hybrid-recommendation-engine microservice. Sign in via /api/auth/login, then "
                + "click Authorize and paste the access token.",
        license = @License(name = "MIT")))
@SecurityScheme(name = "bearerAuth", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
public class OpenApiConfig {
}
