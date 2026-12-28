package com.tylers.pulseRelay.utils;

import com.tylers.pulseRelay.enums.Role;
import com.tylers.pulseRelay.models.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.security.Key;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

@Component
public class JwtHelper {

    @Value("${jwt.secret.key}")
    private String secretKey;

    @Value("${jwt.expiration-milliseconds}")
    private long jwtExpiration;

    public String generateToken(User user) {

        var now = Instant.now();
        var expiration = now.plusMillis(jwtExpiration);

        Map<String, Object> claims = new HashMap<>();
        claims.put("userId",user.getId());
        claims.put("publicId",user.getPublicId());
        claims.put("role",user.getRole());

        return Jwts.builder()
                .claims(claims)
                .subject(user.getEmail())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiration))
                .signWith(getKey())
                .compact();
    }

    public String generateToken(User user, Duration duration) {

        Instant now = Instant.now();
        Instant expiration = now.plus(duration);

        Map<String, Object> claims = new HashMap<>();
        claims.put("userId",user.getId());
        claims.put("publicId",user.getPublicId());
        claims.put("role",user.getRole());

        return Jwts.builder()
                .claims(claims)
                .subject(user.getEmail())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiration))
                .signWith(getKey())
                .compact();
    }

    private Key getKey() {
        byte[] keyBytes = Decoders.BASE64.decode(secretKey);
        return Keys.hmacShaKeyFor(keyBytes);
    }

    public String extractUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }
    public long extractUserId(String token) {
        final Claims claims = extractAllClaims(token);
        return claims.get("userId",Long.class);
    }
    public Role extractRole(String token) {
        final Claims claims = extractAllClaims(token);
        return claims.get("role", Role.class);
    }
    public String extractPublicId(String token) {
        final Claims claims = extractAllClaims(token);
        return claims.get("publicId",String.class);
    }
    private <T> T extractClaim(String token, Function<Claims,T> claimsResolver){
        final Claims claims = extractAllClaims(token);
        return claimsResolver.apply(claims);
    }

    private Claims extractAllClaims(String token){
        return Jwts.parser()
                .verifyWith((SecretKey) getKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public boolean validateToken(String token, UserDetails userDetails) throws ExpiredJwtException {
        final String username = extractUsername(token);
        return (username.equals(userDetails.getUsername()) && !isTokenExpired(token));
    }

    private Date extractExpiration(String token) {
        return extractClaim(token,Claims::getExpiration);
    }

    private boolean isTokenExpired(String token) {
        return extractExpiration(token).before(new Date());
    }


}
