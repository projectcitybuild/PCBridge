package io.sentry.util;

/**
 * Replaces the class of the same name in the Sentry SDK. The engine JAR contains
 * this class and not the original.
 *
 * <p>The original keeps a {@link Random} in a {@link ThreadLocal} on each thread
 * that uses Sentry. The engine uses Sentry on threads that continue after a hot
 * reload, for example the server thread. Each of them then keeps the old engine
 * in memory, and no other thread can remove the value.
 *
 * <p>This class makes a new instance for each call. An instance is small, and its
 * constructor does not block.
 */
public final class SentryRandom {
    private SentryRandom() {
    }

    public static Random current() {
        return new Random();
    }
}
