package com.Lumina.repository.academy;
import com.Lumina.entity.academy.FeePayment;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
public interface FeePaymentRepository extends JpaRepository<FeePayment,UUID> { java.util.List<FeePayment> findByStudentIdOrderByCreatedAtDesc(UUID studentId); java.util.Optional<FeePayment> findByGatewayOrderId(String orderId); @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE) @org.springframework.data.jpa.repository.Query("select p from FeePayment p where p.gatewayOrderId=:orderId") java.util.Optional<FeePayment> lockByGatewayOrderId(String orderId); }
