package com.tylers.pulseRelay.utils;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Collections;
import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class TokenSessionService {

    private final static Duration REFRESH_TTL = Duration.ofDays(7);

    private final StringRedisTemplate redisTemplate;
    private RedisScript<Object> rotateRefreshTokenScript;

    @PostConstruct
    public void init(){
        rotateRefreshTokenScript = RedisScript.of(new ClassPathResource("scripts/rotate-refresh-token.lua"),Object.class);
    }

    public String buildKey(long userId,String familyId) {
        return String.format("auth:refresh:%d:%s",userId,familyId);
    }

    public String createTokenFamily(long userId,String familyId) {
        String refreshToken = UUID.randomUUID().toString();
        redisTemplate.opsForValue().set(buildKey(userId,familyId),refreshToken,REFRESH_TTL);

        return String.format("%d.%s.%s",userId,familyId,refreshToken);
    }

    public String rotateToken(long userId,String familyId, String presentedToken) {
        var key = buildKey(userId,familyId);

        var newSecret = UUID.randomUUID().toString();

        var ttlSeconds = REFRESH_TTL.getSeconds();

        Object result = redisTemplate.execute(rotateRefreshTokenScript, Collections.singletonList(key),presentedToken,newSecret,String.valueOf(ttlSeconds));

        if(result instanceof Long status){

            // Session expired or already logged out
            if(status == 0){
                throw new SecurityException("Session expired or invalid. Please re-authenticate.");
            }

            // Token Reuse
            if(status == -1){
                log.warn("ALERT: Refresh token reuse detected for user {}! Session family {} revoked.", userId, familyId);
                throw new SecurityException("Security breach detected. All active sessions invalidated.");
            }

        }

        if(result == null){
            throw new SecurityException("Session expired or invalid. Please re-authenticate.");
        }

        return result.toString();
    }

    public void revokeSession(long userId,String familyId) {
        redisTemplate.delete(buildKey(userId,familyId));
    }

}
