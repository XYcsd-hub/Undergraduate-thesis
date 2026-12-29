package com.jinjiang.ebike.module.auth.service;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Single-instance in-memory login failure rate limiter (ADR-015).
 *
 * <p>
 * Tracks failed attempts per username + client IP within a sliding window. Once the
 * failure count reaches the configured threshold the key is locked for a fixed period.
 */
@Service
public class LoginAttemptService {

	private final int maxFailures;

	private final long windowMillis;

	private final long lockMillis;

	private final Map<String, Deque<Long>> failures = new HashMap<>();

	private final Map<String, Long> lockedUntil = new HashMap<>();

	public LoginAttemptService(@Value("${app.security.login.max-failures:5}") int maxFailures,
			@Value("${app.security.login.window-minutes:15}") long windowMinutes,
			@Value("${app.security.login.lock-minutes:15}") long lockMinutes) {
		this.maxFailures = Math.max(1, maxFailures);
		this.windowMillis = windowMinutes * 60_000L;
		this.lockMillis = lockMinutes * 60_000L;
	}

	public synchronized boolean isLocked(String key) {
		long now = System.currentTimeMillis();
		Long until = this.lockedUntil.get(key);
		if (until == null) {
			return false;
		}
		if (until <= now) {
			this.lockedUntil.remove(key);
			return false;
		}
		return true;
	}

	public synchronized void recordFailure(String key) {
		long now = System.currentTimeMillis();
		Deque<Long> attempts = this.failures.computeIfAbsent(key, ignored -> new ArrayDeque<>());
		while (!attempts.isEmpty() && attempts.peekFirst() < now - this.windowMillis) {
			attempts.pollFirst();
		}
		attempts.addLast(now);
		if (attempts.size() >= this.maxFailures) {
			this.lockedUntil.put(key, now + this.lockMillis);
			attempts.clear();
		}
	}

	public synchronized void recordSuccess(String key) {
		this.failures.remove(key);
		this.lockedUntil.remove(key);
	}

	public synchronized void clearAll() {
		this.failures.clear();
		this.lockedUntil.clear();
	}

}
