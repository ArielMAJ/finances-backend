package tech.artadevs.finances.services;

import java.time.Duration;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

/**
 * Which login of each account works. The token says who it is and when it ends for good, and this says if it still
 * counts: there is one for each account, so a new login ends the one before, and it ends by itself without use.
 */
@Service
public class SessionService {
    public enum State {
        ACTIVE, ENDED, REPLACED
    }

    /** Checks and renews in one operation, so that two requests at the same time don't bring back what ended */
    private static final RedisScript<Long> USE = RedisScript.of("""
            local current = redis.call('GET', KEYS[1])
            if not current then return 0 end
            if current ~= ARGV[1] then return 2 end
            redis.call('PEXPIRE', KEYS[1], ARGV[2])
            return 1
            """, Long.class);

    private static final RedisScript<Long> END = RedisScript.of("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then return redis.call('DEL', KEYS[1]) end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;
    private final Duration idleTime;

    public SessionService(StringRedisTemplate redis, @Value("${security.session.idle-time}") Duration idleTime) {
        this.redis = redis;
        this.idleTime = idleTime;
    }

    /** Ends the one that the account had */
    public void start(Long userId, String tokenId) {
        redis.opsForValue().set(key(userId), tokenId, idleTime);
    }

    public State use(Long userId, String tokenId) {
        Long state = redis.execute(USE, List.of(key(userId)), tokenId, String.valueOf(idleTime.toMillis()));
        if (state == 1)
            return State.ACTIVE;
        return state == 2 ? State.REPLACED : State.ENDED;
    }

    /** Only if it is still this one, so that an old token can't end a new login */
    public void end(Long userId, String tokenId) {
        redis.execute(END, List.of(key(userId)), tokenId);
    }

    public void endAll(Long userId) {
        redis.delete(key(userId));
    }

    static String key(Long userId) {
        return "finances:session:" + userId;
    }
}
