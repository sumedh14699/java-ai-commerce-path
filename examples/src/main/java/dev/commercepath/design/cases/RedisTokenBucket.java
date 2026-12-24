package dev.commercepath.design.cases;

import java.time.Duration;
import java.util.List;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** One rate limit per client, shared by every instance of the service, kept in Redis. */
public final class RedisTokenBucket {

    // region script
    static final String SCRIPT = """
            -- KEYS[1]: one client's bucket. ARGV[1]: capacity. ARGV[2]: tokens added per second.
            local capacity = tonumber(ARGV[1])
            local per_second = tonumber(ARGV[2])
            local time = redis.call('TIME')            -- Redis's clock: the same for every instance
            local now = tonumber(time[1]) * 1000 + math.floor(tonumber(time[2]) / 1000)
            local saved = redis.call('HMGET', KEYS[1], 'tokens', 'at')
            local tokens = tonumber(saved[1]) or capacity
            local at = tonumber(saved[2]) or now
            tokens = math.min(capacity, tokens + (now - at) / 1000 * per_second)
            local allowed = 0
            local wait_ms = 0
            if tokens >= 1 then
              tokens = tokens - 1
              allowed = 1
            else
              wait_ms = math.ceil((1 - tokens) / per_second * 1000)
            end
            redis.call('HSET', KEYS[1], 'tokens', tostring(tokens), 'at', tostring(now))
            redis.call('PEXPIRE', KEYS[1], math.ceil(capacity / per_second * 1000))   -- full again by then
            return {allowed, wait_ms}                  -- whole numbers: a Lua number loses its decimals on the way out
            """;
    // endregion script

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static final RedisScript<List<Long>> TOKEN_BUCKET = (RedisScript) RedisScript.of(SCRIPT, List.class);

    // region decision
    public record Decision(boolean allowed, Duration retryAfter) {

        /** The answer to a refused request: 429, and how many whole seconds to wait before trying again. */
        public ResponseEntity<Void> refusal() {
            long seconds = Math.max(1, (retryAfter.toMillis() + 999) / 1000);   // Retry-After takes whole seconds
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .header(HttpHeaders.RETRY_AFTER, Long.toString(seconds))
                    .build();
        }
    }
    // endregion decision

    private final StringRedisTemplate redis;
    private final int capacity;
    private final double perSecond;
    private final boolean allowWhenRedisIsDown;

    public RedisTokenBucket(StringRedisTemplate redis, int capacity, double perSecond, boolean allowWhenRedisIsDown) {
        this.redis = redis;
        this.capacity = capacity;
        this.perSecond = perSecond;
        this.allowWhenRedisIsDown = allowWhenRedisIsDown;
    }

    // region decide
    public Decision tryAcquire(String clientId) {
        try {
            List<Long> result = redis.execute(TOKEN_BUCKET, List.of("rate:" + clientId),
                    Integer.toString(capacity), Double.toString(perSecond));
            return new Decision(result.get(0) == 1L, Duration.ofMillis(result.get(1)));
        } catch (RedisConnectionFailureException | QueryTimeoutException redisIsDown) {
            // A choice, not a default: open keeps the shop working with no limit; closed refuses everyone.
            return new Decision(allowWhenRedisIsDown, Duration.ofSeconds(1));
        }
    }
    // endregion decide
}
