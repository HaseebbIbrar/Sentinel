package com.sentinel.backend.repo;

import com.sentinel.backend.domain.Attachment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface AttachmentRepository extends JpaRepository<Attachment, Long> {

    /** Photo details without the image bytes. */
    interface PhotoMeta {
        Long getId();
        String getUploaderName();
        String getUploaderRole();
        String getCaption();
        String getContentType();
        long getSizeBytes();
        LocalDateTime getCreatedAt();
    }

    List<PhotoMeta> findByReportIdOrderByCreatedAtAsc(Long reportId);

    List<PhotoMeta> findByInvestigationCaseIdOrderByCreatedAtAsc(Long caseId);

    long countByReportId(Long reportId);

    long countByInvestigationCaseId(Long caseId);
}
