package dev.commercepath.cloud.gcp;

import org.springframework.boot.availability.ApplicationAvailability;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

// region probe
/**
 * For Cloud Run's HTTP startup probe. Spring Boot marks the application
 * ready only after every ApplicationRunner and CommandLineRunner is done.
 */
@RestController
public class StartupProbe {

    private final ApplicationAvailability availability;

    public StartupProbe(ApplicationAvailability availability) {
        this.availability = availability;
    }

    @GetMapping("/startup")
    public ResponseEntity<Void> startup() {
        boolean ready = availability.getReadinessState()
                == ReadinessState.ACCEPTING_TRAFFIC;
        return ResponseEntity.status(ready ? 200 : 503).build();
    }
}
// endregion probe
