package tech.artadevs.finances.services;

import static java.nio.charset.StandardCharsets.UTF_8;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Mac;
import java.util.Date;
import java.util.function.Function;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import tech.artadevs.finances.models.User;
import tech.artadevs.finances.services.SessionService.State;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.io.DecodingException;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.WeakKeyException;
import jakarta.annotation.PostConstruct;

@Service
public class JwtService {
    /** Changes with the password, so a new one ends every login that was made with the old one */
    private static final String PASSWORD_CLAIM = "pwd";

    /** The account itself, as an email can pass to someone else */
    private static final String USER_CLAIM = "uid";

    private final SessionService sessions;

    @Value("${security.jwt.secret-key}")
    private String secretKey;

    @Value("${security.jwt.expiration-time}")
    private long jwtExpiration;

    public JwtService(SessionService sessions) {
        this.sessions = sessions;
    }

    /** Without a good key the application doesn't start, instead of failing when somebody logs in */
    @PostConstruct
    void checkKey() {
        try {
            getSignInKey();
        } catch (DecodingException | WeakKeyException exception) {
            // Without the cause, which could show a part of the key in the log
            throw new IllegalStateException(
                    "SECRET_KEY has to be 32 random bytes or more. Create one with: openssl rand -hex 32");
        }
    }

    public String extractUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public <T> T extractClaim(String token, Function<Claims, T> claimsResolver) {
        final Claims claims = extractAllClaims(token);
        return claimsResolver.apply(claims);
    }

    /** Logs in: the token is the only one of the account that works from now on */
    public String generateToken(User user) {
        String id = UUID.randomUUID().toString();
        String token = buildToken(id, user);
        sessions.start(user.getId(), id);
        return token;
    }

    public long getExpirationTime() {
        return jwtExpiration;
    }

    private String buildToken(String id, User user) {
        return Jwts
                .builder()
                .id(id)
                .claim(USER_CLAIM, user.getId())
                .claim(PASSWORD_CLAIM, fingerprint(user))
                .subject(user.getUsername())
                .issuedAt(new Date(System.currentTimeMillis()))
                .expiration(new Date(System.currentTimeMillis() + jwtExpiration))
                .signWith(getSignInKey(), Jwts.SIG.HS256)
                .compact();
    }

    /** Also renews the login, which ends after a while without use */
    public State use(String token, User user) {
        // An expired one, or with another signature, does not get past this line
        final Claims claims = extractAllClaims(token);
        final String fingerprint = claims.get(PASSWORD_CLAIM, String.class);
        final boolean isOfTheUser = user.getUsername().equals(claims.getSubject())
                && user.getId().equals(claims.get(USER_CLAIM, Long.class))
                && fingerprint != null
                && MessageDigest.isEqual(fingerprint.getBytes(UTF_8), fingerprint(user).getBytes(UTF_8))
                && claims.getId() != null;
        return isOfTheUser ? sessions.use(user.getId(), claims.getId()) : State.ENDED;
    }

    /** From now on, the token no longer works */
    public void revoke(String token) {
        final Claims claims = extractAllClaims(token);
        final Long userId = claims.get(USER_CLAIM, Long.class);
        if (userId != null && claims.getId() != null)
            sessions.end(userId, claims.getId());
    }

    private String fingerprint(UserDetails userDetails) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(getSignInKey());
            byte[] hash = mac.doFinal(("password:" + userDetails.getPassword()).getBytes(UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(Arrays.copyOf(hash, 16));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private Claims extractAllClaims(String token) {
        return Jwts
                .parser()
                .verifyWith(getSignInKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private SecretKey getSignInKey() {
        byte[] keyBytes = Decoders.BASE64.decode(secretKey);
        return Keys.hmacShaKeyFor(keyBytes);
    }
}
