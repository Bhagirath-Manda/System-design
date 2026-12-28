import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Day 01 - Load Balancing Demo
 *
 * Demonstrates three classic load balancing algorithms with health-check filtering:
 *   1. Round Robin
 *   2. Smooth Weighted Round Robin (NGINX-style)
 *   3. Least Connections
 */
public class LoadBalancerDemo {

    static class Server {
        final String id;
        final int weight;
        boolean healthy;
        int activeConnections;

        // Used by Smooth Weighted Round Robin
        int currentWeight;

        Server(String id, int weight, boolean healthy, int activeConnections) {
            this.id = id;
            this.weight = weight;
            this.healthy = healthy;
            this.activeConnections = activeConnections;
            this.currentWeight = 0;
        }

        @Override
        public String toString() {
            return String.format("%s(w=%d, conn=%d, healthy=%s)", id, weight, activeConnections, healthy);
        }
    }

    static List<Server> healthyServers(List<Server> servers) {
        List<Server> result = new ArrayList<>();
        for (Server s : servers) {
            if (s.healthy) {
                result.add(s);
            }
        }
        if (result.isEmpty()) {
            throw new IllegalStateException("No healthy backend servers available");
        }
        return result;
    }

    /** 1. Round Robin: rotates evenly through healthy servers. */
    static class RoundRobinBalancer {
        private final List<Server> servers;
        private final AtomicInteger index = new AtomicInteger(0);

        RoundRobinBalancer(List<Server> servers) {
            this.servers = servers;
        }

        public Server nextServer() {
            List<Server> pool = healthyServers(servers);
            int i = Math.floorMod(index.getAndIncrement(), pool.size());
            return pool.get(i);
        }
    }

    /** 2. Smooth Weighted Round Robin: distributes requests proportionally without clumping. */
    static class WeightedRoundRobinBalancer {
        private final List<Server> servers;

        WeightedRoundRobinBalancer(List<Server> servers) {
            this.servers = servers;
        }

        public synchronized Server nextServer() {
            List<Server> pool = healthyServers(servers);
            int totalWeight = 0;
            Server best = null;

            for (Server s : pool) {
                s.currentWeight += s.weight;
                totalWeight += s.weight;
                if (best == null || s.currentWeight > best.currentWeight) {
                    best = s;
                }
            }

            best.currentWeight -= totalWeight;
            return best;
        }
    }

    /** 3. Least Connections: picks the healthy server currently handling the fewest requests. */
    static class LeastConnectionsBalancer {
        private final List<Server> servers;

        LeastConnectionsBalancer(List<Server> servers) {
            this.servers = servers;
        }

        public synchronized Server nextServer() {
            List<Server> pool = healthyServers(servers);
            Server best = pool.get(0);
            for (Server s : pool) {
                if (s.activeConnections < best.activeConnections) {
                    best = s;
                }
            }
            best.activeConnections++;
            return best;
        }
    }

    public static void main(String[] args) {
        System.out.println("=== 1. Round Robin (Server-C is unhealthy and skipped) ===");
        List<Server> rrServers = List.of(
                new Server("Server-A", 1, true, 0),
                new Server("Server-B", 1, true, 0),
                new Server("Server-C", 1, false, 0),
                new Server("Server-D", 1, true, 0)
        );
        RoundRobinBalancer rr = new RoundRobinBalancer(rrServers);
        for (int req = 1; req <= 6; req++) {
            System.out.printf("Request %d -> %s%n", req, rr.nextServer().id);
        }

        System.out.println("\n=== 2. Smooth Weighted Round Robin (A=5, B=1, C=1) ===");
        List<Server> wrrServers = List.of(
                new Server("Server-A", 5, true, 0),
                new Server("Server-B", 1, true, 0),
                new Server("Server-C", 1, true, 0)
        );
        WeightedRoundRobinBalancer wrr = new WeightedRoundRobinBalancer(wrrServers);
        for (int req = 1; req <= 7; req++) {
            System.out.printf("Request %d -> %s%n", req, wrr.nextServer().id);
        }

        System.out.println("\n=== 3. Least Connections ===");
        List<Server> lcServers = List.of(
                new Server("Server-A", 1, true, 5),
                new Server("Server-B", 1, true, 2),
                new Server("Server-C", 1, true, 4)
        );
        LeastConnectionsBalancer lc = new LeastConnectionsBalancer(lcServers);
        for (int req = 1; req <= 5; req++) {
            Server chosen = lc.nextServer();
            System.out.printf("Request %d -> %s (active connections now: %d)%n",
                    req, chosen.id, chosen.activeConnections);
        }
    }
}
