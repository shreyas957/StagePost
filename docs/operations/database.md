[Documentation](../README.md) / Operations

# Database

StagePost needs a PostgreSQL database of its own. It is built and tested with PostgreSQL 18.

## Two users

| User | Used for | Rights |
| --- | --- | --- |
| The owner, `stagepost` | Creating and changing the tables, at the start of the server | Owns everything |
| `stagepost_app` | Everything else | Reads and writes what the server needs. It cannot delete anything. In the audit log, the history of actions and the versions of data, it can only add rows |

The server connects as the second user while it runs. So a mistake in the server cannot rewrite the history.

## Set it up

As a PostgreSQL administrator, with your own passwords:

```sql
create role stagepost login password 'choose-one';
create role stagepost_app login password 'choose-another';
create database stagepost owner stagepost;
```

Then give both logins to the server. In a Linux shell:

```bash
export SPRING_DATASOURCE_URL=jdbc:postgresql://db.example.com:5432/stagepost
export SPRING_DATASOURCE_USERNAME=stagepost_app
export SPRING_DATASOURCE_PASSWORD=choose-another
export SPRING_FLYWAY_USER=stagepost
export SPRING_FLYWAY_PASSWORD=choose-one
```

At its start, the server creates the tables and gives `stagepost_app` its rights.

> [!IMPORTANT]
> The second user must be named exactly `stagepost_app`, and must exist before the first start. The migration gives the rights to that name.

## Updates

The tables are changed by [Flyway](https://documentation.red-gate.com/flyway) when a newer server starts. The files are in `config/db/migration` of the project, and the build puts them into the server's jar. Never edit a file that has already run: Flyway compares them and refuses to start. Add a new one instead. Make a backup before an update.

## Backup and size

Everything StagePost knows is in this database: the workflow files, the records, the history and the events that still have to be sent. Back it up like any other PostgreSQL database.

It only grows. Version 1 never deletes a record, an event or an entry in the audit log.

The tables are described under [Tables](../architecture/database.md).

---

Previous: [Server settings](configuration.md) | Next: [Kafka](kafka.md)
