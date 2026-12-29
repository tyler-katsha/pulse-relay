package com.tylers.pulseRelay.utils;

import com.tylers.pulseRelay.annotation.RateLimited;
import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.distributed.BucketProxy;
import io.github.bucket4j.distributed.proxy.ProxyManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("API Rate Limiting Service Unit Tests")
class ApiRateLimitingServiceTest {


    @Mock
    private ProxyManager<String> proxyManager;

    @Mock
    private BucketProxy bucket;

    @InjectMocks
    private ApiRateLimitingService rateLimitingService;

    @Test
    void consumeSuccessfully() {
        String key = "127.0.0.1#AuthController.login";
        RateLimited config = mock(RateLimited.class);
        when(config.capacity()).thenReturn(10L);
        when(config.tokens()).thenReturn(10L);
        when(config.duration()).thenReturn(1L);
        when(config.unit()).thenReturn(ChronoUnit.MINUTES);

        ConsumptionProbe expectedProbe = ConsumptionProbe.consumed(9L, 0L);

        when(proxyManager.getProxy(eq(key), any())).thenReturn(bucket);
        when(bucket.tryConsumeAndReturnRemaining(1)).thenReturn(expectedProbe);

        ConsumptionProbe actual = rateLimitingService.consume(key, config);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Supplier<BucketConfiguration>> configCaptor = ArgumentCaptor.captor();
        verify(proxyManager, times(1)).getProxy(eq(key), configCaptor.capture());
        verify(bucket, times(1)).tryConsumeAndReturnRemaining(1);

        BucketConfiguration builtConfig = configCaptor.getValue().get();
        assertEquals(1, builtConfig.getBandwidths().length);
        assertEquals(10L, builtConfig.getBandwidths()[0].getCapacity());
        assertEquals(Duration.ofMinutes(1).toNanos(), builtConfig.getBandwidths()[0].getRefillPeriodNanos());
        assertTrue(actual.isConsumed());
        assertEquals(9L, actual.getRemainingTokens());
    }
}