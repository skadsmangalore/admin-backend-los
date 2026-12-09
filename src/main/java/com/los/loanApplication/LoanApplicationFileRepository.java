package com.los.loanApplication;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import java.util.List;
import java.util.Optional;
public interface LoanApplicationFileRepository extends JpaRepository<LoanApplicationFile,String>, JpaSpecificationExecutor<LoanApplicationFile> {
    boolean existsByDocumentMasterId(String id);
    List<LoanApplicationFile> findByApplicationIdOrderByUploadedAtAsc(String id);
    Optional<LoanApplicationFile> findByIdAndApplicationId(String id,String applicationId);
}
