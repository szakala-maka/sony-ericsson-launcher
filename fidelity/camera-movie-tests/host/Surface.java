package android.view;
public final class Surface {
    public boolean released;
    public boolean isValid() { return !released; }
    public void release() {
        if (released) throw new AssertionError("Surface released twice");
        released = true;
    }
}
