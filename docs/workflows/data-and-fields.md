[Documentation](../README.md) / Workflows

# Data and fields

The record is a JSON object. Your application sends it at the start and gets it back at the end.

## Which fields to name

Name a field under `fields` if a condition reads it, if a person may change it, if an action requires it, or if it must be there. You do not need to name the others. They pass through unchanged, and can be anything: text, lists or whole objects.

```yaml
fields:
  amount:  { type: number, required: true }
  country: { type: string, required: true }
  iban:    { type: string, masked: true }
```

Only fields at the top level can be named. `applicant.income` cannot be used in a condition. Send such a value as its own field if you need it.

## Types

| Type | Accepts | On the page |
| --- | --- | --- |
| `string` | Text | Text box |
| `number` | A JSON number, such as `1250.50`. Not `"1250.50"` in quotes | Number input |
| `boolean` | `true` or `false` | Choice of yes, no or empty |
| `date` | Text in the form `2026-12-29` | Date input |

Numbers stay exact on the whole way. An amount is never rounded. A number can have at most 1000 digits when it is written out in full.

A wrong type is refused with `INVALID_DATA`. This is checked at the start and at every change. A field without a value always has the right type.

## Empty values

A field has no value if it is missing, if it is `null`, or if it is text with nothing but spaces.

- `required: true`: the field needs a value at the start, and nobody can empty it afterwards.
- `requires: [riskScore]` on an action: the field needs a value when this action is taken. The person can enter it in the same step.
- A person can empty a field that is under `edit` and is not `required`.
- A [condition](conditions.md#fields-without-a-value) that reads an empty field cannot run, and stops the move.

## Changing data

```yaml
credit-review:
  type: TASK
  role: CREDIT_ANALYST
  edit: [riskScore]
  actions:
    done: { to: size-check, requires: [riskScore] }
```

Only the fields in `edit` can change, and only while the person takes an action in this state. There is no saving without acting. All other fields are read-only, whoever asks.

Each change makes a new *revision*. Older ones are kept and are part of the history. An action without changes makes no revision.

## Masked fields

`masked: true` covers a value on the record page until the person opens it. This helps against people who look over a shoulder.

> [!NOTE]
> It is not a protection against people who may see the record. They can open the value on the page, and the REST API and the delivery contain it as it is.

Lists never show record data, masked or not. They do show the record key, so do not use anything secret as a key.

## Size

A record can have [256 KB](../reference/limits.md) as JSON. This is checked at the start and after every change.

## When the record changes something that exists

Your application can also send the old data. The record page then shows old and new next to each other. Conditions can read the old values as `previous.<field>`. How to send them is under [Change existing records](../applications/change-existing-records.md).

---

Previous: [Who may act](who-may-act.md) | Next: [Conditions](conditions.md)
