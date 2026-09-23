package com.Lumina.dto;

import lombok.*;

@Getter @Setter @AllArgsConstructor @NoArgsConstructor @ToString
public class LoginRequestDto {
    private String email;
    private String password;
}
