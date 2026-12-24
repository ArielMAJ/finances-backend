package tech.artadevs.finances.services;

import static java.nio.charset.StandardCharsets.UTF_8;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Mac;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Expiry;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

@Service
public class JwtService {
    /** Changes with the password, so a new one ends every login that was made with the old one */
    private static final String PASSWORD_CLAIM = "pwd";

    /** The tokens of who logged out, until they would expire. In memory, so a restart forgets them */
    private final Cache<String, Instant> revoked = Caffeine.newBuilder()
            .maximumSize(100_000)
            .expireAfter(Expiry.creating((String id, Instant until) -> Duration.between(Instant.now(), until)))
            .build();

    @Value("${security.jwt.secret-key}")
    private String secretKey;

    @Value("${security.jwt.expiration-time}")
    private long jwtExpiration;

    public String extractUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public <T> T extractClaim(String token, Function<Claims, T> claimsResolver) {
        final Claims claims = extractAllClaims(token);
        return claimsResolver.apply(claims);
    }

    public String generateToken(UserDetails userDetails) {
        return generateToken(new HashMap<>(), userDetails);
    }

    public String generateToken(Map<String, Object> extraClaims, UserDetails userDetails) {
        return buildToken(extraClaims, userDetails, jwtExpiration);
    }

    public long getExpirationTime() {
        return jwtExpiration;
    }

    private String buildToken(
            Map<String, Object> extraClaims,
            UserDetails userDetails,
            long expiration
    ) {
        return Jwts
                .builder()
                .claims(extraClaims)
                .id(UUID.randomUUID().toString())
                .claim(PASSWORD_CLAIM, fingerprint(userDetails))
                .subject(userDetails.getUsername())
                .issuedAt(new Date(System.currentTimeMillis()))
                .expiration(new Date(System.currentTimeMillis() + expiration))
                .signWith(getSignInKey(), Jwts.SIG.HS256)
                .compact();
    }

    public boolean isTokenValid(String token, UserDetails userDetails) {
        // An expired one, or with another signature, does not get past this line
        final Claims claims = extractAllClaims(token);
        final String fingerprint = claims.get(PASSWORD_CLAIM, String.class);
        return userDetails.getUsername().equals(claims.getSubject())
                && fingerprint != null
                && MessageDigest.isEqual(fingerprint.getBytes(UTF_8), fingerprint(userDetails).getBytes(UTF_8))
                && claims.getId() != null
                && revoked.getIfPresent(claims.getId()) == null;
    }

    /** From now on, the token no longer works */
    public void revoke(String token) {
        final Claims claims = extractAllClaims(token);
        if (claims.getId() != null)
            revoked.put(claims.getId(), claims.getExpiration().toInstant());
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
