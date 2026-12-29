[Documentation](../README.md) / Workflows

# The workflow file

Every setting that a workflow file can have. For a first file, start with [Write a workflow](write-a-workflow.md).

A setting that StagePost does not know is an error, and so is one in the wrong place. A typing mistake such as `notby` can therefore never switch a rule off.

## The top level

```yaml
workflow: loan-application
recordType: loan
start: document-check
oneAtATime: true
fields:
  amount: { type: number, required: true }
states:
  document-check:
    type: TASK
    role: LOAN_OFFICER
    notBy: [STARTER]
    actions:
      accept: { to: approved }
  approved: { type: END, deliver: true }
```

| Setting | Needed | Default | Meaning |
| --- | --- | --- | --- |
| `workflow` | Yes | | Name of the workflow. It must be the same as the name it is uploaded under. At most 200 characters, no space at either end, and none of `/`, `\`, `;`, `%`. Not `.` or `..` |
| `recordType` | Yes | | What kind of record this is, such as `loan`. At most 200 characters. The pages show it in front of the record key |
| `start` | Yes | | Name of the first state |
| `oneAtATime` | No | `true` | `true`: a record can be in only one open instance at a time. `false`: no limit. See [below](#one-instance-at-a-time) |
| `fields` | No | None | The fields that conditions, `edit` and `requires` use. See [Fields](#fields) |
| `states` | Yes | | The states by name. See [States](#states) |

### One instance at a time

With `oneAtATime: true`, a second start for the same record is refused with `OPEN_INSTANCE_EXISTS` while the first is `RUNNING`, `DELIVERING` or `DELIVERY_FAILED`. "The same record" means the same application, the same `recordType` and the same record key. Two workflows with the same `recordType` therefore block each other, which is useful when both change the same thing.

## Fields

```yaml
fields:
  amount:    { type: number, required: true }
  iban:      { type: string, masked: true }
  approved:  { type: boolean }
  startDate: { type: date }
```

| Setting | Needed | Default | Meaning |
| --- | --- | --- | --- |
| `type` | Yes | | `string`, `number`, `boolean` or `date` |
| `required` | No | `false` | `true`: the record must have a value at the start, and nobody can empty it later |
| `masked` | No | `false` | `true`: the pages cover the value until a person opens it |

A record can have more fields than the file names. They pass through unchanged. More under [Data and fields](data-and-fields.md).

## States

Each state has a name and a `type`:

| Type | What happens |
| --- | --- |
| `TASK` | Waits until a person chooses an action |
| `CHOICE` | Moves on at once. The first condition that is true decides where |
| `END` | The workflow is over |

A state cannot be named `STARTER`.

### TASK

| Setting | Needed | Default | Meaning |
| --- | --- | --- | --- |
| `role` | Yes | | Who can act: a role from the login provider, or `STARTER` |
| `actions` | Yes | | The actions by name. See [Actions](#actions) |
| `notBy` | No | Nobody | Who may **not** act: `STARTER`, or names of `TASK` states. Everyone who acted in such a state is stopped here |
| `edit` | No | Nothing | Fields that a person may change while acting |
| `notify` | No | `false` | `true`: tell the application when a record enters this state |

More under [Who may act](who-may-act.md).

### Actions

```yaml
actions:
  approve: { to: approved, people: 2 }
  done:    { to: size-check, requires: [riskScore] }
  decline: { to: declined, comment: required }
```

| Setting | Needed | Default | Meaning |
| --- | --- | --- | --- |
| `to` | Yes | | The next state. It can be an earlier one |
| `people` | No | `1` | How many different people must choose this action |
| `requires` | No | Nothing | Fields that must have a value before the action is accepted |
| `comment` | No | Free to leave out | The only value is `required`: the person must write a comment |

### CHOICE

```yaml
size-check:
  type: CHOICE
  choose:
    - when: "record.amount > 500000 || record.riskScore > 70"
      to: committee
    - when: "record.country == 'SG'"
      to: local-manager
  otherwise: manager-approval
```

| Setting | Needed | Meaning |
| --- | --- | --- |
| `choose` | Yes | A list of `when` and `to`. The conditions are tried from top to bottom |
| `when` | Yes | A [condition](conditions.md) |
| `to` | Yes | The next state if the condition is true |
| `otherwise` | Yes | The next state if no condition is true |

### END

| Setting | Needed | Meaning |
| --- | --- | --- |
| `deliver` | Yes | `true`: send the finished record to the application. `false`: only tell it that the workflow ended |

`deliver` has no default. If it were forgotten, a record could be lost, or delivered by mistake.

A workflow can have several ends with `deliver: true`, such as `approved` and `approved-with-limits`. The application is told which one was reached.

## Rules for writing the file

- At most 64 KB, and at most 10 levels deep.
- Lists need at least one entry. Leave the setting out instead of writing `[]`.
- Yes-or-no settings accept only `true` and `false`, not `yes` or `on`.
- Names can be words like `yes`, `no` and `on`. StagePost keeps them as you wrote them.
- A name that is there twice is an error.
- YAML anchors and aliases (`&` and `*`) are not allowed.
- Put conditions in quotes. Characters such as `:` and `#` mean something else in YAML.

---

Previous: [Write a workflow](write-a-workflow.md) | Next: [Who may act](who-may-act.md)
