package com.Lumina.entity.academy;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.*;
import java.util.*;
import java.time.Instant;
import java.math.BigDecimal;
@Entity @Table(name="academy_fee_payments") @Getter @Setter @NoArgsConstructor
public class FeePayment {
    @Id @UuidGenerator private UUID id;
    @Column(nullable=false) private UUID studentId;
    @Column(nullable=false,precision=12,scale=2) private BigDecimal amount;
    private String method;
    @Column(length=200) private String reference;
    @Column(unique=true) private String gatewayOrderId;
    @Column(unique=true) private String gatewayPaymentId;
    private boolean confirmed;
    @CreationTimestamp private Instant createdAt;
}
