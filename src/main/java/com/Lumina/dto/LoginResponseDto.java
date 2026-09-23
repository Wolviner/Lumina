package com.Lumina.dto;

import com.Lumina.entity.identity.User;
import lombok.*;

@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@ToString
public class LoginResponseDto {
    private String token;
    private long expirationTime;
    private User user;
}
