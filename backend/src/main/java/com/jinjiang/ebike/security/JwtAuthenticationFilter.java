package com.jinjiang.ebike.security;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import com.jinjiang.ebike.common.exception.BusinessException;
import com.jinjiang.ebike.common.web.RequestContext;
import com.jinjiang.ebike.module.auth.service.UserAuthService;

/**
 * Verifies a Bearer JWT and loads the current user/role/permission state from MySQL.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

	private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);

	private static final String BEARER_PREFIX = "Bearer ";

	private final JwtService jwtService;

	private final UserAuthService userAuthService;

	public JwtAuthenticationFilter(JwtService jwtService, UserAuthService userAuthService) {
		this.jwtService = jwtService;
		this.userAuthService = userAuthService;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
			throws ServletException, IOException {
		String header = request.getHeader(HttpHeaders.AUTHORIZATION);
		if (header != null && header.startsWith(BEARER_PREFIX)) {
			String token = header.substring(BEARER_PREFIX.length()).trim();
			try {
				JwtService.JwtPayload payload = this.jwtService.parse(token);
				LoginUser loginUser = this.userAuthService.loadLoginUser(payload.userId());
				if (loginUser != null) {
					UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
							loginUser, null,
							loginUser.permissions().stream().map(SimpleGrantedAuthority::new).toList());
					SecurityContextHolder.getContext().setAuthentication(authentication);
					MDC.put(RequestContext.USER_ID, String.valueOf(loginUser.id()));
				}
			}
			catch (BusinessException ex) {
				SecurityContextHolder.clearContext();
				log.debug("JWT authentication failed: {}", ex.getMessage());
			}
		}
		try {
			filterChain.doFilter(request, response);
		}
		finally {
			MDC.remove(RequestContext.USER_ID);
		}
	}

}
