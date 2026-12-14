$ErrorActionPreference = 'Stop'
mvn -B -ntp -DskipTests package dependency:copy-dependencies "-DincludeScope=runtime" "-DoutputDirectory=target/distribution"
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

$jar = Get-Item 'target/plagiarism-detector-1.0-SNAPSHOT.jar'
Copy-Item $jar.FullName target/distribution/plagiarism-detector.jar
New-Item -ItemType Directory -Force target/release | Out-Null
jpackage --type msi --name 'Plagiarism Detector' --app-version '1.0.0' --input target/distribution --main-jar plagiarism-detector.jar --main-class com.plagiarism.ui.PlagiarismApp --dest target/release --win-menu --add-modules ALL-MODULE-PATH
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

jar --create --file target/release/acceptance-submissions.zip --no-manifest -C examples/acceptance .
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
$databaseSetup = 'target/database-setup'
New-Item -ItemType Directory -Force "$databaseSetup/database" | Out-Null
Copy-Item compose.yaml "$databaseSetup/"
Copy-Item database/schema.sql "$databaseSetup/database/"
Copy-Item database/migrations "$databaseSetup/database/" -Recurse -Force
jar --create --file target/release/database-setup.zip --no-manifest -C $databaseSetup .
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
