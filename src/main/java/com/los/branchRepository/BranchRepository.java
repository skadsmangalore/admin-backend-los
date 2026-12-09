package com.los.branchRepository;

import com.los.branchEntity.Branch;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface BranchRepository extends JpaRepository<Branch, Long>, JpaSpecificationExecutor<Branch> {
    Optional<Branch> findByBranchIdIgnoreCase(String branchId);
    boolean existsByBranchIdIgnoreCase(String branchId);
    boolean existsByIfscCodeIgnoreCase(String ifscCode);
    boolean existsByBranchIdIgnoreCaseAndIdNot(String branchId, Long id);
    boolean existsByIfscCodeIgnoreCaseAndIdNot(String ifscCode, Long id);
    List<Branch> findByTypeIgnoreCase(String type);

    @Modifying
    @Query("UPDATE Branch b SET b.bankName = :bankName WHERE b.type = 'Sub Branch'")
    int updateAllSubBranchBankNames(@Param("bankName") String bankName);
}
