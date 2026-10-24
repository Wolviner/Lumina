package com.Lumina.service.content;

import com.Lumina.configuration.UserPrincipal;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.List;
import java.util.UUID;
import static org.mockito.Mockito.*;

final class ContentTestSupport {
    static void authenticate(UUID id, String role) {
        UserPrincipal principal = mock(UserPrincipal.class);
        lenient().when(principal.getUserId()).thenReturn(id);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }
}
