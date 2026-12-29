[Documentation](../README.md) / Workflows

# Who may act

Four settings decide who can do something in a `TASK` state: `role`, `notBy`, `people` and `comment`.

## role

```yaml
role: LOAN_OFFICER
```

Everyone with this role can act here. The role comes from your login provider. The name must be exactly the same, including capital letters.

```yaml
role: STARTER
```

Only the person who started the instance can act here.

A person with a role in **any** state of a workflow can also open every record of that workflow and see its data and history, not only the ones waiting for them.

> [!IMPORTANT]
> Roles have no team in them. If two teams both use the role `MANAGER`, the managers of each team can see and approve the other team's records. Use names such as `LENDING_MANAGER`. The admin should look at the role names before publishing.

The admin role of the server cannot be used in a state. Admins manage StagePost and do not see record data.

## notBy

```yaml
notBy: [STARTER, credit-review]
```

This stops people who would otherwise have the role:

- `STARTER`: the person who started the instance.
- The name of a `TASK` state: everyone who took an action there, in any visit.

A person who is stopped does not see the record in their inbox. If they try anyway, the answer is `NOT_ALLOWED_HERE`.

`notBy` always holds, also over the REST API. There is no way around it for admins.

> [!IMPORTANT]
> `notBy` compares IDs. A person must have **the same ID** in your application and in StagePost, or `notBy: [STARTER]` silently does nothing. [Check it](../operations/login-provider.md#3-check-one-persons-id) before the first workflow that matters.

## people

```yaml
actions:
  approve: { to: approved, people: 2 }
  decline: { to: declined, comment: required }
```

`approve` needs two different people. The first action to reach its number wins: here two approvals approve the loan, but one decline ends it.

- One person can act only once per visit. Someone who approved cannot also decline, and cannot take it back.
- If the record leaves the state and comes back, counting starts again.
- A state with `edit` cannot have an action that needs more than one person. The data could change between their decisions.

## comment

```yaml
decline: { to: declined, comment: required }
```

The person must write a reason. Without this setting a comment is possible, but not needed. A comment can have 2000 characters. It is shown in the history of the record, to everyone who may see the record.

## The order of the checks

When a person acts, StagePost checks these things in this order. The first one that fails is the answer.

| | Check | Answer |
| --- | --- | --- |
| 1 | May the person see this record? | `NOT_FOUND` |
| 2 | Is the instance still running? | `INVALID_STATUS` |
| 3 | Did the person look at the latest visit? | `STALE_VIEW` |
| 4 | Does the state have this action? | `UNKNOWN_ACTION` |
| 5 | Does the person have the role? | `ROLE_MISSING` |
| 6 | Does `notBy` stop the person? | `NOT_ALLOWED_HERE` |
| 7 | Has the person already acted in this visit? | `ALREADY_ACTED` |
| 8 | Do the changes, `requires` and `comment` fit? | `INVALID_DATA` |
| 9 | Can the next condition run? | `CONDITION_FAILED` |

After a refusal, nothing has changed.

---

Previous: [The workflow file](workflow-file.md) | Next: [Data and fields](data-and-fields.md)
