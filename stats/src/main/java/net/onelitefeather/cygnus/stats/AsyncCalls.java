package net.onelitefeather.cygnus.stats;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Runs the database calls of the repositories on their executor. Nothing throws into the caller: a call that
 * fails, or that the executor rejects because it is shut down, completes its future exceptionally.
 *
 * @author theEvilReaper
 * @version 1.0.0
 * @since 2.23.0
 */
final class AsyncCalls {

    private AsyncCalls() {
    }

    /**
     * Runs a call on the executor.
     *
     * @param executor runs the call
     * @param call     the call
     * @param <T>      the type of the result
     * @return the result; exceptionally when the call failed or was rejected
     */
    static <T> CompletableFuture<T> submit(Executor executor, Supplier<T> call) {
        return submit(executor, call, _ -> {
        });
    }

    /**
     * Runs a call on the executor and reports a failure before the future completes.
     *
     * @param executor  runs the call
     * @param call      the call
     * @param onFailure called with the reason when the call failed or was rejected
     * @param <T>       the type of the result
     * @return the result; exceptionally when the call failed or was rejected
     */
    static <T> CompletableFuture<T> submit(Executor executor, Supplier<T> call, Consumer<RuntimeException> onFailure) {
        CompletableFuture<T> result = new CompletableFuture<>();
        try {
            executor.execute(() -> {
                try {
                    result.complete(call.get());
                } catch (RuntimeException exception) {
                    onFailure.accept(exception);
                    result.completeExceptionally(exception);
                }
            });
        } catch (RejectedExecutionException exception) {
            onFailure.accept(exception);
            result.completeExceptionally(exception);
        }
        return result;
    }
}
