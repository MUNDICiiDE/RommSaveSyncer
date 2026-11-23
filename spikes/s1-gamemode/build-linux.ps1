<#
Builds the S1 spike as a self-contained Linux x64 bundle (app image with its own JRE plus the
two scripts) inside a Docker container, because jpackage cannot cross-build from Windows.

Output: spikes/s1-gamemode/build/s1-linux-x64.tar.gz
Gradle caches live in the named Docker volume "s1-gradle-home", so reruns are quick.
#>
$ErrorActionPreference = 'Stop'

$spikeDir = $PSScriptRoot
$repoRoot = (Resolve-Path (Join-Path $spikeDir '..\..')).Path
$buildDir = Join-Path $spikeDir 'build'
New-Item -ItemType Directory -Force -Path $buildDir | Out-Null

$image = 's1-builder'
$gradleVolume = 's1-gradle-home'

# jpackage needs objcopy from binutils; the JDK image does not ship it. Cached after the first run.
$dockerfile = @'
FROM eclipse-temurin:21-jdk
RUN apt-get update && apt-get install -y --no-install-recommends binutils && rm -rf /var/lib/apt/lists/*
'@
$dockerfile | docker build --tag $image -
if ($LASTEXITCODE -ne 0) { throw 'docker build of the builder image failed' }

# Runs inside the container (Linux, LF). The Gradle wrapper jar is started directly because
# gradlew is a shell script and may carry CRLF endings on a Windows checkout.
$containerScript = @'
set -eu
cd /work
java -cp gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain \
    --no-daemon --project-cache-dir /gradle-home/project-cache \
    -Prommsavesyncer.spikeOnly=true :spikes:s1-gamemode:createDistributable
stage=/tmp/stage
rm -rf "$stage"
mkdir -p "$stage"
cp -a spikes/s1-gamemode/build/compose/binaries/main/app/s1-gamemode "$stage/s1-gamemode"
for script in s1-wrap.sh dummy-emulator.sh; do
    tr -d '\r' < "spikes/s1-gamemode/dist/$script" > "$stage/$script"
    chmod 755 "$stage/$script"
done
chmod -R a+rX "$stage"
chmod 755 "$stage"/s1-gamemode/bin/*
tar --owner=0 --group=0 -czf spikes/s1-gamemode/build/s1-linux-x64.tar.gz -C "$stage" .
'@ -replace "`r", ''

docker run --rm `
    --mount "type=bind,source=$repoRoot,target=/work" `
    --mount "type=volume,source=$gradleVolume,target=/gradle-home" `
    --env GRADLE_USER_HOME=/gradle-home `
    $image bash -c $containerScript
if ($LASTEXITCODE -ne 0) { throw 'the container build failed' }

Write-Host "Done: $(Join-Path $buildDir 's1-linux-x64.tar.gz')"
