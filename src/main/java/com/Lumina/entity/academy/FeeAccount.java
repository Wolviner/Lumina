package com.Lumina.entity.academy;
import jakarta.persistence.*;
import lombok.*;
import java.util.*;
import java.time.LocalDate;
import java.math.BigDecimal;
@Entity @Table(name="academy_fee_accounts") @Getter @Setter @NoArgsConstructor
public class FeeAccount {
    @Id private UUID studentId;
    @Version private Long version;
    @Column(nullable=false,precision=12,scale=2) private BigDecimal total=BigDecimal.ZERO;
    private LocalDate nextDue;
}
