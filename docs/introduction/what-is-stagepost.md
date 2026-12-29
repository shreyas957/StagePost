[Documentation](../README.md) / Introduction

# What StagePost is

StagePost is a workflow service. It takes a record, such as a loan application, through the steps your team defines, and hands the finished record back to your application.

You describe the steps in one YAML file: the states, who may act in each one, what they may change, and where each action leads. People then approve, ask or decline on StagePost's own pages. When the workflow ends well, StagePost sends the finished record to your application, which saves it in its own database.

```mermaid
flowchart LR
    app[Your application<br/>with the StagePost SDK] -- "1. starts a workflow (REST)" --> sp[StagePost]
    people[People in a browser] -- "2. approve, ask, decline" --> sp
    sp -- "3. finished record (Kafka)" --> app
    app -- "4. saved (Kafka)" --> sp
```

A new workflow is a new file. It needs no new code in StagePost, no new page and no restart.

## What you get

- **Your own states, actions and roles.** StagePost has no built-in "approved" or "manager". Every name comes from your file.
- **Loops and conditions.** An action can lead back to an earlier state. A condition can choose the way, for example by amount.
- **Rules on who may not act.** The person who started a record can be kept from approving it. An action can need two or more people.
- **Pages made from the file.** An inbox, a page per record with the right buttons and inputs, and a history.
- **Unfinished records stay out of your tables.** Your database gets a record only when the workflow has finished.
- **One save per record.** If something fails on the way, the record is sent again, and the SDK recognises one that was already saved.
- **A history of every move:** who, what, when, and which version of the data they saw.

## The two parts

| Part | What it is |
| --- | --- |
| The server | One Spring Boot application, shared by many teams. It stores the workflows, runs them and holds each record until it is finished |
| The SDK | A Spring Boot starter that you add to your application. It starts workflows and receives the finished records |

> [!WARNING]
> **Version 1 is for test data only.** Records are not encrypted in the database or in Kafka. See [What version 1 does not do](what-version-1-does-not-do.md).

---

Next: [Why StagePost exists](why-stagepost.md)
