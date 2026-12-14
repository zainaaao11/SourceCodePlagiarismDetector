# Build, verification, and release

## Shared pipeline stages

1. Build the Java 17 sources, including the ANTLR-generated lexers, with Maven.
2. Run the unit suite and the in-process detection-pipeline integration tests.
3. Run the persistence and import integration tests against MySQL 8.4 through Testcontainers.
4. Run `DetectionQualityTest` on the labeled 30-submission dataset. It requires both known pairs in the first five ranked results and checks verified highlight ranges.
5. Package the Maven artifact. On the main branch, build the Windows MSI with Java 17 `jpackage` and WiX. The installer includes Java runtime components, JavaFX and the application libraries.
6. Publish the installer, sample archive, and Compose database setup to the rolling `latest` prerelease from `main`.

The automated tests read a dedicated test instance. Set `PLAGIARISM_DB_URL`, `PLAGIARISM_DB_USER`, and `PLAGIARISM_DB_PASSWORD` only to run tests against an explicitly provisioned test database. Application passwords and CI credentials are supplied at runtime.

## GitHub Actions

The workflow in `.github/workflows/build-test-package.yml` runs on pushes, pull requests, and manual invocation. The main-branch push jobs build the Windows installer and publish the assets. The deploy job uses repository-scoped `contents: write`; the verification and packaging jobs use read access. GitHub Actions repository restrictions can still require approval for the release job.

## Jenkins multibranch

On a Linux Docker host, start Jenkins from the project root:

```sh
DOCKER_SOCKET_GID=$(stat -c %g /var/run/docker.sock) docker compose -f jenkins/compose.yaml up -d --build
```

Open the controller on port 8080. Configure a Multibranch Pipeline pointed at the repository and enable either the GitHub webhook or periodic branch indexing. The provided image includes Maven, GitHub CLI, and the pipeline plugins. The socket and host mapping let Testcontainers create MySQL containers on the host Docker daemon.

For main-branch installer delivery, attach a Jenkins agent with the label `windows`, Java 17, Maven, and WiX 3.14. Add a Jenkins username/password credential named `github-release` with a repository-scoped token that can write releases. Choose one CI system to publish the rolling tag when both are enabled. The Jenkins job archives the JAR, installer, and JUnit XML reports.
