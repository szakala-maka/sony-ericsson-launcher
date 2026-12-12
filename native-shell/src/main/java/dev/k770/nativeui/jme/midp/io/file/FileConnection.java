package dev.k770.nativeui.jme.midp.io.file;
import java.io.*;
import java.util.Enumeration;
public interface FileConnection extends dev.k770.nativeui.jme.midp.io.Connection {
    long availableSize(); void create() throws IOException; void delete() throws IOException;
    boolean exists(); long fileSize(); String getName(); String getPath(); String getURL();
    boolean isDirectory(); Enumeration<String> list() throws IOException;
    Enumeration<String> list(String filter,boolean hidden) throws IOException;
    void mkdir() throws IOException; InputStream openInputStream() throws IOException;
    OutputStream openOutputStream() throws IOException;
}
