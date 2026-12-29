[Documentation](../README.md) / Contributing

# Build and test

## Commands

On Linux or macOS, use `./mvnw` instead of `.\mvnw.cmd`.

| Command | What it does | Needs Docker |
| --- | --- | --- |
| `.\mvnw.cmd package` | Builds everything and runs the fast tests | No |
| `.\mvnw.cmd verify` | Also runs the tests with a real PostgreSQL and Kafka | Yes |
| `.\mvnw.cmd package -DskipTests` | Only builds | No |
| `.\mvnw.cmd -pl stagepost-engine -am test` | Tests the engine and what it needs | No |

You need Java 21. The tests start their own containers with Testcontainers. The containers from `compose.yaml` do not need to run.

## Two kinds of tests

| Name ends in | Runs in | Needs |
| --- | --- | --- |
| `Tests` | `package` | Only Java |
| `IT` | `verify` | Docker |

Some places to begin:

| Test | Shows |
| --- | --- |
| `WorkflowCheckerTests` in `stagepost-engine` | One broken file for each problem that is refused. The files are in `src/test/resources/refused-drafts` |
| `MoveIT` in `stagepost-server` | A loan from start to end, and every refusal |
| `DeliveryIT` | Each case of the [acknowledgement table](../architecture/delivery.md#acknowledgements) |
| `EndToEndIT` | Server and SDK together, with things failing on purpose |
| `AnyProviderTests`, `RealLoginIT` | The login with three kinds of tokens |

`TestLoginProvider` is a small login provider for tests. No test may depend on a login product.

`TestStagePostServerApplication` starts the server with a login by simple headers instead of a login provider. It is test code and is never part of the released jar.

## Where things go

- [Architecture overview](../architecture/overview.md) explains the modules, and what each one must not contain.
- [AGENTS.md](../../AGENTS.md) has the rules for code and commits, for people and for AI tools.
- Every new Java file begins its main type with a Javadoc header. `AGENTS.md` shows it.
- Code goes into packages by responsibility.
- Never log record data, and never put it into an error message.

## Changing this documentation

- All pages are Markdown files under `docs`. They are made to be read on GitHub.
- Diagrams are [Mermaid](https://mermaid.js.org/) inside the pages. There are no image files.
- Each fact has one place. Link to it instead of repeating it.
- A new page needs an entry in the [table of contents](../README.md), and in the links at the bottom of the pages before and after it.
- If you change a setting, an error code, a limit or an event, change its page under [Reference](../README.md#reference) or [Server settings](../operations/configuration.md) in the same commit.

---

Previous: [Inside the SDK](../architecture/sdk.md)
