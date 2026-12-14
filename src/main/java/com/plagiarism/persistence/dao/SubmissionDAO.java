package com.plagiarism.persistence.dao;

import com.plagiarism.domain.Assignment;
import com.plagiarism.domain.SourceFile;
import com.plagiarism.domain.Submission;

import java.util.List;

public interface SubmissionDAO {
    void save(Submission submission, List<SourceFile> files);

    List<Submission> findForAnalysis(Assignment assignment);
}