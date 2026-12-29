[Documentation](../README.md) / Getting started

# Run StagePost

This starts StagePost on your own computer, with everything it needs. It takes three commands.

You need:

- **Java 21**
- **Docker**, with Docker Compose
- the project's folder: `git clone https://github.com/shreyas957/StagePost.git`

Maven is not needed. The project brings its own.

## 1. Start the containers

In the project's folder:

```powershell
docker compose up -d --wait
```

| Container | Port | For |
| --- | --- | --- |
| PostgreSQL 18 | 5433 | StagePost's database. Not the usual 5432, so it does not disturb one you already have |
| Kafka 4.4.0 | 9092 | Events and acknowledgements |
| Keycloak 26.8.4 | 8180 | The login provider, with [test people](../operations/development-login.md). Only for development: StagePost works with [other providers](../operations/login-provider.md) too |

## 2. Build

On Windows, in PowerShell:

```powershell
.\mvnw.cmd package
```

On Linux or macOS:

```bash
./mvnw package
```

The first build downloads many libraries. Add `-DskipTests` to leave out the tests.

## 3. Start the server

On Windows:

```powershell
java -jar stagepost-server\target\stagepost-server-0.0.1-SNAPSHOT.jar
```

On Linux or macOS:

```bash
java -jar stagepost-server/target/stagepost-server-0.0.1-SNAPSHOT.jar
```

Start it **in the project's folder**. The settings for the development login are in `config/dev/application-dev.properties` there, and Spring Boot looks for them only in the folder you start in.

StagePost creates its tables at the first start. It is ready when the log says `Started StagePostServerApplication`.

## 4. Sign in

Open <http://localhost:8080> and sign in as `officer1` with the password `secret`. You see an empty inbox.

Next: [run a loan through your first workflow](run-your-first-workflow.md).

## Stop it

Press Ctrl+C in the server's window, then:

```powershell
docker compose stop
```

The data stays. `docker compose down -v` deletes the containers **and the local database**.

## If it does not start

| What you see | What to do |
| --- | --- |
| `password authentication failed for user "stagepost_app"` | The database volume is older than that user. If you do not need the data, `docker compose down -v` deletes it, and the next start creates it again |
| `stagepost.security.rolesClaim` ... `must not be blank` | You started the server in another folder, or `SPRING_PROFILES_ACTIVE` is not `dev`. Start it in the project's folder |
| `Port 8080 was already in use` | Another program uses it. The development login only knows port 8080, so stop the other program |
| The browser cannot open the login page | Is Keycloak running? `docker compose ps` must show it as healthy |

More under [Troubleshooting](../operations/troubleshooting.md).

---

Previous: [What version 1 does not do](../introduction/what-version-1-does-not-do.md) | Next: [Run your first workflow](run-your-first-workflow.md)
