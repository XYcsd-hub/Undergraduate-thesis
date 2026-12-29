package com.jinjiang.ebike.common.cache;

import java.time.Duration;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import tools.jackson.databind.ObjectMapper;

/**
 * Cache-aside helper for Redis read cache (ADR-006).
 *
 * <p>
 * Redis is never the source of truth: read failures, write failures and eviction failures
 * are logged and swallowed so callers fall back to MySQL. Callers must not use cached
 * values for reservation or rental decisions.
 */
@Service
public class CacheService {

	private static final Logger log = LoggerFactory.getLogger(CacheService.class);

	private final StringRedisTemplate redisTemplate;

	private final ObjectMapper objectMapper;

	public CacheService(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
		this.redisTemplate = redisTemplate;
		this.objectMapper = objectMapper;
	}

	public <T> Optional<T> get(String key, Class<T> type) {
		try {
			String payload = this.redisTemplate.opsForValue().get(key);
			if (payload == null) {
				return Optional.empty();
			}
			return Optional.ofNullable(this.objectMapper.readValue(payload, type));
		}
		catch (Exception ex) {
			log.warn("Redis cache read failed, key={}, error={}", key, ex.getClass().getSimpleName());
			return Optional.empty();
		}
	}

	public void put(String key, Object value, Duration ttl) {
		try {
			String payload = this.objectMapper.writeValueAsString(value);
			this.redisTemplate.opsForValue().set(key, payload, ttl);
		}
		catch (Exception ex) {
			log.warn("Redis cache write failed, key={}, error={}", key, ex.getClass().getSimpleName());
		}
	}

	public void evict(String key) {
		try {
			this.redisTemplate.delete(key);
		}
		catch (Exception ex) {
			log.warn("Redis cache eviction failed, key={}, error={}", key, ex.getClass().getSimpleName());
		}
	}

}
