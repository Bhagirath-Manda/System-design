import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Day 02 - LRU (Least Recently Used) Cache Demo
 *
 * Demonstrates:
 *   1. Custom O(1) LRU Cache implementation using HashMap + Doubly Linked List.
 *   2. Sentinel dummy head and tail nodes to eliminate null checks and edge cases.
 *   3. Eviction of stale keys when capacity limit is reached.
 *   4. Thread-safety and hit/miss/eviction metric tracking.
 *   5. Concurrent reader/writer stress test simulating a high-throughput cache tier.
 *   6. Comparison with JDK's built-in LinkedHashMap (removeEldestEntry).
 */
public class LruCacheDemo {

    /**
     * Doubly Linked List node holding key-value pair.
     */
    static class Node<K, V> {
        final K key;
        V value;
        Node<K, V> prev;
        Node<K, V> next;

        Node(K key, V value) {
            this.key = key;
            this.value = value;
        }

        @Override
        public String toString() {
            return "[" + key + "=" + value + "]";
        }
    }

    /**
     * Thread-safe O(1) LRU Cache implemented from scratch.
     */
    public static class CustomLruCache<K, V> {
        private final int capacity;
        private final Map<K, Node<K, V>> map;

        // Sentinel nodes
        private final Node<K, V> head; // Head.next is Most Recently Used (MRU)
        private final Node<K, V> tail; // Tail.prev is Least Recently Used (LRU)

        // Metrics
        private final AtomicLong hits = new AtomicLong(0);
        private final AtomicLong misses = new AtomicLong(0);
        private final AtomicLong evictions = new AtomicLong(0);

        public CustomLruCache(int capacity) {
            if (capacity <= 0) {
                throw new IllegalArgumentException("Capacity must be positive");
            }
            this.capacity = capacity;
            this.map = new HashMap<>(capacity);

            // Initialize circular sentinel nodes
            this.head = new Node<>(null, null);
            this.tail = new Node<>(null, null);
            head.next = tail;
            tail.prev = head;
        }

        /**
         * O(1) retrieval. Moves accessed element to MRU (head).
         */
        public synchronized V get(K key) {
            Node<K, V> node = map.get(key);
            if (node == null) {
                misses.incrementAndGet();
                return null;
            }
            hits.incrementAndGet();
            moveToHead(node);
            return node.value;
        }

        /**
         * O(1) insertion or update. If full, evicts LRU element at tail.
         */
        public synchronized void put(K key, V value) {
            Node<K, V> node = map.get(key);
            if (node != null) {
                // Key exists: update value and promote to MRU
                node.value = value;
                moveToHead(node);
                return;
            }

            // Key does not exist: create and insert at MRU
            Node<K, V> newNode = new Node<>(key, value);
            map.put(key, newNode);
            addFirst(newNode);

            // Check capacity limit
            if (map.size() > capacity) {
                Node<K, V> lru = removeLast();
                if (lru != null) {
                    map.remove(lru.key);
                    evictions.incrementAndGet();
                }
            }
        }

        /**
         * Removes a key explicitly from the cache.
         */
        public synchronized boolean remove(K key) {
            Node<K, V> node = map.remove(key);
            if (node != null) {
                unlink(node);
                return true;
            }
            return false;
        }

        public synchronized int size() {
            return map.size();
        }

        public int capacity() {
            return capacity;
        }

        public double hitRate() {
            long total = hits.get() + misses.get();
            return total == 0 ? 0.0 : (hits.get() * 100.0) / total;
        }

        public long getHits() { return hits.get(); }
        public long getMisses() { return misses.get(); }
        public long getEvictions() { return evictions.get(); }

        /**
         * Returns snapshot of keys ordered from MRU (head) to LRU (tail).
         */
        public synchronized List<K> keysInRecencyOrder() {
            List<K> list = new ArrayList<>();
            Node<K, V> curr = head.next;
            while (curr != tail) {
                list.add(curr.key);
                curr = curr.next;
            }
            return list;
        }

        // --- Internal Doubly Linked List Operations ---

        private void addFirst(Node<K, V> node) {
            node.next = head.next;
            node.prev = head;
            head.next.prev = node;
            head.next = node;
        }

        private void unlink(Node<K, V> node) {
            node.prev.next = node.next;
            node.next.prev = node.prev;
        }

        private void moveToHead(Node<K, V> node) {
            unlink(node);
            addFirst(node);
        }

        private Node<K, V> removeLast() {
            if (tail.prev == head) {
                return null; // Empty cache
            }
            Node<K, V> lru = tail.prev;
            unlink(lru);
            return lru;
        }
    }

    /**
     * JDK standard library alternative using LinkedHashMap.
     */
    public static class JdkLruCache<K, V> extends LinkedHashMap<K, V> {
        private final int capacity;

        public JdkLruCache(int capacity) {
            // initialCapacity, loadFactor, accessOrder = true (enables LRU instead of insertion order)
            super(capacity, 0.75f, true);
            this.capacity = capacity;
        }

        @Override
        protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
            return size() > capacity;
        }
    }

    public static void main(String[] args) throws InterruptedException {
        System.out.println("===============================================================");
        System.out.println("             DAY 02: LRU CACHE DEMONSTRATION                  ");
        System.out.println("===============================================================\n");

        // -------------------------------------------------------------
        // PART 1: Basic Operations & Recency Eviction
        // -------------------------------------------------------------
        System.out.println(">>> PART 1: BASIC OPERATIONS & LRU EVICTION (Capacity = 3)");
        CustomLruCache<String, String> cache = new CustomLruCache<>(3);

        System.out.println("  1. Adding: (A=10), (B=20), (C=30)");
        cache.put("A", "10");
        cache.put("B", "20");
        cache.put("C", "30");
        System.out.println("     Cache order [MRU -> LRU]: " + cache.keysInRecencyOrder());

        System.out.println("\n  2. Accessing key 'A' via get(\"A\") -> Value: " + cache.get("A"));
        System.out.println("     Notice 'A' is promoted back to head (MRU)!");
        System.out.println("     Cache order [MRU -> LRU]: " + cache.keysInRecencyOrder());

        System.out.println("\n  3. Adding new key (D=40). Capacity limit (3) exceeded!");
        cache.put("D", "40");
        System.out.println("     'B' was the least recently used, so 'B' was evicted.");
        System.out.println("     Cache order [MRU -> LRU]: " + cache.keysInRecencyOrder());
        System.out.println("     Lookup 'B' (expected null): " + cache.get("B") + " (Miss logged)");

        System.out.println("\n  4. Updating existing key 'C' with value 35: put(\"C\", \"35\")");
        cache.put("C", "35");
        System.out.println("     Cache order [MRU -> LRU]: " + cache.keysInRecencyOrder());
        System.out.printf("     Stats -> Hits: %d, Misses: %d, Evictions: %d, Hit Rate: %.1f%%%n%n",
                cache.getHits(), cache.getMisses(), cache.getEvictions(), cache.hitRate());

        // -------------------------------------------------------------
        // PART 2: Concurrent Multi-Threaded Cache Simulation
        // -------------------------------------------------------------
        System.out.println(">>> PART 2: CONCURRENT STRESS TEST (SIMULATING DATABASE CACHE TIER)");
        CustomLruCache<Integer, String> sharedCache = new CustomLruCache<>(50);
        int totalRequests = 20_000;
        int threadCount = 4;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch latch = new CountDownLatch(threadCount);

        // Pre-populate with hot keys 1 to 50
        for (int i = 1; i <= 50; i++) {
            sharedCache.put(i, "CachedData_#" + i);
        }

        long startTime = System.currentTimeMillis();
        for (int t = 0; t < threadCount; t++) {
            final int threadId = t;
            executor.submit(() -> {
                Random rng = new Random(42 + threadId);
                for (int i = 0; i < totalRequests / threadCount; i++) {
                    // 80/20 rule: 80% requests hit top 20 keys, 20% requests hit keys up to 150 (causing misses/evictions)
                    int key;
                    if (rng.nextDouble() < 0.80) {
                        key = rng.nextInt(20) + 1; // hot keys 1..20
                    } else {
                        key = rng.nextInt(150) + 1; // cold/miss keys
                    }

                    String val = sharedCache.get(key);
                    if (val == null) {
                        // Simulate DB read on cache miss and put into cache
                        sharedCache.put(key, "DB_Data_#" + key);
                    }
                }
                latch.countDown();
            });
        }

        latch.await();
        executor.shutdown();
        long duration = System.currentTimeMillis() - startTime;

        System.out.printf("  Completed %,d requests across %d threads in %d ms%n",
                totalRequests, threadCount, duration);
        System.out.printf("  Total Hits:      %,d%n", sharedCache.getHits());
        System.out.printf("  Total Misses:    %,d%n", sharedCache.getMisses());
        System.out.printf("  Total Evictions: %,d%n", sharedCache.getEvictions());
        System.out.printf("  Cache Hit Rate:  %.2f%%%n", sharedCache.hitRate());
        System.out.println("  [OK] Demonstrated 80/20 Zipfian access pattern with thread-safe eviction!\n");

        // -------------------------------------------------------------
        // PART 3: Quick JDK LinkedHashMap Comparison
        // -------------------------------------------------------------
        System.out.println(">>> PART 3: JDK BUILT-IN ALTERNATIVE (LinkedHashMap removeEldestEntry)");
        JdkLruCache<String, Integer> jdkCache = new JdkLruCache<>(2);
        jdkCache.put("X", 100);
        jdkCache.put("Y", 200);
        jdkCache.get("X"); // access X
        jdkCache.put("Z", 300); // evicts Y
        System.out.println("  JDK LinkedHashMap keys remaining: " + jdkCache.keySet() + " (Y evicted, X preserved)");

        System.out.println("\n===============================================================");
        System.out.println("                LRU CACHE DEMO FINISHED                        ");
        System.out.println("===============================================================");
    }
}
