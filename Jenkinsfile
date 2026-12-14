pipeline {
    agent { label 'built-in' }

    options {
        disableConcurrentBuilds()
        timestamps()
    }

    stages {
        stage('Build') {
            steps {
                sh 'mvn -B -ntp -DskipTests compile'
            }
        }
        stage('Unit tests') {
            steps {
                sh "mvn -B -ntp -Dtest='**/UnitTests/**,DetectionPipelineIntegrationTest,ForceDirectedLayoutTest' test"
            }
        }
        stage('Integration tests') {
            steps {
                sh "mvn -B -ntp -Dplagiarism.requireDocker=true -Dtest='**/persistence/IntegrationTest/**,ImportServiceIntegrationTest' test"
            }
        }
        stage('Quality') {
            steps {
                sh 'mvn -B -ntp -Dplagiarism.requireDocker=true -Dtest=DetectionQualityTest test'
            }
        }
        stage('Package') {
            steps {
                sh 'mvn -B -ntp -DskipTests package'
                archiveArtifacts artifacts: 'target/*.jar'
            }
        }
        stage('Windows installer') {
            when {
                beforeAgent true
                branch 'main'
            }
            agent { label 'windows' }
            steps {
                powershell './scripts/package-windows.ps1'
                stash name: 'release', includes: 'target/release/*'
                archiveArtifacts artifacts: 'target/release/*'
            }
        }
        stage('Deploy') {
            when {
                branch 'main'
            }
            steps {
                unstash 'release'
                withCredentials([usernamePassword(credentialsId: 'github-release', usernameVariable: 'GH_USER', passwordVariable: 'GH_TOKEN')]) {
                    sh '''
                        git config --local credential.helper '!gh auth git-credential'
                        trap 'git config --local --unset-all credential.helper || true' EXIT
                        bash scripts/publish-latest.sh
                    '''
                }
            }
        }
    }
    post {
        always {
            junit testResults: 'target/surefire-reports/TEST-*.xml', allowEmptyResults: true
        }
    }
}
