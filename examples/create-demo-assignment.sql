USE plagiarism_detector;

-- Run once to create a fresh assignment for the import demo.
START TRANSACTION;

INSERT INTO course (name)
VALUES ('Import Demo Course');

INSERT INTO assignment (course_id, title, academic_year)
VALUES (LAST_INSERT_ID(), 'Import Demo - Sum an Array', '2026-2027');

SET @import_demo_assignment_id = LAST_INSERT_ID();

COMMIT;

SELECT @import_demo_assignment_id AS assignment_id;
