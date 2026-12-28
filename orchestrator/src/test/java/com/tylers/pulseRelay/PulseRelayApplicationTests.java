package com.tylers.pulseRelay;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
class PulseRelayApplicationTests {

	private Duration REFRESH_TTL;

	@Mock
	private StringRedisTemplate redisTemplate;
	@Mock
	private RedisScript<Object> rotateRefreshTokenScript;

	@Test
	void contextLoads() {
		REFRESH_TTL = Duration.ofDays(7);
	}

	@Test
	public void successfullyBuildKey() {

		long userId = 1;
		String familyId = UUID.randomUUID().toString();
		String actual = String.format("auth:refresh:%d:%s",userId,familyId);

		Assertions.assertNotNull(actual);
	}

}
