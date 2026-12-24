package dev.commercepath.spring.security;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

// region advice
/**
 * A refused @PreAuthorize throws AccessDeniedException inside the controller call, so Spring MVC's exception
 * handlers see it before Spring Security does. A catch-all @ExceptionHandler(Exception.class) would turn it
 * into a 500. This advice runs first and throws it again, so Spring Security answers 401 or 403, exactly as it
 * does when a URL rule refuses the request.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class AccessDeniedAdvice {

    @ExceptionHandler
    void handBackToSpringSecurity(AccessDeniedException refused) {
        throw refused;
    }
}
// endregion advice
