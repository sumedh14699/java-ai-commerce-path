package dev.commercepath.capstone.deploy;

import java.io.PrintStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.IntConsumer;
import java.util.function.Predicate;

/**
 * Checks the capstone's settings before Spring starts. The web service and the worker pool run the same image with
 * different roles, and each role needs different settings. A problem names the setting and the rule it breaks, and
 * never prints the value, because the value may be a password or a key.
 */
public final class StartupCheck {

    private StartupCheck() {
    }

    // region settings
    /** One image, two roles: the API and agent, or the outbox relay. */
    public enum Role { WEB, WORKER }

    record Setting(String name, Set<Role> roles, String rule,
            Predicate<String> valid) {
    }

    private static final Set<Role> BOTH = EnumSet.allOf(Role.class);
    private static final Set<Role> WEB = EnumSet.of(Role.WEB);
    private static final Set<Role> WORKER = EnumSet.of(Role.WORKER);

    static final List<Setting> SETTINGS = List.of(
            new Setting("DB_URL", BOTH, "must start with jdbc:postgresql://",
                    v -> v.startsWith("jdbc:postgresql://")),
            new Setting("DB_USER", BOTH, "is blank", v -> !v.isBlank()),
            new Setting("DB_PASSWORD", BOTH, "is blank", v -> !v.isBlank()),
            new Setting("REDIS_HOST", WEB, "is blank", v -> !v.isBlank()),
            new Setting("JWT_ISSUER", WEB, "must be an https:// URL",
                    v -> v.startsWith("https://")),
            new Setting("ANTHROPIC_API_KEY", WEB, "is blank",
                    v -> !v.isBlank()),
            new Setting("AGENT_DAILY_LIMIT_USD", WEB,
                    "must be a number above 0 and at most 50",
                    StartupCheck::sensibleLimit),
            new Setting("KAFKA_SERVERS", WORKER,
                    "must be host:port, separated by commas",
                    StartupCheck::hostPorts));
    // endregion settings

    // region check
    /** One line per problem, naming the setting. Never the value. */
    public static List<String> problems(Role role, Map<String, String> env) {
        List<String> problems = new ArrayList<>();
        for (Setting setting : SETTINGS) {
            if (!setting.roles().contains(role)) {
                continue;
            }
            String value = env.get(setting.name());
            if (value == null || value.isEmpty()) {
                problems.add(setting.name() + " is not set");
            } else if (!value.equals(value.strip())) {
                // Often a secret saved with echo, which adds a line break.
                problems.add(setting.name()
                        + " starts or ends with a space or a line break");
            } else if (!setting.valid().test(value)) {
                problems.add(setting.name() + " " + setting.rule());
            }
        }
        return problems;
    }
    // endregion check

    // region launch
    /**
     * The capstone's main method calls this. A bad setting ends the process
     * with status 1 before Spring starts and before the port opens, so the
     * startup probe fails and the revision never gets traffic.
     */
    public static void launch(Map<String, String> env, PrintStream err,
            Runnable startSpring, IntConsumer exit) {
        Role role = role(env.get("APP_ROLE"));
        List<String> problems = role == null
                ? List.of("APP_ROLE must be web or worker")
                : problems(role, env);
        if (!problems.isEmpty()) {
            problems.forEach(p -> err.println("Startup check: " + p));
            exit.accept(1);
            return;
        }
        startSpring.run();
    }
    // endregion launch

    static Role role(String value) {
        if (value == null) {
            return null;
        }
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "web" -> Role.WEB;
            case "worker" -> Role.WORKER;
            default -> null;
        };
    }

    private static boolean sensibleLimit(String value) {
        try {
            BigDecimal limit = new BigDecimal(value);
            return limit.signum() > 0 && limit.compareTo(BigDecimal.valueOf(50)) <= 0;
        } catch (NumberFormatException notANumber) {
            return false;
        }
    }

    private static boolean hostPorts(String value) {
        for (String server : value.split(",", -1)) {
            int colon = server.lastIndexOf(':');
            if (colon < 1 || !server.substring(colon + 1).matches("[0-9]{1,5}")) {
                return false;
            }
        }
        return true;
    }
}
