# Source Code Plagiarism Detector

A JavaFX desktop application for teachers to review similarities across Java and Python submissions. It stores imported source code and analysis runs in MySQL. Scores and highlighted passages are evidence for a teacher to interpret.

## Run locally

You need Java 17, Maven, and Docker with Compose. Open `pom.xml` in IntelliJ to import the Maven project if using the IDE.

From the project root, set the application and root database passwords in your current shell. For example, in PowerShell:

```powershell
$env:PLAGIARISM_DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Database app password' -AsSecureString)).Password
$env:PLAGIARISM_DB_ROOT_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Database root password' -AsSecureString)).Password
docker compose up -d --wait
mvn javafx:run
```

The default JDBC URL is `jdbc:mysql://127.0.0.1:3307/plagiarism_detector`. If port 3307 is occupied, set `PLAGIARISM_DB_PORT` before starting Compose and match that value in `PLAGIARISM_DB_URL`. IntelliJ **Application** run configurations for `com.plagiarism.ui.PlagiarismApp` need these same database settings in their environment. The default user is `plagiarism_app`.

Compose runs the numbered scripts in `database/migrations` on an empty volume. Older databases can apply `002_integrity_indexes.sql` to add indexes. This migration keeps historical rows, including legacy repeated versions. New writes enforce one submission per student per assignment.

## Use the app

1. Choose **New assignment** and create or select a course. Enter an assignment title and academic year.
2. Choose a folder or ZIP with one `FirstName_LastName` directory per submission. Each submission can contain multiple `.java` or `.py` files using one language.
3. Click **Import submissions**. Review the proposed names and select existing student IDs or create new students. Correct any missing or inaccurate names, then confirm. Unsupported files are summarized and skipped. Repeated submissions by the same student in the same assignment are rejected.
4. Choose the k-gram and winnowing window sizes, then click **Run analysis**. The app compares eligible submissions in the same language, including earlier years with the same course ID and assignment title.
5. Use the minimum-similarity slider, inspect matching passages side by side, select edges in the force-directed graph, or export the filtered results to PDF.

## Tests and sample data

```sh
mvn verify
```

JUnit runs component tests, detection-pipeline integration tests, MySQL repository tests, and the labeled detection-quality test. Tests that need MySQL use Testcontainers when Docker is available, or the explicit database settings when supplied. Use `-Dplagiarism.requireDocker=true` to make Docker availability mandatory when using the Testcontainers path.

[The acceptance dataset](examples/acceptance/README.md) contains 30 generated submissions, including two labeled disguised pairs. Import it through the same review dialog used for regular submissions. The automated check requires both pairs within the first five results and verifies matching source ranges.

## Package and release

GitHub Actions builds and tests every push and pull request. A successful push to `main` packages a Windows installer and publishes it with the sample dataset and database setup to the `latest` prerelease. A Jenkins multibranch pipeline is also provided. [Pipeline setup](docs/ci-cd.md)

## Project documentation

- [Project brief](docs/project_brief.md)
- [Requirements](docs/requirements.md)
- [Architecture](docs/architecture.md)
- [Use cases](docs/use-cases.md)
- [Detection design](docs/detection-design.md)
- [Data model](docs/data-model.md)
- [PlantUML sources](diagrams)
