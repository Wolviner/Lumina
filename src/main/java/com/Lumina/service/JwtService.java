package com.Lumina.service;

import java.security.Key;
import java.util.Date;
import java.util.HashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import com.Lumina.configuration.UserPrincipal;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

@Service
public class JwtService implements JwtServiceInterface {

    @Value("${security.jwt.secret-key}")
    private String secretKey;

    @Value("${security.jwt.expiration-time}")
    private long expirationTime;

    @Override
    public String extractUserName(String token) {
        return extractClaims(token).getSubject();
    }

    @Override
    public Date ExtractExpirationTime(String token) {
        return extractClaims(token).getExpiration();
    }

    @Override
    public boolean isTokenExpired(String token) {
        return extractClaims(token).getExpiration().before(new Date(System.currentTimeMillis()));
    }

    @Override
    public boolean isTokenValid(String token, UserDetails userDetails) {
        String email= extractUserName(token);
        if(userDetails instanceof UserPrincipal principal) {
            Object claim=extractClaims(token).get("cv");
            long version=claim instanceof Number number?number.longValue():0;
            if(version!=principal.credentialsVersion()) return false;
        }
        return (email.equals(userDetails.getUsername()) && !isTokenExpired(token));
    }

    @Override
    public Claims extractClaims(String token) {
        return Jwts
                .parser()
                .setSigningKey(getSignInKey())
                .build()
                .parseClaimsJws(token)
                .getBody();
    }

    @Override
    public String generateToken(UserPrincipal userPrincipal) {
        return generateToken(new HashMap<String, Object>(), userPrincipal);
    }

    private String generateToken(HashMap<String, Object> claims, UserPrincipal userPrincipal) {
        claims.put("cv",userPrincipal.credentialsVersion());
        return buildToken(claims, userPrincipal,expirationTime);
    }

    private String buildToken(HashMap<String, Object> claims, UserPrincipal userPrincipal, long expirationTime) {
        return Jwts
                .builder()
                .setClaims(claims)
                .setSubject(userPrincipal.getUsername())
                .setIssuedAt(new Date(System.currentTimeMillis()))
                .setExpiration(new Date(System.currentTimeMillis() + expirationTime))
                .signWith(getSignInKey(), SignatureAlgorithm.HS256)
                .compact();
    }

    private Key getSignInKey() {
        byte[] keyBytes=Decoders.BASE64.decode(secretKey);
        return Keys.hmacShaKeyFor(keyBytes);
    }

    @Override
    public long expirationTime() {
        return expirationTime;
    }

}
