[Documentation](../README.md) / Workflows

# Example workflows

Three complete files. They are also in the project, under [stagepost-engine/src/test/resources/workflows](../../stagepost-engine/src/test/resources/workflows), and its tests use them.

| Example | Shows |
| --- | --- |
| [Beneficiary change](#beneficiary-change) | The smallest useful workflow: a second person checks |
| [Loan application](#loan-application) | A loop, a condition and a committee |
| [Purchase request](#purchase-request) | Every setting there is |

The roles in the first two exist in the [development login](../operations/development-login.md). Those of the purchase request do not.

## Beneficiary change

```yaml
workflow: beneficiary-change
recordType: beneficiary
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

It has no `fields`, because nothing in it reads or changes the data. The record can still hold anything.

## Loan application

```yaml
workflow: loan-application
recordType: loan
start: document-check

fields:
  amount:    { type: number, required: true }
  country:   { type: string, required: true }
  riskScore: { type: number }

states:
  document-check:
    type: TASK
    role: LOAN_OFFICER
    notBy: [STARTER]
    actions:
      accept:  { to: credit-review }
      ask:     { to: customer-reply, comment: required }
      decline: { to: declined, comment: required }

  customer-reply:
    type: TASK
    role: STARTER
    edit: [amount]
    actions:
      resubmit: { to: document-check }

  credit-review:
    type: TASK
    role: CREDIT_ANALYST
    edit: [riskScore]
    actions:
      done: { to: size-check, requires: [riskScore] }

  size-check:
    type: CHOICE
    choose:
      - when: "record.amount > 500000 || record.riskScore > 70"
        to: committee
    otherwise: manager-approval

  manager-approval:
    type: TASK
    role: LOAN_MANAGER
    notBy: [STARTER, credit-review]
    actions:
      approve: { to: approved }
      decline: { to: declined, comment: required }

  committee:
    type: TASK
    role: LOAN_COMMITTEE
    notBy: [STARTER, credit-review]
    notify: true
    actions:
      approve: { to: approved, people: 2 }
      decline: { to: declined, comment: required }

  approved: { type: END, deliver: true }
  declined: { type: END, deliver: false }
```

- `ask` leads to the starter, and `resubmit` leads back. This can happen as often as needed.
- The analyst must enter the risk score, because `done` requires it. So the condition in `size-check` always finds a value.
- Nobody approves a loan that they started or reviewed.
- `notify: true` tells the lending application when a loan reaches the committee.

## Purchase request

```yaml
workflow: purchase-request
recordType: purchase
start: review
oneAtATime: false

fields:
  amount:   { type: number, required: true }
  supplier: { type: string, required: true, masked: true }
  budget:   { type: string }
  urgent:   { type: boolean }
  neededBy: { type: date }

states:
  review:
    type: TASK
    role: REVIEWER
    notBy: [STARTER]
    edit: [budget, neededBy]
    actions:
      forward: { to: size-check, requires: [budget] }
      ask:     { to: correct, comment: required }
      no:      { to: refused, comment: required }

  correct:
    type: TASK
    role: STARTER
    edit: [amount, supplier]
    actions:
      resubmit: { to: review }

  size-check:
    type: CHOICE
    choose:
      - when: "record.amount > 1000"
        to: board
    otherwise: manager

  manager:
    type: TASK
    role: MANAGER
    notBy: [STARTER, review]
    actions:
      approve: { to: ordered }
      back:    { to: review }

  board:
    type: TASK
    role: BOARD
    notBy: [STARTER, review]
    notify: true
    actions:
      approve: { to: ordered, people: 2 }
      back:    { to: review, people: 2 }
      decline: { to: refused, comment: required }

  ordered: { type: END, deliver: true }
  refused: { type: END, deliver: false }
```

- `oneAtATime: false`: several requests for the same record can run at the same time.
- `no` is the name of an action here. In other YAML programs it could turn into `false`.
- In `board`, `back` needs two people too. Whichever of the three actions first has enough people wins.

---

Previous: [Publish a workflow](publish-a-workflow.md) | Next: [Install the SDK](../applications/install-the-sdk.md)
