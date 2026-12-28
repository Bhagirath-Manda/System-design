import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Day 01 - Token Bucket Rate Limiter Demo
 *
 * Thread-safe per-client rate limiter using the Token Bucket algorithm.
 * Allows short bursts up to `capacity` and refills steadily at `refillTokensPerSecond`.
 */
public class TokenBucketRateLimiterDemo {

    static class TokenBucket {
        private final double capacity;
        private final double refillTokensPerNano;
        private double tokens;
        private long lastRefillNanos;

        TokenBucket(double capacity, double refillTokensPerSecond) {
            if (capacity <= 0 || refillTokensPerSecond <= 0) {
                throw new IllegalArgumentException("Capacity and refill rate must be positive");
            }
            this.capacity = capacity;
            this.refillTokensPerNano = refillTokensPerSecond / 1_000_000_000.0;
            this.tokens = capacity; // start full so initial bursts are allowed
            this.lastRefillNanos = System.nanoTime();
        }

        public synchronized boolean tryConsume() {
            refill();
            if (tokens >= 1.0) {
                tokens -= 1.0;
                return true;
            }
            return false;
        }

        public synchronized double availableTokens() {
            refill();
            return tokens;
        }

        private void refill() {
            long now = System.nanoTime();
            long elapsedNanos = now - lastRefillNanos;
            if (elapsedNanos > 0) {
                double tokensToAdd = elapsedNanos * refillTokensPerNano;
                tokens = Math.min(capacity, tokens + tokensToAdd);
                lastRefillNanos = now;
            }
        }
    }

    static class RateLimiterService {
        private final double capacity;
        private final double refillTokensPerSecond;
        private final Map<String, TokenBucket> buckets = new ConcurrentHashMap<>();

        RateLimiterService(double capacity, double refillTokensPerSecond) {
            this.capacity = capacity;
            this.refillTokensPerSecond = refillTokensPerSecond;
        }

        public boolean allowRequest(String clientId) {
            TokenBucket bucket = buckets.computeIfAbsent(
                    clientId,
                    id -> new TokenBucket(capacity, refillTokensPerSecond)
            );
            return bucket.tryConsume();
        }

        public double remainingTokens(String clientId) {
            TokenBucket bucket = buckets.get(clientId);
            return bucket == null ? capacity : bucket.availableTokens();
        }
    }

    public static void main(String[] args) throws InterruptedException {
        // Capacity = 3 tokens (max burst), Refill rate = 2 tokens per second
        RateLimiterService limiter = new RateLimiterService(3, 2);
        String alice = "user-alice";
        String bob = "user-bob";

        System.out.println("=== Burst of 5 requests from Alice (capacity=3, refill=2/sec) ===");
        for (int i = 1; i <= 5; i++) {
            boolean allowed = limiter.allowRequest(alice);
            System.out.printf("Alice req %d: %s (remaining: %.2f)%n",
                    i, allowed ? "200 OK" : "429 Too Many Requests", limiter.remainingTokens(alice));
        }

        System.out.println("\n=== Independent bucket for Bob ===");
        boolean bobAllowed = limiter.allowRequest(bob);
        System.out.printf("Bob req 1:   %s (remaining: %.2f)%n",
                bobAllowed ? "200 OK" : "429 Too Many Requests", limiter.remainingTokens(bob));

        System.out.println("\n=== Sleeping 1.1 seconds to refill ~2 tokens for Alice ===");
        Thread.sleep(1100);

        for (int i = 6; i <= 8; i++) {
            boolean allowed = limiter.allowRequest(alice);
            System.out.printf("Alice req %d: %s (remaining: %.2f)%n",
                    i, allowed ? "200 OK" : "429 Too Many Requests", limiter.remainingTokens(alice));
        }
    }
}
