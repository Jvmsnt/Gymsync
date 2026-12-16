import java.util.Arrays;

enum RateTier {
    REGULAR("Regular", 0),
    STUDENT("Student", 15),
    SENIOR("Senior", 20),
    PWD("PWD", 20);

    final String id;
    final int discount;
    final int monthly;
    final int walkIn;

    RateTier(String id, int discount) {
        this.id = id;
        this.discount = discount;
        monthly = 1000 * (100 - discount) / 100;
        walkIn = 100 * (100 - discount) / 100;
    }

    static String normalize(String raw) {
        var tier = parse(raw);
        return tier == null ? null : tier.id;
    }

    private static RateTier parse(String raw) {
        if (raw == null || raw.isBlank()) return REGULAR;
        String value = raw.trim();
        if ("Senior Citizen".equalsIgnoreCase(value)) return SENIOR;
        for (var tier : values()) {
            if (tier.id.equalsIgnoreCase(value)) return tier;
        }
        return null;
    }

    static RateTier forRecord(String raw) {
        var tier = parse(raw);
        return tier == null ? REGULAR : tier;
    }

    boolean needsId() { return this != REGULAR; }

    static String[] names() {
        return Arrays.stream(values()).map(t -> t.id).toArray(String[]::new);
    }
}
