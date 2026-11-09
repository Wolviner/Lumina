package com.Lumina.service.academy;

import com.Lumina.configuration.UserPrincipal;
import com.Lumina.controller.academy.AdminController;
import com.Lumina.entity.academy.*;
import com.Lumina.entity.identity.*;
import com.Lumina.repository.UserRepository;
import com.Lumina.repository.academy.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.junit.jupiter.api.*;
import java.util.*;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;

/** Dedicated local schema: never uses or migrates the existing public application tables. */
@SpringBootTest(properties={"media.pipeline.enabled=false","spring.flyway.enabled=false","academy.email.webhook-url=","academy.razorpay.key-id=","academy.razorpay.key-secret=",
    "spring.datasource.url=jdbc:postgresql://localhost:5432/lumina",
    "spring.jpa.properties.hibernate.default_schema=academy_admin_qa_20261110",
    "spring.jpa.properties.hibernate.hbm2ddl.create_namespaces=true","spring.jpa.hibernate.ddl-auto=update"})
@Transactional
class AcademyPersistenceTest {
    @Autowired UserRepository users;
    @Autowired AcademyService academy;
    @Autowired AdminController controller;
    @Autowired AcademyPostRepository posts;
    @Autowired AcademyMarkRepository marks;
    @Autowired AcademyNoticeRepository notices;
    @Autowired FeePaymentRepository payments;
    User admin,student;
    @BeforeEach void setup(){
        admin=users.saveAndFlush(User.builder().email(UUID.randomUUID()+"@example.test").fullName("QA admin").roles(Set.of(RoleType.ADMIN)).build());
        student=users.saveAndFlush(User.builder().email(UUID.randomUUID()+"@example.test").fullName("QA student").roles(Set.of(RoleType.STUDENT)).build());
        authenticate(admin);
    }
    void authenticate(User u){var principal=new UserPrincipal(u);SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal,null,principal.getAuthorities()));}
    @AfterEach void cleanup(){SecurityContextHolder.clearContext();}
    @Test void administratorsCanReadDashboardButStudentsCannotCallAdminController(){
        assertNotNull(controller.overview());authenticate(student);
        assertThrows(org.springframework.security.access.AccessDeniedException.class,()->controller.overview());
        assertThrows(org.springframework.security.access.AccessDeniedException.class,()->controller.students());
    }
    @Test void feePlansAndReceiptsPersistAndBalancesReconcile(){
        var plan=academy.saveFee(student.getId(),new BigDecimal("12000"),java.time.LocalDate.now().plusDays(30),null);
        assertNotNull(plan.getVersion());academy.recordPayment(student.getId(),new BigDecimal("4000"),"CASH","QA receipt");
        assertEquals(0,((BigDecimal)academy.fee(student.getId()).get("due")).compareTo(new BigDecimal("8000")));
        assertEquals(1,payments.findByStudentIdOrderByCreatedAtDesc(student.getId()).size());
    }
    @Test void publishedMarksGenerateAudienceNotificationsAndAbsentRemainsNull(){
        var p=new AcademyPost();p.setKind(AcademyPost.Kind.EXAM);p.setTitle("QA exam");p.setTotalMarks(100);p.setDate(java.time.LocalDate.now());posts.saveAndFlush(p);
        academy.saveMarks(p.getId(),List.of(new AcademyService.MarkInput(student.getId(),null)));
        assertNull(marks.findByExamId(p.getId()).getFirst().getMarks());
        academy.publishResults(p.getId(),true);assertTrue(posts.findById(p.getId()).orElseThrow().isResultsPublished());
        assertFalse(notices.findTop100ByUserIdOrderByCreatedAtDesc(student.getId()).isEmpty());
    }
}
