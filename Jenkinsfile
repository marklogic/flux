@Library('shared-libraries') _

def publishGradleHome = null

def runtests(){
  cleanupDocker()

  sh label:'mlsetup', script: '''#!/bin/bash
    cd $WORKSPACE/flux;
    sudo /usr/local/sbin/mladmin stop;
    sudo /usr/local/sbin/mladmin remove;
    mkdir -p $WORKSPACE/flux/docker/sonarqube;
    MARKLOGIC_LOGS_VOLUME=/tmp docker-compose up -d --build;
  '''

  // 'set -e' causes the script to fail if any command fails.
  sh label:'deploy-test-app', script: '''#!/bin/bash
    set -e
    export JAVA_HOME=`eval echo "$JAVA_HOME_DIR"`;
    export GRADLE_USER_HOME=$WORKSPACE$GRADLE_DIR;
    export PATH=$JAVA_HOME/bin:$PATH;

    cd $WORKSPACE/flux;
    ./gradlew -i mlWaitTillReady
    ./gradlew mlTestConnections
    ./gradlew -i  mlDeploy;

    wget https://neon.com/postgresqltutorial/dvdrental.zip;
    unzip dvdrental.zip -d docker/postgres/ ;
    docker exec -i docker-tests-flux-postgres-1 psql -U postgres -c "CREATE DATABASE dvdrental";
    docker exec -i docker-tests-flux-postgres-1 pg_restore -U postgres -d dvdrental /opt/dvdrental.tar;
    curl "http://localhost:8008/api/pull" -d '{"model":"all-minilm"}'
  '''

  sh label:'runtests', script: '''#!/bin/bash
    export JAVA_HOME=`eval echo "$JAVA_HOME_DIR"`;
    export GRADLE_USER_HOME=$WORKSPACE$GRADLE_DIR;
    export PATH=$JAVA_HOME/bin:$PATH;
    cd $WORKSPACE/flux;
    ./gradlew --refresh-dependencies clean testCodeCoverageReport || true;
  '''
  junit '**/*.xml'
}

def postCleanup(){
  updateWorkspacePermissions()
  sh label:'mlcleanup', script: '''#!/bin/bash
    cd $WORKSPACE/flux;
    docker-compose rm -fsv || true;
    echo "y" | docker volume prune --filter all=1 || true;
  '''
  cleanupDocker()
}

pipeline{
  agent none

  options {
    checkoutToSubdirectory 'flux'
    buildDiscarder logRotator(artifactDaysToKeepStr: '7', artifactNumToKeepStr: '', daysToKeepStr: '30', numToKeepStr: '')
  }

  environment{
    JAVA_HOME_DIR="/home/builder/java/jdk-17.0.2"
    GRADLE_DIR   =".gradle"
  }

  stages{

    stage('tests'){
      environment{
        scannerHome = tool 'SONAR_Progress'
      }
      agent{ label 'devExpLinuxPool'}
      steps{
        runtests()
      }
      post{
        always{
          postCleanup()
        }
      }
    }

    stage('publishApi'){
      agent {label 'devExpLinuxPool'}
      when {
        branch 'develop'
      }
      steps{
        script {
          publishGradleHome = sh(
            script: 'mktemp -d "$WORKSPACE/gradle-publish-${BUILD_NUMBER}-XXXXXX"',
            returnStdout: true
          ).trim()
          withEnv(["GRADLE_USER_HOME=${publishGradleHome}"]) {
            withCredentials([usernamePassword(
              credentialsId: 'ml-maven-artifactory-publish',
              usernameVariable: 'ORG_GRADLE_PROJECT_mavenUser',
              passwordVariable: 'ORG_GRADLE_PROJECT_mavenPassword'
            )]) {
              sh label:'publishApi', script: '''#!/bin/bash
                set -e
                set +x
                : "${ORG_GRADLE_PROJECT_publishUrl:?Global publish URL is missing}"
                : "${ORG_GRADLE_PROJECT_mavenUser:?Maven username is missing}"
                : "${ORG_GRADLE_PROJECT_mavenPassword:?Maven password is missing}"

                export JAVA_HOME=`eval echo "$JAVA_HOME_DIR"`
                export PATH=$JAVA_HOME/bin:$GRADLE_USER_HOME:$PATH
                cd $WORKSPACE/flux
                ./gradlew clean
                ./gradlew publish
              '''
            }
          }
        }
      }
      post {
        always {
          script {
            if (publishGradleHome) {
              withEnv(["PUBLISH_GRADLE_HOME=${publishGradleHome}"]) {
                sh '''#!/bin/bash
                  set -e
                  rm -rf -- "$PUBLISH_GRADLE_HOME"
                  test ! -e "$PUBLISH_GRADLE_HOME"
                  echo "Temporary Gradle home removed"
                '''
              }
            }
          }
        }
      }
    }

    stage('publish'){
      agent{ label 'devExpLinuxPool'}
      when {
        branch 'develop'
      }
      environment{
        DMC_USER     = credentials('MLBUILD_USER')
        DMC_PASSWORD = credentials('MLBUILD_PASSWORD')
      }
      steps{
        script{
          sh label:'publish', script: '''#!/bin/bash
            export JAVA_HOME=`eval echo "$JAVA_HOME_DIR"`;
            export GRADLE_USER_HOME=$WORKSPACE$GRADLE_DIR;
            export PATH=$JAVA_HOME/bin:$GRADLE_USER_HOME:$PATH;
            cd $WORKSPACE/flux;
            ./gradlew clean;
            ./gradlew distZip;
          '''
          archiveArtifacts artifacts: '**/build/**/*.zip', followSymlinks: false
          def artifactory = Artifactory.newServer(url: 'https://bed-artifactory.bedford.progress.com:443/artifactory/', credentialsId: 'builder-credentials-artifactory')
          def uploadSpec = """{
            "files": [
              {
                "pattern": "${WORKSPACE}/**/build/**/*.zip",
                "target": "ml-generic-dev-tierpoint/flux/",
                "props": "build.number=${BUILD_NUMBER};build.name=${JOB_NAME}"
              }
             ]
            }"""
            artifactory.upload(uploadSpec)
            echo "${uploadSpec}"
        }
      }
    }

    stage('regressions'){
      when{
        allOf{
          branch 'develop'
        }
      }
      environment{
        JAVA_HOME_DIR="/home/builder/java/jdk-17.0.2"
        GRADLE_DIR   =".gradle"
      }
      agent{ label 'devExpLinuxPool'}
      steps{
        runtests()
      }
      post{
        always{
          postCleanup()
        }
      }
    }

  }
}
