package com.Lumina.service.academy;

import com.Lumina.entity.academy.*;
import com.Lumina.repository.academy.*;
import com.Lumina.exception.*;
import com.Lumina.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import java.util.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.security.MessageDigest;

@Service @RequiredArgsConstructor
public class AcademyPayments {
    private final AcademyService academy;
    private final FeeAccountRepository accounts;
    private final FeePaymentRepository payments;
    @Value("${academy.razorpay.key-id:}") private String keyId;
    @Value("${academy.razorpay.key-secret:}") private String keySecret;
    @Value("${academy.razorpay.webhook-secret:}") private String webhookSecret;
    public boolean configured(){return keyId!=null&&!keyId.isBlank()&&keySecret!=null&&!keySecret.isBlank();}
    private RestClient client(){
        if(!configured())throw new IllegalStateException("Razorpay is not configured");
        var factory=new org.springframework.http.client.JdkClientHttpRequestFactory(java.net.http.HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(5)).build());
        factory.setReadTimeout(java.time.Duration.ofSeconds(15));
        return RestClient.builder().requestFactory(factory).baseUrl("https://api.razorpay.com/v1").defaultHeaders(h->h.setBasicAuth(keyId,keySecret)).build();
    }
    @Transactional public Map<String,Object> order(BigDecimal amount){
        if(!configured())throw new IllegalStateException("Razorpay is not configured");
        UUID id=SecurityUtils.getCurrentUserId();academy.requireStudent(id);
        accounts.lockById(id).orElseThrow(()->new IllegalArgumentException("No fee account is configured"));
        if(amount==null||amount.signum()<=0||amount.scale()>2||amount.compareTo((BigDecimal)academy.fee(id).get("due"))>0)throw new IllegalArgumentException("Amount must be positive and within the outstanding balance");
        // Reuse an unconfirmed matching order to avoid duplicate checkout orders on retries.
        var pending=payments.findByStudentIdOrderByCreatedAtDesc(id).stream().filter(p->!p.isConfirmed()&&p.getGatewayOrderId()!=null&&p.getAmount().compareTo(amount)==0).findFirst();
        if(pending.isPresent())return checkout(pending.get());
        Map<?,?> result=client().post().uri("/orders").body(Map.of("amount",amount.movePointRight(2).longValueExact(),"currency","INR","receipt",UUID.randomUUID().toString())).retrieve().body(Map.class);
        if(result==null||result.get("id")==null)throw new IllegalStateException("Razorpay did not return an order");
        var p=new FeePayment();p.setStudentId(id);p.setAmount(amount);p.setMethod("RAZORPAY");p.setGatewayOrderId(result.get("id").toString());payments.saveAndFlush(p);return checkout(p);
    }
    private Map<String,Object> checkout(FeePayment p){return Map.of("keyId",keyId,"orderId",p.getGatewayOrderId(),"amount",p.getAmount().movePointRight(2).longValueExact(),"currency","INR");}
    @Transactional public void verify(String orderId,String paymentId,String signature){
        var p=payments.lockByGatewayOrderId(orderId).orElseThrow(()->new ResourceNotFoundException("Order not found"));
        if(!p.getStudentId().equals(SecurityUtils.getCurrentUserId()))throw new UnauthorizedException("Not your order");
        if(!signature(orderId+"|"+paymentId,signature,keySecret))throw new IllegalArgumentException("Payment signature is invalid");
        confirm(p,paymentId);
    }
    // Webhooks and browser callbacks share the same locked, idempotent confirmation path.
    @Transactional public void webhook(String raw,String signature){
        if(webhookSecret==null||webhookSecret.isBlank()||!signature(raw,signature,webhookSecret))throw new IllegalArgumentException("Webhook signature is invalid");
        Map<?,?> event;
        try{event=new tools.jackson.databind.json.JsonMapper().readValue(raw,Map.class);}catch(Exception e){throw new IllegalArgumentException("Invalid webhook body");}
        if(!"payment.captured".equals(event.get("event")))return;
        var payload=(Map<?,?>)event.get("payload");var payment=(Map<?,?>)((Map<?,?>)payload.get("payment")).get("entity");
        String orderId=Objects.toString(payment.get("order_id"),"");
        var p=payments.lockByGatewayOrderId(orderId);if(p.isPresent())confirm(p.get(),Objects.toString(payment.get("id"),""));
    }
    private void confirm(FeePayment p,String paymentId){
        if(!paymentId.matches("pay_[A-Za-z0-9]+"))throw new IllegalArgumentException("Invalid payment ID");
        if(p.isConfirmed()){if(!Objects.equals(p.getGatewayPaymentId(),paymentId))throw new IllegalArgumentException("Order already paid");return;}
        Map<?,?> remote=client().get().uri("/payments/{id}",paymentId).retrieve().body(Map.class);
        if(remote==null||!p.getGatewayOrderId().equals(remote.get("order_id"))||!"captured".equals(remote.get("status"))||!"INR".equals(remote.get("currency"))
            ||new BigDecimal(remote.get("amount").toString()).compareTo(p.getAmount().movePointRight(2))!=0)throw new IllegalStateException("Payment is not yet captured or does not match the order");
        accounts.lockById(p.getStudentId()).orElseThrow();
        p.setGatewayPaymentId(paymentId);p.setConfirmed(true);p.setReference(paymentId);payments.saveAndFlush(p);
    }
    static boolean signature(String body,String supplied,String secret){
        if(supplied==null||secret==null||secret.isBlank())return false;
        try{Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8),"HmacSHA256"));return MessageDigest.isEqual(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)),HexFormat.of().parseHex(supplied));}catch(Exception e){return false;}
    }
}
