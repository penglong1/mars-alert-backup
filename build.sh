#!/bin/bash
set -ex

java -version
mvn -v

rm -rf ./build/

#git clone ${REPOS}
mvn clean install

# The mail relay is a separately running Python service. Include its source and
# the release hooks in the package so the deployment system installs it beside
# the Mars Alert JAR and registers both processes with Supervisor.
mkdir -p ./build/mail-relay
cp -R ./mail-relay/. ./build/mail-relay/
cp ./deploy/install.sh ./deploy/check.sh ./deploy/mars-alert.conf ./build/
chmod 0755 ./build/install.sh ./build/check.sh

if [ -z "$(ls -A ./build/)" ]; then
  echo "no jars found, build fail"
  exit 1
fi

#tar -zcvf $PACKAGE_NAME _package
#mv $PACKAGE_NAME ${WORKSPACE}
