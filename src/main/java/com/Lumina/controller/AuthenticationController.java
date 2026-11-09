package com.Lumina.controller;

import com.Lumina.configuration.UserPrincipal;
import com.Lumina.dto.LoginRequestDto;
import com.Lumina.dto.LoginResponseDto;
import com.Lumina.dto.RegisterUserDto;
import com.Lumina.entity.identity.User;
import com.Lumina.service.AuthenticationService;
import com.Lumina.service.JwtService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.GetMapping;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthenticationController {

    @Autowired
    private JwtService jwtService;

    @Autowired
    private AuthenticationService authService;

    @PostMapping("/signup")
    public ResponseEntity<User> signup(@jakarta.validation.Valid @RequestBody RegisterUserDto registerUserDto) {
        User registerUser = authService.signUp(registerUserDto);
        return ResponseEntity.ok(registerUser);
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponseDto> login(@RequestBody LoginRequestDto loginUserDto){
        User authenticateduser = authService.login(loginUserDto);
        academy.logForUser(authenticateduser,"LOGIN",null,null);
        String token = jwtService.generateToken(new UserPrincipal(authenticateduser));

        LoginResponseDto loginResponseDto = new LoginResponseDto();
        loginResponseDto.setUser(authenticateduser);
        loginResponseDto.setToken(token);
        loginResponseDto.setExpirationTime(jwtService.expirationTime());

        return ResponseEntity.ok(loginResponseDto);

    }

    @GetMapping("/me")
    @org.springframework.security.access.prepost.PreAuthorize("isAuthenticated()")
    public SessionUser me() {
        var principal = (UserPrincipal) org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        var user = userRepository.findById(principal.getUserId()).orElseThrow();
        return new SessionUser(user.getId(), user.getFullName(), user.getEmail(), user.getRoles());
    }

    @Autowired private com.Lumina.repository.UserRepository userRepository;
    @Autowired private com.Lumina.service.academy.AcademyService academy;
    public record SessionUser(java.util.UUID id, String fullName, String email, java.util.Set<com.Lumina.entity.identity.RoleType> roles) {}
}
