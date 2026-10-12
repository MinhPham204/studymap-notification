package com.memap.notificationservice.config.security;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Converts Keycloak realm roles from JWT token to Spring Security
 * GrantedAuthorities.
 * Extracts roles from: realm_access.roles claim in the JWT.
 */
@Component
public class CustomAuthoritiesConverter implements Converter<Jwt, Collection<GrantedAuthority>> {

  private static final String REALM_ACCESS_CLAIM = "realm_access";
  private static final String ROLES_CLAIM = "roles";

  @Override
  @SuppressWarnings("unchecked")
  public Collection<GrantedAuthority> convert(Jwt jwt) {
    Map<String, Object> realmAccess = jwt.getClaim(REALM_ACCESS_CLAIM);

    if (realmAccess == null || realmAccess.isEmpty()) {
      return Collections.emptyList();
    }

    Object rolesObj = realmAccess.get(ROLES_CLAIM);
    if (!(rolesObj instanceof List)) {
      return Collections.emptyList();
    }

    List<String> roles = (List<String>) rolesObj;

    return roles.stream()
        .map(role -> new SimpleGrantedAuthority(role.toUpperCase()))
        .collect(Collectors.toList());
  }
}
