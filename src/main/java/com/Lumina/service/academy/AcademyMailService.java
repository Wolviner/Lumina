package com.Lumina.service.academy;
import com.Lumina.entity.academy.AcademyEmail;
import com.Lumina.repository.academy.AcademyEmailRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import java.util.Map;
import java.time.Duration;
import java.net.http.HttpClient;

@Service @RequiredArgsConstructor
public class AcademyMailService {
    private final AcademyEmailRepository emails;
    @Value("${academy.email.webhook-url:}") private String webhook;
    @Value("${academy.email.webhook-token:}") private String token;
    public boolean configured(){return webhook!=null&&webhook.startsWith("https://");}
    public void queue(String to,String subject,String text){if(!configured())return;var e=new AcademyEmail();e.setRecipient(to);e.setSubject(subject);e.setBody(text);emails.save(e);}
    public long pendingCount(){return emails.countBySentFalse();}
    @Scheduled(fixedDelayString="${academy.email.poll-ms:60000}") @Transactional
    public void deliver(){
        if(!configured())return;
        var factory=new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());factory.setReadTimeout(Duration.ofSeconds(10));
        var client=RestClient.builder().requestFactory(factory).build();
        for(var email:emails.pending(org.springframework.data.domain.PageRequest.of(0,5))){
            email.setAttempts(email.getAttempts()+1);
            try{client.post().uri(webhook).headers(h->{if(token!=null&&!token.isBlank())h.setBearerAuth(token);h.set("Idempotency-Key",email.getId().toString());})
                .body(Map.of("to",email.getRecipient(),"subject",email.getSubject(),"text",email.getBody())).retrieve().toBodilessEntity();email.setSent(true);}
            catch(org.springframework.web.client.RestClientException ex){/* Retry on the next poll, up to five attempts. */}
        }
    }
}
