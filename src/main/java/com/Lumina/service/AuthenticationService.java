package com.Lumina.service;

import com.Lumina.dto.LoginRequestDto;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;

import com.Lumina.dao.AuthenticationDao;
import com.Lumina.dto.LoginResponseDto;
import com.Lumina.dto.RegisterUserDto;
import com.Lumina.entity.identity.User;

@Service
public class AuthenticationService implements AuthenticationServiceInterface {

    @Autowired
    private AuthenticationDao authenticationDao;

    @Autowired
    private AuthenticationManager authManager;

    @Override
    public User signUp(RegisterUserDto regUserDto) {
        return authenticationDao.signUp(regUserDto);
    }

    @Override
    public User login(LoginRequestDto loginRequestDto) {
        authManager.authenticate(new UsernamePasswordAuthenticationToken(
                loginRequestDto.getEmail(),
                loginRequestDto.getPassword()
                )
        );
        return authenticationDao.login(loginRequestDto);
    }
}