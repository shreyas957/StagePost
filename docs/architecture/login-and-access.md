[Documentation](../README.md) / Architecture

# Login and access

## Who is calling

Every rule asks one small interface, so no rule depends on how people sign in.

```java
public interface CurrentCaller {
    Caller get();
}
```

A `Caller` has an ID, a type (`PERSON` or `CLIENT`), roles and, for an application, its OAuth client ID.

```mermaid
flowchart LR
    b[Person in a browser] -- "OpenID Connect, then a session" --> c1[Security for pages]
    t[Person's token] -- bearer --> c2[Security for /api]
    s[Application's token] -- bearer --> c2
    c1 --> cc[CurrentCaller]
    c2 --> cc
    cc --> r[The same services and rules]
```

There are two separate security configurations in `SecurityConfiguration`:

| | `/api/**` | Everything else |
| --- | --- | --- |
| Login | Bearer token | OpenID Connect login in the browser |
| Session | None | Yes, in memory |
| CSRF protection | Not needed, because there is no cookie | Yes |
| Without a login | 401 | Goes to the login provider |

## Reading a token

- Signature, issuer, expiry and **audience** are checked. Without the audience, a token made for any other application would work here.
- If the token's OAuth client is registered in StagePost, the caller is that application, without any roles. So an application can never take an action.
- Otherwise the caller is a person. The ID and the roles come from the claims named in the [settings](../operations/configuration.md#login).
- On the pages, the ID and roles come from the ID token, and from the user info for what is missing there. The access token is meant for the API, and an application should not look into it.
- Access tokens of the type `at+jwt` (RFC 9068) are accepted as well as `JWT`.

The addresses of the provider are read at the first login and not at the start. So the server can start while the provider is down.

No code names a login product. If a provider needs something special, it must become a setting.

## Who may see an instance

`AccessRules.mayRead` decides: the application that started it, the starter, and everyone with a role in its workflow version. All others get `NOT_FOUND`, the same as for an unknown ID, so nobody can find out which IDs exist.

The admin role gives no access to data. A workflow file that uses the admin role in a state is refused, because it would open a way around this.

The whole table is under [Security](../operations/security.md#who-may-see-and-do-what).

## Audit log

Each change writes one row to `audit_log`, in the same transaction.

| Event | When |
| --- | --- |
| `STARTED` | The instance was started |
| `ACTED` | A person took an action |
| `MOVED` | A state was entered |
| `CANCELLED` | The starter cancelled it |
| `DELIVERY_REQUESTED` | It ended with `deliver: true` |
| `DELIVERED`, `CONFLICT`, `DELIVERY_FAILED` | The answer of the application, or no answer in time |
| `RETRIED` | A person sent it again |
| `CLOSED_BY_PERSON` | A person gave up the delivery |

- `details` holds states, actions, numbers and the **names** of changed fields. It never holds values or comments.
- `actor_type` is `PERSON`, `CLIENT` for an application, or `SYSTEM` for StagePost itself.
- Each instance has its own chain, numbered from 1. One chain for everything would make all teams wait for each other.

Each row has a hash of itself and of the row before:

```text
hash = sha256(previous hash + JSON of [instance_id, seq, at, actor, actor_type, event, details])
```

`AuditCheck` walks a chain and finds the first row that was changed afterwards. In version 1 only the tests use it. There is no page or request for it.

This shows that a row was edited. It cannot show that the last rows were deleted, or that someone with full rights wrote the whole chain again.

---

Previous: [Tables](database.md) | Next: [Inside the SDK](sdk.md)
