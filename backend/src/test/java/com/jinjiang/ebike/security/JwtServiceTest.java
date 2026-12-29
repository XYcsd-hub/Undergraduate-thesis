package com.jinjiang.ebike.security;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import com.jinjiang.ebike.common.exception.BusinessException;
import com.jinjiang.ebike.common.response.ErrorCode;
import com.jinjiang.ebike.config.JwtProperties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {

	private static final SecretKey KEY = new SecretKeySpec(
			"01234567890123456789012345678901".getBytes(StandardCharsets.UTF_8), "HmacSHA256");

	@Test
	void issuedTokenRoundTripsClaims() {
		JwtService service = new JwtService(encoder(), decoder(), new JwtProperties("", 120));
		LoginUser user = new LoginUser(7L, "jwt-user", "JWT 用户", 1, List.of(new LoginUser.RoleInfo(1L, "ADMIN", "管理员")),
				List.of("dashboard:view"), null);

		JwtService.IssuedToken issued = service.issue(user);
		assertNotNull(issued.token());
		assertTrue(issued.expiresAt().isAfter(Instant.now()));

		JwtService.JwtPayload payload = service.parse(issued.token());
		assertEquals(7L, payload.userId());
		assertEquals("jwt-user", payload.username());
		assertEquals(List.of("ADMIN"), payload.roles());
		assertNotNull(payload.expiresAt());
	}

	@Test
	void expiredTokenIsRejectedWithUnauthorizedBusinessError() {
		JwtEncoder encoder = encoder();
		Instant past = Instant.now().minusSeconds(3600);
		JwtClaimsSet claims = JwtClaimsSet.builder()
			.issuer("campus-ebike")
			.subject("7")
			.issuedAt(past.minusSeconds(60))
			.expiresAt(past)
			.build();
		String expiredToken = encoder
			.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
			.getTokenValue();
		JwtService service = new JwtService(encoder, decoder(), new JwtProperties("", 120));

		BusinessException ex = assertThrows(BusinessException.class, () -> service.parse(expiredToken));
		assertEquals(ErrorCode.UNAUTHORIZED, ex.getErrorCode());
	}

	private JwtEncoder encoder() {
		return NimbusJwtEncoder.withSecretKey(KEY).build();
	}

	private JwtDecoder decoder() {
		return NimbusJwtDecoder.withSecretKey(KEY).build();
	}

}
