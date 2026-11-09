package com.Lumina.entity.academy;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UuidGenerator;
import java.util.UUID;
import java.math.BigDecimal;
@Entity @Table(name="academy_marks",uniqueConstraints=@UniqueConstraint(columnNames={"exam_id","student_id"}))
@Getter @Setter @NoArgsConstructor
public class AcademyMark {
    @Id @UuidGenerator private UUID id;
    @Column(name="exam_id",nullable=false) private UUID examId;
    @Column(name="student_id",nullable=false) private UUID studentId;
    @Column(precision=8,scale=2) private BigDecimal marks;
}
