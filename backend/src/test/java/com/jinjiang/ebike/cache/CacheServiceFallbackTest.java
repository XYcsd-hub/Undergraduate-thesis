package com.jinjiang.ebike.cache;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;

import com.jinjiang.ebike.common.cache.CacheService;

import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CacheServiceFallbackTest {

	@Test
	void redisFailureIsSwallowedAndReturnsEmptyOnRead() {
		StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
		when(redisTemplate.opsForValue()).thenThrow(new RedisConnectionFailureException("redis down"));
		CacheService cacheService = new CacheService(redisTemplate, new JsonMapper());

		assertTrue(cacheService.get("ebike:live:1", String.class).isEmpty());
		assertDoesNotThrow(() -> cacheService.put("ebike:live:1", "value", Duration.ofSeconds(5)));
		assertDoesNotThrow(() -> cacheService.evict("ebike:live:1"));
	}

}
