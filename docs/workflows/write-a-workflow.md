[Documentation](../README.md) / Workflows

# Write a workflow

You write a workflow for refunds, in three steps. Each step is a complete file that works.

The rule at the start: a second person must check every refund.

## Step 1: a second person checks

```yaml
workflow: refund
recordType: refund
start: check

states:
  check:
    type: TASK
    role: PAYMENTS_CHECKER
    notBy: [STARTER]
    actions:
      approve: { to: approved }
      reject:  { to: rejected, comment: required }

  approved: { type: END, deliver: true }
  rejected: { type: END, deliver: false }
```

- `start` names the first state.
- `check` is a `TASK`: it waits for a person with the role `PAYMENTS_CHECKER`. That is a role from your login provider, written exactly the same.
- `notBy: [STARTER]` keeps the person who started the refund from approving it.
- `approve` and `reject` become buttons. `comment: required` makes the person give a reason.
- `approved` hands the refund to your application. `rejected` does not.

## Step 2: large refunds need another person

A condition needs to read the amount, so the file must now name it under `fields`.

```yaml
workflow: refund
recordType: refund
start: check

fields:
  amount: { type: number, required: true }
  iban:   { type: string, required: true, masked: true }

states:
  check:
    type: TASK
    role: PAYMENTS_CHECKER
    notBy: [STARTER]
    actions:
      approve: { to: size-check }
      reject:  { to: rejected, comment: required }

  size-check:
    type: CHOICE
    choose:
      - when: "record.amount > 1000"
        to: second-check
    otherwise: approved

  second-check:
    type: TASK
    role: PAYMENTS_CHECKER
    notBy: [STARTER, check]
    notify: true
    actions:
      approve: { to: approved }
      reject:  { to: rejected, comment: required }

  approved: { type: END, deliver: true }
  rejected: { type: END, deliver: false }
```

- `size-check` is a `CHOICE`. It waits for nobody: the record moves on at once.
- `second-check` has the same role as `check`. `notBy: [STARTER, check]` makes sure that it is a different person.
- `notify: true` tells your application that a refund has entered this state.
- `masked: true` covers the account number on the page until someone opens it.
- `required: true` refuses a start without this value. The amount is needed, because a condition that reads an empty field cannot run.

## Step 3: ask for a correction

Sometimes the checker only has a question. Add an action that leads to the starter, and one that leads back:

```yaml
workflow: refund
recordType: refund
start: check

fields:
  amount: { type: number, required: true }
  iban:   { type: string, required: true, masked: true }
  reason: { type: string }

states:
  check:
    type: TASK
    role: PAYMENTS_CHECKER
    notBy: [STARTER]
    actions:
      approve: { to: size-check }
      ask:     { to: correct, comment: required }
      reject:  { to: rejected, comment: required }

  correct:
    type: TASK
    role: STARTER
    edit: [amount, reason]
    actions:
      resubmit: { to: check, requires: [reason] }

  size-check:
    type: CHOICE
    choose:
      - when: "record.amount > 1000"
        to: second-check
    otherwise: approved

  second-check:
    type: TASK
    role: PAYMENTS_CHECKER
    notBy: [STARTER, check]
    notify: true
    actions:
      approve: { to: approved }
      reject:  { to: rejected, comment: required }

  approved: { type: END, deliver: true }
  rejected: { type: END, deliver: false }
```

```mermaid
flowchart LR
    check -- approve --> size{size-check}
    check -- ask --> correct
    correct -- resubmit --> check
    check -- reject --> rejected([rejected])
    size -- "over 1000" --> second[second-check]
    size -- otherwise --> approved([approved])
    second -- approve --> approved
    second -- reject --> rejected
```

- `role: STARTER` means the one person who started this refund.
- `edit` names the only fields that person can change. The account number stays as it was.
- `requires: [reason]` accepts `resubmit` only when `reason` has a value.
- After `resubmit`, the refund is in `check` again. It is a new visit, so it needs a new decision.

## Try it

With [StagePost running](../getting-started/run-stagepost.md) and its development login:

1. As `admin`, open **Workflows** and register an application: key `payments`, client ID `payments-service`, role `PAYMENTS_OWNER`.
2. As `payments-owner`, choose **Upload a workflow**, enter the name `refund` and paste the file from step 3.
3. As `admin`, publish it.
4. Start a refund, as in [Run your first workflow](../getting-started/run-your-first-workflow.md#4-start-a-loan), with the client `payments-service`, the secret `payments-service-dev-secret`, and this body:

   ```json
   {
     "workflow": "refund",
     "recordKey": "REFUND-1",
     "starterId": "00000000-0000-4000-8000-000000000001",
     "data": { "amount": 2500, "iban": "DE89370400440532013000" }
   }
   ```

5. Play it through with `checker1`, `checker2` and `officer1`, who is the starter here.

## Go on

- Every setting: [The workflow file](workflow-file.md)
- [Who may act](who-may-act.md), [Data and fields](data-and-fields.md), [Conditions](conditions.md)
- What StagePost checks before a file goes live: [Checks and warnings](checks-and-warnings.md)

---

Previous: [Connect an application](../getting-started/connect-an-application.md) | Next: [The workflow file](workflow-file.md)
