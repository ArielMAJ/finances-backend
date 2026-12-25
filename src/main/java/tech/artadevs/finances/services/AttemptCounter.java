package tech.artadevs.finances.services;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

/** Counts something for a while, for every instance of the application */
@Component
public class AttemptCounter {
    /** The time counts from the first one */
    private static final RedisScript<Long> ADD = RedisScript.of("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[1]) end
            return count
            """, Long.class);

    private static final RedisScript<Long> TAKE_BACK = RedisScript.of("""
            if redis.call('EXISTS', KEYS[1]) == 1 then return redis.call('DECR', KEYS[1]) end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;

    public AttemptCounter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** Counts one more and answers how many there are, in one operation */
    public long add(String name, Duration window) {
        return redis.execute(ADD, List.of(key(name)), String.valueOf(window.toMillis()));
    }

    public void takeBack(String name) {
        redis.execute(TAKE_BACK, List.of(key(name)));
    }

    public void reset(String name) {
        redis.delete(key(name));
    }

    /** The names have emails and addresses, which don't need to be readable there */
    private String key(String name) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(name.getBytes(UTF_8));
            return "finances:attempts:" + HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
