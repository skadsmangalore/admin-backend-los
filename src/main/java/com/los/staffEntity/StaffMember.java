package com.los.staffEntity;

import com.los.branchEntity.Branch;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "LOS_STAFF")
public class StaffMember {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "los_staff_seq")
    @SequenceGenerator(name = "los_staff_seq", sequenceName = "LOS_STAFF_SEQ", allocationSize = 1)
    private Long id;

    @Column(name = "FULL_NAME", nullable = false, length = 200)
    private String fullName;

    @Column(name = "EMAIL", nullable = false, unique = true, length = 254)
    private String email;

    @Column(name = "PHONE", nullable = false, length = 10)
    private String phone;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "BRANCH_ID", nullable = false)
    private Branch branch;

    @Column(name = "ROLE", nullable = false, length = 40)
    private String role;

    @Column(name = "DATE_JOINED", nullable = false)
    private LocalDate dateJoined;

    @Column(name = "STATUS", nullable = false, length = 20)
    private String status = "Active";

    @Column(name = "PASSWORD_HASH", nullable = false, length = 255)
    private String passwordHash;

    @Column(name = "CREATED_AT", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_AT", nullable = false)
    private LocalDateTime updatedAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "LOS_STAFF_PERMISSION", joinColumns = @JoinColumn(name = "STAFF_ID"))
    @Column(name = "PERMISSION_CODE", nullable = false, length = 80)
    private Set<String> permissionCodes = new HashSet<>();

    public Long getId() { return id; }
    public String getFullName() { return fullName; }
    public void setFullName(String value) { fullName = value; }
    public String getEmail() { return email; }
    public void setEmail(String value) { email = value; }
    public String getPhone() { return phone; }
    public void setPhone(String value) { phone = value; }
    public Branch getBranch() { return branch; }
    public void setBranch(Branch value) { branch = value; }
    public String getRole() { return role; }
    public void setRole(String value) { role = value; }
    public LocalDate getDateJoined() { return dateJoined; }
    public void setDateJoined(LocalDate value) { dateJoined = value; }
    public String getStatus() { return status; }
    public void setStatus(String value) { status = value; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String value) { passwordHash = value; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime value) { createdAt = value; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime value) { updatedAt = value; }
    public Set<String> getPermissionCodes() { return permissionCodes; }
    public void setPermissionCodes(Set<String> value) { permissionCodes = value; }
}
