package dev.commercepath.spring.core;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.context.annotation.Bean;

// region auto-config
/**
 * What a library's auto-configuration looks like. Spring Boot finds this class through the file
 * META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports, and creates a
 * PriceRounding bean only if the application has not defined its own.
 */
@AutoConfiguration
@EnableConfigurationProperties(PriceRoundingAutoConfiguration.RoundingProperties.class)
public class PriceRoundingAutoConfiguration {

    /** Bound from commerce.pricing.* properties, such as commerce.pricing.step-paise=100. */
    @ConfigurationProperties("commerce.pricing")
    public record RoundingProperties(@DefaultValue("100") long stepPaise) {}

    @Bean
    @ConditionalOnMissingBean
    PriceRounding priceRounding(RoundingProperties properties) {
        return new PriceRounding(properties.stepPaise());
    }
}
// endregion auto-config
