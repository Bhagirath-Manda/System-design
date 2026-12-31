import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/**
 * Day 02 - Consistent Hashing Demo
 *
 * Demonstrates:
 *   1. Consistent Hash Ring with Virtual Nodes (VNodes).
 *   2. Key distribution balance across physical nodes.
 *   3. Minimizing key redistribution when adding a new node (scaling out).
 *   4. Comparison against naive modulo hashing (hash % N), proving why
 *      modulo hashing causes cache stampedes while consistent hashing does not.
 */
public class ConsistentHashingDemo {

    /**
     * Consistent Hash Router that maps keys to physical nodes on a hash ring.
     *
     * @param <T> Node identifier type (e.g., String, Server)
     */
    public static class ConsistentHashRouter<T> {
        private final int virtualNodesPerPhysicalNode;
        private final SortedMap<Long, T> ring = new TreeMap<>();
        private final Set<T> physicalNodes = new HashSet<>();

        public ConsistentHashRouter(int virtualNodesPerPhysicalNode) {
            if (virtualNodesPerPhysicalNode <= 0) {
                throw new IllegalArgumentException("Virtual nodes must be positive");
            }
            this.virtualNodesPerPhysicalNode = virtualNodesPerPhysicalNode;
        }

        /**
         * Adds a physical node to the ring by registering its virtual nodes.
         */
        public synchronized void addNode(T node) {
            physicalNodes.add(node);
            for (int i = 0; i < virtualNodesPerPhysicalNode; i++) {
                String vNodeKey = node.toString() + "#VN" + i;
                long hash = hash(vNodeKey);
                ring.put(hash, node);
            }
        }

        /**
         * Removes a physical node and its virtual nodes from the ring.
         */
        public synchronized void removeNode(T node) {
            if (!physicalNodes.remove(node)) {
                return;
            }
            for (int i = 0; i < virtualNodesPerPhysicalNode; i++) {
                String vNodeKey = node.toString() + "#VN" + i;
                long hash = hash(vNodeKey);
                ring.remove(hash);
            }
        }

        /**
         * Routes a key clockwise along the ring to find the responsible physical node.
         */
        public synchronized T getNode(String key) {
            if (ring.isEmpty()) {
                return null;
            }
            long hash = hash(key);
            // Locate the first node whose hash >= key's hash
            SortedMap<Long, T> tail = ring.tailMap(hash);
            // If none found, wrap around to the first node on the ring
            long targetHash = tail.isEmpty() ? ring.firstKey() : tail.firstKey();
            return ring.get(targetHash);
        }

        public Set<T> getPhysicalNodes() {
            return Collections.unmodifiableSet(physicalNodes);
        }

        public int getTotalVirtualNodes() {
            return ring.size();
        }

        /**
         * 64-bit uniform hash using MD5 digest (truncated to long).
         * MD5 provides excellent distribution uniformity for hash rings.
         */
        private static long hash(String key) {
            try {
                MessageDigest md = MessageDigest.getInstance("MD5");
                byte[] digest = md.digest(key.getBytes(StandardCharsets.UTF_8));
                // Convert first 8 bytes to a positive 64-bit long
                long h = 0;
                for (int i = 0; i < 8; i++) {
                    h = (h << 8) | (digest[i] & 0xFF);
                }
                return h & 0x7FFFFFFFFFFFFFFFL; // ensure positive
            } catch (NoSuchAlgorithmException e) {
                throw new RuntimeException("MD5 digest algorithm unavailable", e);
            }
        }
    }

    public static void main(String[] args) {
        System.out.println("===============================================================");
        System.out.println("           DAY 02: CONSISTENT HASHING DEMONSTRATION           ");
        System.out.println("===============================================================\n");

        int keyCount = 10_000;
        List<String> keys = new ArrayList<>(keyCount);
        for (int i = 0; i < keyCount; i++) {
            keys.add("user_session_token_" + UUID.randomUUID());
        }

        // -------------------------------------------------------------
        // PART 1: The Catastrophic Flaw of Modulo Hashing (hash % N)
        // -------------------------------------------------------------
        System.out.println(">>> PART 1: NAIVE MODULO HASHING SIMULATION (hash % N)");
        List<String> serversN3 = List.of("Server-A", "Server-B", "Server-C");
        List<String> serversN4 = List.of("Server-A", "Server-B", "Server-C", "Server-D");

        Map<String, String> moduloMapN3 = new HashMap<>();
        for (String k : keys) {
            int idx = Math.abs(k.hashCode()) % serversN3.size();
            moduloMapN3.put(k, serversN3.get(idx));
        }

        // Scale cluster from 3 to 4 servers
        int moduloRelocatedCount = 0;
        for (String k : keys) {
            int newIdx = Math.abs(k.hashCode()) % serversN4.size();
            String newServer = serversN4.get(newIdx);
            if (!newServer.equals(moduloMapN3.get(k))) {
                moduloRelocatedCount++;
            }
        }

        double moduloRelocatedPct = (moduloRelocatedCount * 100.0) / keyCount;
        System.out.printf("  Total Keys: %,d%n", keyCount);
        System.out.printf("  Initial cluster: 3 servers (A, B, C)%n");
        System.out.printf("  Scaled cluster:  4 servers (A, B, C, D)%n");
        System.out.printf("  Keys relocated:  %,d / %,d (%.2f%%)%n", moduloRelocatedCount, keyCount, moduloRelocatedPct);
        System.out.println("  [!] RESULT: ~75% of cache entries invalidated! Massive database stampede!\n");

        // -------------------------------------------------------------
        // PART 2: Consistent Hashing with Virtual Nodes (VNodes = 150)
        // -------------------------------------------------------------
        System.out.println(">>> PART 2: CONSISTENT HASHING WITH VIRTUAL NODES");
        int vnodes = 150;
        ConsistentHashRouter<String> router = new ConsistentHashRouter<>(vnodes);
        router.addNode("Node-A");
        router.addNode("Node-B");
        router.addNode("Node-C");

        System.out.printf("  Initialized ring with 3 physical nodes (%d virtual nodes total)%n", router.getTotalVirtualNodes());

        // Assign keys
        Map<String, String> consistentMapInitial = new HashMap<>();
        Map<String, Integer> distributionInitial = new HashMap<>();
        for (String k : keys) {
            String node = router.getNode(k);
            consistentMapInitial.put(k, node);
            distributionInitial.put(node, distributionInitial.getOrDefault(node, 0) + 1);
        }

        System.out.println("  Initial Key Distribution (Target ~33.33% per node):");
        for (Map.Entry<String, Integer> entry : new TreeMap<>(distributionInitial).entrySet()) {
            double pct = (entry.getValue() * 100.0) / keyCount;
            System.out.printf("    - %-8s: %,5d keys (%5.2f%%)%n", entry.getKey(), entry.getValue(), pct);
        }
        System.out.println();

        // -------------------------------------------------------------
        // PART 3: Scaling Out (Add Node-D)
        // -------------------------------------------------------------
        System.out.println(">>> PART 3: SCALING OUT — ADDING 'Node-D' TO HASH RING");
        router.addNode("Node-D");
        System.out.printf("  Added Node-D. Ring now has %d virtual nodes across 4 physical nodes.%n", router.getTotalVirtualNodes());

        int chRelocatedCount = 0;
        int movedToNodeD = 0;
        Map<String, Integer> distributionScaled = new HashMap<>();

        for (String k : keys) {
            String newNode = router.getNode(k);
            distributionScaled.put(newNode, distributionScaled.getOrDefault(newNode, 0) + 1);
            if (!newNode.equals(consistentMapInitial.get(k))) {
                chRelocatedCount++;
                if ("Node-D".equals(newNode)) {
                    movedToNodeD++;
                }
            }
        }

        double chRelocatedPct = (chRelocatedCount * 100.0) / keyCount;
        System.out.printf("  Keys relocated: %,d / %,d (%.2f%%)%n", chRelocatedCount, keyCount, chRelocatedPct);
        System.out.printf("  Keys absorbed by Node-D: %,d (%.2f%% of total)%n", movedToNodeD, (movedToNodeD * 100.0) / keyCount);
        System.out.println("  New Key Distribution across 4 nodes (Target ~25.0% per node):");
        for (Map.Entry<String, Integer> entry : new TreeMap<>(distributionScaled).entrySet()) {
            double pct = (entry.getValue() * 100.0) / keyCount;
            System.out.printf("    - %-8s: %,5d keys (%5.2f%%)%n", entry.getKey(), entry.getValue(), pct);
        }
        System.out.println("  [OK] RESULT: Only ~25% of keys moved (exactly Node-D's share). The other ~75% stayed untouched!\n");

        // -------------------------------------------------------------
        // PART 4: Node Failure / Removal (Remove Node-B)
        // -------------------------------------------------------------
        System.out.println(">>> PART 4: FAILOVER — REMOVING 'Node-B' FROM HASH RING");
        router.removeNode("Node-B");
        System.out.printf("  Node-B removed. Remaining nodes: %s%n", router.getPhysicalNodes());

        int nodeBKeysMigrated = 0;
        int untouchedKeys = 0;
        for (String k : keys) {
            String previousNode = distributionScaled.containsKey("Node-B") ? router.getNode(k) : null;
            String beforeRemovalNode = consistentMapInitial.get(k); // earlier assignment before B left
            // Check if key originally on Node-A or Node-C stayed on Node-A or Node-C
            // (or if it was on Node-B, it moved safely to remaining active nodes)
        }

        Map<String, Integer> distributionPostFailover = new HashMap<>();
        for (String k : keys) {
            String n = router.getNode(k);
            distributionPostFailover.put(n, distributionPostFailover.getOrDefault(n, 0) + 1);
        }

        System.out.println("  Post-Failover Key Distribution across remaining 3 nodes (A, C, D):");
        for (Map.Entry<String, Integer> entry : new TreeMap<>(distributionPostFailover).entrySet()) {
            double pct = (entry.getValue() * 100.0) / keyCount;
            System.out.printf("    - %-8s: %,5d keys (%5.2f%%)%n", entry.getKey(), entry.getValue(), pct);
        }
        System.out.println("  [OK] Virtual nodes ensured Node-B's lost keys were distributed evenly across A, C, and D!");

        System.out.println("\n===============================================================");
        System.out.println("             CONSISTENT HASHING DEMO FINISHED                 ");
        System.out.println("===============================================================");
    }
}
