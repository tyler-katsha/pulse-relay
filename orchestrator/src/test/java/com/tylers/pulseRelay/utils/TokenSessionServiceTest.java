package com.tylers.pulseRelay.utils;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.Collections;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Token Session Service Unit Tests")
class TokenSessionServiceTest {

    private static final long USER_ID = 42L;
    private static final String FAMILY_ID = "family-123";
    private static final String EXPECTED_KEY = "auth:refresh:42:family-123";
    private static final Duration REFRESH_TTL = Duration.ofDays(7);
    private static final String EXPECTED_TTL_SECONDS = String.valueOf(REFRESH_TTL.getSeconds());

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @InjectMocks
    private TokenSessionService tokenSessionService;

    @BeforeEach
    void setUp() {
        // @PostConstruct is not invoked by Mockito, so initialize the Lua script manually
        tokenSessionService.init();
    }

    @DisplayName("Build Key Formats Correctly")
    @Test
    void buildKeyFormatsCorrectly() {
        assertEquals(EXPECTED_KEY, tokenSessionService.buildKey(USER_ID, FAMILY_ID));
    }

    @DisplayName("Create Token Family Stores Secret And Returns Composite Token")
    @Test
    void createTokenFamilySuccessfully() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        String token = tokenSessionService.createTokenFamily(USER_ID, FAMILY_ID);

        ArgumentCaptor<String> secretCaptor = ArgumentCaptor.captor();
        verify(valueOperations, times(1))
                .set(eq(EXPECTED_KEY), secretCaptor.capture(), eq(REFRESH_TTL));

        String storedSecret = secretCaptor.getValue();
        assertDoesNotThrow(() -> UUID.fromString(storedSecret));
        assertEquals(String.format("%d.%s.%s", USER_ID, FAMILY_ID, storedSecret), token);
    }

    @DisplayName("Rotate Token Successfully")
    @Test
    void rotateTokenSuccessfully() {
        String presentedToken = UUID.randomUUID().toString();
        String expectedRotatedToken = "rotated-secret";

        when(redisTemplate.execute(
                ArgumentMatchers.<RedisScript<String>>any(),
                eq(Collections.singletonList(EXPECTED_KEY)),
                eq(presentedToken),
                anyString(),
                eq(EXPECTED_TTL_SECONDS)
        )).thenReturn(expectedRotatedToken);

        String result = tokenSessionService.rotateToken(USER_ID, FAMILY_ID, presentedToken);

        ArgumentCaptor<String> newSecretCaptor = ArgumentCaptor.captor();
        verify(redisTemplate, times(1)).execute(
                ArgumentMatchers.<RedisScript<String>>any(),
                eq(Collections.singletonList(EXPECTED_KEY)),
                eq(presentedToken),
                newSecretCaptor.capture(),
                eq(EXPECTED_TTL_SECONDS)
        );

        assertEquals(expectedRotatedToken, result);
        assertDoesNotThrow(() -> UUID.fromString(newSecretCaptor.getValue()));
        assertNotEquals(presentedToken, newSecretCaptor.getValue());
    }

    @DisplayName("Rotate Token Throws SecurityException When Session Expired (0)")
    @Test
    void rotateTokenThrowsWhenSessionExpired() {
        String presentedToken = UUID.randomUUID().toString();

        when(redisTemplate.execute(
                ArgumentMatchers.<RedisScript<String>>any(),
                eq(Collections.singletonList(EXPECTED_KEY)),
                eq(presentedToken),
                anyString(),
                eq(EXPECTED_TTL_SECONDS)
        )).thenReturn("0");

        SecurityException ex = assertThrows(
                SecurityException.class,
                () -> tokenSessionService.rotateToken(USER_ID, FAMILY_ID, presentedToken)
        );

        assertEquals("Session expired or invalid. Please re-authenticate.", ex.getMessage());
    }

    @DisplayName("Rotate Token Throws SecurityException When Token Reuse Detected (-1)")
    @Test
    void rotateTokenThrowsWhenTokenReuseDetected() {
        String presentedToken = UUID.randomUUID().toString();

        when(redisTemplate.execute(
                ArgumentMatchers.<RedisScript<String>>any(),
                eq(Collections.singletonList(EXPECTED_KEY)),
                eq(presentedToken),
                anyString(),
                eq(EXPECTED_TTL_SECONDS)
        )).thenReturn("-1");

        SecurityException ex = assertThrows(
                SecurityException.class,
                () -> tokenSessionService.rotateToken(USER_ID, FAMILY_ID, presentedToken)
        );

        assertEquals("Security breach detected. All active sessions invalidated.", ex.getMessage());
    }

    @DisplayName("Rotate Token Throws SecurityException When Redis Returns Null")
    @Test
    void rotateTokenThrowsWhenResultIsNull() {
        String presentedToken = UUID.randomUUID().toString();

        when(redisTemplate.execute(
                ArgumentMatchers.<RedisScript<String>>any(),
                eq(Collections.singletonList(EXPECTED_KEY)),
                eq(presentedToken),
                anyString(),
                eq(EXPECTED_TTL_SECONDS)
        )).thenReturn(null);

        SecurityException ex = assertThrows(
                SecurityException.class,
                () -> tokenSessionService.rotateToken(USER_ID, FAMILY_ID, presentedToken)
        );

        assertEquals("Session expired or invalid. Please re-authenticate.", ex.getMessage());
    }

    @DisplayName("Revoke Session Deletes Redis Key")
    @Test
    void revokeSessionDeletesKey() {
        tokenSessionService.revokeSession(USER_ID, FAMILY_ID);

        verify(redisTemplate, times(1)).delete(EXPECTED_KEY);
    }
}