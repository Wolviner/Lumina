package com.Lumina.service.academy;

import com.Lumina.entity.academy.*;
import com.Lumina.entity.academy.AcademyPost.Kind;
import com.Lumina.entity.identity.*;
import com.Lumina.repository.*;
import com.Lumina.repository.academy.*;
import com.Lumina.exception.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import java.util.*;
import java.time.*;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AcademyServiceTest {
    @Mock UserRepository users; @Mock BatchRepository batches; @Mock AcademyPostRepository posts;
    @Mock AcademyAssetRepository assets; @Mock VideoRepository videos; @Mock AcademyMarkRepository marks;
    @Mock AcademyActivityRepository activity; @Mock AcademyNoticeRepository notices; @Mock AcademyPreferenceRepository preferences;
    @Mock FeeAccountRepository accounts; @Mock FeePaymentRepository payments; @Mock PasswordEncoder encoder;
    @Mock AcademyMailService mail;
    @InjectMocks AcademyService service;
    UUID studentId=UUID.randomUUID(),batchId=UUID.randomUUID(),examId=UUID.randomUUID();
    User student;
    @BeforeEach void setup(){student=User.builder().id(studentId).email("student@example.test").fullName("Student").roles(Set.of(RoleType.STUDENT)).build();student.setBatchId(batchId);}
    @Test void targetingRequiresBothBatchAndIndividualMembership(){
        var post=new AcademyPost();post.getBatchIds().add(batchId);post.getStudentIds().add(UUID.randomUUID());
        assertFalse(service.visible(post,student));post.getStudentIds().add(studentId);assertTrue(service.visible(post,student));
        student.setBatchId(UUID.randomUUID());assertFalse(service.visible(post,student));
    }
    @Test void allAudienceIncludesStudentsWithoutBatchButNeverInactiveOrExpired(){
        var post=new AcademyPost();student.setBatchId(null);assertTrue(service.visible(post,student));
        post.setAvailableUntil(Instant.now().minusSeconds(1));assertFalse(service.visible(post,student));post.setAvailableUntil(null);
        student.suspend();assertFalse(service.visible(post,student));
    }
    @Test void privilegedAccountCannotBeDeactivatedAsStudent(){
        student.setRoles(Set.of(RoleType.STUDENT,RoleType.ADMIN));when(users.findById(studentId)).thenReturn(Optional.of(student));
        assertThrows(IllegalArgumentException.class,()->service.studentStatus(studentId,"SUSPENDED"));assertTrue(student.isActive());
    }
    @Test void suspensionAndRetirementKeepTheUserRecord(){
        when(users.findById(studentId)).thenReturn(Optional.of(student));service.studentStatus(studentId,"SUSPENDED");assertFalse(student.isActive());
        service.studentStatus(studentId,"ACTIVE");assertTrue(student.isActive());service.studentStatus(studentId,"DELETED");assertEquals("DELETED",student.accountStatus());verify(users,never()).delete(any());
    }
    @Test void cannotDeleteBatchThatStillTargetsContent(){
        var p=new AcademyPost();p.getBatchIds().add(batchId);when(users.findAll()).thenReturn(List.of());when(posts.findAll()).thenReturn(List.of(p));
        assertThrows(IllegalStateException.class,()->service.deleteBatch(batchId));verify(batches,never()).deleteById(any());
    }
    @Test void scoresOutsideAudienceAndAboveTotalAreRejected(){
        var exam=new AcademyPost();exam.setId(examId);exam.setKind(Kind.EXAM);exam.setTotalMarks(100);exam.getBatchIds().add(batchId);
        when(posts.findById(examId)).thenReturn(Optional.of(exam));when(users.findById(studentId)).thenReturn(Optional.of(student));
        assertThrows(IllegalArgumentException.class,()->service.saveMarks(examId,List.of(new AcademyService.MarkInput(studentId,new BigDecimal("101")))));
        student.setBatchId(UUID.randomUUID());assertThrows(IllegalArgumentException.class,()->service.saveMarks(examId,List.of(new AcademyService.MarkInput(studentId,BigDecimal.TEN))));verify(marks,never()).save(any());
    }
    @Test void zeroIsAValidScoreAndBlankIsAbsent(){
        var exam=new AcademyPost();exam.setId(examId);exam.setKind(Kind.EXAM);exam.setTotalMarks(100);
        when(posts.findById(examId)).thenReturn(Optional.of(exam));when(users.findById(studentId)).thenReturn(Optional.of(student));
        service.saveMarks(examId,List.of(new AcademyService.MarkInput(studentId,BigDecimal.ZERO)));
        ArgumentCaptor<AcademyMark> capture=ArgumentCaptor.forClass(AcademyMark.class);verify(marks).save(capture.capture());assertEquals(BigDecimal.ZERO,capture.getValue().getMarks());
        clearInvocations(marks);service.saveMarks(examId,List.of(new AcademyService.MarkInput(studentId,null)));verify(marks).save(capture.capture());assertNull(capture.getValue().getMarks());
    }
    @Test void offlinePaymentCannotExceedActualBalance(){
        when(users.findById(studentId)).thenReturn(Optional.of(student));var account=new FeeAccount();account.setStudentId(studentId);account.setTotal(new BigDecimal("1000"));
        when(accounts.lockById(studentId)).thenReturn(Optional.of(account));when(accounts.findById(studentId)).thenReturn(Optional.of(account));
        var old=new FeePayment();old.setAmount(new BigDecimal("700"));old.setConfirmed(true);when(payments.findByStudentIdOrderByCreatedAtDesc(studentId)).thenReturn(List.of(old));
        assertThrows(IllegalArgumentException.class,()->service.recordPayment(studentId,new BigDecimal("301"),"CASH","receipt"));verify(payments,never()).saveAndFlush(any());
        assertEquals(new BigDecimal("300"),service.fee(studentId).get("due"));
    }
    @Test void signingRejectsTamperingAndMalformedHex(){
        String signature="0af7291b52b58b2e6d755ad59934a14cc3f31f13c4a14c243bd2e55cfd769900";
        assertFalse(AcademyPayments.signature("changed",signature,"secret"));assertFalse(AcademyPayments.signature("body","malformed","secret"));
        try{var mac=javax.crypto.Mac.getInstance("HmacSHA256");mac.init(new javax.crypto.spec.SecretKeySpec("secret".getBytes(),"HmacSHA256"));String valid=HexFormat.of().formatHex(mac.doFinal("body".getBytes()));assertTrue(AcademyPayments.signature("body",valid,"secret"));}catch(Exception e){fail(e);}
    }
    @Test void suspensionIsReflectedBySecurityPrincipal(){var principal=new com.Lumina.configuration.UserPrincipal(student);assertTrue(principal.isEnabled());student.suspend();assertFalse(principal.isEnabled());assertFalse(principal.isAccountNonLocked());}
}
