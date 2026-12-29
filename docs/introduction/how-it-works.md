[Documentation](../README.md) / Introduction

# How it works

This page follows one loan from start to end. The names in it, such as `credit-review`, come from an example file. They are not part of StagePost.

## The parts

```mermaid
flowchart TD
    person([Person]) --> pages
    code --> sdk
    subgraph team[Your application]
        code[Your code]
        sdk[StagePost SDK]
    end
    subgraph service[StagePost server]
        pages[Pages] --> engine[Workflow engine]
        rest[REST API] --> engine
        delivery[Delivery]
    end
    sdk -- start --> rest
    engine --> db[(StagePost's database)]
    db --> delivery
    delivery -- finished record --> kafka[[Kafka]]
    kafka -- acknowledgement --> delivery
    kafka -- finished record --> sdk
    sdk -- acknowledgement --> kafka
    sdk -- save --> teamdb[("Your database:<br/>business tables and workflow_inbox")]
```

The login provider is not in the picture. People sign in there for the pages, and the SDK gets its token there.

StagePost has its own database. It never reads or writes yours: the SDK, inside your application, does the saving.

## The life of a loan

```mermaid
flowchart TD
    check[document-check<br/>loan officer] -- accept --> review[credit-review<br/>analyst adds a risk score]
    check -- ask --> reply[customer-reply<br/>the starter corrects the amount]
    reply -- resubmit --> check
    check -- decline --> declined([declined<br/>nothing is delivered])
    review -- done --> size{size-check}
    size -- large or risky --> committee[committee<br/>two people must approve]
    size -- otherwise --> manager[manager-approval<br/>manager]
    manager -- approve --> approved([approved<br/>delivered to the team])
    manager -- decline --> declined
    committee -- approve --> approved
    committee -- decline --> declined
```

1. **Start.** A loan officer enters an application in the lending system. The system calls `workflows.start(...)` and saves nothing in its loan table.
2. **First state.** StagePost creates an *instance* and puts it in `document-check`. It appears in the inbox of every other loan officer. The one who started it cannot act there, because the file says so.
3. **People act.** Another officer accepts. An analyst enters a risk score.
4. **A condition decides.** `size-check` waits for nobody. Loans over 500,000 or with a high risk score go to the committee, all others to the manager.
5. **The end.** Two people in the committee approve. The record reaches `approved`, which is marked `deliver: true`.
6. **Delivery.** StagePost sends the record through Kafka. The SDK calls your method, which inserts the loan, and then acknowledges it. The instance becomes `DELIVERED`.

A declined loan reaches an end marked `deliver: false`. Your application then only hears that the workflow ended.

The complete file is under [Example workflows](../workflows/examples.md#loan-application).

## What happens when something fails

| Problem | What happens |
| --- | --- |
| The start gets no answer | The SDK sends the same request again with the same key, so nothing starts twice |
| Two people act at the same moment | One is first. The other is checked against what is true after that, and may get a refusal |
| Kafka is down at the end | The finished record waits in StagePost's database and is sent when Kafka is back |
| Your save fails | The SDK tries again, then reports it. A person can send the record again from StagePost |
| Your application stops in the middle | The record arrives again after the restart. If it was already saved, it is not saved again |
| Your application does not answer for 15 minutes | The delivery counts as failed. If the answer comes later, it is still accepted |

How this is built is under [Delivery](../architecture/delivery.md).

---

Previous: [Why StagePost exists](why-stagepost.md) | Next: [Terms](concepts.md)
