package dev.commercepath.cloud.gcp;

import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * A small Cloud Run service: Pub/Sub pushes stock changes to it, and it keeps the search index's stock levels
 * current. The settings below are what Cloud Run's container contract asks of a Spring Boot service.
 */
@SpringBootApplication
public class StockEventsApp {

    // region cloud-run
    /** Cloud Run's rules, in the property names Spring Boot reads. */
    static final Map<String, Object> CLOUD_RUN = Map.of(
            // Cloud Run sends requests to the port in $PORT. Spring
            // Boot reads server.port, not PORT, so map one to the other.
            "server.port", "${PORT:8080}",
            // After SIGTERM, Cloud Run waits 10 seconds, then kills
            // the container. Spring Boot would wait up to 30 seconds.
            "spring.lifecycle.timeout-per-shutdown-phase", "8s",
            // gcloud's default: at most 80 requests at once per vCPU.
            // Tomcat's own default is 200 threads.
            "server.tomcat.threads.max", "80");

    /** The application with those settings as defaults. */
    public static SpringApplication application() {
        SpringApplication app = new SpringApplication(StockEventsApp.class);
        app.setDefaultProperties(CLOUD_RUN);
        return app;
    }

    public static void main(String[] args) {
        application().run(args);
    }
    // endregion cloud-run
}
