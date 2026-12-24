package dev.commercepath.spring.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@WebMvcTest(ProductController.class)
class WebConfigTest {

    @Autowired
    MockMvcTester mvc;

    @MockitoBean
    Catalogue catalogue;

    @BeforeEach
    void stock() {
        given(catalogue.find("RUN-9"))
                .willReturn(Optional.of(new Catalogue.Product("RUN-9", "Trail running shoe", 3_999_00)));
    }

    // region default
    @Test
    void aClientThatSendsNoVersionGetsVersion1() {
        assertThat(mvc.get().uri("/products/RUN-9"))
                .hasStatusOk()
                .bodyJson().hasPath("$.pricePaise").doesNotHavePath("$.price");
    }

    @Test
    void anUnsupportedVersionIs400() {
        assertThat(mvc.get().uri("/products/RUN-9").header("API-Version", "3.0"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .hasContentType("application/problem+json");
    }
    // endregion default

    // region deprecation
    @Test
    void version1ResponsesSayWhenItWillStopWorking() {
        MvcTestResult v1 = mvc.get().uri("/products/RUN-9").header("API-Version", "1.0").exchange();
        MvcTestResult v2 = mvc.get().uri("/products/RUN-9").header("API-Version", "2.0").exchange();

        assertThat(v1).hasHeader("Deprecation", "@1796083200")             // 1 December 2026, in Unix seconds
                .hasHeader("Sunset", "Wed, 30 Jun 2027 00:00:00 GMT")
                .hasHeader("Link", "<https://example.com/docs/api-versions>; rel=\"sunset\"; type=\"text/html\"");
        assertThat(v2).doesNotContainHeader("Deprecation").doesNotContainHeader("Sunset");
    }
    // endregion deprecation
}
