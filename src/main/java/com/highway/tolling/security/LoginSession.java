package com.highway.tolling.security;

import com.highway.tolling.model.User;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Component;

/** Starts the server-side session after a password was checked. */
@Component
public class LoginSession {

    private final SecurityContextRepository contextRepository;

    public LoginSession(SecurityContextRepository contextRepository) {
        this.contextRepository = contextRepository;
    }

    public void start(User user, HttpServletRequest request, HttpServletResponse response) {
        if (request.getSession(false) != null) {
            request.changeSessionId(); // a session id known before login must not work after it
        }
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                AuthenticatedUser.of(user), null, AuthorityUtils.createAuthorityList("ROLE_" + user.getRole())));
        SecurityContextHolder.setContext(context);
        contextRepository.saveContext(context, request, response);
    }
}
