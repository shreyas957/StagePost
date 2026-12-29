[Documentation](../README.md) / Workflows

# Conditions

A `CHOICE` state uses conditions to decide where a record goes next.

```yaml
size-check:
  type: CHOICE
  choose:
    - when: "record.amount > 500000 || record.riskScore > 70"
      to: committee
  otherwise: manager-approval
```

The conditions are tried from top to bottom, and the first true one wins. If none is true, the record goes to `otherwise`.

Conditions are written in [JEXL](https://commons.apache.org/proper/commons-jexl/), a small expression language. StagePost allows only a part of it, because workflow files come from many teams.

## What a condition can read

| Name | Value |
| --- | --- |
| `record.<field>` | The current data. Only fields that are named under `fields` |
| `previous.<field>` | The data before the change, if your application sent it. The same field names |
| `starter.id` | The ID of the person who started the instance |
| `starter.type` | Always `PERSON` in version 1 |

If a field's name is not a plain word, put it in quotes: `record.'risk-score' > 70`. Without the quotes, `-` means minus.

## What a condition can do

| | How | Example |
| --- | --- | --- |
| Compare | `==`, `!=`, `<`, `<=`, `>`, `>=` | `record.amount >= 1000` |
| Combine | `&&`, `\|\|`, `!` and brackets, or the words `and`, `or`, `not` | `!record.urgent && record.amount < 50` |
| Calculate | `+`, `-`, `*`, `/`, `%` | `record.amount > previous.amount * 1.1` |
| Look in a list | `=~` (is in), `!~` (is not in) | `record.country =~ ['SG', 'MY']` |
| Count | `size(...)` | `size(record.country) == 2` |

- Text goes in single quotes, because the whole condition is in double quotes.
- Dates are text in the form `2026-12-29`, so they compare correctly: `record.due < '2027-01-01'`.
- Dividing gives the exact result: 5 / 2 is 2.5.
- The result must be true or false. `record.amount` alone is an error.

## Fields without a value

> [!IMPORTANT]
> If a condition reads a field that has no value, the condition cannot run. The move is refused with `CONDITION_FAILED`, and the record stays where it was.

This is on purpose. "The risk score is missing" is not the same as "the risk score is low".

It looks at every field in the condition. In `record.urgent || record.amount > 1000` both fields need a value, also when `urgent` is true. An empty field cannot be tested either: `empty(record.reason)` and `record.reason == null` are refused in the same way.

To be safe, make sure that the value is there:

- `required: true`, if it is known at the start
- `requires: [riskScore]` on the action that leads to the condition
- for `previous`, use it only in workflows where your application always sends the old data

StagePost does not check this when you upload the file.

If a record does get stuck, someone who can edit the field in the current state fills it in and tries again. If nobody can, the starter cancels it.

## What is not allowed

| Not allowed | Example |
| --- | --- |
| Calling methods | `record.country.length()` |
| Regular expressions | `record.name =~ 'A.*'` |
| `? :` and `??` | `record.urgent ? 1 : 2` |
| Several statements, variables, loops, comments | `record.a; record.b` |
| Values inside objects | `record.applicant.income` |
| Numbers with three or more digits after `e` | `1e100` |
| More than 500 characters | |

Everything in this table is refused when you upload the file.

## How the check at upload works

StagePost runs each condition with sample data made from `fields`: different numbers, true and false, the text `sample`, and a date. A condition that fails on them is refused. This finds typing mistakes and wrong types before a real record does. It cannot find a missing value, or a division by a field that is zero one day.

---

Previous: [Data and fields](data-and-fields.md) | Next: [Checks and warnings](checks-and-warnings.md)
