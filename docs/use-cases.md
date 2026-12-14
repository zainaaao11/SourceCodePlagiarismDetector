# Use Cases

**Project:** Source Code Plagiarism Detector

## 1. Actor

**Teacher:** The primary user of the application, responsible for managing assignments, importing submissions, analyzing similarities, and reviewing results.

## 2. Use Cases

### UC-01: Manage Courses and Assignments

**Actor:** Teacher

**Description:** The teacher creates or selects a course and an assignment.

**Main flow:**
1. The teacher opens the course and assignment management interface.
2. The teacher creates or selects a course.
3. The teacher creates or selects an assignment, specifying its title and academic year.
4. The application stores or retrieves the corresponding information.

### UC-02: Import Submissions

**Actor:** Teacher

**Precondition:** A course and assignment have been selected.

**Description:** The teacher imports student submissions from a folder or ZIP archive.

**Main flow:**
1. The teacher selects a folder or ZIP archive.
2. The application identifies students using the `FirstName_LastName` folder naming convention.
3. The application imports the source files belonging to each student.
4. The submissions and original source files are stored in MySQL and associated with the selected assignment.

### UC-03: Analyze Submissions

**Actor:** Teacher

**Precondition:** Submissions have been imported.

**Description:** The teacher launches a similarity analysis.

**Main flow:**
1. The teacher selects an assignment and starts the analysis.
2. The application retrieves the relevant submissions, including previous years' submissions with the same course and assignment title.
3. The detection engine generates fingerprints from normalized source code.
4. The application identifies matching fingerprints and calculates similarity percentages.
5. Comparison results are stored and displayed as a ranked list of suspicious pairs.

Only submissions written in the same programming language are compared.

### UC-04: Review Suspicious Pairs

**Actor:** Teacher

**Precondition:** An analysis has been completed.

**Description:** The teacher examines suspicious pairs using the ranked list and side-by-side code view.

**Main flow:**
1. The teacher views the ranked list of suspicious pairs.
2. The teacher adjusts the similarity threshold using the slider.
3. The application filters the results.
4. The teacher selects a suspicious pair.
5. The application displays the original source code side by side, highlighting corresponding matching blocks in the same colour.

### UC-05: View Similarity Graph

**Actor:** Teacher

**Precondition:** An analysis has been completed.

**Description:** The teacher views similarity relationships between students.

**Main flow:**
1. The teacher opens the similarity graph.
2. The application displays students as nodes.
3. Edges connect students whose similarity exceeds the selected threshold.
4. A force-directed layout positions the nodes to reveal clusters of students who may have shared code.

### UC-06: Export PDF Report

**Actor:** Teacher

**Precondition:** An analysis has been completed.

**Description:** The teacher exports the analysis results.

**Main flow:**
1. The teacher selects the PDF report export option.
2. The application generates a report containing the assignment information and suspicious pairs with their similarity percentages.
3. The teacher selects a destination and saves the PDF file.

## 3. Use-Case Relationships

- Managing courses and assignments precedes importing submissions.
- Analyzing submissions requires imported submissions.
- Reviewing suspicious pairs, viewing the similarity graph, and exporting a PDF report require completed analysis results.

The rendered workflow and editable use cases are defined in `diagrams/useCase.puml`.