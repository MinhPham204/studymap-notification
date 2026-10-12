package com.memap.notificationservice.config.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Filter to extract JWT token from query parameter and add it to Authorization
 * header.
 * This is necessary for SSE connections since EventSource doesn't support
 * custom headers.
 */
@Slf4j
@Component
public class JwtFromQueryParamFilter extends OncePerRequestFilter {

  private static final String TOKEN_QUERY_PARAM = "token";
  private static final String AUTHORIZATION_HEADER = "Authorization";
  private static final String BEARER_PREFIX = "Bearer ";

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
      FilterChain filterChain) throws ServletException, IOException {

    // Check if Authorization header is already present
    String authHeader = request.getHeader(AUTHORIZATION_HEADER);

    // If no Authorization header, try to extract from query parameter
    if (authHeader == null || authHeader.isEmpty()) {
      String token = request.getParameter(TOKEN_QUERY_PARAM);
      if (token != null && !token.isEmpty()) {
        log.debug("Extracted JWT token from query parameter for SSE connection");
        // Wrap the request to inject the Authorization header
        request = new HttpServletRequestWrapper(request, BEARER_PREFIX + token);
      }
    }

    filterChain.doFilter(request, response);
  }

  /**
   * Wrapper class to inject Authorization header with token from query parameter
   */
  public static class HttpServletRequestWrapper extends jakarta.servlet.http.HttpServletRequestWrapper {
    private final String authorizationHeaderValue;

    public HttpServletRequestWrapper(HttpServletRequest request, String authorizationHeaderValue) {
      super(request);
      this.authorizationHeaderValue = authorizationHeaderValue;
    }

    @Override
    public String getHeader(String name) {
      if (AUTHORIZATION_HEADER.equalsIgnoreCase(name)) {
        return authorizationHeaderValue;
      }
      return super.getHeader(name);
    }
  }
}
