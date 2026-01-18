package ru.homework.vt;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Запуск пачки блокирующих задач на виртуальных потоках с ограничением параллелизма.
 */
public final class BatchRunner {
    private final Work work;

    public BatchRunner(Work work) {
        this.work = Objects.requireNonNull(work);
    }

    /**
     * Выполняет doWork(id) для каждого id:
     * - каждая задача на виртуальном потоке
     * - ограничение параллельности maxParallelism (Semaphore)
     * - возвращаем map id -> result
     * - если упала любая задача — бросаем исключение
     */
    public Map<String, String> runAll(List<String> ids, int maxParallelism) {
        if (maxParallelism <= 0) {
            throw new IllegalArgumentException("maxParallelism must be > 0");
        }

        Semaphore sem = new Semaphore(maxParallelism);
        AtomicReference<Throwable> firstError = new AtomicReference<>(null);

        try (ExecutorService exec = Executors.newVirtualThreadPerTaskExecutor()) {
            List<CompletableFuture<Void>> futures = new ArrayList<>(ids.size());
            ConcurrentHashMap<String, String> results = new ConcurrentHashMap<>();

            for (String id : ids) {
                CompletableFuture<Void> f = CompletableFuture.runAsync(() -> {
                    // Если уже есть ошибка — можно быстро выйти (опционально)
                    if (firstError.get() != null) return;

                    boolean acquired = false;
                    try {
                        sem.acquire();
                        acquired = true;

                        String r = work.doWork(id);
                        results.put(id, r);
                    } catch (Throwable t) {
                        firstError.compareAndSet(null, t);
                    } finally {
                        if (acquired) {
                            sem.release();
                        }
                    }
                }, exec);

                futures.add(f);
            }

            // Дожидаемся всех
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();

            Throwable err = firstError.get();
            if (err != null) {
                if (err instanceof RuntimeException re) throw re;
                throw new RuntimeException(err);
            }

            // Возвращаем обычную Map (порядок не важен)
            return new HashMap<>(results);
        }
    }
}
