package com.los.documentMaster;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Entity
@Table(name = "LOS_DOCUMENT_MASTER")
@Getter @Setter
public class DocumentMaster {
    @Id @Column(name="DOCUMENT_MASTER_ID", length=40) private String id;
    @Column(name="DOCUMENT_CODE", nullable=false, unique=true, length=60) private String documentCode;
    @Column(name="DOCUMENT_NAME", nullable=false, length=200) private String documentName;
    @Column(name="STATUS", nullable=false, length=20) private String status;
    @Lob @Column(name="CONFIG_JSON", nullable=false) private String configJson;
    @Column(name="CREATED_AT", nullable=false) private LocalDateTime createdAt;
    @Column(name="UPDATED_AT", nullable=false) private LocalDateTime updatedAt;
    @Column(name="CREATED_BY", nullable=false, length=100) private String createdBy;
    @Column(name="UPDATED_BY", nullable=false, length=100) private String updatedBy;
    @Version @Column(name="VERSION", nullable=false) private Long version;
}
