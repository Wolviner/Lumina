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

@RestController
@RequestMapping("/api/v1/auth")
public class AuthenticationController {

    @Autowired
    private JwtService jwtService;

    @Autowired
    private AuthenticationService authService;

    @PostMapping("/signup")
    public ResponseEntity<User> signup(@RequestBody RegisterUserDto registerUserDto) {
        User registerUser = authService.signUp(registerUserDto);
        return ResponseEntity.ok(registerUser);
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponseDto> login(@RequestBody LoginRequestDto loginUserDto){
        User authenticateduser = authService.login(loginUserDto);
        String token = jwtService.generateToken(new UserPrincipal(authenticateduser));

        LoginResponseDto loginResponseDto = new LoginResponseDto();
        loginResponseDto.setUser(authenticateduser);
        loginResponseDto.setToken(token);
        loginResponseDto.setExpirationTime(jwtService.expirationTime());

        return ResponseEntity.ok(loginResponseDto);

    }
}
