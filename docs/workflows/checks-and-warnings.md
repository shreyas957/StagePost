[Documentation](../README.md) / Workflows

# Checks and warnings

StagePost checks a file when it is uploaded, and again when it is published. There are two results:

- A **problem** means that the workflow cannot work. The file is refused and not saved. You see all problems of one kind at once, each with its line.
- A **warning** means that the workflow works, but a record could be delivered without a second person. The file is saved, and the admin must give a reason to publish it.

## First: is it written correctly?

These come first. If the file has any of them, the checks below do not run yet.

| Message | What to do |
| --- | --- |
| `not valid YAML` | Often a missing space, a tab, or a `:` in text without quotes |
| `unknown setting '...'` | A typing mistake, or a setting that belongs to another type of state |
| `'...' is missing` | Add the setting |
| `'...' must be one of [...]` | Use one of the values in the list |
| `'...' must be text`, `must be a whole number`, `must be a list with at least one entry` | Correct the value |
| `'...' is there twice` | Rename or remove one |
| `must contain names with their settings` | The part is empty, or is a list |
| `the file is larger than 64 KB`, `more than 10 levels`, `YAML aliases are not allowed` | See [Rules for writing the file](workflow-file.md#rules-for-writing-the-file) |

## Second: can it work?

**Names**

- The name in the file is not the one it is uploaded under.
- The name of the workflow or the record type is too long, or has [characters that are not allowed](workflow-file.md#the-top-level).
- A state is named `STARTER`.

**The way through**

- `start`, `to` or `otherwise` names a state that does not exist.
- A state cannot be reached from the start.
- A state has no way to an `END`.
- A `CHOICE` has no `otherwise`.
- Choices lead to each other in a circle, with no person in it.

**People**

- `notBy` names something that is not a `TASK` state or `STARTER`.
- `role: STARTER` together with `notBy: [STARTER]`, or with `people` above 1. Nobody could ever finish that state.
- `people` is below 1.
- A state has `edit` and an action that needs more than one person.
- A state uses the server's admin role.

**Fields and conditions**

- `edit`, `requires` or a condition names a field that is not under `fields`.
- A condition has a mistake, uses something that is [not allowed](conditions.md#what-is-not-allowed), or fails on sample data.

## Warnings

| Warning | It means |
| --- | --- |
| `a record can be delivered without anyone except the starter acting on it` | There is a way from the start to an end with `deliver: true` on which the starter could do everything alone |
| `state ...: a person can edit the data and no one else acts before it is delivered` | After this state, a changed record can reach an end with `deliver: true` without a later state whose `notBy` names this state |

How to make a warning go away:

- For the first one, add `notBy: [STARTER]` to a state that every record must pass, or let an action there need two people.
- For the second one, add the editing state to `notBy` in a later state that every record must pass. If the editing state has `role: STARTER`, then `notBy: [STARTER]` works too.

A warning does not have to go away. Some records really need no second person. Then the admin publishes the workflow with a reason, and the reason is kept with the version.

This file gets the first warning, because the starter may have the role `PAYMENTS_CHECKER` too:

```yaml
workflow: note
recordType: note
start: review
states:
  review:
    type: TASK
    role: PAYMENTS_CHECKER
    actions:
      approve: { to: approved }
  approved: { type: END, deliver: true }
```

---

Previous: [Conditions](conditions.md) | Next: [Publish a workflow](publish-a-workflow.md)
