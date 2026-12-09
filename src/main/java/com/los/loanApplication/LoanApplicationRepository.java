package com.los.loanApplication;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.Collection;
import java.util.List;
public interface LoanApplicationRepository extends JpaRepository<LoanApplication,String>, JpaSpecificationExecutor<LoanApplication> {
    interface FolderDetails { String getId(); String getCustomerId(); String getCustomerName(); }
    @Query("select a.id as id, a.customerId as customerId, a.customerName as customerName from LoanApplication a where a.id in :ids")
    List<FolderDetails> findFolderDetails(@Param("ids") Collection<String> ids);
    long countByStatus(String status);
    // Lock the parent even before the first assessment exists, serializing concurrent saves.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from LoanApplication a where a.id = :id")
    Optional<LoanApplication> findForEligibilityUpdate(@Param("id") String id);
}
