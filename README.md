# System Design — Daily Learning

Daily log of system design concepts — **2 topics every day**, each with concise Markdown notes and runnable Java examples.

## Progress Log

| Day | Date | Topics | Folder |
| --- | --- | --- | --- |
| 01 | 2026-12-28 | Load Balancing & Rate Limiting (Token Bucket) | [`Day-01/`](./Day-01/) |
| 02 | 2026-12-29 | Consistent Hashing & LRU Cache | [`Day-02/`](./Day-02/) |

## Folder Convention

Each day lives in its own folder (`Day-XX/`):
- `explanation.md` — Conceptual notes, trade-offs, diagrams, and interview review questions.
- `*.java` — Self-contained, runnable Java implementations demonstrating each topic.

## Running Examples

```bash
cd Day-01
javac *.java
java LoadBalancerDemo
java TokenBucketRateLimiterDemo
```
