package com.tylers.pulseRelay.utils;

import com.tylers.pulseRelay.annotation.RateLimited;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.distributed.BucketProxy;
import io.github.bucket4j.distributed.proxy.ProxyManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;

@Service
@RequiredArgsConstructor
public class ApiRateLimitingService {

    private final ProxyManager<String> proxyManager;

    public ConsumptionProbe consume(String key, RateLimited config) {
        Bucket bucket = proxyManager.getProxy(key, () -> buildConfig(config));
        return bucket.tryConsumeAndReturnRemaining(1);
    }

    private BucketConfiguration buildConfig(RateLimited config) {
        Duration duration = Duration.of(config.duration(), config.unit());

        Bandwidth limit = Bandwidth.builder()
                .capacity(config.capacity())
                .refillGreedy(config.tokens(), duration)
                .build();

        return BucketConfiguration.builder()
                .addLimit(limit)
                .build();
    }
}