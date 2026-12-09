package com.los.eligibility;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** The current indicative assessment for an application; saving it does not approve a loan. */
@Entity
@Table(name = "LOS_ELIGIBILITY_ASSESSMENT", uniqueConstraints = @UniqueConstraint(name = "UK_LOS_EL_APPLICATION", columnNames = "APPLICATION_ID"))
@Getter
@Setter
public class EligibilityAssessment {
    @Id
    @Column(name = "ASSESSMENT_ID", length = 40)
    private String id;

    @Column(name = "APPLICATION_ID", nullable = false, length = 40)
    private String applicationId;

    @Column(name = "DECISION", nullable = false, length = 20)
    private String decision;

    @Column(name = "INPUTS_HASH", nullable = false, length = 8)
    private String inputsHash;

    @Column(name = "APPLICATION_UPDATED_AT", nullable = false)
    private LocalDateTime applicationUpdatedAt;

    @Lob
    @Column(name = "RESULT_JSON", nullable = false)
    private String resultJson;

    @Column(name = "CREATED_BY", nullable = false, length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", nullable = false, length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT", nullable = false)
    private LocalDateTime updatedAt;
}
