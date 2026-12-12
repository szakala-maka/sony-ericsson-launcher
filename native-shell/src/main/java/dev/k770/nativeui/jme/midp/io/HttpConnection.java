package dev.k770.nativeui.jme.midp.io;
public interface HttpConnection extends Connection {
    String getHeaderField(String name); String getHost(); long getLength(); int getResponseCode();
    java.io.InputStream openInputStream(); void setRequestMethod(String method);
    void setRequestProperty(String key,String value);
}
