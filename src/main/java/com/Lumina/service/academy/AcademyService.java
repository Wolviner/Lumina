package com.Lumina.service.academy;

import com.Lumina.entity.academy.*;
import com.Lumina.entity.academy.AcademyPost.Kind;
import com.Lumina.entity.identity.*;
import com.Lumina.entity.content.VideoStatus;
import com.Lumina.repository.*;
import com.Lumina.repository.academy.*;
import com.Lumina.exception.*;
import com.Lumina.util.SecurityUtils;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.data.domain.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

@Service @RequiredArgsConstructor @Transactional
public class AcademyService {
    private final UserRepository users;
    private final BatchRepository batches;
    private final AcademyPostRepository posts;
    private final AcademyAssetRepository assets;
    private final VideoRepository videos;
    private final AcademyMarkRepository marks;
    private final AcademyActivityRepository activity;
    private final AcademyNoticeRepository notices;
    private final AcademyPreferenceRepository preferences;
    private final FeeAccountRepository accounts;
    private final FeePaymentRepository payments;
    private final PasswordEncoder encoder;
    private final AcademyMailService mail;

    public record StudentInput(@NotBlank @Size(max=100) String fullName,
        @NotBlank @Email @Size(max=255) String email,
        @Pattern(regexp="[a-z0-9._-]{3,30}") String loginId, UUID batchId, String password) {}
    public record StudentView(UUID id,String fullName,String email,String loginId,UUID batchId,String status,Instant createdAt) {}
    public StudentView studentView(User u) {
        return new StudentView(u.getId(),u.getFullName(),u.getEmail(),u.getLoginId(),u.getBatchId(),u.accountStatus(),u.getCreatedAt());
    }
    public List<User> studentUsers() { return users.findAll().stream().filter(u->u.getRoles().contains(RoleType.STUDENT) && !u.accountStatus().equals("DELETED")).toList(); }
    public List<StudentView> students() { return users.findAll().stream().filter(u->u.getRoles().contains(RoleType.STUDENT)).sorted(Comparator.comparing(User::getFullName,String.CASE_INSENSITIVE_ORDER)).map(this::studentView).toList(); }
    public User studentRecord(UUID id) {
        User u=users.findById(id).orElseThrow(()->new ResourceNotFoundException("Student not found"));
        if(!u.getRoles().contains(RoleType.STUDENT))throw new ResourceNotFoundException("Student not found");return u;
    }
    public User requireStudent(UUID id) {
        User u=users.findById(id).orElseThrow(()->new ResourceNotFoundException("Student not found"));
        if(!u.getRoles().contains(RoleType.STUDENT) || u.accountStatus().equals("DELETED")) throw new ResourceNotFoundException("Student not found");
        return u;
    }
    public StudentView saveStudent(UUID id,StudentInput in) {
        User u=id==null?new User():requireStudent(id);
        String email=in.email().trim().toLowerCase(Locale.ROOT);
        users.findByEmailIgnoreCase(email).filter(other->!other.getId().equals(id)).ifPresent(other->{throw new IllegalArgumentException("Email already in use");});
        String login=in.loginId()==null || in.loginId().isBlank()?null:in.loginId();
        if(login!=null) users.findByLoginId(login).filter(other->!other.getId().equals(id)).ifPresent(other->{throw new IllegalArgumentException("Login ID already in use");});
        if(in.batchId()!=null && !batches.existsById(in.batchId())) throw new IllegalArgumentException("Batch not found");
        if(id==null) { validatePassword(in.password()); u.setPasswordHash(encoder.encode(in.password()));u.setRoles(new HashSet<>(Set.of(RoleType.STUDENT))); }
        u.setFullName(in.fullName().trim());u.setEmail(email);u.setLoginId(login);u.setBatchId(in.batchId());
        return studentView(users.saveAndFlush(u));
    }
    public static void validatePassword(String password) {
        if(password==null || password.length()<10 || password.length()>72 || !password.matches(".*[A-Z].*") || !password.matches(".*[0-9].*") || !password.matches(".*[^A-Za-z0-9].*"))
            throw new IllegalArgumentException("Use 10–72 characters including an uppercase letter, number and symbol");
    }
    public void studentStatus(UUID id,String status) {
        User u=studentRecord(id);
        // Combined mentor/admin identities cannot be disabled through the student portal.
        if(u.getRoles().contains(RoleType.ADMIN)||u.getRoles().contains(RoleType.MENTOR)) throw new IllegalArgumentException("Manage privileged accounts outside student administration");
        switch(status) { case "ACTIVE"->u.activate();case "SUSPENDED"->u.suspend();case "DELETED"->u.retire();default->throw new IllegalArgumentException("Unknown status"); }
        if(!u.isActive()){u.setCredentialsChangedAt(Instant.now());u.setCredentialsVersion(u.getCredentialsVersion()+1);}
    }
    public List<Map<String,Object>> batches() {
        var students=studentUsers();
        return batches.findAll().stream().sorted(Comparator.comparing(Batch::getName)).map(b->Map.<String,Object>of("id",b.getId(),"name",b.getName(),"version",b.getVersion(),"students",students.stream().filter(u->b.getId().equals(u.getBatchId())).count())).toList();
    }
    public Batch saveBatch(UUID id,String name,Long version) {
        if(name==null||name.isBlank()||name.trim().length()>100) throw new IllegalArgumentException("A batch name of up to 100 characters is required");
        Batch b=id==null?new Batch():batches.findById(id).orElseThrow(()->new ResourceNotFoundException("Batch not found"));
        if(id!=null&&!Objects.equals(b.getVersion(),version)) throw new IllegalStateException("Batch changed. Reload before saving.");
        if(!name.trim().equalsIgnoreCase(b.getName())&&batches.existsByNameIgnoreCase(name.trim())) throw new IllegalArgumentException("Batch name already exists");
        b.setName(name.trim());return batches.saveAndFlush(b);
    }
    public void deleteBatch(UUID id) {
        if(studentUsers().stream().anyMatch(u->id.equals(u.getBatchId())) || posts.findAll().stream().anyMatch(p->p.getBatchIds().contains(id)))
            throw new IllegalStateException("Reassign students and content before deleting this batch");
        batches.deleteById(id);
    }
    public record PostInput(@NotNull Kind kind,@NotBlank @Size(max=200) String title,
        @Size(max=120) String subject,@Size(max=80) String category,@Size(max=10000) String description,
        @Size(max=1500) String link,LocalDate date,Instant startsAt,Instant availableUntil,
        Instant questionReleaseAt,Instant answerReleaseAt,UUID videoId,UUID assetId,UUID answerAssetId,
        Integer totalMarks,Integer weekday,LocalTime time,String mode,@Size(max=1000) Set<UUID> batchIds,@Size(max=2000) Set<UUID> studentIds,
        boolean notifyStudents,Long version,Set<Integer> repeatDays,LocalDate repeatUntil) {}

    private AcademyPost snapshot(AcademyPost post) {
        var copy=new AcademyPost();org.springframework.beans.BeanUtils.copyProperties(post,copy);
        copy.setBatchIds(new HashSet<>(post.getBatchIds()));copy.setStudentIds(new HashSet<>(post.getStudentIds()));return copy;
    }
    public List<AcademyPost> list(Kind kind) { return posts.findByKindOrderByCreatedAtDesc(kind).stream().map(this::snapshot).toList(); }
    public AcademyPost requirePost(UUID id) { return posts.findById(id).orElseThrow(()->new ResourceNotFoundException("Item not found")); }
    public List<AcademyPost> savePost(UUID id,PostInput in) {
        AcademyPost p=id==null?new AcademyPost():requirePost(id);
        if(id!=null && (!Objects.equals(p.getVersion(),in.version())||p.getKind()!=in.kind())) throw new IllegalStateException("Item changed. Reload before saving.");
        validatePost(in);
        p.setKind(in.kind());p.setTitle(in.title().trim());p.setSubject(in.subject());p.setCategory(in.category());p.setDescription(in.description());p.setLink(in.link());
        p.setDate(in.date());p.setStartsAt(in.startsAt());p.setAvailableUntil(in.availableUntil());p.setQuestionReleaseAt(in.questionReleaseAt());p.setAnswerReleaseAt(in.answerReleaseAt());
        p.setVideoId(in.videoId());p.setAssetId(in.assetId());p.setAnswerAssetId(in.answerAssetId());p.setTotalMarks(in.totalMarks());p.setWeekday(in.weekday());p.setTime(in.time());p.setMode(in.mode());
        p.setBatchIds(new HashSet<>(Objects.requireNonNullElse(in.batchIds(),Set.of())));p.setStudentIds(new HashSet<>(Objects.requireNonNullElse(in.studentIds(),Set.of())));
        if(p.getKind()==Kind.EXAM && id!=null && marks.findByExamId(id).stream().anyMatch(m->m.getMarks()!=null&&m.getMarks().compareTo(BigDecimal.valueOf(in.totalMarks()))>0))
            throw new IllegalArgumentException("Total marks cannot be lower than an existing score");
        var saved=new ArrayList<AcademyPost>();saved.add(posts.saveAndFlush(p));
        // Explicit bounded occurrence generation, no unbounded background scheduler.
        if(id==null && in.repeatDays()!=null&&!in.repeatDays().isEmpty()) {
            if(in.kind()!=Kind.LIVE_CLASS&&in.kind()!=Kind.EXAM) throw new IllegalArgumentException("Only classes and exams can repeat");
            LocalDate start=in.kind()==Kind.LIVE_CLASS?in.startsAt().atZone(ZoneId.of("Asia/Kolkata")).toLocalDate():in.date();
            if(in.repeatUntil()==null||in.repeatUntil().isBefore(start)||in.repeatUntil().isAfter(start.plusDays(90))||in.repeatDays().stream().anyMatch(day->day<1||day>7))
                throw new IllegalArgumentException("Choose repeat weekdays and an end date within 90 days");
            UUID series=UUID.randomUUID();p.setSeriesId(series);
            for(LocalDate d=start.plusDays(1);!d.isAfter(in.repeatUntil());d=d.plusDays(1)) if(in.repeatDays().contains(d.getDayOfWeek().getValue())) {
                AcademyPost copy=new AcademyPost();org.springframework.beans.BeanUtils.copyProperties(p,copy,"id","version","createdAt","batchIds","studentIds");
                copy.setBatchIds(new HashSet<>(p.getBatchIds()));copy.setStudentIds(new HashSet<>(p.getStudentIds()));copy.setDate(d);
                long days=java.time.temporal.ChronoUnit.DAYS.between(start,d);
                if(p.getStartsAt()!=null)copy.setStartsAt(p.getStartsAt().plus(Duration.ofDays(days)));
                if(p.getQuestionReleaseAt()!=null)copy.setQuestionReleaseAt(p.getQuestionReleaseAt().plus(Duration.ofDays(days)));
                if(p.getAnswerReleaseAt()!=null)copy.setAnswerReleaseAt(p.getAnswerReleaseAt().plus(Duration.ofDays(days)));
                if(p.getAvailableUntil()!=null)copy.setAvailableUntil(p.getAvailableUntil().plus(Duration.ofDays(days)));
                saved.add(posts.save(copy));
            }
        }
        if(in.notifyStudents()) notifyPost(p,p.getKind().name(),p.getTitle());
        return saved;
    }
    private void validatePost(PostInput in) {
        if(in.batchIds()!=null) for(UUID id:in.batchIds()) if(!batches.existsById(id))throw new IllegalArgumentException("Batch not found");
        if(in.studentIds()!=null) for(UUID id:in.studentIds())requireStudent(id);
        for(UUID id:Arrays.asList(in.assetId(),in.answerAssetId())) if(id!=null&&!assets.existsById(id))throw new IllegalArgumentException("Upload the attachment first");
        if(in.link()!=null&&!in.link().isBlank()) {
            java.net.URI uri;
            try {uri=java.net.URI.create(in.link());}catch(Exception e){throw new IllegalArgumentException("Invalid link");}
            if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null)throw new IllegalArgumentException("Use a full HTTPS link");
        }
        if(in.kind()==Kind.RECORDING) {
            if(in.videoId()==null) throw new IllegalArgumentException("Upload a recording first");
            var v=videos.findById(in.videoId()).orElseThrow(()->new IllegalArgumentException("Recording not found"));
            if(v.getLesson()!=null)throw new IllegalArgumentException("Course lesson videos remain in their original courses; upload an academy recording separately");
            if(v.getStatus()!=VideoStatus.READY)throw new IllegalStateException("Wait for video processing to finish before publishing");
        }
        if((in.kind()==Kind.NOTE||in.kind()==Kind.LIBRARY)&&in.assetId()==null)throw new IllegalArgumentException("Upload a document first");
        if(in.kind()==Kind.LIVE_CLASS && (in.startsAt()==null||in.link()==null||in.link().isBlank()))throw new IllegalArgumentException("Class time and meeting link are required");
        if(in.kind()==Kind.EXAM && (in.date()==null||in.totalMarks()==null||in.totalMarks()<1||in.totalMarks()>100000))throw new IllegalArgumentException("Exam date and valid total marks are required");
        if(in.kind()==Kind.TIMETABLE && (in.weekday()==null||in.weekday()<1||in.weekday()>7||in.time()==null||!Set.of("ONLINE","OFFLINE","HYBRID").contains(Objects.requireNonNullElse(in.mode(),""))))throw new IllegalArgumentException("Day, time and mode are required");
        if(in.availableUntil()!=null) {
            if(in.startsAt()!=null&&!in.availableUntil().isAfter(in.startsAt()))throw new IllegalArgumentException("Expiry must follow the start time");
            for(Instant release:Arrays.asList(in.questionReleaseAt(),in.answerReleaseAt())) if(release!=null&&!release.isBefore(in.availableUntil()))throw new IllegalArgumentException("Release must be before expiry");
        }
    }
    public boolean visible(AcademyPost p,User user) {
        if(!user.isActive()||p.isCancelled() || p.getAvailableUntil()!=null&&!p.getAvailableUntil().isAfter(Instant.now()))return false;
        return (p.getBatchIds().isEmpty() || user.getBatchId()!=null&&p.getBatchIds().contains(user.getBatchId()))
            && (p.getStudentIds().isEmpty() || p.getStudentIds().contains(user.getId()));
    }
    public AcademyPost requireVisible(UUID id) {
        var p=requirePost(id);
        if(SecurityUtils.hasRole("ADMIN"))return p;
        User u=users.findById(SecurityUtils.getCurrentUserId()).orElseThrow(()->new UnauthorizedException("Sign in required"));
        if(!visible(p,u))throw new UnauthorizedException("This item is unavailable for your account");return p;
    }
    public void requireVideo(UUID videoId) {
        if(SecurityUtils.hasRole("ADMIN"))return;
        if(posts.findByVideoId(videoId).stream().noneMatch(p->{try{requireVisible(p.getId());return true;}catch(UnauthorizedException ex){return false;}}))throw new UnauthorizedException("Recording access required");
    }
    public void notifyPost(AcademyPost p,String type,String title) {
        for(User u:users.findAll()) if(u.isActive()&&(u.getRoles().contains(RoleType.ADMIN)||(u.getRoles().contains(RoleType.STUDENT)&&audience(p,u)&&(p.getAvailableUntil()==null||p.getAvailableUntil().isAfter(Instant.now()))))) {
            if(preferences.findById(u.getId()).map(pref->pref.getMuted().contains(type)).orElse(false))continue;
            AcademyNotice n=new AcademyNotice();n.setUserId(u.getId());n.setPostId(p.getId());n.setType(type);n.setTitle(title);notices.save(n);
            mail.queue(u.getEmail(),"Lumina · "+title,"Your academy has an update: "+title+". Sign in to view the details.");
        }
    }
    public void log(String type,UUID postId,String title) {
        UUID id=SecurityUtils.getCurrentUserId();if(id==null)return;
        users.findById(id).ifPresent(u->logForUser(u,type,postId,title));
    }
    public void logForUser(User u,String type,UUID postId,String title) {var a=new AcademyActivity();a.setUserId(u.getId());a.setUserName(u.getFullName());a.setType(type);a.setPostId(postId);a.setTitle(title);activity.save(a);}
    public Page<AcademyActivity> activity(String type,UUID postId,int page) {
        var pageable=PageRequest.of(Math.max(0,page),50,Sort.by("createdAt").descending());
        if(postId!=null)return activity.findByPostId(postId,pageable);
        return type==null||type.isBlank()?activity.findAll(pageable):activity.findByType(type,pageable);
    }
    public void deletePost(UUID id) { requirePost(id);posts.deleteById(id); }
    public void cancel(UUID id) { var p=requirePost(id);p.setCancelled(true);notifyPost(p,"LIVE_CLASS","Class cancelled: "+p.getTitle()); }
    public record MarkInput(@NotNull UUID studentId,@DecimalMin("0") BigDecimal marks) {}
    public void saveMarks(UUID id,List<MarkInput> inputs) {
        var exam=requirePost(id);if(exam.getKind()!=Kind.EXAM)throw new IllegalArgumentException("Choose an exam");
        for(var input:inputs) {
            var student=requireStudent(input.studentId());
            if(!audience(exam,student))throw new IllegalArgumentException("Student is outside this exam's audience");
            if(input.marks()!=null&&(input.marks().signum()<0||input.marks().compareTo(BigDecimal.valueOf(exam.getTotalMarks()))>0))throw new IllegalArgumentException("Marks must be between zero and total marks");
            var m=marks.findByExamIdAndStudentId(id,input.studentId()).orElseGet(AcademyMark::new);
            m.setExamId(id);m.setStudentId(input.studentId());m.setMarks(input.marks());marks.save(m);
        }
        log("MARKS",id,exam.getTitle());
    }
    public boolean audience(AcademyPost p,User u) { return (p.getBatchIds().isEmpty()||p.getBatchIds().contains(u.getBatchId()))&&(p.getStudentIds().isEmpty()||p.getStudentIds().contains(u.getId())); }
    public List<AcademyMark> marks(UUID id) { var p=requireVisible(id);if(!SecurityUtils.hasRole("ADMIN")&&!p.isResultsPublished())throw new UnauthorizedException("Results are not published");return marks.findByExamId(id); }
    public void publishResults(UUID id,boolean publish) { var p=requirePost(id);if(p.getKind()!=Kind.EXAM)throw new IllegalArgumentException("Choose an exam");p.setResultsPublished(publish);if(publish)notifyPost(p,"RESULT","Results published: "+p.getTitle()); }
    public Map<String,Object> fee(UUID id) {
        var student=studentRecord(id);var a=accounts.findById(id).orElseGet(()->{var x=new FeeAccount();x.setStudentId(id);return x;});
        var history=payments.findByStudentIdOrderByCreatedAtDesc(id);
        BigDecimal paid=history.stream().filter(FeePayment::isConfirmed).map(FeePayment::getAmount).reduce(BigDecimal.ZERO,BigDecimal::add);
        var result=new LinkedHashMap<String,Object>();result.put("student",studentView(student));result.put("account",a);result.put("payments",history);result.put("paid",paid);result.put("due",a.getTotal().subtract(paid).max(BigDecimal.ZERO));return result;
    }
    public FeeAccount saveFee(UUID id,BigDecimal total,LocalDate nextDue,Long version) {
        studentRecord(id);if(total==null||total.signum()<0||total.scale()>2||total.compareTo(new BigDecimal("10000000"))>0)throw new IllegalArgumentException("Invalid fee total");
        var a=accounts.lockById(id).orElseGet(()->{var x=new FeeAccount();x.setStudentId(id);return x;});
        if(!Objects.equals(a.getVersion(),version))throw new IllegalStateException("Fee account changed; reload before saving");
        BigDecimal paid=(BigDecimal)fee(id).get("paid");if(total.compareTo(paid)<0)throw new IllegalArgumentException("Fee total cannot be less than recorded payments");
        a.setTotal(total);a.setNextDue(nextDue);return accounts.saveAndFlush(a);
    }
    public FeePayment recordPayment(UUID id,BigDecimal amount,String method,String reference) {
        studentRecord(id);accounts.lockById(id).orElseThrow(()->new IllegalArgumentException("Set the fee total first"));
        if(amount==null||amount.signum()<=0||amount.scale()>2||amount.compareTo((BigDecimal)fee(id).get("due"))>0)throw new IllegalArgumentException("Payment must be positive and cannot exceed the balance");
        if(!Set.of("CASH","BANK_TRANSFER","UPI","CHEQUE").contains(method))throw new IllegalArgumentException("Choose a payment method");
        if(reference!=null&&reference.length()>200)throw new IllegalArgumentException("Reference is too long");
        var p=new FeePayment();p.setStudentId(id);p.setAmount(amount);p.setMethod(method);p.setReference(reference);p.setConfirmed(true);payments.saveAndFlush(p);log("FEES",null,"Recorded payment for "+studentRecord(id).getFullName());return p;
    }
    public List<AcademyNotice> notices() { return notices.findTop100ByUserIdOrderByCreatedAtDesc(SecurityUtils.getCurrentUserId()); }
    public void readNotice(UUID id,boolean remove) {
        var n=notices.findById(id).orElseThrow(()->new ResourceNotFoundException("Notification not found"));
        if(!n.getUserId().equals(SecurityUtils.getCurrentUserId()))throw new UnauthorizedException("Not your notification");
        if(remove)notices.delete(n);else n.setRead(true);
    }
    public Set<String> preferences() { return preferences.findById(SecurityUtils.getCurrentUserId()).map(p->Set.copyOf(p.getMuted())).orElse(Set.of()); }
    public void savePreferences(Set<String> muted) {
        if(!Set.of("RECORDING","NOTE","LIBRARY","UPDATE","LIVE_CLASS","EXAM","RESULT","FEES").containsAll(muted))throw new IllegalArgumentException("Unknown notification category");
        var p=new AcademyPreference();p.setUserId(SecurityUtils.getCurrentUserId());p.setMuted(new HashSet<>(muted));preferences.save(p);
    }
    public Map<String,Object> overview() {
        var all=posts.findAll();var stats=new LinkedHashMap<String,Object>();
        stats.put("students",studentUsers().size());stats.put("activeStudents",studentUsers().stream().filter(User::isActive).count());stats.put("batches",batches.count());
        for(var kind:Kind.values())stats.put(kind.name(),all.stream().filter(p->p.getKind()==kind).count());
        stats.put("upcoming",all.stream().filter(p->p.getKind()==Kind.LIVE_CLASS&&!p.isCancelled()&&p.getStartsAt()!=null&&p.getStartsAt().isAfter(Instant.now())).sorted(Comparator.comparing(AcademyPost::getStartsAt)).limit(5).map(this::snapshot).toList());
        stats.put("pendingResults",all.stream().filter(p->p.getKind()==Kind.EXAM&&!p.isResultsPublished()).count());
        var fees=students().stream().map(u->fee(u.id())).toList();
        stats.put("collected",fees.stream().map(f->(BigDecimal)f.get("paid")).reduce(BigDecimal.ZERO,BigDecimal::add));
        stats.put("outstanding",fees.stream().map(f->(BigDecimal)f.get("due")).reduce(BigDecimal.ZERO,BigDecimal::add));
        stats.put("overdue",fees.stream().filter(f->{var a=(FeeAccount)f.get("account");return a.getNextDue()!=null&&a.getNextDue().isBefore(LocalDate.now(ZoneId.of("Asia/Kolkata")))&&((BigDecimal)f.get("due")).signum()>0;}).count());
        stats.put("recentActivity",activity(null,null,0).getContent().stream().limit(6).toList());
        var events=activity.findAll();var days=new ArrayList<Map<String,Object>>();for(int i=6;i>=0;i--){LocalDate d=LocalDate.now(ZoneId.of("Asia/Kolkata")).minusDays(i);long count=events.stream().filter(a->a.getCreatedAt()!=null&&a.getCreatedAt().atZone(ZoneId.of("Asia/Kolkata")).toLocalDate().equals(d)).count();days.add(Map.of("date",d,"count",count));}stats.put("engagement",days);
        return stats;
    }
}
