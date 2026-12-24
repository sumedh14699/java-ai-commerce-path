package dev.commercepath.spring.security;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

// region shop
/**
 * Starts Spring MVC and Spring Security with the given classes, and no web server for the API. The settings
 * point at TestTokens' JWK set on a local port, so the real decoder fetches real keys on every test.
 */
final class TestShop implements AutoCloseable {

    private final AnnotationConfigWebApplicationContext context;
    final MockMvcTester mvc;

    private TestShop(AnnotationConfigWebApplicationContext context, MockMvcTester mvc) {
        this.context = context;
        this.mvc = mvc;
    }

    static TestShop start(Class<?>... components) {
        AnnotationConfigWebApplicationContext context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(WebSetup.class);
        context.register(components);
        context.refresh();
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        return new TestShop(context, MockMvcTester.create(mockMvc));
    }

    MvcTestResult get(String uri, String token) {
        return mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
    }

    MvcTestResult post(String uri, String token) {
        return mvc.post().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
    }

    @Override
    public void close() {
        context.close();
    }

    /** What Spring Boot would set up: Spring MVC, the settings and the data. */
    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    static class WebSetup {

        @Bean
        TokenSettings tokenSettings() {
            return new TokenSettings(TestTokens.ISSUER, TestTokens.AUDIENCE, TestTokens.jwksUri());
        }

        @Bean
        OrderBook orderBook() {
            return new OrderBook(
                    new PlacedOrder("ord-1", "c-42", 4_397_00, "PLACED"),
                    new PlacedOrder("ord-2", "c-77", 1_299_00, "PLACED"));
        }
    }
}
// endregion shop
