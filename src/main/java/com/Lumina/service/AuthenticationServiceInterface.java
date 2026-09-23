package com.Lumina.service;

import com.Lumina.dto.LoginRequestDto;
import com.Lumina.dto.RegisterUserDto;
import com.Lumina.entity.identity.User;

public interface AuthenticationServiceInterface {

    User signUp(RegisterUserDto regUserDto);

    User login(LoginRequestDto loginRequestDto);

}