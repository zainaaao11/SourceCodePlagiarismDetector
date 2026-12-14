# Software Architecture

**Project:** Source Code Plagiarism Detector

## 1. Architecture Overview

The application follows a **modular monolithic architecture** with layered organization.
All components are part of a single Java application, with clear responsibilities and dependencies. This architecture was chosen for its simplicity, maintainability, and suitability for a desktop application developed by one person.
The application uses JavaFX for its graphical interface and MySQL for persistent storage.

## 2. Architecture Layers

The application is divided into four main layers.

### 2.1 Presentation Layer

**Technology:** JavaFX

Responsible for interactions between the teacher and the application.

Main responsibilities:

- Import submissions.
- Display ranked suspicious pairs and the threshold slider.
- Show the side-by-side code view.
- Display the similarity graph.
- Initiate PDF report export.

JavaFX views delegate algorithm workflows to the application services, and assignment metadata operations to JdbcWorkspaceDAO. Long-running imports, analyses, database operations, and PDF generation run in JavaFX background tasks; UI updates occur on the JavaFX Application Thread.

### 2.2 Application Layer

Responsible for coordinating the application's operations.

Main components:

- **ImportService:** Coordinates folder and ZIP imports.
- **AnalysisService:** Creates an AnalysisRun, generates fingerprints for current and historical submissions with its settings, coordinates comparisons, and marks the run completed or failed.
- **ReportService:** Generates PDF reports.

This layer connects the presentation layer to the detection engine and persistence layer.

### 2.3 Detection Engine

Responsible for analyzing source code and calculating similarities.

Main components:

| Component | Responsibility |
|---|---|
| Tokenizer | Converts Java or Python source code into tokens |
| Normalizer | Replaces identifiers and literals after the lexer removes comments |
| KGramGenerator | Generates overlapping k-grams |
| RollingHash | Computes Rabin–Karp rolling hashes |
| Winnowing | Selects representative fingerprints |
| JaccardSimilarity | Calculates similarity percentages |

The detection engine works independently of JavaFX and MySQL, allowing it to be unit-tested separately.

### 2.4 Persistence Layer

**Technology:** JDBC with the DAO pattern and MySQL.

Responsible for storing and retrieving:

- Courses, assignments, and students.
- Submissions and their source files.
- Fingerprints and their positions.
- Analysis runs and their configuration/status.
- Comparison results linked to their analysis run.

The persistence layer uses numbered SQL migration scripts and JDBC batch inserts.

## 3. Main Processing Workflow

When the teacher starts an analysis, the application follows these steps:

1. **Import:** The teacher selects a course, assignment, and folder or ZIP archive.
2. **Store:** The application saves the imported submissions and original source files.
3. **Normalize:** Source files are tokenized and normalized.
4. **Fingerprint:** k-grams, Rabin–Karp rolling hashes, and winnowing produce fingerprints.
5. **Compare:** The detection engine calculates Jaccard similarity from distinct hash sets for eligible saved submissions. An indexed MySQL join retrieves shared fingerprint positions for the chosen file pair during review. Matching code blocks are verified and located by the engine, as described in detection-design.md.
6. **Display:** Suspicious pairs are ranked and filtered according to the similarity threshold.
7. **Review:** The teacher can inspect matching blocks in the side-by-side code view, explore the similarity graph, or export a PDF report.

Historical comparisons include submissions from assignments with the same title and `course_id`, including previous academic years, under the stable-title assumption in requirements.md.

Only submissions written in the same programming language are compared.

## 4. Module Dependencies

The architecture follows the **Dependency Inversion Principle (DIP)**: high-level modules are independent of low-level implementation details, and both depend on abstractions.

- The **Presentation Layer** depends on the Application Layer.
- The **Application Layer** uses the Detection Engine and DAO abstractions.
- The **Persistence Layer** implements DAO abstractions using JDBC.
- The **Persistence Layer** communicates with the MySQL database through JDBC.
- The **Detection Engine** is independent of the Presentation Layer, Persistence Layer, and database.

Shared domain models represent entities such as `Student`, `Assignment`, `Submission`, `SourceFile`, and `Fingerprint`.

These dependencies promote loose coupling, maintainability, and testability.

## 5. Testing and Deployment

Development follows Test-Driven Development (TDD).

- **Unit tests:** Verify normalization, hashing, winnowing, and similarity calculations.
- **Integration tests:** Verify DAO operations using MySQL through Testcontainers.
- **Acceptance tests:** Verify the required 30-submission detection scenario.

GitHub Actions and the Jenkins multibranch configuration provide build, test, quality, and package stages.

The final application is distributed as a packaged Java desktop application. MySQL must be accessible for persistent storage. The installer bundles a Java runtime, not a MySQL server. Database setup, connection configuration, and numbered migrations must be documented. Build the native installer on the target operating system; a Linux Jenkins container does not generate Windows or macOS installers. Only one target OS is required initially.

## 6. Architecture Rationale

A modular monolith was chosen over microservices because:

- The project is developed by one person.
- All components can run within one Java application.
- Direct method calls are sufficient for communication between modules.
- Independent deployment of individual services is unnecessary.
- A layered design provides separation of responsibilities without additional infrastructure.

This architecture keeps the project simple while supporting the required functionality and testing strategy.