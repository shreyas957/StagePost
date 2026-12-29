[Documentation](../README.md) / Operations

# Kafka

StagePost sends finished records and other events through Kafka, and receives the answers of the applications. Tested with Kafka 4.4.0.

## Topics

Each registered application has two topics. `lending` is its client key.

| Topic | From | To | Holds |
| --- | --- | --- | --- |
| `workflow.events.lending` | StagePost | The application | Finished records and other events |
| `workflow.acks.lending` | The application | StagePost | Its answers |

StagePost creates them when the application is registered, with [3 partitions](configuration.md#delivery) and the replication factor that your Kafka uses by default. If Kafka cannot be reached at that moment, StagePost tries again every minute.

If your Kafka does not let StagePost create topics, create them yourself. StagePost leaves topics alone that already exist.

> [!WARNING]
> Do not add partitions to a topic that is in use. Later events of a running record could then overtake earlier ones.

## Rights

> [!IMPORTANT]
> The topics contain complete records. Without access rules, every program that reaches Kafka can read them all. The containers for development have no rules.

| Who | Topic | Needs |
| --- | --- | --- |
| StagePost | `workflow.events.*` | Create, write |
| StagePost | `workflow.acks.*` | Create, read, with the consumer group `stagepost-server` |
| The application `lending` | `workflow.events.lending` | Read, with the consumer group `stagepost-sdk-lending` |
| The application `lending` | `workflow.acks.lending` | Write |

No application may write to another one's `workflow.acks` topic. StagePost believes that an answer in this topic comes from that application.

These rules follow from what the code does. They have not been tried on a Kafka with access rules.

## How long Kafka keeps events

Kafka deletes old messages, by default after 7 days. This must be longer than an application is ever switched off. If a finished record is deleted before the application has read it, it is not lost: the delivery is marked as failed with `NO_ACK`, and a person can [send it again](../inbox/failed-deliveries.md). A deleted `ENDED` or `STATE_ENTERED` event does not come back.

## Large records

A record can be [256 KB](configuration.md#records), and Kafka's usual limit for a message is about 1 MB. If you raise `stagepost.record.max-size`, raise these too:

- on Kafka: `message.max.bytes`, or `max.message.bytes` of the topics
- in the server: `spring.kafka.producer.properties.max.request.size`

An event that is larger than the server may send is written to its log as an error and stays unsent. Events of other records are not held up.

## When Kafka is down

People can go on working. Finished records and events wait in StagePost's database and are sent when Kafka is back, in the right order for each record. The time for the answer starts only when Kafka has the record.

---

Previous: [Database](database.md) | Next: [Login provider](login-provider.md)
