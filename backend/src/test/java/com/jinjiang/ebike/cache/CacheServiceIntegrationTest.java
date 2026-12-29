package com.jinjiang.ebike.cache;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.jinjiang.ebike.common.cache.CacheKeys;
import com.jinjiang.ebike.common.cache.CacheService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
class CacheServiceIntegrationTest {

	@Autowired
	private CacheService cacheService;

	@Test
	void putGetAndEvictUseJsonRoundTrip() {
		String key = "ebike:test:" + UUID.randomUUID();
		CachePayload payload = new CachePayload("cache-value", 42);
		assertEquals("ebike:live:7", CacheKeys.vehicleLive(7L));

		this.cacheService.put(key, payload, Duration.ofSeconds(30));
		Optional<CachePayload> loaded = this.cacheService.get(key, CachePayload.class);
		assertTrue(loaded.isPresent());
		assertEquals(payload, loaded.get());

		this.cacheService.evict(key);
		assertTrue(this.cacheService.get(key, CachePayload.class).isEmpty());
	}

	public record CachePayload(String name, int value) {
	}

}
