// Trusted SCM pipeline. Deploy configuration comes from the Jenkins environment.
def shouldDeploy() {
    params.ACTION in ['DEPLOY', 'ROLLBACK'] ||
        (params.ACTION == 'AUTO' && env.PH_AUTO_DEPLOY?.trim()?.toLowerCase() != 'false')
}

def runAgent(String operation) {
    withEnv(["PH_DEPLOY_OPERATION=${operation}"]) {
        sh(label: "PocketHealth: ${operation}", script: agentScript())
    }
}

def withDeployIdentity(String operation) {
    def sshId = env.PH_SSH_CREDENTIALS_ID?.trim()
    if (sshId) {
        sshagent(credentials: [sshId]) {
            withEnv(['PH_SSH_FROM_AGENT=true']) {
                runAgent(operation)
            }
        }
    } else {
        withEnv(['PH_SSH_FROM_AGENT=false']) {
            runAgent(operation)
        }
    }
}

def onVm(String operation) {
    def knownHostsId = env.PH_KNOWN_HOSTS_ID?.trim()
    if (knownHostsId) {
        withCredentials([file(credentialsId: knownHostsId, variable: 'PH_KNOWN_HOSTS')]) {
            withDeployIdentity(operation)
        }
    } else {
        withEnv(['PH_KNOWN_HOSTS=']) {
            withDeployIdentity(operation)
        }
    }
}

pipeline {
    agent any
    options {
        skipDefaultCheckout(true)
        disableConcurrentBuilds()
        timeout(time: 45, unit: 'MINUTES')
    }
    triggers { githubPush() }
    parameters {
        choice(name: 'ACTION', choices: ['AUTO', 'BUILD', 'DEPLOY', 'ROLLBACK'],
            description: 'AUTO packages and deploys on the VM unless PH_AUTO_DEPLOY=false. BUILD verifies Maven only. ROLLBACK reuses saved images.')
    }
    stages {
        stage('Checkout') {
            steps {
                checkout scm
                script {
                    env.PH_RELEASE = sh(script: 'printf "%s-%s" "$(git rev-parse HEAD)" "$BUILD_NUMBER"',
                                        returnStdout: true).trim()
                }
            }
        }
        stage('Build and Test') {
            when { expression { params.ACTION != 'ROLLBACK' } }
            steps { sh 'sh ./mvnw -B -ntp clean verify' }
        }
        stage('Release') {
            when { expression { shouldDeploy() } }
            stages {
                stage('Deploy Configuration') {
                    steps { script { onVm('check') } }
                }
                stage('Transfer') {
                    when { expression { params.ACTION != 'ROLLBACK' } }
                    steps { script { onVm('transfer') } }
                }
                stage('Package on VM') {
                    when { expression { params.ACTION != 'ROLLBACK' } }
                    steps { script { onVm('package') } }
                }
                stage('Deploy') {
                    steps {
                        script { onVm(params.ACTION == 'ROLLBACK' ? 'rollback' : 'deploy') }
                    }
                }
                stage('Health Check') {
                    steps { script { onVm('health') } }
                }
            }
        }
    }
}

def agentScript() {
    return '''#!/usr/bin/env bash
# The Jenkins agent needs no Docker. Only tested JARs and deployment files are sent.
set -euo pipefail
operation=${PH_DEPLOY_OPERATION:?Missing PH_DEPLOY_OPERATION}

fail() { echo "$*" >&2; exit 1; }
release=${PH_RELEASE:?Missing PH_RELEASE}
[[ $release =~ ^[0-9a-f]{40,64}-[0-9]+$ ]] || fail "Invalid release ID"
platform=${PH_TARGET_PLATFORM:-}
[[ -z $platform || $platform =~ ^linux/(amd64|arm64)$ ]] || fail "PH_TARGET_PLATFORM must be linux/amd64 or linux/arm64"

host=${PH_DEPLOY_HOST:-10.10.10.103}
user=${PH_DEPLOY_USER:-dev}
port=${PH_DEPLOY_PORT:-22}
root=${PH_DEPLOY_DIR:-/opt/pockethealth}
known_hosts=${PH_KNOWN_HOSTS:-${PH_KNOWN_HOSTS_PATH:-/var/jenkins_home/.ssh/known_hosts}}
[[ $host =~ ^[[:alnum:]][[:alnum:].-]*$ && $user =~ ^[a-zA-Z_][a-zA-Z0-9_-]*$ ]] || fail "Invalid SSH destination"
[[ $port =~ ^[1-9][0-9]{0,4}$ && $port -le 65535 ]] || fail "Invalid SSH port"
# Only absolute paths with ordinary directory names; shell metacharacters are rejected.
root_pattern='^(/[a-zA-Z0-9_-][a-zA-Z0-9_. -]*)+$'
[[ $root =~ $root_pattern ]] || fail "Invalid absolute deploy path"
[[ -r $known_hosts && -s $known_hosts ]] || fail "Missing known_hosts: configure PH_KNOWN_HOSTS_ID or PH_KNOWN_HOSTS_PATH"
identity=()
if [[ ${PH_SSH_FROM_AGENT:-false} == true ]]; then
    [[ -n ${SSH_AUTH_SOCK:-} ]] || fail "Jenkins SSH agent did not expose a credential socket"
else
    key=${PH_SSH_KEY_PATH:-/var/jenkins_home/.ssh/pockethealth_ed25519}
    [[ -r $key && -s $key ]] || fail "Missing SSH key: configure PH_SSH_CREDENTIALS_ID or PH_SSH_KEY_PATH"
    identity=(-o IdentitiesOnly=yes -i "$key")
fi
remote() {
    ssh -T -a -F /dev/null -p "$port" -o BatchMode=yes -o ConnectTimeout=15 \\
        -o ServerAliveInterval=30 -o StrictHostKeyChecking=yes -o UpdateHostKeys=no \\
        -o "UserKnownHostsFile=\\"$known_hosts\\"" -o GlobalKnownHostsFile=/dev/null \\
        ${identity[@]+"${identity[@]}"} "$user@$host" "$@"
}

case "$operation" in
    transfer)
        files=(.dockerignore docker-compose.yml nginx/nginx.conf)
        for app in core-service assistant-service notification-service; do
            files+=("$app/Dockerfile" "$app/target/$app.jar")
        done
        for file in "${files[@]}"; do
            [[ -f $file && -s $file && ! -L $file ]] || fail "Missing or invalid build artifact: $file"
        done

        dest="$root/releases/$release"
        # A failed or interrupted transfer never changes the active release.
        remote "umask 077; test -s '$root/.env' && mkdir -p '$root/releases' && mkdir '$dest'"
        COPYFILE_DISABLE=1 tar -cf - "${files[@]}" | remote "tar -xf - -C '$dest' && touch '$dest/.uploaded'"
        ;;
    check|package|deploy|health|rollback)
        remote "bash -s -- '$operation' '$root' '$release' '$platform'" <<'POCKETHEALTH_REMOTE'
#!/usr/bin/env bash
# Executed over SSH on Debian. Never source the deployment .env as shell code.
set -euo pipefail
umask 077
operation=$1
root=$2
request=$3
requested_platform=$4
fail() { echo "$*" >&2; exit 1; }
cd "$root" || fail "Deployment directory does not exist on the VM: $root"
[[ -r .env && -s .env ]] || fail "Missing or unreadable server .env"
platform() {
    docker version --format '{{.Server.Os}}/{{.Server.Arch}}' ||
        fail "Docker daemon is not available to the deployment user on the VM"
}
if [[ $operation == check ]]; then
    [[ -w . ]] || fail "Deployment directory is not writable on the VM: $root"
    for tool in docker tar flock curl; do
        command -v "$tool" >/dev/null || fail "Missing on the VM: $tool"
    done
    native=$(platform)
    docker compose version >/dev/null || fail "Docker Compose plugin is missing on the VM"
    echo "PocketHealth VM ready ($native)"
    exit 0
fi
exec 9>.deploy.lock
flock -n 9 || fail "Another deployment is in progress"

apps=(core-service assistant-service notification-service)
if [[ $operation == package ]]; then
    dest="$root/releases/$request"
    [[ -f "$dest/.uploaded" ]] || fail "Release transfer is incomplete: $request"
    native=$(platform)
    arch=${requested_platform:-$native}
    [[ $arch == "$native" ]] || fail "Target architecture $arch does not match the VM ($native)"
    for app in "${apps[@]}"; do
        [[ -s "$dest/$app/target/$app.jar" && -s "$dest/$app/Dockerfile" ]] ||
            fail "Missing tested JAR or Dockerfile for $app"
        DOCKER_BUILDKIT=1 docker build --platform "$arch" --target prebuilt --load \\
            -t "pockethealth/$app:$request" -f "$dest/$app/Dockerfile" "$dest"
    done
    exit 0
fi

# The pending record survives an interrupted rollout. Keep the last known
# good release until the separate health stage has verified its replacement.
case "$operation" in
    deploy) tag=$request ;;
    rollback)
        target=.previous
        if [[ -s .pending ]]; then target=.active; fi
        [[ -s $target ]] || fail "No verified release available for rollback"
        read -r tag < "$target"
        ;;
    health)
        read -r owner tag < .pending
        [[ $owner == "$request" ]] || fail "A different build owns the pending release"
        ;;
    *) fail "Unknown release operation" ;;
esac
[[ $tag =~ ^[0-9a-f]{40,64}-[0-9]+$ ]] || fail "Invalid image tag"
export IMAGE_TAG="$tag"
compose() {
    docker compose --env-file "$root/.env" -f "$root/releases/$tag/docker-compose.yml" "$@"
}
record() {
    printf '%s\\n' "$2" > "$1.tmp"
    mv -f "$1.tmp" "$1"
}

if [[ $operation != health ]]; then
    compose config --quiet
    native=$(platform)
    for app in "${apps[@]}"; do
        actual=$(docker image inspect -f '{{.Os}}/{{.Architecture}}' "pockethealth/$app:$tag")
        [[ $actual == "$native" ]] || fail "$app: image is $actual, VM needs $native"
    done
    record .pending "$request $tag"
    compose up -d --no-build --wait --wait-timeout 240
    exit 0
fi

for service in "${apps[@]}" postgres rabbitmq nginx; do
    id=$(compose ps -q "$service")
    [[ -n $id ]] || fail "Missing service: $service"
    state=$(docker inspect -f '{{.State.Status}}:{{.State.Health.Status}}' "$id")
    [[ $state == running:healthy ]] || fail "$service: $state"
    if [[ $service == *-service ]]; then
        image=$(docker inspect -f '{{.Config.Image}}' "$id")
        [[ $image == "pockethealth/$service:$tag" ]] || fail "Unexpected image for $service"
    fi
done
binding=$(compose port nginx 80)
binding=${binding%%$'\\n'*}
host=${binding%:*}
port=${binding##*:}
case "$host" in
    0.0.0.0) host=127.0.0.1 ;;
    '[::]') host='[::1]' ;;
esac
[[ $port =~ ^[0-9]+$ ]] || fail "No published nginx port"
code=$(curl --silent --show-error --noproxy '*' --max-time 10 --output /dev/null \\
    --write-out '%{http_code}' "http://$host:$port/health")
[[ $code == 200 ]] || fail "Nginx /health returned $code"

if [[ -s .active ]]; then
    read -r current < .active
    if [[ $tag != "$current" ]]; then record .previous "$current"; fi
fi
record .active "$tag"
rm -f .pending
echo "Verified PocketHealth release $tag"
POCKETHEALTH_REMOTE
        ;;
    *) fail "Unknown operation: $operation" ;;
esac
'''
}
