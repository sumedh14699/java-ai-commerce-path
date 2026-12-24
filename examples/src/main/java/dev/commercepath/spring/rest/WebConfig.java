package dev.commercepath.spring.rest;

import java.net.URI;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.accept.StandardApiVersionDeprecationHandler;
import org.springframework.web.servlet.config.annotation.ApiVersionConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

// region versioning
@Configuration(proxyBeanMethods = false)
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void configureApiVersioning(ApiVersionConfigurer configurer) {
        StandardApiVersionDeprecationHandler deprecations = new StandardApiVersionDeprecationHandler();
        deprecations.configureVersion("1.0")
                .setDeprecationDate(ZonedDateTime.of(2026, 12, 1, 0, 0, 0, 0, ZoneOffset.UTC))
                .setSunsetDate(ZonedDateTime.of(2027, 6, 30, 0, 0, 0, 0, ZoneOffset.UTC))
                .setSunsetLink(URI.create("https://example.com/docs/api-versions"));

        configurer.useRequestHeader("API-Version")
                .addSupportedVersions("1.0", "2.0")
                .setDefaultVersion("1.0")   // clients written before versioning send no header: keep their format
                .setDeprecationHandler(deprecations);
    }
}
// endregion versioning
