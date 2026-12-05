package io.github.lumpq.darkforest.force.cost;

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
public record MoneyCostType(Plugin owner) implements ForceCostType {

    @Override
    public String id() {
        return "money";
    }

    @Override
    public CostEntry parse(ConfigurationSection e, CustomItems items) {
        double amount = e.getDouble("amount", 0);
        if (amount <= 0) throw new IllegalArgumentException("amount 는 0보다 커야 합니다.");
        return new Entry(amount);
    }

    @SuppressWarnings("unchecked")
    private static Object economy() {
        try {
            Class<?> c = Class.forName("net.milkbowl.vault.economy.Economy");
            RegisteredServiceProvider<Object> rsp = Bukkit.getServicesManager().getRegistration((Class<Object>) c);
            return rsp != null ? rsp.getProvider() : null;
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
    }

    private static Object call(Object eco, String name, Object... args) throws ReflectiveOperationException {
        Class<?> iface = Class.forName("net.milkbowl.vault.economy.Economy");
        Class<?>[] types = new Class<?>[args.length];
        for (int i = 0; i < args.length; i++) types[i] = args[i] instanceof Double ? double.class : OfflinePlayer.class;
        Method m = iface.getMethod(name, types);
        return m.invoke(eco, args);
    }

    private record Entry(double amount) implements CostEntry {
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
            Object eco = economy();
            if (eco == null) return false;
            try {
                return (Boolean) call(eco, "has", c.player(), amount);
            } catch (ReflectiveOperationException | RuntimeException e) {
                return false;
            }
        }

        @Override
        public String haveText(CostContext c) {
            Object eco = economy();
            if (eco == null) return "-";
            try {
                return fmt((Double) call(eco, "getBalance", c.player()));
            } catch (ReflectiveOperationException | RuntimeException e) {
                return "?";
            }
        }

        @Override
        public boolean take(CostContext c) {
            Object eco = economy();
            if (eco == null) return false;
            try {
                Object resp = call(eco, "withdrawPlayer", c.player(), amount);
                return (Boolean) resp.getClass().getMethod("transactionSuccess").invoke(resp);
            } catch (ReflectiveOperationException | RuntimeException e) {
                return false;
            }
        }

        @Override
        public void refund(CostContext c, double percent) {
            Object eco = economy();
            if (eco == null) return;
            try {
                call(eco, "depositPlayer", c.player(), amount * percent / 100.0);
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
        }

        private static String fmt(double d) {
            return d == Math.floor(d) ? String.valueOf((long) d) : String.format(Locale.ROOT, "%.2f", d);
        }
    }
}
