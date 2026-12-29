package com.jinjiang.ebike.security;

import java.time.Instant;
import java.util.List;

import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.stereotype.Service;

import com.jinjiang.ebike.common.exception.BusinessException;
import com.jinjiang.ebike.common.response.ErrorCode;
import com.jinjiang.ebike.config.JwtProperties;

/**
 * Issues and parses the short-lived stateless JWT access token (ADR-007).
 */
@Service
public class JwtService {

	private static final String ISSUER = "campus-ebike";

	private final JwtEncoder jwtEncoder;

	private final JwtDecoder jwtDecoder;

	private final JwtProperties jwtProperties;

	public JwtService(JwtEncoder jwtEncoder, JwtDecoder jwtDecoder, JwtProperties jwtProperties) {
		this.jwtEncoder = jwtEncoder;
		this.jwtDecoder = jwtDecoder;
		this.jwtProperties = jwtProperties;
	}

	public IssuedToken issue(LoginUser user) {
		Instant now = Instant.now();
		Instant expiresAt = now.plusSeconds(this.jwtProperties.expirationMinutes() * 60);
		JwtClaimsSet claims = JwtClaimsSet.builder()
			.issuer(ISSUER)
			.issuedAt(now)
			.expiresAt(expiresAt)
			.subject(String.valueOf(user.id()))
			.claim("username", user.username())
			.claim("roles", user.roleCodes())
			.build();
		JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
		Jwt jwt = this.jwtEncoder.encode(JwtEncoderParameters.from(header, claims));
		return new IssuedToken(jwt.getTokenValue(), expiresAt);
	}

	public JwtPayload parse(String token) {
		try {
			Jwt jwt = this.jwtDecoder.decode(token);
			String subject = jwt.getSubject();
			if (subject == null || subject.isBlank()) {
				throw new JwtException("Missing subject");
			}
			List<String> roles = jwt.getClaimAsStringList("roles");
			return new JwtPayload(Long.valueOf(subject), jwt.getClaimAsString("username"),
					roles == null ? List.of() : List.copyOf(roles), jwt.getExpiresAt());
		}
		catch (JwtException | IllegalArgumentException ex) {
			throw new BusinessException(ErrorCode.UNAUTHORIZED, "令牌无效或已过期");
		}
	}

	public record IssuedToken(String token, Instant expiresAt) {
	}

	public record JwtPayload(Long userId, String username, List<String> roles, Instant expiresAt) {
	}

}
