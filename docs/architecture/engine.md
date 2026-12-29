[Documentation](../README.md) / Architecture

# Engine

`stagepost-engine` is plain Java. It gets everything it needs as arguments, saves nothing, and answers what should happen.

```mermaid
flowchart LR
    yaml[Workflow file] --> reader[WorkflowReader]
    reader --> def[WorkflowDefinition]
    def --> checker[WorkflowChecker]
    checker --> result[Problems and warnings]
    def --> we[WorkflowEngine]
    view[InstanceView] --> we
    req[ActionRequest] --> we
    we --> task[TaskHandler]
    we --> choice[ChoiceHandler]
    we --> ends[EndHandler]
    choice --> cond[ConditionEvaluator]
    we --> outcome[MoveOutcome]
```

| Package in `com.stagepost.engine` | Holds |
| --- | --- |
| `definition` | A workflow file as Java records that cannot be changed |
| `reader` | Text to definition |
| `move` | What goes into a move and what comes out, and the reasons for a refusal |
| `condition` | Conditions. The only package that uses JEXL |
| `checker` | Problems and warnings of a file |
| `handler` | The behaviour of `TASK`, `CHOICE` and `END` |
| `com.stagepost.engine` itself | `WorkflowEngine`, which the server calls |

## Reading a file

`WorkflowReader` works on SnakeYAML's tree of nodes, not on maps. In a map, an action named `no` becomes `false`, a repeated name silently replaces the first one, and line numbers are lost.

It collects all problems instead of stopping at the first. Unknown settings are problems, so that a typing mistake cannot switch off a rule.

## Checking a file

`WorkflowChecker` finds what the user sees under [Checks and warnings](../workflows/checks-and-warnings.md). Only the check for the admin role is in the server's `DefinitionService`, because the engine does not know the server's settings.

The two warnings look for a path from one state to an end with `deliver: true`:

- **Only the starter acted.** Begin at the start. A state blocks the path if its `notBy` has `STARTER`. An action blocks it if it needs two or more people. If a path remains, there is a warning.
- **Edited, and nobody else looked.** Begin after a state with `edit`. A later state blocks the path if its `notBy` names the editing state, or if the editing state has `role: STARTER` and the later one has `notBy: [STARTER]`.

## A move

`WorkflowEngine` has three methods:

| Method | Answers |
| --- | --- |
| `start(definition, data, previousData, starter)` | Where a new record goes first |
| `act(definition, view, request)` | What an action does |
| `offer(definition, view, personId, roles)` | Which actions a person can take now |

`MoveOutcome` tells the server what to save: new data if it changed, the visits that were entered, whether the workflow ended and whether to deliver. A refusal is a `MoveRefusedException` with a reason. The names of the reasons are the same as the API's error codes.

```mermaid
flowchart TD
    a[Action accepted] --> b{Enough people<br/>for this action?}
    b -- no --> wait[Stay in this state]
    b -- yes --> c[Enter the next state,<br/>a new visit]
    c --> d{Type of state}
    d -- TASK --> stop[Wait for a person]
    d -- CHOICE --> e[The first true condition,<br/>or otherwise]
    e --> c
    d -- END --> f{deliver?}
    f -- true --> g[DELIVERING]
    f -- false --> h[CLOSED]
```

The checker refuses files in which choices lead in a circle, so this always stops. As a second guard, the engine gives up when one move takes more steps than the workflow has states.

**A new type of state** is a new value of `StateType` and a new `StateHandler`. The reader must also know its settings.

## Conditions

Workflow files come from many teams, so a condition must not be able to do harm. JEXL can do much more than compare numbers. With loose settings, two conditions that were tried did real damage: `record.clear()` emptied the record, and `record.country.repeat(1000000000)` used up the memory of the whole server. A regular expression on a short text was still running after 3 seconds, with the record locked.

`ConditionEvaluator` therefore allows only what is needed:

| Protection | Against |
| --- | --- |
| Permissions begin with `JexlPermissions.NONE` | Reaching Java classes |
| Method calls, `new`, loops, variables and assignments are off | Changing data, using up time or memory |
| `createExpression`, never `createScript` | Several statements |
| Characters such as `?`, `^`, `#` and `;` are refused before JEXL reads the text | Syntax that JEXL has no switch for |
| `ConditionArithmetic` lets `=~` work on lists only | Regular expressions |
| At most two digits after `e` in a number | `1e999999999`, which JEXL writes out in full in an error message |
| A copy of the data | Changing the record |

And so that the result is right:

- Every field that the condition reads must have a value. This is checked before JEXL runs, because JEXL would accept some comparisons with a missing value.
- Numbers are `BigDecimal`. Amounts stay exact.
- `&&`, `||` and `!` accept only real true or false values, and so does the result.
- `5 =~ [1, 2, 5]` compares values and not Java types.

A message of JEXL can contain record data. It is never passed on.

---

Previous: [Architecture overview](overview.md) | Next: [Starts and moves](starts-and-moves.md)
