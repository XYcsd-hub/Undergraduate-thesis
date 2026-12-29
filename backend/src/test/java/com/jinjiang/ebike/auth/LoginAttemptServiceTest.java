package com.jinjiang.ebike.auth;

import org.junit.jupiter.api.Test;

import com.jinjiang.ebike.module.auth.service.LoginAttemptService;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoginAttemptServiceTest {

	@Test
	void locksAfterMaxFailuresAndClearsOnSuccess() {
		LoginAttemptService service = new LoginAttemptService(3, 15, 15);
		String key = "student|127.0.0.1";
		service.recordFailure(key);
		service.recordFailure(key);
		assertFalse(service.isLocked(key));
		service.recordFailure(key);
		assertTrue(service.isLocked(key));
		service.recordSuccess(key);
		assertFalse(service.isLocked(key));
	}

	@Test
	void successfulAttemptResetsFailureWindow() {
		LoginAttemptService service = new LoginAttemptService(2, 15, 15);
		String key = "teacher|127.0.0.1";
		service.recordFailure(key);
		service.recordSuccess(key);
		service.recordFailure(key);
		assertFalse(service.isLocked(key));
		service.recordFailure(key);
		assertTrue(service.isLocked(key));
	}

}
