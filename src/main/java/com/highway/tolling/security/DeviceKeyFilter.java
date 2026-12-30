package com.highway.tolling.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Lets the GPS simulator identify itself with a shared key. Without a configured key nothing is accepted. */
class DeviceKeyFilter extends OncePerRequestFilter {

    static final String HEADER = "X-Device-Key";

    private final byte[] key;

    DeviceKeyFilter(String key) {
        this.key = key.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String sent = request.getHeader(HEADER);
        if (sent != null && key.length > 0
                && MessageDigest.isEqual(key, sent.getBytes(StandardCharsets.UTF_8))) {
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                    "gps-device", null, AuthorityUtils.createAuthorityList("ROLE_DEVICE")));
            SecurityContextHolder.setContext(context);
        }
        chain.doFilter(request, response);
    }
}
