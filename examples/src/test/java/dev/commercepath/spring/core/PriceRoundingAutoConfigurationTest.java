package dev.commercepath.spring.core;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.annotation.ImportCandidates;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class PriceRoundingAutoConfigurationTest {

    // region runner
    /** Starts a small application context for each test, with only this auto-configuration. */
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(PriceRoundingAutoConfiguration.class));

    @Test
    void createsADefaultRoundingToTheNearestRupee() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(PriceRounding.class);
            assertThat(context.getBean(PriceRounding.class).round(3_999_50L)).isEqualTo(4_000_00L);
        });
    }

    @Test
    void aPropertyChangesTheStep() {
        runner.withPropertyValues("commerce.pricing.step-paise=1").run(context ->
                assertThat(context.getBean(PriceRounding.class).round(3_999_50L)).isEqualTo(3_999_50L));
    }

    @Configuration(proxyBeanMethods = false)
    static class OwnRounding {
        @Bean
        PriceRounding fiveRupeeSteps() {
            return new PriceRounding(500);
        }
    }

    @Test
    void theApplicationsOwnBeanWinsAndTheDefaultBacksAway() {
        runner.withUserConfiguration(OwnRounding.class).run(context -> {
            assertThat(context).hasSingleBean(PriceRounding.class);
            assertThat(context.getBean(PriceRounding.class).stepPaise()).isEqualTo(500);
        });
    }
    // endregion runner

    @Test
    void anInvalidPropertyStopsTheContextFromStarting() {
        runner.withPropertyValues("commerce.pricing.step-paise=0").run(context ->
                assertThat(context).hasFailed());
    }

    // region imports
    @Test
    void theImportsFileRegistersTheAutoConfiguration() {
        var candidates = ImportCandidates.load(AutoConfiguration.class, getClass().getClassLoader());

        assertThat(candidates.getCandidates()).contains(PriceRoundingAutoConfiguration.class.getName());
    }
    // endregion imports
}
