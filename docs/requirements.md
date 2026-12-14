# Software Requirements Specification

**Project:** Source Code Plagiarism Detector

## 1. Introduction

### 1.1 Purpose

The purpose of this document is to define the functional and non-functional requirements of the Source Code Plagiarism Detector application, along with its technical constraints and acceptance criteria.

The application aims to assist teachers in identifying potential plagiarism in student programming assignments by analyzing source-code similarities.

### 1.2 Scope

The application is a JavaFX desktop application supporting source-code analysis in Java and Python.

It allows teachers to import student submissions, generate code fingerprints, identify similar submissions, visualize matching code blocks, and export analysis reports.

A submission may contain multiple source-code files, all written in the same supported language: Java or Python. Mixed-language submissions are outside the scope of the project.

The application supports comparisons between submissions belonging to the same course and assignment, including submissions from previous academic years.

Internet code searching and AI-generated code detection are excluded from the project scope.

The application identifies similarities that require human investigation. It does not automatically establish plagiarism.

## 2. Actors

### 2.1 Primary Actor: Teacher

The teacher interacts with the application to:

- Manage courses and assignments.
- Import student submissions.
- Configure and execute similarity analyses.
- Examine suspicious pairs and matching code blocks.
- Visualize relationships between students.
- Export analysis reports.

No additional user roles are required by the current specification.

## 3. Functional Requirements

### FUN-01 - Course and Assignment Management

**Requirement:** The application must allow teachers to create and manage courses and their associated assignments.

**Acceptance criteria:**

- Each assignment is associated with a course.
- The teacher can select the course and assignment to be analyzed.
- The system can distinguish occurrences of the same assignment across academic years.

### FUN-02 - Submission Import

**Requirement:** The application must allow teachers to import student submissions from a folder or ZIP archive. A submission may contain multiple Java or Python source files.

**Acceptance criteria:**

- Both folder and ZIP imports are supported.
- Multiple source files can belong to a single submission.
- Imported files remain associated with their original submission.
- The original source code and relative file paths are preserved.
- Unsupported files are handled without causing the entire application to fail.

### FUN-03 - Student Identification

**Requirement:** The application must associate each imported submission with an identifiable student using the student's first and last name.

**Acceptance criteria:**

- The application can extract proposed student names from submission folder names following the `FirstName_LastName` convention.
- The teacher can verify and correct the identified student before confirming the import.
- Students sharing the same first and last names can be distinguished internally.

### FUN-04 - Submission Persistence

**Requirement:** The application must store imported submissions and their associated information so they remain available for future analyses.

**Acceptance criteria:**

- Imported submissions remain available after the application is restarted.
- Each submission remains associated with its student, course, assignment, and academic year.
- Previously imported submissions can be retrieved for comparison without requiring reimport.

### FUN-05 - Tokenization and Normalization

**Requirement:** The application must tokenize and normalize Java and Python source code by removing comments and replacing identifiers and literals with standardized placeholders.

**Acceptance criteria:**

- Both Java and Python source files can be tokenized.
- Changing comments or renaming identifiers does not change the resulting normalized token sequence.
- Literals are replaced by consistent placeholders.
- Keywords, operators, and relevant structural tokens are preserved.
- The normalized tokens retain sufficient positional information to locate their corresponding original code.

### FUN-06 - Fingerprint Generation

**Requirement:** The application must generate source-code fingerprints using k-grams, Rabin–Karp rolling hashing, and the winnowing algorithm.

**Acceptance criteria:**

- Normalized token sequences are divided into overlapping k-grams.
- Rolling hashes are calculated for the generated k-grams.
- The winnowing algorithm selects representative fingerprints using the minimum hash in each window with a consistent tie-breaking rule.
- Each selected fingerprint retains its hash and position.
- The k-gram length `k` and winnowing window size `w` are configurable.
- Configured parameters are applied when an analysis is executed.

### FUN-07 - Submission Comparison

**Requirement:** The application must compare submissions using their generated fingerprints to identify shared source-code structures.

**Acceptance criteria:**

- The application identifies shared fingerprints between submissions.
- Comparisons include submissions from the current assignment and historical submissions of the same assignment within the same course.
- Submissions belonging to unrelated courses or assignments are excluded from the comparison scope.
- The comparison process produces a similarity score for each evaluated candidate pair.

### FUN-08 - Similarity Ranking and Filtering

**Requirement:** The application must display suspicious submission pairs ranked by similarity percentage and allow the teacher to filter the results using a configurable threshold.

**Acceptance criteria:**

- Comparison results are displayed in descending order of similarity.
- Every displayed pair includes the corresponding students and similarity percentage.
- Similarity values are represented between 0% and 100%.
- A threshold slider allows the teacher to modify the minimum displayed similarity.
- Pairs below the selected threshold are excluded from the filtered results.

### FUN-09 - Side-by-Side Code Comparison

**Requirement:** The application must allow teachers to inspect two submissions side by side, with corresponding matching source-code blocks highlighted using the same colour.

**Acceptance criteria:**

- The teacher can open a comparison from the ranked results.
- The original source code of both submissions is displayed.
- Matching source-code regions are highlighted in corresponding colours.
- Highlighted regions correspond to the original source-code locations identified by the detection process.
- The teacher can identify the files containing the matching regions.

### FUN-10 - Similarity Graph Visualization

**Requirement:** The application must visualize similarity relationships between students using a graph with a force-directed layout.

**Acceptance criteria:**

- Students are represented as graph nodes.
- Edges connect students whose submission similarity is positive and meets or exceeds the selected threshold.
- The graph layout is generated using a force-directed algorithm.
- Groups of connected students can be visually identified.
- Changing the similarity threshold updates the displayed relationships.

### FUN-11 - PDF Report Export

**Requirement:** The application must allow teachers to export similarity analysis results as a PDF report.

**Acceptance criteria:**

- The teacher can request a PDF report for an analyzed assignment.
- The generated report identifies the analyzed assignment.
- The report includes the relevant suspicious pairs and their similarity scores.
- The generated PDF can be opened using a standard PDF reader.

## 4. Non-Functional Requirements

### NFR-01 - Performance and Scalability

**Requirement:** The application must efficiently process the 30-submission acceptance dataset specified in project_brief.md. Larger datasets may be processed subject to available computing resources.

**Acceptance criteria:**

- The application successfully processes the required 30-submission acceptance dataset.
- Fingerprint indexing is used to identify matching candidates rather than comparing every possible pair of source files in full.
- The application can process larger datasets, subject to available computing resources.

Specific execution-time targets will be established through performance testing.

### NFR-02 - Reliability

**Requirement:** The application must handle import, analysis, and persistence failures without silently corrupting stored data.

**Acceptance criteria:**

- Invalid input files and database failures produce understandable error messages.
- Failed operations do not leave partially imported submissions incorrectly marked as successfully imported.
- Previously stored submissions remain available after a failed analysis.

### NFR-03 - Usability

**Requirement:** The application must provide a clear and usable graphical interface for teachers.

**Acceptance criteria:**

- The main operations can be performed through the JavaFX interface.
- Similarity rankings and highlighted matching regions are visually distinguishable.
- Long-running analyses do not freeze the JavaFX interface.

### NFR-04 - Maintainability and Testability

**Requirement:** The software must follow a modular design with clearly separated responsibilities and components that can be tested independently.

**Acceptance criteria:**

- The detection engine can be tested without launching the JavaFX interface or connecting to MySQL.
- User interface components do not directly implement fingerprinting algorithms or SQL queries.
- The application follows a modular monolithic architecture with well-defined component boundaries.

### NFR-05 - Reproducibility

**Requirement:** The detection process must produce consistent results for identical inputs and configuration parameters.

**Acceptance criteria:**

- Identical normalized token sequences produce identical fingerprints using the same configuration.
- Reanalyzing unchanged submissions with the same parameters produces equivalent similarity results.
- The parameters used for an analysis can be identified when reviewing its results.
- An `AnalysisRun` record stores the assignment, `k`, `w`, algorithm version, creation time, and status. Fingerprints and comparison results belong to that run. Each new analysis creates a new run.

### NFR-06 - Data Protection

**Requirement:** The application must protect stored submissions and database access credentials.

**Acceptance criteria:**

- Database credentials are not hardcoded into application source code.
- Student submissions are not transmitted to external code-analysis services.
- Student source code is not included in publicly distributed sample datasets without authorization.

## 5. Technical and Development Constraints

The following constraints apply to the implementation.

### 5.1 Technology Stack

- **Java 17:** Main implementation language.
- **JavaFX:** Desktop graphical interface.
- **MySQL:** Relational database.
- **JDBC:** Database communication.
- **DAO pattern:** Encapsulation of persistence operations.
- **Maven:** Build and dependency management.
- **JUnit 5:** Unit testing framework.
- **Testcontainers:** Integration testing against a real MySQL instance.
- **Docker:** Container environment for MySQL, integration testing, and Jenkins.
- **Jenkins and GitHub Actions:** CI/CD automation.

### 5.2 Database Constraints

The database must:

- Provide entities for courses, assignments, students, submissions, source files, analysis runs, fingerprints, and comparison results.
- Support the storage of multiple source files per submission.
- Store fingerprint hashes, associated submissions, and positions.
- Include an index on fingerprint hashes to support matching through SQL joins.
- Use numbered SQL migration scripts to manage schema changes.
- Support JDBC batch inserts for efficient fingerprint storage.
- Preserve historical submissions for future comparisons.

### 5.3 Development and Testing Constraints

The project must follow Test-Driven Development (TDD).

The testing strategy must include:

- Normalization tests covering identifier renaming and comment modifications.
- Rolling hash and winnowing tests verified against hand-computed examples.
- Similarity tests covering identical files, renamed identifiers, reordered methods, and unrelated programs.
- Repository integration tests against MySQL using Testcontainers.
- An automated detection-quality check using labeled submissions.

### 5.4 CI/CD Constraints

The project must provide a Jenkins Declarative Pipeline configured as a multi-branch pipeline.

The pipeline must:

- Be triggered by GitHub webhooks or SCM polling.
- Execute Build, Unit Tests, Integration Tests, Detection Quality, and Package stages on every push.
- Use a real MySQL container for integration testing.
- Fail the quality stage when a known copied pair is missed.
- Run a Deploy stage only on the main branch.
- Archive application installers and publish the installer and sample dataset to the GitHub `latest` pre-release.

Jenkins LTS must be runnable through a Docker-based setup with access to the Docker environment required for testing.

## 6. System Acceptance Scenario

### AC-01 - End-to-End Plagiarism Detection

**Scenario:** Analyze a dataset containing 30 student submissions, including two deliberately disguised copied pairs.

**Acceptance criteria:**

- The application successfully imports all 30 submissions.
- The detection process identifies both known copied pairs among the highest-ranked results.
- The teacher can open each detected pair in the side-by-side comparison interface.
- Corresponding matching source-code regions are highlighted.
- The detection-quality check fails if a required copied pair is missed.

The exact ranking cut-off and detection configuration will be defined in the testing strategy before executing the acceptance test.

## 7. Design Decisions for Simplicity

To keep the project manageable while satisfying the specifications, the following decisions and assumptions have been adopted:

- **Submission naming convention:** Each student's submission is contained in a folder named `FirstName_LastName`. All submissions are assumed to follow this convention.
- **Student identification:** Folder names propose first and last names. Before saving, the teacher verifies the names and selects an existing student record or creates a new one. Database IDs, not names, identify students; equal names do not imply the same student.
- **No duplicate submissions:** Each student can import one submission per assignment occurrence. Legacy stored versions are retained for past runs. Reimports for the same student and assignment occurrence are rejected with an understandable message. Imported source content is not overwritten.
- **Supported languages:** Each submission contains source files written entirely in Java or entirely in Python. Comparisons are performed only between submissions written in the same language.
- **Historical comparisons:** Submissions are compared with those belonging to assignments with the same title and `course_id`, including previous academic years. Assignment titles are assumed to remain consistent and refer to the same exercise across years. Titles used for historical matching must not be renamed or reused for different exercises. Each pair is evaluated once; submissions are not compared with themselves.
- **Input validation:** The normal case is correctly organized, valid source files. Invalid folder names can be corrected before import. Unsupported files are skipped with a summary; submissions with no supported source files or with mixed languages are rejected. Import failures are reported, and each submission is stored in a JDBC transaction so incomplete submissions are rolled back. Files that cannot be tokenized are reported and the analysis is marked failed, without displaying partial results as completed.