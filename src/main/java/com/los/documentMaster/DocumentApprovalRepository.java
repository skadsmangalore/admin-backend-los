package com.los.documentMaster;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface DocumentApprovalRepository extends JpaRepository<DocumentApproval,String> {
    List<DocumentApproval> findAllByOrderBySubmittedAtDesc();
    boolean existsByDocumentIdAndStatus(String documentId,String status);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from DocumentApproval r where r.id=:id")
    Optional<DocumentApproval> lockRequest(@Param("id") String id);
    @Modifying @Query(value="LOCK TABLE LOS_DOCUMENT_APPROVAL IN SHARE ROW EXCLUSIVE MODE WAIT 10",nativeQuery=true)
    void lockSubmissions();
}
