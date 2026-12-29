[Documentation](../README.md) / Introduction

# Terms

The words used everywhere in this documentation and in StagePost itself.

| Term | Meaning |
| --- | --- |
| **Workflow** | A team's definition of states and the moves between them, written in a YAML file |
| **Version** | One upload of a workflow file. It starts as a draft. At most one version of a workflow is published at a time |
| **State** | A place where a record can be, such as `credit-review`. The team chooses the names |
| **Action** | Something a person can do in a state, such as `approve`. The team chooses the names |
| **Record** | The data that moves through the workflow, as a JSON object |
| **Record key** | What the record is about, such as a loan reference. The team's application chooses it |
| **Instance** | One record moving through one workflow. It has an ID that StagePost creates |
| **Visit** | One stay of an instance in one state. Visits are counted 1, 2, 3 and so on over the whole instance |
| **Revision** | One version of the record's data. It goes up by one when an action changes data |
| **Starter** | The person who started the instance. In workflow files: `STARTER` |
| **Calling service** | A team's application that is registered in StagePost. It starts workflows and gets the finished records. Its short name is the *client key* |
| **Workflow owner** | A person who may upload workflow files for a calling service |
| **Admin** | A person who registers calling services and publishes workflows. Admins do not see record data |
| **Status** | Where an instance stands for StagePost, such as `RUNNING` or `DELIVERED` |
| **Delivery** | Sending the finished record to the calling service, and waiting for its acknowledgement |
| **Acknowledgement** | The calling service's answer to a delivery: saved, conflict or failed |

## State and status

These two are easy to mix up.

- The **state** comes from your workflow file and says where the record is: `credit-review`, `committee`, `approved`.
- The **status** is the same for every workflow and says how the instance is doing: `RUNNING`, `DELIVERING`, `DELIVERED` and four others.

A loan can be in the state `approved` with the status `DELIVERY_FAILED`: people approved it, but the lending application could not save it. All seven are explained under [Statuses](../reference/statuses.md).

## Visits

A record can enter the same state more than once. Each time is a new visit with its own number, so nothing from an earlier visit counts again. If one of two needed approvals was given and the record then went back for a correction, both approvals are needed again.

An action always names the visit the person was looking at. If the record has moved on since, the action is refused. Nobody can decide on something they have not seen.

---

Previous: [How it works](how-it-works.md) | Next: [What version 1 does not do](what-version-1-does-not-do.md)
