# Data Model

**Project:** Source Code Plagiarism Detector

## 1. Overview

The application uses MySQL to store courses, assignments, students, submissions, source files, fingerprints, and comparison results.
The data model supports multi-file submissions and historical comparisons.

## 2. Main Entities

### Course

Represents a course.

**Attributes:**

- `id`: Primary key
- `name`: Course name

### Assignment

Represents an assignment associated with a course and academic year.

**Attributes:**

- `id`: Primary key
- `course_id`: Foreign key referencing Course
- `title`: Assignment title
- `academic_year`: Academic year

Assignments with the same title and course can be compared across different academic years.

### Student

Represents a student identified from a submission folder.

**Attributes:**

- `id`: Primary key
- `first_name`: Student's first name
- `last_name`: Student's last name

### Submission

Represents the work submitted by one student for one assignment.

**Attributes:**

- `id`: Primary key
- `student_id`: Foreign key referencing Student
- `assignment_id`: Foreign key referencing Assignment
- `language`: Programming language (Java or Python)

Each submission contains one or more source files.

### SourceFile

Represents an individual source-code file belonging to a submission.

**Attributes:**

- `id`: Primary key
- `submission_id`: Foreign key referencing Submission
- `relative_path`: Original file path within the submission
- `content`: Original source code

### AnalysisRun

Represents one execution of the detector for a selected assignment occurrence.

**Attributes:**

- `id`: Primary key
- `assignment_id`: Foreign key referencing the selected Assignment
- `k`: K-gram length used
- `w`: Winnowing window size used
- `algorithm_version`: Identifies the tokenizer, normalization, hashing, and scoring implementation and its fixed settings
- `created_at`: Run creation time
- `status`: `RUNNING`, `COMPLETED`, or `FAILED`

A new analysis creates a new record. Results from earlier runs are not overwritten. All included current and historical source files are fingerprinted using this run's configuration. Only completed runs are shown as completed results.

### Fingerprint

Represents a fingerprint selected by the winnowing algorithm for one analysis run.

**Attributes:**

- `id`: Primary key
- `submission_id`: Foreign key referencing Submission
- `source_file_id`: Foreign key referencing SourceFile
- `analysis_run_id`: Foreign key referencing AnalysisRun
- `hash`: Fingerprint hash
- `position`: Position in the normalized token sequence

The source file and position allow matching fingerprints to be associated with their original code.

### ComparisonResult

Represents the similarity result between two submissions.

**Attributes:**

- `id`: Primary key
- `analysis_run_id`: Foreign key referencing AnalysisRun
- `submission_a_id`: Foreign key referencing Submission
- `submission_b_id`: Foreign key referencing Submission
- `similarity`: Calculated similarity percentage

## 3. Entity Relationships

| Relationship | Cardinality |
|---|---|
| Course → Assignment | One-to-many |
| Assignment → Submission | One-to-many |
| Student → Submission | One-to-many |
| Submission → SourceFile | One-to-many |
| Submission → Fingerprint | One-to-many |
| SourceFile → Fingerprint | One-to-many |
| Assignment → AnalysisRun | One-to-many |
| AnalysisRun → Fingerprint | One-to-many |
| AnalysisRun → ComparisonResult | One-to-many |
| ComparisonResult → Submission | Two references to Submission; a submission may participate in multiple comparisons |

## 4. Database Constraints

- Each primary key uniquely identifies a database record.
- Foreign keys preserve relationships between entities.
- Each student has at most one submission per assignment occurrence: unique `(student_id, assignment_id)`.
- Relative file paths are unique within a submission: unique `(submission_id, relative_path)`.
- Assignment titles are unique within the same course and academic year.
- A fingerprint belongs to a source file within its associated submission.
- The `fingerprints.hash` column must be indexed to support efficient matching through SQL joins.
- Comparison results use `submission_a_id < submission_b_id` to prevent self-comparisons and reversed pairs.
- Comparison pairs are unique within a run: unique `(analysis_run_id, submission_a_id, submission_b_id)`.
- Similarity is between 0 and 100; `k` and `w` are positive integers.

## 5. Historical Comparisons

Historical comparisons use `course_id` and assignment title to identify relevant submissions across academic years. Titles are assumed to remain unchanged and represent the same exercise; titles used for historical matching must not be renamed or reused for different exercises.

For example, submissions for **Lab4: design patterns** in **Software engineering** from 2026 can be compared with submissions for the same assignment in 2025.

## 6. Persistence

- The application uses JDBC and the DAO pattern for database access.
- Fingerprints are inserted using JDBC batch operations.
- The database schema is managed through numbered SQL migration scripts.
- Original source code is preserved for the side-by-side code view.
- Every analysis generates fingerprints for all included current and historical submissions under its own `analysis_run_id`; existing runs are not overwritten.
- Imported source content is preserved unchanged. Matching highlights can be reconstructed from that content using the saved run configuration and algorithm version.