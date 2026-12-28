package io.github.elvishan2008.redis.store;

/** How many random keys with an expiry were checked, and how many of them had expired and were removed. */
public record ExpirySample(int checked, int expired) {
}
