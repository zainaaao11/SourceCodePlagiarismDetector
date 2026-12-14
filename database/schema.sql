CREATE DATABASE IF NOT EXISTS plagiarism_detector
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;

USE plagiarism_detector;

CREATE TABLE IF NOT EXISTS course (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(255) NOT NULL,
    PRIMARY KEY (id)
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS assignment (
    id BIGINT NOT NULL AUTO_INCREMENT,
    course_id BIGINT NOT NULL,
    title VARCHAR(255) COLLATE utf8mb4_0900_as_cs NOT NULL,
    academic_year VARCHAR(32) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_assignment_course_title_year (course_id, title, academic_year),
    CONSTRAINT fk_assignment_course
        FOREIGN KEY (course_id) REFERENCES course (id)
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS student (
    id BIGINT NOT NULL AUTO_INCREMENT,
    first_name VARCHAR(120) NOT NULL,
    last_name VARCHAR(120) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_student_name (last_name, first_name)
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS submission (
    id BIGINT NOT NULL AUTO_INCREMENT,
    assignment_id BIGINT NOT NULL,
    student_id BIGINT NOT NULL,
    language ENUM('JAVA', 'PYTHON') NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_submission_assignment_student (assignment_id, student_id),
    CONSTRAINT fk_submission_assignment
        FOREIGN KEY (assignment_id) REFERENCES assignment (id),
    CONSTRAINT fk_submission_student
        FOREIGN KEY (student_id) REFERENCES student (id)
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS source_file (
    id BIGINT NOT NULL AUTO_INCREMENT,
    submission_id BIGINT NOT NULL,
    relative_path VARCHAR(512) COLLATE utf8mb4_0900_bin NOT NULL,
    content LONGTEXT NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_source_file_submission_path (submission_id, relative_path),
    UNIQUE KEY uq_source_file_submission_id (submission_id, id),
    CONSTRAINT fk_source_file_submission
        FOREIGN KEY (submission_id) REFERENCES submission (id)
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS analysis_run (
    id BIGINT NOT NULL AUTO_INCREMENT,
    assignment_id BIGINT NOT NULL,
    k INT NOT NULL,
    w INT NOT NULL,
    algorithm_version VARCHAR(64) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    status ENUM('RUNNING', 'COMPLETED', 'FAILED') NOT NULL DEFAULT 'RUNNING',
    PRIMARY KEY (id),
    KEY idx_analysis_run_assignment_created (assignment_id, created_at),
    CONSTRAINT fk_analysis_run_assignment
        FOREIGN KEY (assignment_id) REFERENCES assignment (id),
    CONSTRAINT chk_analysis_run_k CHECK (k > 0),
    CONSTRAINT chk_analysis_run_w CHECK (w > 0)
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS fingerprint (
    id BIGINT NOT NULL AUTO_INCREMENT,
    run_id BIGINT NOT NULL,
    submission_id BIGINT NOT NULL,
    source_file_id BIGINT NOT NULL,
    hash BIGINT NOT NULL,
    token_position INT NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_fingerprint_run_file_position (run_id, source_file_id, token_position),
    KEY idx_fingerprint_run_submission_hash (run_id, submission_id, hash),
    KEY idx_fingerprint_run_file_hash (run_id, source_file_id, hash),
    CONSTRAINT fk_fingerprint_run
        FOREIGN KEY (run_id) REFERENCES analysis_run (id),
    CONSTRAINT fk_fingerprint_file_owner
        FOREIGN KEY (submission_id, source_file_id) REFERENCES source_file (submission_id, id),
    CONSTRAINT chk_fingerprint_token_position CHECK (token_position >= 0)
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS comparison_result (
    id BIGINT NOT NULL AUTO_INCREMENT,
    run_id BIGINT NOT NULL,
    submission_a_id BIGINT NOT NULL,
    submission_b_id BIGINT NOT NULL,
    similarity DOUBLE NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_comparison_run_pair (run_id, submission_a_id, submission_b_id),
    KEY idx_comparison_run_similarity (run_id, similarity),
    CONSTRAINT fk_comparison_run
        FOREIGN KEY (run_id) REFERENCES analysis_run (id),
    CONSTRAINT fk_comparison_submission_a
        FOREIGN KEY (submission_a_id) REFERENCES submission (id),
    CONSTRAINT fk_comparison_submission_b
        FOREIGN KEY (submission_b_id) REFERENCES submission (id),
    CONSTRAINT chk_comparison_pair_order CHECK (submission_a_id < submission_b_id),
    CONSTRAINT chk_comparison_similarity CHECK (similarity >= 0 AND similarity <= 100)
) ENGINE = InnoDB;