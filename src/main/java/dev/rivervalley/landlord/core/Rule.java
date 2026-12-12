package dev.rivervalley.landlord.core;

/** Expected gameplay rejection, safe to show to the player. */
public final class Rule extends RuntimeException {
    public Rule(String message) { super(message, null, false, false); }

    public static void require(boolean condition, String message) {
        if (!condition) throw new Rule(message);
    }

    public static <T> T check(T value, String message) {
        if (value == null) throw new Rule(message);
        return value;
    }

    public static int number(String value, int min, int max) {
        try {
            int n = Integer.parseInt(value);
            if (n >= min && n <= max) return n;
        } catch (NumberFormatException ignored) {}
        throw new Rule("请输入 " + min + " 到 " + max + " 的整数");
    }

    public static String name(String input) {
        String value = input.strip();
        require(!value.isBlank() && value.codePointCount(0, value.length()) <= 16
                && value.codePoints().noneMatch(c -> Character.isISOControl(c) || c == 167
                    || Character.getType(c) == Character.FORMAT), "名称需要 1 至 16 个可见字符");
        return value;
    }
}
