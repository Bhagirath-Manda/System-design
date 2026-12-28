# Day 01 — Load Balancing & Rate Limiting

**Date:** 2026-12-28  
**Topics Covered:**
1. Load Balancing (Round Robin, Weighted Round Robin, Least Connections)
2. Rate Limiting (Token Bucket Algorithm)

---

## Topic 1: Load Balancing

### What is it?
A **Load Balancer (LB)** sits in front of a pool of backend servers and distributes incoming client requests across them. It prevents any single server from becoming overwhelmed, improves response times, and increases availability by routing around unhealthy servers.

```text
                ┌──► Server A (healthy)
Clients ──► [ Load Balancer ] ──► Server B (healthy)
                └──► Server C (unhealthy — skipped)
```

### Why do we need it?
- **Horizontal Scaling:** Add more servers behind the LB as traffic grows.
- **High Availability & Fault Tolerance:** Automatically stop sending traffic to crashed or unhealthy instances.
- **Better Performance:** Avoids hotspots by spreading load evenly (or proportionally to server capacity).
- **Decoupling:** Clients only need the LB's address, never individual backend IPs.

### Common Algorithms
| Algorithm | How It Works | Best For | Trade-off |
| --- | --- | --- | --- |
| **Round Robin** | Sends requests sequentially: A → B → C → A… | Identical servers, stateless requests | Ignores server load and hardware differences |
| **Weighted Round Robin** | Higher-weight servers receive proportionally more requests | Heterogeneous servers (e.g., one has 2× CPU/RAM) | Still ignores real-time active load |
| **Least Connections** | Picks the server with the fewest active connections | Long-lived or uneven requests (WebSockets, heavy DB queries) | Slightly more state to track |
| **IP Hash** | Hashes client IP to pick a server | Basic session stickiness | Uneven distribution if many users share a NAT IP |

### L4 vs L7 Load Balancing
- **Layer 4 (Transport — TCP/UDP):** Routes based on IP/port only. Very fast, low overhead.
- **Layer 7 (Application — HTTP/HTTPS):** Inspects URL paths, headers, cookies (e.g., route `/api` to API servers and `/images` to media servers). Supports TLS termination.

### Real-World Examples
- **AWS Elastic Load Balancing (ALB / NLB)**, **NGINX**, **HAProxy**, **Envoy**, **Cloudflare**.

### Java Example
See [`LoadBalancerDemo.java`](./LoadBalancerDemo.java), which implements:
- A `Server` model tracking `id`, `weight`, `healthy`, and `activeConnections`.
- **Round Robin**, **Weighted Round Robin** (smooth weighted algorithm), and **Least Connections** strategies.
- Automatic skipping of unhealthy servers.

---

## Topic 2: Rate Limiting (Token Bucket Algorithm)

### What is it?
A **Rate Limiter** controls how many requests a client (user, IP, API key) can make within a given time window. Excess requests are rejected (typically with HTTP `429 Too Many Requests`), queued, or throttled.

### Why do we need it?
- **Protect Against Abuse & DDoS:** Stops bots or runaway scripts from exhausting server resources.
- **Prevent Cascading Failures:** Keeps downstream services and databases within safe capacity.
- **Fair Usage & Billing:** Enforce per-tier quotas (e.g., free users: 60 req/min, pro users: 600 req/min).
- **Cost Control:** Avoid surprise bills from third-party APIs or autoscaling spikes.

### How the Token Bucket Algorithm Works
Imagine a bucket with a fixed **capacity** (max burst size) and a steady **refill rate** (tokens added per second):
1. When a request arrives, refill tokens based on elapsed time since the last check (capped at `capacity`).
2. If at least **1 token** is available, consume it and **allow** the request.
3. If the bucket is empty, **reject** the request (`429 Too Many Requests`).

```text
  Refill rate (r tokens/sec)
         │
         ▼
   ┌───────────┐
   │  ●  ●  ●  │  ◄── Capacity (max burst = b)
   │  ●  ●     │
   └─────┬─────┘
         │  1 token consumed per request
         ▼
   Allow (200) / Empty → Reject (429)
```

### Comparison with Other Rate Limiting Algorithms
| Algorithm | Burst Handling | Memory Usage | Key Trait |
| --- | --- | --- | --- |
| **Token Bucket** | Allows controlled bursts up to bucket capacity | O(1) per key | Smooth long-term rate + burst friendly (used by AWS, Stripe) |
| **Leaky Bucket** | Smooths bursts into constant outflow | Queue size | Fixed processing rate; old requests can starve |
| **Fixed Window Counter** | Double-rate spike at window edges | O(1) per key | Very simple, slightly inaccurate at boundaries |
| **Sliding Window Log** | Very accurate | O(requests in window) | High memory for busy clients |

### Where Rate Limiting Lives in Production
- Typically implemented at the **API Gateway** or reverse proxy using a shared store like **Redis** (with atomic Lua scripts) so multiple gateway instances share the same counters.
- Return helpful headers: `X-RateLimit-Limit`, `X-RateLimit-Remaining`, and `Retry-After`.

### Java Example
See [`TokenBucketRateLimiterDemo.java`](./TokenBucketRateLimiterDemo.java), which implements a thread-safe per-client Token Bucket rate limiter using fractional token refill based on `System.nanoTime()`.

---

## How to Run the Java Examples

From this directory (`Day-01/`):

```bash
javac LoadBalancerDemo.java TokenBucketRateLimiterDemo.java
java LoadBalancerDemo
java TokenBucketRateLimiterDemo
```

---

## Quick Interview Questions to Review
1. Why is Least Connections often preferred over Round Robin for WebSocket or streaming services?
2. How does a load balancer know a backend server is unhealthy? (Active health checks vs passive circuit breaking.)
3. Why is the Token Bucket algorithm preferred over Fixed Window Counter for public REST APIs?
4. In a distributed system with 5 API gateway instances, how do you avoid allowing 5× the intended rate limit?
