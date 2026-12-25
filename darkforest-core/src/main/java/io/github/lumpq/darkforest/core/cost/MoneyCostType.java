package io.github.lumpq.darkforest.core.cost;

import io.github.lumpq.darkforest.cost.CostContext;
import io.github.lumpq.darkforest.cost.CostEntry;
import io.github.lumpq.darkforest.cost.CostItems;
import io.github.lumpq.darkforest.cost.CostType;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.lang.reflect.Method;
import java.util.Locale;

/**
 * type: money, amount: 금액. Vault 경제 플러그인이 있어야 합니다. (Vault 를 컴파일 의존성으로 두지 않고 리플렉션으로 호출)
 * Vault 가 없으면 이 비용은 항상 지불 불가로 처리됩니다.
 */
public final class MoneyCostType implements CostType {
    private record VaultAccess(Class<?> economy, Method has, Method balance, Method withdraw,
                               Method deposit, Method transactionSuccess) {}

    private final Plugin owner;
    private volatile VaultAccess vaultAccess;

    public MoneyCostType(Plugin owner) {
        this.owner = owner;
    }

    @Override
    public Plugin owner() {
        return owner;
    }

    @Override
    public String id() {
        return "money";
    }

    @Override
    public CostEntry parse(ConfigurationSection e, CostItems items) {
        double amount = e.getDouble("amount", 0);
        if (amount <= 0) throw new IllegalArgumentException("amount 는 0보다 커야 합니다.");
        return new Entry(this, amount);
    }

    @SuppressWarnings("unchecked")
    private Object economy() {
        try {
            VaultAccess access = access();
            RegisteredServiceProvider<Object> rsp = Bukkit.getServicesManager()
                    .getRegistration((Class<Object>) access.economy());
            return rsp != null ? rsp.getProvider() : null;
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        } catch (ReflectiveOperationException e) {
            Bukkit.getLogger().warning("Vault 경제 API 메서드를 찾지 못했습니다: " + e.getMessage());
            return null;
        }
    }

    private VaultAccess access() throws ReflectiveOperationException {
        VaultAccess current = vaultAccess;
        if (current != null) return current;
        synchronized (this) {
            current = vaultAccess;
            if (current != null) return current;
            Class<?> economy = Class.forName("net.milkbowl.vault.economy.Economy");
            Method withdraw = economy.getMethod("withdrawPlayer", OfflinePlayer.class, double.class);
            current = new VaultAccess(economy,
                    economy.getMethod("has", OfflinePlayer.class, double.class),
                    economy.getMethod("getBalance", OfflinePlayer.class),
                    withdraw,
                    economy.getMethod("depositPlayer", OfflinePlayer.class, double.class),
                    withdraw.getReturnType().getMethod("transactionSuccess"));
            vaultAccess = current;
            return current;
        }
    }

    private static Object invoke(Method method, Object economy, Object... args) throws ReflectiveOperationException {
        return method.invoke(economy, args);
    }

    private record Entry(MoneyCostType service, double amount) implements CostEntry {
        @Override
        public String type() {
            return "money";
        }

        @Override
        public String displayName() {
            return "돈";
        }

        @Override
        public String amountText() {
            return fmt(amount);
        }

        @Override
        public boolean has(CostContext c) {
            Object eco = service.economy();
            if (eco == null) return false;
            try {
                return (Boolean) invoke(service.access().has(), eco, c.player(), amount);
            } catch (ReflectiveOperationException | RuntimeException e) {
                return false;
            }
        }

        @Override
        public String haveText(CostContext c) {
            Object eco = service.economy();
            if (eco == null) return "-";
            try {
                return fmt((Double) invoke(service.access().balance(), eco, c.player()));
            } catch (ReflectiveOperationException | RuntimeException e) {
                return "?";
            }
        }

        @Override
        public boolean take(CostContext c) {
            Object eco = service.economy();
            if (eco == null) return false;
            try {
                Object resp = invoke(service.access().withdraw(), eco, c.player(), amount);
                return (Boolean) service.access().transactionSuccess().invoke(resp);
            } catch (ReflectiveOperationException | RuntimeException e) {
                return false;
            }
        }

        @Override
        public void refund(CostContext c, double percent) {
            Object eco = service.economy();
            if (eco == null) return;
            try {
                Object resp = invoke(service.access().deposit(), eco, c.player(), amount * percent / 100.0);
                if (!(Boolean) service.access().transactionSuccess().invoke(resp)) {
                    Bukkit.getLogger().warning("Vault 환급 거래가 실패했습니다 (" + amount + " x " + percent + "%).");
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                Bukkit.getLogger().warning("Vault 환급 중 오류가 발생했습니다: " + e.getMessage());
            }
        }

        private static String fmt(double d) {
            return d == Math.floor(d) ? String.valueOf((long) d) : String.format(Locale.ROOT, "%.2f", d);
        }
    }
}
