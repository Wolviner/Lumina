package com.Lumina.service.academy;
import com.Lumina.entity.identity.*;
import com.Lumina.repository.academy.ResetTokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.client.RestClient;
import java.util.*;
import java.time.*;
import java.nio.charset.StandardCharsets;
import java.security.*;

@Service @RequiredArgsConstructor
public class AcademyRecovery {
    private final ResetTokenRepository tokens;
    private final PasswordEncoder encoder;
    @Value("${academy.email.webhook-url:}") private String webhook;
    @Value("${academy.email.webhook-token:}") private String webhookToken;
    @Value("${academy.frontend-url:http://localhost:3000}") private String frontend;
    public boolean configured(){return webhook!=null&&webhook.startsWith("https://");}
    private void email(User user,String subject,String message){
        if(!configured())throw new IllegalStateException("Email delivery is not configured. Set academy.email.webhook-url before sending.");
        var factory=new org.springframework.http.client.JdkClientHttpRequestFactory(java.net.http.HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());factory.setReadTimeout(Duration.ofSeconds(15));
        RestClient.builder().requestFactory(factory).build().post().uri(webhook).headers(h->h.setBearerAuth(webhookToken)).body(Map.of("to",user.getEmail(),"subject",subject,"text",message)).retrieve().toBodilessEntity();
    }
    @Transactional public void send(User user){
        if(!user.isActive())throw new IllegalArgumentException("Activate this student before resetting their password");
        byte[] bytes=new byte[32];new SecureRandom().nextBytes(bytes);String raw=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        var token=PasswordResetToken.builder().user(user).tokenHash(hash(raw)).expiresAt(Instant.now().plusSeconds(1800)).build();tokens.save(token);
        email(user,"Reset your Lumina password","Reset your password within 30 minutes: "+frontend+"/reset-password?token="+raw);
    }
    @Transactional public void reset(String raw,String password){
        AcademyService.validatePassword(password);
        var token=tokens.findByTokenHash(hash(raw)).orElseThrow(()->new IllegalArgumentException("Reset link is invalid or expired"));
        if(Boolean.TRUE.equals(token.getIsUsed())||!token.getExpiresAt().isAfter(Instant.now())||!token.getUser().isActive())throw new IllegalArgumentException("Reset link is invalid or expired");
        if(token.getUser().getCredentialsChangedAt()!=null && token.getCreatedAt().isBefore(token.getUser().getCredentialsChangedAt()))throw new IllegalArgumentException("Reset link is invalid or expired");
        token.getUser().setPasswordHash(encoder.encode(password));token.getUser().setCredentialsChangedAt(Instant.now());token.getUser().setCredentialsVersion(token.getUser().getCredentialsVersion()+1);token.setIsUsed(true);
    }
    public void feeReminder(User user,Map<String,Object> fee){email(user,"Lumina fee reminder","Your outstanding fee balance is INR "+fee.get("due")+". Please sign in to review your fees.");}
    static String hash(String raw){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));}catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}}
}
