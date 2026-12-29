[Documentation](../README.md) / Introduction

# Why StagePost exists

## The problem

Many teams build an approval by adding columns such as `stage`, `created_by` and `approved_by` to a business table. This works at first. Then four problems appear:

- **Unfinished records sit beside real ones.** Every query must remember to filter them out.
- **Each team writes the same logic again,** with different bugs.
- **A new step needs a code change, a table change and a release.**
- **The columns keep only the latest step,** so the history is lost.

## The idea

StagePost moves this work out of the business table:

1. The unfinished record lives in StagePost, not in your tables.
2. The steps are in a file that you can change without a release.
3. The rules, the pages, the history and the safe hand-over are written once, for every team.

StagePost does not know or care what the record is. Your code decides what to do with it at the end: insert it, update something, or call another system.

## When it fits

Use it when a record passes through people and rules before it is final:

- a second person checks payments, limits or customer details (often called maker-checker)
- loan or account applications
- new suppliers
- reviews of documents or policies
- refunds and exceptions

## When it does not fit

- The process is mostly automatic, with few or no people in it.
- You need parallel branches, timers or calls to other services. Version 1 has none of them.
- One small application has one simple approval that will never change. A column is enough there.

## Why not a workflow engine?

Camunda, Flowable and Temporal are more powerful and more mature. Choose one of them for long automatic processes with many service calls, timers and parallel branches.

StagePost does a narrower job: people working on one record. For that job it brings four things that you would otherwise build around an engine:

- a short YAML file instead of diagrams or workflow code
- a ready inbox, with buttons and inputs made from the file
- built-in rules on who may not act
- safe delivery of the finished record into your own database

---

Previous: [What StagePost is](what-is-stagepost.md) | Next: [How it works](how-it-works.md)
