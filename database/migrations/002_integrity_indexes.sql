USE plagiarism_detector;

SET @fingerprint_index_sql = IF(
    EXISTS(SELECT 1 FROM information_schema.statistics
           WHERE table_schema = DATABASE() AND table_name = 'fingerprint'
             AND index_name = 'idx_fingerprint_run_file_hash'),
    'SELECT 1',
    'ALTER TABLE fingerprint ADD INDEX idx_fingerprint_run_file_hash (run_id, source_file_id, hash)'
);
PREPARE add_fingerprint_index FROM @fingerprint_index_sql;
EXECUTE add_fingerprint_index;
DEALLOCATE PREPARE add_fingerprint_index;

-- Leave archived legacy versions intact. The DAO enforces this rule for all new imports.
SET @submission_index_sql = IF(
    EXISTS(SELECT 1 FROM information_schema.statistics
           WHERE table_schema = DATABASE() AND table_name = 'submission'
             AND index_name = 'uq_submission_assignment_student')
    OR EXISTS(SELECT 1 FROM submission GROUP BY assignment_id, student_id HAVING COUNT(*) > 1),
    'SELECT 1',
    'ALTER TABLE submission ADD UNIQUE INDEX uq_submission_assignment_student (assignment_id, student_id)'
);
PREPARE add_submission_index FROM @submission_index_sql;
EXECUTE add_submission_index;
DEALLOCATE PREPARE add_submission_index;
