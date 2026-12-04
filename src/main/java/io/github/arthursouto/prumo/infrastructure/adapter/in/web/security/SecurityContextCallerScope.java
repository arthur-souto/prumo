package io.github.arthursouto.prumo.infrastructure.adapter.in.web.security;

import io.github.arthursouto.prumo.application.port.out.CallerScopePort;
import io.github.arthursouto.prumo.domain.model.auth.TokenScope;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class SecurityContextCallerScope implements CallerScopePort {

    @Override
    public boolean readOnly() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> TokenScope.READ.authority().equals(authority.getAuthority()));
    }
}
