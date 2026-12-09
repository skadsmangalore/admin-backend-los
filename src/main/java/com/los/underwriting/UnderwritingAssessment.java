package com.los.underwriting;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "LOS_UNDERWRITING_ASSESSMENT")
@Getter
@Setter
public class UnderwritingAssessment {
    @Id
    @Column(name = "ASSESSMENT_ID", length = 40)
    private String id;

    @Column(name = "APPLICATION_ID", nullable = false, length = 40)
    private String applicationId;

    @Column(name = "STATUS", nullable = false, length = 30)
    private String status;

    @Lob
    @Column(name = "ASSESSMENT_JSON", nullable = false)
    private String assessmentJson;

    @Column(name = "CREATED_BY", nullable = false, length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT", nullable = false)
    private LocalDateTime createdAt;
}
