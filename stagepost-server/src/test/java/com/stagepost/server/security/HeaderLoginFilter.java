package com.stagepost.server.security;

import java.io.IOException;
import java.util.Arrays;
import java.util.Set;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Test code only: believes whatever the headers say. {@code X-Dev-User} with {@code X-Dev-Roles}
 * (separated by commas) is a person, {@code X-Dev-Client} is an application. Sending both a user and a
 * client counts as not signed in.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class HeaderLoginFilter extends OncePerRequestFilter {

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		Caller caller = readCaller(request);
		if (caller != null) {
			SecurityContext context = SecurityContextHolder.createEmptyContext();
			context.setAuthentication(
					UsernamePasswordAuthenticationToken.authenticated(caller, null, AuthorityUtils.NO_AUTHORITIES));
			SecurityContextHolder.setContext(context);
		}
		chain.doFilter(request, response);
	}

	private static Caller readCaller(HttpServletRequest request) {
		String user = request.getHeader("X-Dev-User");
		String client = request.getHeader("X-Dev-Client");
		if (StringUtils.hasText(user) == StringUtils.hasText(client)) {
			return null;
		}
		if (StringUtils.hasText(client)) {
			return Caller.client(client, client);
		}
		String[] roles = StringUtils.tokenizeToStringArray(request.getHeader("X-Dev-Roles"), ",");
		return Caller.person(user, Set.copyOf(Arrays.asList(roles)));
	}

}
