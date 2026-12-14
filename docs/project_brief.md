#Source Code Plagiarism Detector

**Source:** Software Engineering Course — Project Specification
**Status:** Original Project Brief

> This document contains the original project specification provided by the professor. Requirements analysis, architectural decisions, and implementation details are documented separately.

---

## Project Description

You will build a JavaFX application that helps teachers detect copied code among student assignments. Submissions (Java or Python files) are imported into a MySQL database; the program normalizes the code (removing comments, renaming identifiers), splits it into k-grams, computes rolling hashes, and selects fingerprints with the winnowing algorithm. Pairs of submissions are ranked by similarity, and a side-by-side view highlights the matching code blocks. A similarity graph shows clusters of students who may have shared code. You will learn and apply tokenization, rolling hashes (Rabin–Karp), winnowing, similarity measures and how a database supports large comparisons.

## Key Features

- Import a folder or ZIP of submissions per assignment; supported languages: Java and Python.
- Tokenizer and normalizer (comments removed, identifiers and literals replaced by placeholders).
- k-gram fingerprints with Rabin–Karp rolling hash and winnowing; configurable k and window size.
- Ranked list of suspicious pairs with similarity percentage; threshold slider.
- Side-by-side code view with matching blocks highlighted in the same colour.
- Similarity graph (students as nodes, edges above the threshold) drawn with force-directed layout; report export to PDF.

## Database — MySQL

- Tables for courses, assignments, students, submissions, fingerprints (hash, submission, position) and comparison results.
- An index on the fingerprint hash so matching fingerprints are found with a single SQL join.
- Previous years' submissions kept in the database so new work can be compared with old work.
- Schema in numbered migration scripts; DAO layer over JDBC with batch inserts.

## Test-Driven Development

- Normalizer tests first: renaming variables or changing comments must produce identical token streams.
- Rolling hash and winnowing tested against hand-computed examples.
- Similarity tests on prepared pairs: identical, renamed, reordered methods, completely different.
- Repository tests against a real MySQL instance (Testcontainers).
- Acceptance scenarios: import 30 submissions with two disguised copies, find both pairs in the top results, open the side-by-side view.

## CI/CD Pipeline — Jenkins

**Trigger:** The multibranch pipeline receives a GitHub webhook (or polls with pollSCM), so every push runs build, tests with MySQL, the detection-quality check and packaging; on main, a Deploy stage publishes the installer and sample dataset as the "latest" pre-release.

- **Setup:** Jenkins LTS runs on a team member's computer with one docker run command, with access to Docker.
- **Declarative Jenkinsfile** with stages: Build → Unit tests → Integration tests (MySQL container) → Quality → Package.
- **Detection quality check:** A stage runs the detector on a labelled set of submissions and fails if a known copied pair is missed.
- **Release:** Installers archived by Jenkins and attached to the GitHub Release with a sample dataset.