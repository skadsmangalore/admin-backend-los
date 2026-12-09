package com.los.documentMaster;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface DocumentMasterRepository extends JpaRepository<DocumentMaster, String> {
    List<DocumentMaster> findAllByOrderByDocumentNameAsc();
    boolean existsByDocumentCodeIgnoreCaseAndIdNot(String code, String id);
    boolean existsByDocumentCodeIgnoreCase(String code);
    @Query("select distinct a.documentId from DocumentApproval a where a.status = 'PENDING' and a.documentId is not null")
    List<String> pendingApprovalDocumentIds();
    @Modifying
    @Query(value="LOCK TABLE LOS_DOCUMENT_MASTER IN SHARE MODE WAIT 10", nativeQuery=true)
    void lockForLoanRequirements();
    // Serialize name checks and writes across application instances, including the empty-table case.
    @Modifying
    @Query(value="LOCK TABLE LOS_DOCUMENT_MASTER IN SHARE ROW EXCLUSIVE MODE WAIT 10", nativeQuery=true)
    void lockForNameValidation();
    @Query(value="SELECT LAST_NUMBER FROM LOS_DOCUMENT_CODE_COUNTER WHERE CODE_PREFIX = :prefix FOR UPDATE", nativeQuery=true)
    Long lockDocumentCodeCounter(@Param("prefix") String prefix);
    @Query(value="SELECT LAST_NUMBER FROM LOS_DOCUMENT_CODE_COUNTER WHERE CODE_PREFIX = :prefix", nativeQuery=true)
    Long readDocumentCodeCounter(@Param("prefix") String prefix);
    @Modifying
    @Query(value="UPDATE LOS_DOCUMENT_CODE_COUNTER SET LAST_NUMBER = :number WHERE CODE_PREFIX = :prefix", nativeQuery=true)
    int updateDocumentCodeCounter(@Param("prefix") String prefix, @Param("number") long number);
}
