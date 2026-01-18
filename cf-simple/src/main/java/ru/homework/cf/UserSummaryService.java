package ru.homework.cf;

import ru.homework.cf.model.Order;
import ru.homework.cf.model.UserProfile;
import ru.homework.cf.model.UserSummary;
import ru.homework.cf.service.OrdersService;
import ru.homework.cf.service.ProfileService;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * Сервис, который собирает сводку пользователя из двух блокирующих источников
 * с помощью CompletableFuture.
 */
public final class UserSummaryService {
    private final ProfileService profileService;
    private final OrdersService ordersService;
    private final Executor executor;

    public UserSummaryService(ProfileService profileService, OrdersService ordersService, Executor executor) {
        this.profileService = Objects.requireNonNull(profileService);
        this.ordersService = Objects.requireNonNull(ordersService);
        this.executor = Objects.requireNonNull(executor);
    }

    /**
     * Асинхронно собирает сводку по пользователю:
     * - профиль и заказы запрашиваются параллельно
     * - результат объединяется через thenCombine
     * - исключения пробрасываются наружу
     */
    public CompletableFuture<UserSummary> getUserSummary(String userId) {
        CompletableFuture<UserProfile> profileF =
                CompletableFuture.supplyAsync(() -> profileService.fetchProfile(userId), executor);

        CompletableFuture<List<Order>> ordersF =
                CompletableFuture.supplyAsync(() -> ordersService.fetchOrders(userId), executor);

        return profileF.thenCombine(ordersF, (profile, orders) -> {
            long total = 0;
            for (Order o : orders) {
                total += o.amountRub();
            }
            return new UserSummary(profile.userId(), profile.name(), orders.size(), total);
        });
    }
}
