package android.content;

public final class Context {
    private final ContentResolver resolver;
    public Context(ContentProvider provider) {
        if (!provider.onCreate()) throw new AssertionError();
        resolver = new ContentResolver(provider);
    }
    public String getPackageName() { return "test.contacts"; }
    public ContentResolver getContentResolver() { return resolver; }
}
