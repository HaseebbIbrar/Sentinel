package com.sentinel.backend.repo;

import com.sentinel.backend.domain.CaseNote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CaseNoteRepository extends JpaRepository<CaseNote, Long> {
    List<CaseNote> findByInvestigationCaseIdOrderByCreatedAtAsc(Long caseId);
}
