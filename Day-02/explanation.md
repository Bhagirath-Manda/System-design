# Day 02 — Consistent Hashing & LRU Cache

**Date:** 2026-12-29  
**Topics Covered:**
1. Consistent Hashing (Hash Ring, Virtual Nodes / Vnodes, Minimizing Redistribution)
2. LRU Cache (Least Recently Used Eviction, Doubly Linked List + HashMap, Concurrency)

---

## Topic 1: Consistent Hashing

### What is it?
**Consistent Hashing** is a distributed partitioning scheme that maps both system nodes (servers/shards) and data keys to positions on an abstract circular ring. When the cluster grows or shrinks, consistent hashing ensures that only a tiny fraction of keys (`K/N`, where `K` is the number of keys and `N` is the number of nodes) are remapped to new servers, rather than reshuffling all keys across the cluster.

```text
                  Hash Ring [0 .. 2^32 - 1]
                       
                            0 / 2^32
                               │
                      Node-A (VNode 1)
                     ╱                 ╲
              Key-1 ◄                   ► Node-B (VNode 1)
                   │                     │
       Node-C (VNode 2)                 Key-2
                   │                     │
                    ╲                   ╱
                      Node-B (VNode 2)
                               │
```

---

### Why do we need it?
In simple distributed caching or sharding, the naive approach routes requests using modulus arithmetic:
$$\text{serverIndex} = \text{hash}(\text{key}) \pmod N$$

#### The Modulo Pitfall (`hash(key) % N`):
1. Suppose you have $N = 4$ cache servers. Keys are nicely distributed across servers `0, 1, 2, 3`.
2. One server crashes ($N = 3$) or a new server is added ($N = 5$).
3. Now, virtually **every key's target server changes** because $\text{hash}(\text{key}) \pmod 4 \neq \text{hash}(\text{key}) \pmod 3$.
4. **Catastrophic Cache Stampede:** With almost $100\%$ cache misses simultaneously, all client traffic floods the primary database, frequently taking down the entire backend system.

Consistent Hashing solves this problem: adding or removing a node affects **only its immediate neighbors** on the ring.

---

### How Consistent Hashing Works

1. **Circular Ring Space:**
   - Both keys and nodes are hashed into a large fixed range, such as $[0, 2^{32} - 1]$ or $[0, 2^{64} - 1]$, conceptually arranged as a clockwise ring.
2. **Placing Nodes on the Ring:**
   - Hash each server's identifier (IP address, host name, or UUID): $\text{hash}(\text{server\_id}) \to \text{position on ring}$.
3. **Placing Keys on the Ring:**
   - Hash each data key: $\text{hash}(\text{key}) \to \text{position on ring}$.
4. **Locating the Responsible Node:**
   - To find which server holds a key, walk **clockwise** along the ring starting from the key's position until you encounter the first server. That server is responsible for the key.
5. **Node Joins:**
   - A new server takes ownership of keys between its predecessor and itself. Only those keys move; other servers remain unaffected.
6. **Node Leaves / Dies:**
   - The failing server's keys fall forward to its clockwise successor. Only keys belonging to the dead node are re-routed.

---

### The Non-Uniform Distribution Problem & Virtual Nodes (Vnodes)

#### The Problem:
- With only a few physical nodes (e.g. 3 or 5), hashing their hostnames produces arbitrary, non-uniform points on the ring.
- One server might end up responsible for $60\%$ of the ring while another gets only $10\%$. This causes severe **hotspots** and uneven memory/CPU utilization.
- If a server fails, all its load dumps onto a **single successor node**, often triggering a cascading crash.

```text
[Hotspot without Vnodes]
            Node A (pos 10)
             /           \
            /             \   <-- Node B owns ~75% of ring!
           /               \
Node C (pos 50) ------------ Node B (pos 90)
```

#### The Solution: Virtual Nodes (Vnodes)
- Instead of placing each physical server once, map each physical server to **multiple virtual nodes** (e.g. 100 to 500 vnodes per server):
  - `NodeA#0`, `NodeA#1`, `NodeA#2`, ..., `NodeA#199`
  - `NodeB#0`, `NodeB#1`, `NodeB#2`, ..., `NodeB#199`
- Benefits of Virtual Nodes:
  1. **Uniform Key Distribution:** Standard deviation of key allocation drops dramatically, achieving near-perfect balance across physical machines.
  2. **Heterogeneous Hardware:** Powerful servers can be assigned proportionally more vnodes (e.g., Server with 64GB RAM gets 200 vnodes; Server with 32GB RAM gets 100 vnodes).
  3. **Even Cascading Distribution:** When a physical server fails, its keys are spread across *many* different remaining physical servers rather than crushing just one.

---

### Real-World Production Examples
- **Apache Cassandra & Amazon DynamoDB:** Distribute partition keys across cluster nodes using token rings and virtual nodes.
- **Memcached (Ketama Client):** Consistent hashing client-side library routing cache keys across Memcached nodes without inter-server communication.
- **Discord & Akamai / Cloudflare:** Route user sessions or cache assets to specific edge gateways or guild management workers.

---

## Topic 2: LRU Cache (Least Recently Used)

### What is it?
A **Least Recently Used (LRU) Cache** is a fixed-capacity, high-speed memory cache that discards the least recently accessed items first when it reaches maximum capacity.

Every access (`get`) or insertion (`put`) marks an item as **Most Recently Used (MRU)**. Items not requested for the longest time naturally drift toward the **Least Recently Used (LRU)** end and get evicted when new space is required.

---

### Why do we need it?
- **Principle of Locality (Temporal Locality):** Programs tend to access the same data repeatedly over short intervals. Keeping recently accessed items in RAM avoids expensive disk I/O, database queries, or external network calls.
- **Bounded Memory:** Systems have finite memory. Without an eviction policy, unbounded caches lead to `OutOfMemoryError` (OOM) or garbage collection freezes.

---

### Data Structure: Doubly Linked List + Hash Map

To achieve **$O(1)$ time complexity** for both `get` and `put`, an LRU cache combines two complementary data structures:

1. **Hash Map (`Map<Key, Node>`):**
   - Provides instant $O(1)$ lookup from key to the corresponding linked list node.
2. **Doubly Linked List (`Node: prev, next, key, value`):**
   - Maintains order of recency.
   - Removing any arbitrary node is $O(1)$ because we have pointers to both its `prev` and `next`.
   - Inserting a node at the head (MRU) is $O(1)$.
   - Evicting the node at the tail (LRU) is $O(1)$.

```text
  [Head / MRU]                                              [Tail / LRU]
 ┌────────────┐     ┌────────────┐     ┌────────────┐     ┌────────────┐
 │ Dummy Head │◄───►│ Node (k1)  │◄───►│ Node (k2)  │◄───►│ Dummy Tail │
 └────────────┘     └────────────┘     └────────────┘     └────────────┘
        ▲                 ▲                  ▲                  ▲
        │                 │                  │                  │
        │           ┌─────┴──────────────────┴─────┐            │
        └───────────┤   HashMap: {k1: Node, ...}   ├────────────┘
                    └──────────────────────────────┘
```

> **Implementation Tip:** Using sentinel **dummy head** and **dummy tail** nodes eliminates null checks and edge cases when adding/removing the first and last elements.

---

### Cache Eviction Policies Comparison

| Policy | Mechanism | Strengths | Weaknesses |
| --- | --- | --- | --- |
| **LRU (Least Recently Used)** | Evicts item untouched for the longest time | Simple, predictable, excellent for temporal locality | Vulnerable to batch scans / sequential read pollution |
| **LFU (Least Frequently Used)** | Tracks access frequency counts | Retains popular evergreen data | High memory overhead for counters; historical items stay stuck |
| **FIFO (First In First Out)** | Evicts oldest inserted item | Trivially simple queue | Frequently used items get evicted prematurely |
| **W-TinyLFU (Caffeine Cache)** | Window LRU admission filter + TinyLFU sketch | Industry state-of-the-art; resists scan pollution | Complex probabilistic counting filter |

---

### Cache Writing & Invalidation Patterns

When pairing an LRU cache with an underlying persistent datastore:

1. **Cache-Aside (Lazy Loading):**
   - Application checks cache first. On miss, reads from DB and writes to cache.
   - On write: Application updates DB, then invalidates (removes) the cache entry.
2. **Write-Through:**
   - Application writes to cache; cache synchronously writes to DB before returning success.
3. **Write-Behind (Write-Back):**
   - Application writes to cache; cache immediately returns and asynchronously flushes batches to DB. Risky on node crashes.
4. **Write-Around:**
   - Writes go directly to DB, bypassing cache. Prevents cache pollution from write-heavy data that isn't immediately read.

---

## How to Run the Java Examples

From this directory (`Day-02/`):

```bash
javac ConsistentHashingDemo.java LruCacheDemo.java
java ConsistentHashingDemo
java LruCacheDemo
```

### What the Demos Show:
1. **`ConsistentHashingDemo.java`**:
   - Compares classic modulo routing (`hash(k) % N`) vs Consistent Hashing with virtual nodes.
   - Simulates adding a node to a 3-node cluster with 10,000 keys:
     - Modulo routing forces **~75% of all keys to migrate** (massive cache eviction).
     - Consistent hashing migrates **only ~25% of keys** (specifically, only those assigned to the new node; all others remain untouched).
   - Demonstrates uniform distribution metrics across virtual nodes.
2. **`LruCacheDemo.java`**:
   - Zero-dependency implementation of thread-safe `LruCache` using custom Doubly Linked List and `HashMap`.
   - Real-world simulation: Cache eviction, hit/miss metric tracking, concurrent reader/writer threads.
   - Includes comparison with JDK `LinkedHashMap`'s `removeEldestEntry`.

---

## Quick Interview Questions to Review

1. **Why does modulo hashing (`hash(key) % N`) cause a cache stampede during autoscaling or server failure?**
   - Changing $N$ alters the modulus remainder for almost all keys. Nearly all existing cache mappings become invalid simultaneously, flooding the primary database.
2. **How do virtual nodes (vnodes) prevent cascading failures in consistent hashing?**
   - If a physical server dies, its vnodes are interleaved throughout the ring. Its keys are absorbed evenly across *all* remaining servers rather than dumping the entire burden onto one physical successor.
3. **Why do we use a Doubly Linked List instead of a Singly Linked List for an LRU cache?**
   - To remove a node in $O(1)$ time, we must update the previous node's pointer (`prev.next = next`). A singly linked list would require an $O(N)$ traversal from the head to find the preceding node.
4. **How would you handle cache penetration (requests for keys that do not exist anywhere in DB or cache)?**
   - Use a **Bloom Filter** in front of the cache to quickly detect non-existent keys without hitting the database, or cache `null` values with a very short TTL.
