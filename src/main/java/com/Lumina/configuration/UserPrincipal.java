package com.Lumina.configuration;

import java.util.Collection;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import com.Lumina.entity.identity.User;
import com.Lumina.entity.identity.RoleType;
import lombok.AllArgsConstructor;

@AllArgsConstructor
public class UserPrincipal implements UserDetails {

    @Autowired
    private User user;

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return user.getRoles()
                .stream()
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                .toList();
    }

    @Override
    public String getPassword() {
        System.out.println(user.getRoles()+((Object)user.getRoles()).getClass().getSimpleName());
        return user.getPasswordHash();
    }

    @Override
    public String getUsername() {
        return user.getEmail();
    }

    @Override public boolean isEnabled() { return user.isActive(); }
    @Override public boolean isAccountNonLocked() { return user.isActive(); }
    public java.time.Instant credentialsChangedAt() { return user.getCredentialsChangedAt(); }
    public long credentialsVersion() { return user.getCredentialsVersion(); }

    public UUID getUserId() {
        return user.getId();
    }
}
