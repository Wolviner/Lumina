package com.Lumina.controller.academy;
import com.Lumina.service.academy.*;
import com.Lumina.entity.academy.*;
import com.Lumina.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import java.util.*;
import java.math.BigDecimal;

/** Student API is ready for the separately approved student interface. */
@RestController @RequiredArgsConstructor
public class AcademyController {
    private final AcademyService academy;
    private final AcademyStorage storage;
    private final AcademyPayments payments;
    private final AcademyRecovery recovery;
    @GetMapping("/api/v1/academy/posts") @PreAuthorize("hasRole('STUDENT')")
    public Object posts(@RequestParam AcademyPost.Kind kind){
        var u=academy.requireStudent(SecurityUtils.getCurrentUserId());
        return academy.list(kind).stream().filter(p->academy.visible(p,u)).map(p->{
            var copy=new AcademyPost();org.springframework.beans.BeanUtils.copyProperties(p,copy);
            if(copy.getQuestionReleaseAt()!=null&&copy.getQuestionReleaseAt().isAfter(java.time.Instant.now()))copy.setAssetId(null);
            if(copy.getAnswerReleaseAt()!=null&&copy.getAnswerReleaseAt().isAfter(java.time.Instant.now()))copy.setAnswerAssetId(null);
            copy.setStudentIds(Set.of());return copy;
        }).toList();
    }
    @GetMapping("/api/v1/academy/posts/{id}/attachment") @PreAuthorize("hasRole('STUDENT')") public Object open(@PathVariable UUID id,@RequestParam(defaultValue="false") boolean answer){return storage.open(id,answer);}
    @PostMapping("/api/v1/academy/posts/{id}/view") @PreAuthorize("hasRole('STUDENT')") public void view(@PathVariable UUID id){var p=academy.requireVisible(id);academy.log(p.getKind().name(),id,p.getTitle());}
    @GetMapping("/api/v1/academy/exams/{id}/marks") @PreAuthorize("hasRole('STUDENT')") public Object marks(@PathVariable UUID id){return academy.marks(id);}
    @GetMapping("/api/v1/academy/fees") @PreAuthorize("hasRole('STUDENT')") public Object fees(){return academy.fee(SecurityUtils.getCurrentUserId());}
    public record Order(@NotNull @DecimalMin("0.01") BigDecimal amount){}
    @PostMapping("/api/v1/academy/fees/order") @PreAuthorize("hasRole('STUDENT')") public Object order(@Valid @RequestBody Order in){return payments.order(in.amount());}
    public record Verification(@NotBlank String orderId,@NotBlank String paymentId,@NotBlank String signature){}
    @PostMapping("/api/v1/academy/fees/verify") @PreAuthorize("hasRole('STUDENT')") public void verify(@Valid @RequestBody Verification in){payments.verify(in.orderId(),in.paymentId(),in.signature());}
    @PostMapping("/api/v1/auth/razorpay/webhook") public void webhook(@RequestBody String raw,@RequestHeader("X-Razorpay-Signature") String signature){payments.webhook(raw,signature);}
    public record Reset(@NotBlank String token,@NotBlank String password){}
    @PostMapping("/api/v1/auth/reset-password") public void reset(@Valid @RequestBody Reset in){recovery.reset(in.token(),in.password());}
    @GetMapping("/api/v1/academy/notifications") @PreAuthorize("hasRole('STUDENT')") public Object notices(){return academy.notices();}
    @PatchMapping("/api/v1/academy/notifications/{id}") @PreAuthorize("hasRole('STUDENT')") public void read(@PathVariable UUID id){academy.readNotice(id,false);}
    @DeleteMapping("/api/v1/academy/notifications/{id}") @PreAuthorize("hasRole('STUDENT')") public void dismiss(@PathVariable UUID id){academy.readNotice(id,true);}
    @GetMapping("/api/v1/academy/preferences") @PreAuthorize("hasRole('STUDENT')") public Object preferences(){return academy.preferences();}
    @PutMapping("/api/v1/academy/preferences") @PreAuthorize("hasRole('STUDENT')") public void preferences(@RequestBody Set<String> muted){academy.savePreferences(muted);}
}
