[Documentation](../README.md) / Operations

# Security

## Who may see and do what

| | Starter | Role in the workflow | Workflow owner | Admin | The application |
| --- | --- | --- | --- | --- | --- |
| See data and history | Own records | Yes | No | No | Its own instances |
| See ID, state, status and error code of all records | No | No | Of their application | Yes | No |
| Start a workflow | No | No | No | No | Yes |
| Act in a state | Only in `STARTER` states | In states with their role | No | No | No |
| Cancel a running record | Yes | No | No | No | No |
| Send a failed delivery again, or give up | No | Yes | No | No | No |
| Upload a workflow | No | No | Yes | No | No |
| Publish a workflow | No | No | No | Yes, but not their own upload | No |
| Register an application | No | No | No | Yes | No |

"Role in the workflow" means a role that is named in any state of the version that the record is on. A person with several of these gets the rights of each, except where `notBy` stops them.

An ID that you may not see gets the same answer as one that does not exist.

## What protects the data

- Record data never appears in StagePost's log, in error messages or in the audit log. The same is true for the SDK.
- Lists show record keys, but no data. The status page does not show keys either, because a key can point to a customer.
- A link to the team's page must use `https` and the registered host, so a record cannot lead to a fake site.
- The REST API accepts only tokens. The pages use a session, with protection against forged requests (CSRF).
- [Conditions](../workflows/conditions.md) in workflow files cannot reach Java classes, files or the network.
- Each move leaves an entry in an [audit log](../architecture/login-and-access.md#audit-log), which the server's database user can neither change nor delete.

## What does not

- **Nothing is encrypted** in the database or in Kafka.
- StagePost **trusts the application** when it says who the starter is.
- Whoever can read an application's Kafka topic can read its records.
- [Masked fields](../workflows/data-and-fields.md#masked-fields) are only covered on the page.
- Finished records are never deleted.

## Before real use

> [!CAUTION]
> Version 1 is for test data only. This list is what must change around it. It does not make version 1 ready for real customer data.

**Login**

- Use your own [login provider](login-provider.md), and your own values for every login setting.
- Do not copy the `config` folder or the Keycloak realm. Their secrets are public.
- Have no client like `stagepost-dev`. A program should never handle a person's password.
- [Check one person's ID](login-provider.md#3-check-one-persons-id) in all places.

**Network**

- Use HTTPS everywhere, and set `server.servlet.session.cookie.secure=true`.
- Behind a reverse proxy, set `server.forward-headers-strategy=framework`. Otherwise the address after the login is wrong. The proxy must remove `Forwarded` and `X-Forwarded-*` headers that come from outside.
- Protect Kafka with a login, encryption and [access rules](kafka.md#rights).

**Passwords**

- Set your own [database passwords](database.md#set-it-up). The defaults are public.
- Give secrets to the server through environment variables or a secret store, not through a file in Git.

**More than one server**

- Several servers can run on the same database. The jobs in the background do not get in each other's way.
- Sessions of the pages are kept in memory. The load balancer must send a browser to the same server each time. After a restart, people sign in again.

---

Previous: [Register an application](register-an-application.md) | Next: [Troubleshooting the server](troubleshooting.md)
