pipeline {
    agent any

    environment {
        MAIL_HOST     = 'mail.toadvm.com'
        SERVER_IP     = '167.172.239.141'
        DOMAIN        = 'toadvm.com'
        SMTP_USER     = credentials('mail-admin-user')
        SMTP_PASS     = credentials('mail-admin-password')
        SSH_KEY       = credentials('toadvm-ssh-key')
    }

    stages {
        stage('Build') {
            steps {
                dir('test-build') {
                    sh 'mvn clean compile'
                }
            }
        }

        stage('Server Connectivity Tests') {
            steps {
                dir('test-build') {
                    sh '''
                        mvn exec:java \
                            -Dexec.mainClass="com.toadvm.mailtest.MailServerTest" \
                            -Dexec.args="--host ${MAIL_HOST} --ip ${SERVER_IP} --domain ${DOMAIN}"
                    '''
                }
            }
        }

        stage('Send Test Email') {
            when {
                expression { params.SEND_TEST_EMAIL == true }
            }
            steps {
                dir('test-build') {
                    sh '''
                        mvn exec:java \
                            -Dexec.mainClass="com.toadvm.mailtest.SendTestEmail" \
                            -Dexec.args="${TEST_RECIPIENT} ${SMTP_USER} ${SMTP_PASS} --host ${SERVER_IP} --port 587"
                    '''
                }
            }
        }

        stage('Ansible Lint') {
            steps {
                sh 'ansible-lint site.yml security-setup.yml || true'
            }
        }

        stage('Deploy (Manual Trigger)') {
            when {
                expression { params.DEPLOY == true }
            }
            steps {
                sshagent(credentials: ['toadvm-ssh-key']) {
                    sh '''
                        ansible-playbook -i inventory/hosts-new-toad.yml site.yml \
                            --diff --check
                    '''
                }
            }
        }
    }

    parameters {
        booleanParam(name: 'SEND_TEST_EMAIL', defaultValue: false,
                     description: 'Send test emails to verify delivery')
        string(name: 'TEST_RECIPIENT', defaultValue: 'rchandra.mishra@gmail.com',
               description: 'Email address to send test emails to')
        booleanParam(name: 'DEPLOY', defaultValue: false,
                     description: 'Run Ansible deployment (dry-run)')
    }

    post {
        always {
            echo "Pipeline completed for ${env.BRANCH_NAME ?: 'main'}"
        }
        failure {
            echo 'Mail server tests failed — check connectivity and service status'
        }
    }
}
