# phaser-client [![CI](https://github.com/JeffersonLab/phaser-client/actions/workflows/ci.yaml/badge.svg)](https://github.com/JeffersonLab/phaser-client/actions/workflows/ci.yaml)
A graphical user interface client for operators to interact with the [RF Phaser server](https://code.jlab.org/acc/ops/acs/certified/phaser-server) at JLab.

![Screenshot](https://raw.githubusercontent.com/JeffersonLab/phaser-client/main/Screenshot.png)

---
- [Overview](https://github.com/JeffersonLab/phaser-client#overview)
- [Install](https://github.com/JeffersonLab/phaser-client#install)
- [API](https://github.com/JeffersonLab/phaser-client#api) 
- [Configure](https://github.com/JeffersonLab/phaser-client#configure)
- [Build](https://github.com/JeffersonLab/phaser-client#build)
- [Develop](https://github.com/JeffersonLab/phaser-client#develop)
- [Release](https://github.com/JeffersonLab/phaser-client#release)
- [Deploy](https://github.com/JeffersonLab/phaser-client#deploy)
- [See Also](https://github.com/JeffersonLab/phaser-client#see-also)  
---

## Overview
This application provides an interface for operators to control the RF Phaser server.  The server provides a means to optimize RF cavity phase angle in order to maximize the amount of energy to the accelerator beam, while minimizing energy spread.  See [docs](https://github.com/JeffersonLab/phaser-client/tree/main/doc).

### Algorithm selection

New jobs default to **SKI**. The client enables **KREST** when the server reports a release version newer than 3.1.2 or identifies an algorithm in a job notification on this connection. Released servers through 3.1.2 silently run SKI for every job. A development build reporting 3.1.2 can demonstrate support when the client observes a running job.

The server decides whether to accept KREST in its current mode. If the server rejects a job, the client shows the error and leaves the dialog open. It never retries with SKI.

KREST uses fixed phase kicks. The two error limits are disabled for KREST, and the client sends their configured defaults to satisfy the [start command](doc/client-server-protocol.md#start). Kick samples apply to both algorithms.

The main window shows the algorithm reported by the server. The Job Details tab reads `JOB.ALGORITHM` from Oracle. Older schemas without this column show SKI. Apply the [phaser-db migration](https://code.jlab.org/acc/iac/containers/db/phaser-db/-/blob/v2.0.0/README.md#upgrading-an-existing-results-database) before deploying a server that writes the algorithm. The local test server supports both choices and echoes the job until stopped. It does not write history.

## Install
The client requires Java 11 or later, an RF Phaser server, and an Oracle results database. [phaser-db](https://code.jlab.org/acc/iac/containers/db/phaser-db) maintains the [results schema](https://code.jlab.org/acc/iac/containers/db/phaser-db/-/blob/v2.0.0/container/oracle/initdb.d/02_ddl.sql) and provides an Oracle XE image for development and testing. See [Develop](#develop) to run it with the bundled test server.

Download from [Releases](https://github.com/JeffersonLab/phaser-client/releases) or [build](https://github.com/JeffersonLab/phaser-client#build) the [distribution](https://github.com/JeffersonLab/phaser-client#release) yourself.

Run `bin/phaser-client` on Unix or `bin\phaser-client.bat` on Windows. With no arguments, the client uses `server.host` and `server.port` from `config/client.properties`.

### Choose a server for one launch

Use `--server HOST` to keep the configured port or `--server HOST:PORT` to override both settings. For example, to connect to a local test server on the configured port or on port 3048, run one of these commands.

```sh
bin/phaser-client --server localhost
bin/phaser-client --server localhost:3048
```

The override leaves the configuration file and Oracle connection unchanged. Check that the configured database matches the intended environment. An invalid option or failed connection never causes a retry against the configured host. Use `--help` for usage.

The banner shows the hostname or address used to connect, the port, the server version and the mode reported at startup. The window title repeats the mode and endpoint. `MODE UNKNOWN` means the server did not provide a recognized mode. The mode display does not affect algorithm selection.

## API
- [javadocs](https://jeffersonlab.github.io/phaser-client/)

## Configure
The app expects two configuration files:

| NAME                | DESCRIPTION           | EXAMPLE                                                                                                    |
|---------------------|-----------------------|------------------------------------------------------------------------------------------------------------|
| client.properties   | client configuration  | [client.properties](https://github.com/JeffersonLab/phaser-client/blob/main/config/client.properties)      |
| logging.properties  | logging configuration | [logging.properties](https://github.com/JeffersonLab/phaser-client/blob/main/config/logging.properties)    | 

The client.properties must be in the classpath and the logging.properties must be referenced via Java System Property `java.util.logging.config.file`.  The scripts generated in the install step handle both the classpath and system property and assume the config files are in a directory named `config` at the root of the project.

## Build
This project is built with [Java 21](https://adoptium.net/) (compiled to Java 11 bytecode), and uses the [Gradle 9](https://gradle.org/) build tool to automatically download dependencies and build the project from source:

```
git clone https://github.com/JeffersonLab/phaser-client.git
cd phaser-client
gradlew build
```

**Note**: If you do not already have Gradle installed, it will be installed automatically by the wrapper script included in the source

**Note for JLab On-Site Users**: Jefferson Lab has an intercepting [proxy](https://gist.github.com/slominskir/92c25a033db93a90184a5994e71d0b78)

## Develop
Start the local Oracle XE database and follow its logs. The `phaser-db:2` image includes the schema and test accounts.

```sh
docker compose -f deps.yaml up -d
docker compose -f deps.yaml logs -f oracle
```

Wait for `DATABASE IS READY TO USE!`, then press Ctrl+C to stop following the logs. The database listens on localhost port 1521 by default. To use another port, export `PHASER_DB_PORT` before running Compose and set the same port in `db.url` in `config/client.properties`.

Start the test server.

```sh
./gradlew runServer
```

In another terminal, start the client.

```sh
./gradlew runClient
```

**Note**: The default [configuration](https://github.com/JeffersonLab/phaser-client#configure) assumes a connection to the test server and Oracle DB on localhost and therefore `client.properties` contain:
```
server.host=localhost
server.port=2048
db.url=jdbc:oracle:thin:@//localhost:1521/xepdb1
db.user=phaser_reader
db.password=password
```

To discard the local test data, run `docker compose -f deps.yaml down`. The next `up` starts with a fresh database.

**Note**: Javadocs can be generated with the command:
```
gradlew javadoc
```

**Note**: The graphical Java Swing forms were built using the [Apache Netbeans](https://netbeans.apache.org/) Matisse builder tool.  It's recommended that graphical component modifications be made using this tool, which modifies the XML `*.form` files.  The XML is used to dyanamically generate Java Swing code.  

## Release
1. Bump the version number in the VERSION file and commit and push to GitHub (using [Semantic Versioning](https://semver.org/)).
1. The CD GitHub Action should run automatically invoking:
    - The Create release GitHub Action to tag the source and create release notes summarizing any pull requests. Edit the release notes to add any missing details. A distribution zip file artifact is attached to the release.
    - The [Publish docs](https://github.com/JeffersonLab/java-workflows/blob/main/.github/workflows/gh-pages-publish.yaml) GitHub Action to create and publish javadocs. 
    - The [Deploy to JLab](https://github.com/JeffersonLab/general-workflows/blob/main/.github/workflows/jlab-deploy-app.yaml) GitHub Action to deploy to the JLab dev environment (PRO link is untouched).

## Deploy
At Jefferson Lab this application is deployed to the certified apps area and launched via JMenu using search keyword `phaser`.  Deploying a new version is partially automated on release with the code being staged via [deploy.sh](https://github.com/JeffersonLab/phaser-client/blob/main/cd/deploy.sh).

After testing to ensure the new app version launches and works as expected (and to verify the Help dialog indicates the new version), you can make the new version the live version by updating the symbolic link:
```
ssh sqam@devl00
cd /cs/certified/apps/phaser
unlink PRO
ln -s ${VERSION} PRO
```

Generally the [configure](https://github.com/JeffersonLab/phaser-client/tree/main#configure) step must be done as the default configs assume localhost.  The deploy script just copies the config from the previous version.  

The steps above will only update the `dev` filesystem.   To update others such as `ops` generally the SQAM runs a sync with:
```
/cs/certified/admin/rsync_certified
```

**Note**: The JLab certified app linking system may attempt to use nested relative linking, which [doesn't work with our start script](https://github.com/JeffersonLab/phaser-client/issues/2).  Be sure absolute paths are set.  Generally certified apps are available in a fiefdom user's path by default via this linking.  Currently the app is available on the path as `phaser-client`.

## See Also
- [icalibrate](https://github.com/JeffersonLab/icalibrate)
- [jlog](https://github.com/JeffersonLab/jlog)
