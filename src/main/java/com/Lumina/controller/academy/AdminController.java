package com.Lumina.controller.academy;

import com.Lumina.service.academy.*;
import com.Lumina.entity.academy.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.util.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@RestController @RequestMapping("/api/v1/admin") @PreAuthorize("hasRole('ADMIN')") @RequiredArgsConstructor
public class AdminController {
    private final AcademyService academy;
    private final AcademyStorage storage;
    private final AcademyRecovery recovery;
    private final AcademyPayments gateway;
    @GetMapping("/overview") public Object overview(){return academy.overview();}
    @GetMapping("/students") public Object students(){return academy.students();}
    @PostMapping("/students") public Object createStudent(@Valid @RequestBody AcademyService.StudentInput in){return academy.saveStudent(null,in);}
    @PutMapping("/students/{id}") public Object updateStudent(@PathVariable UUID id,@Valid @RequestBody AcademyService.StudentInput in){return academy.saveStudent(id,in);}
    public record Status(@NotNull String status){}
    @PatchMapping("/students/{id}/status") public void studentStatus(@PathVariable UUID id,@Valid @RequestBody Status in){academy.studentStatus(id,in.status());}
    @PostMapping("/students/{id}/reset") public void reset(@PathVariable UUID id){recovery.send(academy.requireStudent(id));}
    @GetMapping("/batches") public Object batches(){return academy.batches();}
    public record BatchInput(@NotBlank String name,Long version){}
    @PostMapping("/batches") public Object createBatch(@Valid @RequestBody BatchInput in){return academy.saveBatch(null,in.name(),null);}
    @PutMapping("/batches/{id}") public Object updateBatch(@PathVariable UUID id,@Valid @RequestBody BatchInput in){return academy.saveBatch(id,in.name(),in.version());}
    @DeleteMapping("/batches/{id}") public void deleteBatch(@PathVariable UUID id){academy.deleteBatch(id);}
    @GetMapping("/posts") public Object posts(@RequestParam AcademyPost.Kind kind){return academy.list(kind);}
    @PostMapping("/posts") public Object createPost(@Valid @RequestBody AcademyService.PostInput in){return academy.savePost(null,in);}
    @PutMapping("/posts/{id}") public Object updatePost(@PathVariable UUID id,@Valid @RequestBody AcademyService.PostInput in){return academy.savePost(id,in);}
    @DeleteMapping("/posts/{id}") public void deletePost(@PathVariable UUID id){academy.deletePost(id);}
    @PostMapping("/posts/{id}/cancel") public void cancel(@PathVariable UUID id){academy.cancel(id);}
    @PostMapping("/assets") public Object upload(@RequestParam MultipartFile file){return storage.upload(file);}
    @GetMapping("/posts/{id}/attachment") public Object attachment(@PathVariable UUID id,@RequestParam(defaultValue="false") boolean answer){return storage.open(id,answer);}
    @GetMapping("/exams/{id}/marks") public Object marks(@PathVariable UUID id){return academy.marks(id);}
    public record Marks(@NotNull @Size(max=1000) @Valid List<AcademyService.MarkInput> marks){}
    @PutMapping("/exams/{id}/marks") public void saveMarks(@PathVariable UUID id,@Valid @RequestBody Marks in){academy.saveMarks(id,in.marks());}
    public record Publication(boolean published){}
    @PatchMapping("/exams/{id}/publication") public void publish(@PathVariable UUID id,@RequestBody Publication in){academy.publishResults(id,in.published());}
    @GetMapping("/activity") public Object activity(@RequestParam(required=false) String type,@RequestParam(required=false) UUID postId,@RequestParam(defaultValue="0") int page){return academy.activity(type,postId,page);}
    @GetMapping("/fees") public Object fees(){return academy.students().stream().map(s->academy.fee(s.id())).toList();}
    @GetMapping("/fees/{id}") public Object fee(@PathVariable UUID id){return academy.fee(id);}
    public record FeeInput(@NotNull @DecimalMin("0") BigDecimal total,LocalDate nextDue,Long version){}
    @PutMapping("/fees/{id}") public Object fee(@PathVariable UUID id,@Valid @RequestBody FeeInput in){return academy.saveFee(id,in.total(),in.nextDue(),in.version());}
    public record Payment(@NotNull @DecimalMin("0.01") BigDecimal amount,@NotBlank String method,@Size(max=200) String reference){}
    @PostMapping("/fees/{id}/payments") public Object payment(@PathVariable UUID id,@Valid @RequestBody Payment in){return academy.recordPayment(id,in.amount(),in.method(),in.reference());}
    @PostMapping("/fees/{id}/remind") public void remind(@PathVariable UUID id){recovery.feeReminder(academy.requireStudent(id),academy.fee(id));}
    @GetMapping("/integrations") public Object integrations(){return Map.of("razorpay",gateway.configured(),"email",recovery.configured());}
    @GetMapping("/notifications") public Object notices(){return academy.notices();}
    @PatchMapping("/notifications/{id}") public void read(@PathVariable UUID id){academy.readNotice(id,false);}
    @DeleteMapping("/notifications/{id}") public void dismiss(@PathVariable UUID id){academy.readNotice(id,true);}
    @GetMapping("/preferences") public Object preferences(){return academy.preferences();}
    @PutMapping("/preferences") public void preferences(@RequestBody Set<String> muted){academy.savePreferences(muted);}
}
