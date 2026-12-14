package com.plagiarism.persistence.dao;

import java.util.function.BiConsumer;

@FunctionalInterface
public interface ImportTransaction {
    // Both DAOs must participate in the same transaction for the duration of the callback.
    void run(BiConsumer<StudentDAO, SubmissionDAO> work);
}
