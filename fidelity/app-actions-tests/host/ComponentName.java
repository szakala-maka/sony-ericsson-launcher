package android.content;

public final class ComponentName {
    private final String pkg, name;

    public ComponentName(String pkg, String name) {
        this.pkg = pkg;
        this.name = name;
    }

    public static ComponentName unflattenFromString(String value) {
        int slash = value.indexOf('/');
        if (slash < 0 || slash == value.length() - 1) return null;
        String pkg = value.substring(0, slash);
        String name = value.substring(slash + 1);
        return new ComponentName(pkg, name.startsWith(".") ? pkg + name : name);
    }

    public String getPackageName() { return pkg; }
    public String flattenToString() { return pkg + "/" + name; }

    @Override public boolean equals(Object other) {
        return other instanceof ComponentName && pkg.equals(((ComponentName) other).pkg)
                && name.equals(((ComponentName) other).name);
    }

    @Override public int hashCode() { return pkg.hashCode() ^ name.hashCode(); }
}
