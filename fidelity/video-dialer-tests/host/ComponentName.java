package android.content;

public class ComponentName {
    private final String pkg, name;
    public ComponentName(String pkg, String name) { this.pkg = pkg; this.name = name; }
    @Override public int hashCode() { return pkg.hashCode() ^ name.hashCode(); }
    @Override public boolean equals(Object other) {
        if (!(other instanceof ComponentName)) return false;
        ComponentName c = (ComponentName) other;
        return pkg.equals(c.pkg) && name.equals(c.name);
    }
}
