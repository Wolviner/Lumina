package com.Lumina.dao;

import java.util.Set;
import java.util.stream.Collectors;

import com.Lumina.dto.LoginRequestDto;
import com.Lumina.entity.identity.RoleType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Repository;

import com.Lumina.dto.LoginResponseDto;
import com.Lumina.dto.RegisterUserDto;
import com.Lumina.entity.identity.User;
import com.Lumina.repository.UserRepository;

@Repository
public class AuthenticationDao {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    public User signUp(RegisterUserDto regUserDto) {
        if (regUserDto.getRoles() == null || regUserDto.getRoles().isEmpty()
                || regUserDto.getRoles().stream().anyMatch(role -> role == null || (!role.equalsIgnoreCase("STUDENT") && !role.equalsIgnoreCase("MENTOR"))))
            throw new IllegalArgumentException("Choose student or mentor when creating an account");
        User user = new User();
        user.setEmail(regUserDto.getEmail());
        user.setPasswordHash(passwordEncoder.encode(regUserDto.getPassword()));
        Set<RoleType> roleTypes = regUserDto.getRoles().stream()
                .map(role -> RoleType.valueOf(role.toUpperCase()))
                .collect(Collectors.toSet());
        user.setRoles(roleTypes);
        user.setFullName(regUserDto.getFullName());
        User savedUser = userRepository.save(user);

        return savedUser;
    }

    public User login(LoginRequestDto loginRequestDto) {
        return userRepository.findByEmailIgnoreCase(loginRequestDto.getEmail()).orElseThrow();
    }

    public User oAuthUserAuthentication(String email, String name, String picture) {
        return userRepository.findByEmail(email)
                .orElseGet(() -> {
                    User newUser = User.builder()
                            .email(email)
                            .fullName(name)
                            .avatarUrl(picture)
                            .emailVerified(true)
                            .roles(Set.of(RoleType.STUDENT))
                            .build();
                    return userRepository.save(newUser);
                });


    }
}
